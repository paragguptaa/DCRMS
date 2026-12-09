"""
Real-model inference for complaint category prediction.

This module is deliberately honest about the fact that a trained model may not exist
yet: model_is_loaded() returns False until model/complaint_classifier.h5 (or .pt) is
actually present, and app.py only calls predict_image() when that's true and
DEMO_MODE=false. Until then, the app runs entirely on the demo/mock prediction path -
this file is scaffolding for when you DO train a model (see /training).

Expected model contract (once trained):
  Input : a single RGB image
  Output: (category: str, confidence: float in [0,1])
"""
import os
from pathlib import Path

MODEL_PATH = Path(__file__).parent.parent / "model" / "complaint_classifier.h5"

CATEGORIES = [
    "Sanitation", "Road Damage", "Water", "Electricity",
    "Street Light", "Drainage", "Public Area", "Other",
]

_model = None


def model_is_loaded() -> bool:
    """True only if a real trained model file exists AND has been loaded into memory."""
    global _model
    if _model is not None:
        return True
    if not MODEL_PATH.exists():
        return False
    try:
        _load_model()
        return _model is not None
    except Exception:
        return False


def _load_model():
    """Loads the trained Keras/TensorFlow model. Only called once a model file exists."""
    global _model
    # Imported lazily so this dependency is optional until you actually train a model -
    # see requirements.txt / README.md for enabling REAL mode.
    import tensorflow as tf  # type: ignore
    _model = tf.keras.models.load_model(str(MODEL_PATH))


def predict_image(image_file) -> tuple[str, float]:
    """Runs the trained model on an uploaded image file. Raises if no model is loaded."""
    if not model_is_loaded():
        raise RuntimeError("No trained model available - run in DEMO_MODE instead.")

    import numpy as np  # type: ignore
    from PIL import Image  # type: ignore

    img = Image.open(image_file.stream).convert("RGB").resize((224, 224))
    array = np.expand_dims(np.array(img) / 255.0, axis=0)

    predictions = _model.predict(array)[0]
    best_index = int(np.argmax(predictions))
    return CATEGORIES[best_index], float(predictions[best_index])
