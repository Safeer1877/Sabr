"""Counts how often the shipped models would wrongly cover ordinary photos, with the rules of ShieldPolicy.kt.

Usage: python measure.py folder-with-the-two-tflite-files folder-of-ordinary-photos first last
"""
import glob
import sys
import time

import numpy as np
import tensorflow as tf
from PIL import Image

RULES = {'standard': (0.90, 0.10, 0.50, False), 'strict': (0.50, 0.05, 0.30, True)}  # Keep in step with ShieldPolicy.kt.


class Model:
    def __init__(self, path, side):
        self.net, self.side, self.runs, self.spent = tf.lite.Interpreter(path, num_threads=2), side, 0, 0.0
        self.net.allocate_tensors()
        self.source, self.target = (d()[0]['index'] for d in (self.net.get_input_details, self.net.get_output_details))

    def __call__(self, image):
        pixels = np.asarray(image.resize((self.side, self.side), Image.BILINEAR), np.float32)[None]
        started = time.time()
        self.net.set_tensor(self.source, pixels)
        self.net.invoke()
        answer = self.net.get_tensor(self.target)[0].copy()
        self.runs, self.spent = self.runs + 1, self.spent + time.time() - started
        return answer


def views(image):
    """All of it, and if it is far from square also squares along its long side, as RegionPlanner.views does."""
    yield image
    w, h = image.size
    short, spare = min(w, h), abs(w - h)
    if spare >= short * 0.4:
        count = 2 if spare < short * 0.8 else 3
        for step in range(count):
            at = spare * step // (count - 1)
            yield image.crop((at, 0, at + short, short) if w > h else (0, at, short, at + short))


if __name__ == '__main__':
    first = Model(sys.argv[1] + '/image-shield.tflite', 224)
    second = Model(sys.argv[1] + '/second-look.tflite', 384)
    photos = sorted(glob.glob(sys.argv[2] + '/**/*.jpg', recursive=True))[int(sys.argv[3]):int(sys.argv[4])]
    covered = dict.fromkeys([*RULES, 'first alone at 0.80'], 0)
    for path in photos:
        looks = [(view, first(view)) for view in views(Image.open(path).convert('RGB'))]
        doubts = {}
        for name, (certain, doubt, agreed, gore) in RULES.items():
            def is_explicit(index):
                view, (g, e, _) = looks[index]
                if e >= certain or gore and e + g >= certain:
                    return True
                if e < doubt:
                    return False
                if index not in doubts:
                    doubts[index] = second(view)[0]
                return doubts[index] >= agreed
            covered[name] += any(is_explicit(i) for i in range(len(looks)))
        covered['first alone at 0.80'] += any(scores[1] >= 0.80 for _, scores in looks)
    print('photos', len(photos), 'wrongly covered', covered)
    for name, model in (('first', first), ('second', second)):
        print(name, 'model:', model.runs, 'looks,', round(model.spent / max(model.runs, 1) * 1000, 1), 'ms each')
