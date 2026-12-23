# The picture check

Sabr Guard can look at the pictures on the screen and cover the explicit ones. This page says what it uses, what was measured, and what it cannot do.

## How it works

1. When the screen changes, Guard finds where the open app draws pictures and videos. If the app does not say, it splits the window into six tiles.
2. Android gives Guard a picture of the screen, in memory only. Android 14 and newer give the app's own window without Sabr's covers. Android 11 to 13 give the whole screen.
3. Each region is shrunk to 224 × 224 and scored by a small model on the phone. Sabr draws a coarse mosaic over the explicit ones.
4. The picture is dropped. Sabr keeps the scores of the last 128 pictures in memory, never the pictures.

Nothing is written to storage or sent anywhere.

## The model

- [`OwenElliott/image-safety-classifier-xs`](https://huggingface.co/OwenElliott/image-safety-classifier-xs), revision `2b33625727f94d117e9896bec2521d8fa030caa2`, MIT licence. Based on SwiftFormer-XS, Apache-2.0.
- Source file: `onnx/image-safety-classifier-xs.onnx`, SHA-256 `8c28c49d9075f3ad15ebdc2961f02d5b3f99be944815b848b49c9f0e6f3fb689`.
- Shipped file: `app/src/main/assets/guard/image-shield.tflite`, SHA-256 `144a8b9c7d07d72ae6109aa72653395f10ed24323d81fac438fd133692ccaa4f`.
- It gives three scores that add up to one: gore, explicit and safe.

`tools/image-model/convert.py` rebuilds the shipped file from the source file. Two runs on one machine gave the same bytes.

## What was measured

On 128 ordinary photos (COCO128), each whole, its top left quarter and its middle, 384 pictures in all, with `tools/image-model/measure.py`:

| | Result |
|---|---|
| Largest difference from the original model | 0.071 |
| Average difference | 0.002 |
| Ordinary pictures wrongly covered, Standard (explicit ≥ 0.80) | 2 of 384 (0.5%) |
| Ordinary pictures wrongly covered, Strict (explicit + gore ≥ 0.50) | 9 of 384 (2.3%) |
| Time for each picture on a desktop processor, 4 threads | 8 ms |

## What was not measured

- **How many explicit pictures it catches.** We chose not to collect or view such pictures. The model's author reports 97.76% accuracy on their own test set. That number is theirs, and on a real phone, with small thumbnails and drawings, expect less.
- Speed, heat and battery use on real phones.
- Fairness across skin colours and clothing. 128 photos are too few to say.

## Limits

- It covers a picture after seeing it, so in Standard a picture can show for a moment. Strict hides new pictures until they are checked, on Android 14 and newer.
- It sees nothing in apps that forbid screenshots, such as banking apps and private browser tabs, or in a work profile, Secure Folder or Private Space.
- Android limits screenshots, so fast video is checked about once a second.
- On Android 8 to 10 there is no picture check.
