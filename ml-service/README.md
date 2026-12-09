# DCRMS ML/DS Service

Small Flask microservice backing two DCRMS features:
1. **Image category prediction** (`POST /predict-category`) - Feature 1
2. **Complaint volume forecasting** (`POST /forecast`) - Feature 4

It is entirely optional at runtime: if it isn't running, the Spring Boot app's
`MlPredictionClient` / `ForecastClient` fall back to local demo/linear-trend logic
automatically, so the main DCRMS app always works without this service.

## Quick start - real predictions (no training needed)

The service uses OpenAI's pretrained **CLIP** model to score a photo against plain-English
descriptions of each category (garbage, pothole, leaking pipe, broken street light, ...).
It is a real model, but it is *not* trained or evaluated on DCRMS photos, so treat results
as suggestions - the UI always asks the citizen to verify.

```cmd
cd ml-service
python -m venv venv
venv\Scripts\activate
pip install -r requirements.txt
python app.py
```

- The first start downloads the model (~600 MB) from Hugging Face - wait for
  `CLIP model ready.` in the console before using the app.
- Open `http://localhost:5001/health` - it should show `"zeroShotAvailable": true`.
- Runs on `http://localhost:5001` (matches `dcrms.ml.service-url`).

Order of preference inside `/predict-category`: your own trained CNN (if
`model/complaint_classifier.h5` exists) -> CLIP zero-shot -> random demo guess
(`"demo": true`, only if torch/transformers are not installed or `DEMO_MODE=true`).

## Optional: train your own CNN

1. Add real labelled images under `datasets/<category>/` - see `datasets/README.md`.
2. `pip install tensorflow` and run `python training/train_model.py`.
3. Restart `python app.py` - the trained model is used automatically.

## Endpoints

| Method | Path               | Body                                          | Response                                      |
|--------|--------------------|------------------------------------------------|------------------------------------------------|
| GET    | `/health`          | -                                              | `{status, demoMode, modelLoaded}`               |
| POST   | `/predict-category`| multipart form, field `image`                  | `{category, confidence, demo, method, lowConfidence}` |
| POST   | `/forecast`        | JSON `{monthlyCounts: [...], periods: N}`      | `{predictions: [...], insufficientData}`        |

## Configuration (Spring Boot side)

In `src/main/resources/application.properties`:
```properties
dcrms.ml.service-url=http://localhost:5001
dcrms.ml.demo-mode=false
dcrms.ml.timeout-ms=4000
```
