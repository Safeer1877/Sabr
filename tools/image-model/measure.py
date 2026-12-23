"""Compares the shipped model with the original on ordinary photos, and counts wrong covers.

Usage: python measure.py xs.onnx image-shield.tflite folder-of-ordinary-photos
"""
import glob
import sys
import time

import numpy as np
import onnxruntime as ort
import tensorflow as tf
from PIL import Image

STANDARD, STRICT = 0.80, 0.50  # Keep in step with ShieldPolicy.kt.


def crops(path):
    """The whole photo, its top left quarter and its middle, as the app sees pictures at many sizes."""
    image = Image.open(path).convert('RGB')
    w, h = image.size
    for crop in (image, image.crop((0, 0, w // 2, h // 2)), image.crop((w // 4, h // 4, 3 * w // 4, 3 * h // 4))):
        yield np.asarray(crop.resize((224, 224), Image.BILINEAR), np.float32)


original = ort.InferenceSession(sys.argv[1])
shipped = tf.lite.Interpreter(sys.argv[2], num_threads=4)
shipped.allocate_tensors()
source, target = shipped.get_input_details()[0]['index'], shipped.get_output_details()[0]['index']
inputs = [crop for path in sorted(glob.glob(sys.argv[3] + '/**/*.jpg', recursive=True)) for crop in crops(path)]
expected = np.stack([original.run(None, {'image': x.transpose(2, 0, 1)[None]})[0][0] for x in inputs])
started, actual = time.time(), []
for x in inputs:
    shipped.set_tensor(source, x[None])
    shipped.invoke()
    actual.append(shipped.get_tensor(target)[0])
actual = np.stack(actual)
print('pictures', len(inputs), 'ms each', round((time.time() - started) / len(inputs) * 1000, 1))
print('difference: largest', abs(actual - expected).max().round(4), 'average', abs(actual - expected).mean().round(4))
print('wrongly covered: standard', (actual[:, 1] >= STANDARD).sum(), 'strict', (actual[:, 0] + actual[:, 1] >= STRICT).sum())
