"""
Zero-shot complaint-category prediction using OpenAI's CLIP model (via Hugging Face).

Why this exists: a custom CNN needs a labelled dataset we don't have. CLIP is a
pretrained image/text model that can score a photo against plain-English descriptions
of each category WITHOUT any DCRMS-specific training. It is a real model doing real
inference - but it is NOT trained or evaluated on DCRMS complaint photos, so its
accuracy on your data is unmeasured. Treat results as suggestions (the UI already does).

First use downloads the model (~600 MB) from Hugging Face, then it is cached locally.
Requires: pip install torch transformers pillow
"""
import logging
import math

log = logging.getLogger("dcrms-zero-shot")

MODEL_NAME = "openai/clip-vit-base-patch32"

# Several descriptions per category - more robust than a single prompt.
CATEGORY_PROMPTS = {
    "Sanitation": [
        "a photo of garbage and litter piled up on a street",
        "a photo of an overflowing garbage bin",
        "a photo of waste dumped in a public place",
    ],
    "Road Damage": [
        "a photo of a pothole in a road",
        "a photo of a cracked and damaged road surface",
        "a photo of a broken road with holes",
    ],
    "Water": [
        "a photo of a leaking water pipe",
        "a photo of a burst water pipeline with water gushing out",
        "a photo of water leakage on a street",
    ],
    "Electricity": [
        "a photo of exposed electric wires hanging down",
        "a photo of a damaged electric pole or transformer",
        "a photo of tangled power cables on a utility pole",
    ],
    "Street Light": [
        "a photo of a broken street light",
        "a photo of a street lamp post that is not working",
        "a photo of a damaged street lamp",
    ],
    "Drainage": [
        "a photo of a blocked drain full of dirty water",
        "a photo of an overflowing sewer on a street",
        "a photo of a clogged drain and sewage",
    ],
    "Public Area": [
        "a photo of a damaged park bench or playground",
        "a photo of vandalised public property",
        "a photo of a dirty or broken public toilet or bus stop",
    ],
    "Other": [
        "a photo of a person or people",
        "a photo of an indoor room or an everyday object",
        "a photo unrelated to any civic problem",
    ],
}

CATEGORIES = list(CATEGORY_PROMPTS.keys())
LOW_CONFIDENCE_THRESHOLD = 0.45

_model = None
_processor = None


def zero_shot_available() -> bool:
    """True if torch + transformers are installed (does not load the model)."""
    try:
        import torch  # noqa: F401
        import transformers  # noqa: F401
        return True
    except Exception:
        return False


def _ensure_loaded():
    global _model, _processor
    if _model is not None:
        return
    from transformers import CLIPModel, CLIPProcessor  # type: ignore
    log.info("Loading CLIP model '%s' (first run downloads ~600 MB)...", MODEL_NAME)
    _model = CLIPModel.from_pretrained(MODEL_NAME)
    _processor = CLIPProcessor.from_pretrained(MODEL_NAME)
    _model.eval()
    log.info("CLIP model ready.")


def warm_up():
    """Load the model now so the first citizen request is not slow."""
    _ensure_loaded()


def aggregate_to_categories(prompt_probs):
    """
    Turns per-prompt probabilities (flat list, in CATEGORY_PROMPTS order) into
    per-category probabilities by summing each category's prompts, then renormalising.
    Pure function - unit-testable without any model.
    """
    result = {}
    index = 0
    for category, prompts in CATEGORY_PROMPTS.items():
        result[category] = sum(prompt_probs[index:index + len(prompts)])
        index += len(prompts)
    total = sum(result.values())
    if total <= 0:
        raise ValueError("Probabilities sum to zero")
    return {c: p / total for c, p in result.items()}


def _softmax(values):
    m = max(values)
    exps = [math.exp(v - m) for v in values]
    s = sum(exps)
    return [e / s for e in exps]


def predict_zero_shot(image_file):
    """Returns (category, confidence, low_confidence_flag)."""
    import torch  # type: ignore
    from PIL import Image  # type: ignore

    _ensure_loaded()
    image = Image.open(image_file.stream).convert("RGB")
    texts = [p for prompts in CATEGORY_PROMPTS.values() for p in prompts]

    inputs = _processor(text=texts, images=image, return_tensors="pt", padding=True)
    with torch.no_grad():
        logits = _model(**inputs).logits_per_image[0].tolist()  # one score per prompt

    per_category = aggregate_to_categories(_softmax(logits))
    best = max(per_category, key=per_category.get)
    confidence = per_category[best]
    return best, confidence, confidence < LOW_CONFIDENCE_THRESHOLD
