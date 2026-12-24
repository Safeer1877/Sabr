# The window: Sabr's look and movement

Approved by the owner on 24 December 2026 from a live prototype. This is both the design and the plan.

## The idea

The phone's screen is a window. Behind it is a real space with air, light and stars. One solid thing
floats in it, lit from behind, and the edge of the glass catches the light all around the screen. What
floats is always the one thing that matters on that page. Words and buttons lie on the window, plain
and large. There are no cards, no glass panels, no status lights and no decoration without a reason.

| Page | What floats |
| --- | --- |
| Home | The days of steadfastness |
| Guard | One arch for each layer of protection. It is lit only while that layer truly works |
| Prayer | The next prayer's time, with the sun on its path over the day's prayers |
| Heart | A string of 33 beads to count on |
| Countdown | The time that is left |
| A hard moment | Only light, which grows and sinks with a slow breath |
| Welcome | The word صبر |
| Qibla | A needle |
| An app at rest | A doorway in the light of that prayer, or the moon at night |
| Pages that are read | Nothing, and dimmer air |

## Rules

1. **Honest.** An arch or a "Focus is on" is lit only when the protection behind it works.
2. **Nobody loses.** Every day with focus on is a star, for good. Turning focus off or slipping takes
   none away. Milestones (7, 21, 40, 70, 100 and so on) are only a moment of joy.
3. **Readable.** All text has a contrast of at least 4.5 to 1 in all seven lights. A test checks it.
4. **Calm.** Everything that moves comes to rest. When nothing moves, nothing is drawn. Android's
   "remove animations" and battery saver are respected.
5. **Never needed.** If a phone cannot draw the window, a flat painted sky takes its place, and the
   filter does not notice. A failure in the drawing can never end the process the filter lives in.
6. **Light.** No picture files and no 3D library: one shapes file of about 140 KB and a few shaders.

## Lights

Fajr, Duha, Asr, Maghrib and Isha follow the sky by the user's own prayer times. Ward and Lulu are two
more to choose. Each has a material for the number: porcelain, pearl or ember. The user can keep one
light, follow the sky, and pick the material, and sees every change at once in the window itself.

## The horizon

The four places stand on the curve of the ground, and the dawn is behind the one the user is in. It
moves with the pages. The user can tap a place, swipe the pages, or draw a finger along the ground.

## Parts

- `scripts/window/shapes.py` cuts the outlines of all shapes from the typefaces into `shapes.bin`.
- `app/src/main/assets/window/` holds that file and the shaders.
- `core/.../window/` is the space itself, without Android: the lights, the springs, where every solid
  is in a moment (`WindowMotion`), and how it is painted (`WindowPainter`, over a small `Graphics`).
- `app/.../ui/window/` connects it to the screen (`WindowView`), to touch and tilt, and to Compose.
- `app/.../ui/screens/` holds the horizon, the look sheet and the pages.

## Plan

1. The space and its tests, on Android. 2. Every Android screen, in three languages. 3. Proof on
Android 8 to 16 in CI, looking at the pictures, then a preview for the owner. 4. The same shapes, lights
and pages on iPhone, with Metal and SwiftUI, proven by its own CI.
