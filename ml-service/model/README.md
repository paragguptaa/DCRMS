This folder holds the trained model file once you run training/train_model.py:

  complaint_classifier.h5

Until that file exists, app.py automatically runs in DEMO_MODE (or falls back to it
even if DEMO_MODE=false), so the service is always usable during development/demo
without a trained model.
