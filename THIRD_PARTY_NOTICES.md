# Third-party notices

This file records the third-party assets and libraries used by ROADGUARD 360.
It is not a global similarity/plagiarism scan and does not guarantee uniqueness.

## Bundled helmet/PPE model

- Files: `app/src/main/assets/helmet_ppe_model.tflite`,
  `app/src/main/assets/helmet_ppe_labels.txt`
- Upstream project: <https://github.com/spritlesoftware/ppe-detection-android>
- Model file: <https://raw.githubusercontent.com/spritlesoftware/ppe-detection-android/main/app/src/main/assets/model.tflite>
- Labels: `helmet`, `no-helmet`, `no-vest`, `person`, `vest`
- SHA-256 of the bundled `.tflite`: `39F9220D20F25CCC55F20361932C63E92D0B3DEDA13B16DFE76353C428DC8661`
- License: MIT, reproduced below.

The decoder in `YoloOutputDecoder` is an independent Java implementation of the
raw float output format documented in the upstream `Detector.kt`. The model's
training-data provenance is not documented in that repository; detection quality
has not been validated on a physical device in this workspace.

```text
MIT License

Copyright (c) 2024–2026 Surendra Maran and contributors

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## Other bundled model

`app/src/main/assets/people_alert_model.tflite` is the pre-existing person-only
detector. The exact binary provenance and redistribution terms are not verified
in this repository; see `README.md` for the recorded upstream URL and caveat.

## Libraries

AndroidX, Material Components, Room, CameraX, TensorFlow Lite Task Vision,
TensorFlow Lite runtime/support, Guava and JUnit are third-party dependencies
declared in `app/build.gradle.kts` and retain their respective upstream licenses.

Conventional Android boilerplate in this project (View Binding inflation,
permission launchers, RecyclerView adapters and Room DAO/repository scaffolding)
follows standard AndroidX patterns. Project-specific session rules, YOLO output
decoding, UI copy and integration code were written for ROADGUARD 360.
