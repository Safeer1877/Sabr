"""Rebuilds the second picture model, a small vision transformer, in TensorFlow and writes the TFLite file Sabr ships.

Usage: python convert_second.py model.safetensors second-look.tflite
"""
import sys

import numpy as np
import tensorflow as tf
from safetensors.numpy import load_file

SIDE, PATCH, WIDTH, HEADS, LAYERS = 384, 16, 192, 3, 12
TOKENS = (SIDE // PATCH) ** 2 + 1
weights = load_file(sys.argv[1])


def dense(x, name):
    return tf.nn.bias_add(tf.matmul(x, weights[name + '.weight'].T), weights[name + '.bias'])


def norm(x, name):
    mean = tf.reduce_mean(x, -1, keepdims=True)
    variance = tf.reduce_mean(tf.math.squared_difference(x, mean), -1, keepdims=True)
    return (x - mean) * tf.math.rsqrt(variance + 1e-6) * weights[name + '.weight'] + weights[name + '.bias']


def attention(x, name):
    # One matrix each for the question, the key and the value, with the heads side by side.
    parts = tf.split(tf.reshape(dense(x, name + '.qkv'), [TOKENS, 3, HEADS, WIDTH // HEADS]), 3, axis=1)
    q, k, v = (tf.transpose(p[:, 0], [1, 0, 2]) for p in parts)
    share = tf.nn.softmax(tf.matmul(q, k, transpose_b=True) * (WIDTH // HEADS) ** -0.5)
    return dense(tf.reshape(tf.transpose(tf.matmul(share, v), [1, 0, 2]), [TOKENS, WIDTH]), name + '.proj')


def run(image):
    """[image] holds colours from 0 to 255. The answer is how likely it is to be explicit."""
    x = tf.nn.conv2d(image / 127.5 - 1.0, weights['patch_embed.proj.weight'].transpose(2, 3, 1, 0), PATCH, 'VALID')
    x = tf.reshape(tf.nn.bias_add(x, weights['patch_embed.proj.bias']), [TOKENS - 1, WIDTH])
    x = tf.concat([weights['cls_token'][0], x], 0) + weights['pos_embed'][0]
    for i in range(LAYERS):
        x = x + attention(norm(x, f'blocks.{i}.norm1'), f'blocks.{i}.attn')
        x = x + dense(tf.nn.gelu(dense(norm(x, f'blocks.{i}.norm2'), f'blocks.{i}.mlp.fc1'), approximate=False), f'blocks.{i}.mlp.fc2')
    return tf.nn.softmax(dense(norm(x[:1], 'norm'), 'head'))[:, :1]


signature = [tf.TensorSpec([1, SIDE, SIDE, 3], tf.float32, name='image')]
converter = tf.lite.TFLiteConverter.from_concrete_functions([tf.function(run, input_signature=signature).get_concrete_function()])
converter.optimizations = [tf.lite.Optimize.DEFAULT]  # 8-bit weights, float activations
converter.target_spec.supported_ops = [tf.lite.OpsSet.TFLITE_BUILTINS]
with open(sys.argv[2], 'wb') as out:
    out.write(converter.convert())
