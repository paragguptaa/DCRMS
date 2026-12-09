"""
DCRMS ML/DS microservice.

Two endpoints, both called by the Spring Boot app (see MlPredictionClient / ForecastClient):

  POST /predict-category   - image -> {category, confidence}
  POST /forecast            - {monthlyCounts, periods} -> {predictions}

DEMO_MODE (env var, default "true") controls whether /predict-category uses a real
trained model (inference/predict.py) or a lightweight rule-based mock. See README.md
for how to switch to REAL mode once you have trained a model.

This service is intentionally optional: if it is not running, Spring Boot's clients
fall back to a local demo prediction / linear-trend forecast on their own, so the main
app always still works.
"""
import os
import random
import logging

from flask import Flask, request, jsonify

from inference.predict import predict_image, model_is_loaded
from inference.zero_shot import zero_shot_available, predict_zero_shot, warm_up
from utils.forecasting import forecast_next_periods

logging.basicConfig(level=logging.INFO)
log = logging.getLogger("dcrms-ml-service")

app = Flask(__name__)

# DEMO_MODE=true forces the random/mock prediction. Default is false: use a trained
# model if present, else the CLIP zero-shot model, else (only if neither is installed) demo.
DEMO_MODE = os.environ.get("DEMO_MODE", "false").lower() == "true"
CATEGORIES = [
    "Sanitation", "Road Damage", "Water", "Electricity",
    "Street Light", "Drainage", "Public Area", "Other",
]


@app.route("/health", methods=["GET"])
def health():
    return jsonify({
        "status": "up",
        "demoMode": DEMO_MODE,
        "trainedModelLoaded": model_is_loaded(),
        "zeroShotAvailable": zero_shot_available(),
    })


@app.route("/predict-category", methods=["POST"])
def predict_category():
    if "image" not in request.files:
        return jsonify({"error": "No image file provided"}), 400

    image_file = request.files["image"]
    if image_file.filename == "":
        return jsonify({"error": "Empty filename"}), 400

    if not DEMO_MODE:
        # 1) Your own trained CNN, if you have trained one (training/train_model.py)
        if model_is_loaded():
            try:
                category, confidence = predict_image(image_file)
                return jsonify({"category": category, "confidence": round(confidence, 2),
                                "demo": False, "method": "trained CNN",
                                "lowConfidence": confidence < 0.5})
            except Exception as e:  # noqa: BLE001
                log.exception("Trained-model inference failed: %s", e)
                image_file.stream.seek(0)

        # 2) Pretrained CLIP zero-shot model (no training data needed)
        if zero_shot_available():
            try:
                category, confidence, low = predict_zero_shot(image_file)
                log.info("CLIP prediction: %s (%.2f)", category, confidence)
                return jsonify({"category": category, "confidence": round(confidence, 2),
                                "demo": False, "method": "CLIP zero-shot",
                                "lowConfidence": low})
            except Exception as e:  # noqa: BLE001
                log.exception("CLIP inference failed: %s", e)

    # 3) DEMO fallback - random, always flagged demo=true. Never presented as real.
    category = random.choice(CATEGORIES)
    confidence = round(random.uniform(0.55, 0.85), 2)
    log.info("Demo prediction: %s (%.2f)", category, confidence)
    return jsonify({"category": category, "confidence": confidence, "demo": True,
                    "method": "demo", "lowConfidence": True})


@app.route("/forecast", methods=["POST"])
def forecast():
    data = request.get_json(silent=True) or {}
    monthly_counts = data.get("monthlyCounts", [])
    periods = int(data.get("periods", 2))

    if len(monthly_counts) < 3:
        return jsonify({
            "predictions": [],
            "insufficientData": True,
            "message": "Insufficient historical data for reliable forecasting.",
        }), 200

    predictions = forecast_next_periods(monthly_counts, periods)
    return jsonify({"predictions": predictions, "insufficientData": False})


if __name__ == "__main__":
    log.info("Starting DCRMS ML service (DEMO_MODE=%s, trainedModel=%s, zeroShot=%s)",
             DEMO_MODE, model_is_loaded(), zero_shot_available())
    if not DEMO_MODE and not model_is_loaded() and zero_shot_available():
        warm_up()  # download/load CLIP now so the first request isn't slow
    app.run(host="0.0.0.0", port=int(os.environ.get("PORT", 5001)))
