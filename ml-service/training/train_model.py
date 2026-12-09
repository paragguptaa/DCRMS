"""
Training script for the complaint-image category classifier.

THIS IS A STARTING POINT, NOT A TRAINED MODEL. Running it requires you to first
populate datasets/ with real labelled photos (see datasets/README.md) - without
real data this will train on nothing meaningful. That is intentional: we are not
going to fabricate a dataset and pretend it produces a real model.

Usage (once you have real images in datasets/<category>/*.jpg):
    cd ml-service
    pip install -r requirements.txt
    python training/train_model.py

Produces: model/complaint_classifier.h5
After training, set DEMO_MODE=false when starting app.py to use the real model.
"""
from pathlib import Path

DATASET_DIR = Path(__file__).parent.parent / "datasets"
MODEL_OUT = Path(__file__).parent.parent / "model" / "complaint_classifier.h5"

IMAGE_SIZE = (224, 224)
BATCH_SIZE = 16
EPOCHS = 15


def main():
    import tensorflow as tf  # type: ignore

    categories = [d.name for d in DATASET_DIR.iterdir() if d.is_dir()]
    image_counts = {c: len(list((DATASET_DIR / c).glob("*"))) for c in categories}
    total_images = sum(image_counts.values())

    print(f"Found categories: {image_counts}")
    if total_images < 50:
        raise SystemExit(
            f"Only {total_images} images found across all categories. "
            "Add real labelled photos to datasets/<category>/ before training - "
            "see datasets/README.md. Refusing to train on an unrealistic dataset."
        )

    train_ds = tf.keras.utils.image_dataset_from_directory(
        DATASET_DIR, validation_split=0.2, subset="training", seed=42,
        image_size=IMAGE_SIZE, batch_size=BATCH_SIZE,
    )
    val_ds = tf.keras.utils.image_dataset_from_directory(
        DATASET_DIR, validation_split=0.2, subset="validation", seed=42,
        image_size=IMAGE_SIZE, batch_size=BATCH_SIZE,
    )
    class_names = train_ds.class_names
    print(f"Classes (in model output order): {class_names}")

    # A small CNN - enough for a student project; swap in a pretrained backbone
    # (e.g. MobileNetV2 transfer learning) for meaningfully better accuracy.
    model = tf.keras.Sequential([
        tf.keras.layers.Rescaling(1. / 255, input_shape=IMAGE_SIZE + (3,)),
        tf.keras.layers.Conv2D(16, 3, activation="relu"),
        tf.keras.layers.MaxPooling2D(),
        tf.keras.layers.Conv2D(32, 3, activation="relu"),
        tf.keras.layers.MaxPooling2D(),
        tf.keras.layers.Conv2D(64, 3, activation="relu"),
        tf.keras.layers.MaxPooling2D(),
        tf.keras.layers.Flatten(),
        tf.keras.layers.Dense(128, activation="relu"),
        tf.keras.layers.Dropout(0.3),
        tf.keras.layers.Dense(len(class_names), activation="softmax"),
    ])
    model.compile(optimizer="adam", loss="sparse_categorical_crossentropy", metrics=["accuracy"])
    model.summary()

    history = model.fit(train_ds, validation_data=val_ds, epochs=EPOCHS)

    val_accuracy = history.history["val_accuracy"][-1]
    print(f"Final validation accuracy: {val_accuracy:.2%}")
    print("NOTE: report this number honestly - do not claim higher accuracy than measured.")

    MODEL_OUT.parent.mkdir(exist_ok=True)
    model.save(MODEL_OUT)
    print(f"Saved model to {MODEL_OUT}")


if __name__ == "__main__":
    main()
