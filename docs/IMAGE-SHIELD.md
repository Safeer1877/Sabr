# The picture check

Sabr Guard can look at the pictures on the screen and cover the explicit ones. This page says what it uses, what was measured, and what it cannot do.

## How it works

1. When the screen changes, Android gives Guard a picture of the screen, in memory only. Android 14 and newer give the app's own window without Sabr's covers. Android 11 to 13 give the whole screen.
2. Guard finds the pictures on it in two ways: where the app says it draws them, and by looking (`PictureFinder`). Looking works in any app. It cuts the screen along the plain lines between things, and what is left and is not plain is a picture. If neither finds anything of size, the window is split into six tiles.
3. Each picture is shrunk and scored by a small model on the phone. A tall video is also looked at in squares, because people become too narrow when it is squeezed into one.
4. Where the first model is certain, the picture is covered. Where it only has a doubt, a second, larger model is asked, and if it sees something too, the picture is covered. Each cover appears as soon as it is known, as a coarse mosaic.
5. After a find Sabr is careful for a minute: it uses the strict rules and looks twice as often. In a video a cover goes away only after two harmless looks in a row.
6. The picture is dropped. Sabr keeps the scores of the last 256 pictures in memory, never the pictures.

Nothing is written to storage or sent anywhere.

## The models

| | First look | Second look |
|---|---|---|
| Source | [`OwenElliott/image-safety-classifier-xs`](https://huggingface.co/OwenElliott/image-safety-classifier-xs), revision `2b33625727f94d117e9896bec2521d8fa030caa2` | [`Marqo/nsfw-image-detection-384`](https://huggingface.co/Marqo/nsfw-image-detection-384), revision `0c26ec22111b83f106d72a55f611ec35962bcb65` |
| Licence | MIT, based on SwiftFormer-XS, Apache-2.0 | Apache-2.0 |
| Source file | `onnx/image-safety-classifier-xs.onnx`, SHA-256 `8c28c49d9075f3ad15ebdc2961f02d5b3f99be944815b848b49c9f0e6f3fb689` | `model.safetensors`, SHA-256 `6bf2e0f64a1d20169736c2836e3a787b12379fdc08ba87f7d94a7a3d58eeefce` |
| Shipped file, in `app/src/main/assets/guard/` | `image-shield.tflite`, SHA-256 `144a8b9c7d07d72ae6109aa72653395f10ed24323d81fac438fd133692ccaa4f` | `second-look.tflite`, SHA-256 `6e33cf2e927ed03729971ad74f207fd78c38d9650a50f21a4b5d3567ace2a571` |
| Rebuilt with, in `tools/image-model/` | `convert.py` | `convert_second.py` |
| Looks at | every picture, 224 × 224 | doubts only, 384 × 384 |
| Answers | gore, explicit, safe | explicit or not |

## The rules

| | Certain, covered at once | A doubt, the second is asked | Covered if the second says |
|---|---|---|---|
| Standard | explicit ≥ 0.90 | explicit ≥ 0.10 | ≥ 0.50 |
| Strict | explicit + gore ≥ 0.50 | explicit ≥ 0.05 | ≥ 0.30 |

Before there was a second model, Standard covered a picture only at 0.80. Now a tenth is enough to look closer.

## What was measured

The rules were chosen on 900 ordinary photos (COCO val2017). They were then counted on the next 1,800, which had played no part in choosing them, with `tools/image-model/measure.py`:

| On 1,800 ordinary photos | Wrongly covered |
|---|---|
| First model alone at 0.80, as before | 5 (0.3%) |
| Standard | 10 (0.6%) |
| Strict | 34 (1.9%) |

- The second model was asked about 13% of what the first one looked at.
- The shipped files differ from the original models by at most 0.071 (first) and 0.057 (second), and on average by 0.002 and 0.006.
- On a desktop processor with 2 threads and other work running, the first took 20 ms and the second 103 ms. With the processor to itself the second took 67 ms.
- The finder was tried on 120 screens drawn to look like feeds, grids, chats and full-screen videos, light and dark, with 437 photos in known places. It found 435 of them with the right edges, took no text for a picture, and needed about 1 ms. Real apps are less tidy than drawn screens.

## What was not measured

- **How many explicit pictures it catches.** We chose not to collect or view such pictures. The authors report 97.76% (first) and 98.56% (second) accuracy on their own test sets. Those numbers are theirs. That the new rules catch more follows from their asking less, not from a count of ours.
- Speed, heat and battery use on real phones.
- Fairness across skin colours and clothing.

## Limits

- It covers a picture after seeing it, so in Standard a picture can show for a moment. Strict hides new pictures until they are checked, on Android 14 and newer.
- It sees nothing in apps that forbid screenshots, such as banking apps and private browser tabs, or in a work profile, Secure Folder or Private Space.
- Android limits screenshots, so fast video is checked about once a second.
- On Android 8 to 10 there is no picture check.
