# Third-party notices

This file is the third-party notice for KataGO Android. It covers the project's native board renderer and
original stone-placement audio, and lists the principal third-party components distributed with the app
and source tree. Third-party components remain under their own licenses; nothing in this notice relicenses
them. The project's own original code and original generated audio are licensed under the root `LICENSE`
(MIT), also packaged at `assets/licenses/KataGO-Android-MIT.txt`.

The native board renderer does **not** add Three.js, WebGL, React, Tauri, Manrope/Cormorant fonts, HDRI
files, Freesound recordings, joseki data or neural-network weights. The renderer uses only Android
`Bitmap`/`Canvas`/Compose; the separately generated stone impacts are documented in section 6.

## 1. Masame source code — MIT

- Project: [Slymaster/masame](https://github.com/Slymaster/masame)
- Reference: `develop` at `ef3a6f5aab1f20a03201f678986d44d084911f60` (2026-12-20), with `main` at
  `475ffbc7d5bb8b73456ec13f9db09962db74b1c0` also checked for the notices and relevant files.
- Copyright: **Copyright (c) 2026 Sylvain Rey**
- License: **MIT** (`LICENSE` in the cloned repository; confirmed as Masame's own code in
  `THIRD_PARTY_NOTICES.md`, including the "Original work" section for procedural effects in `src/board3d/`).
- Adapted source areas and what was used:
  - `src/board/BoardView.ts`: top-down board composition, cast/contact board shadows, board thickness and
    bevel, warm upper-left light, ink grid and coordinates, radial-gradient stones, per-stone highlight,
    clamshell growth marks, last-move ring, contact shadow and ghost-stone treatment.
  - `src/board/noise.ts`: deterministic hash/mulberry-style random stream used for stable per-stone variation.
  - `src/board3d/logic.ts`, `src/board3d/stoneSets.ts`, `src/board3d/stones.ts`: biconvex stone concept,
    Japanese set radii/profile and 2D colour stops.
  - `src/board3d/sets/japonaise.ts` and `japonaise.gl.ts`: slate/shell palette, growth-band recipe, matte
    slate and pearly shell shading cues. Three.js materials/shaders themselves were not copied.
- Android adaptation: `BoardArt.kt`, `BoardGeometry.kt`, `BoardView.kt` and `MiniBoardView.kt` under
  `KataGO_Android/app/src/main/kotlin/com/chuishui/katago/`. The JavaScript/DOM/WebGL code was rewritten
  as native Kotlin Android Canvas code with pre-rendered sprite/bitmap caches and shared touch geometry.
- Full license text (also packaged at `KataGO_Android/app/src/main/assets/licenses/masame-MIT.txt`):

```text
MIT License

Copyright (c) 2026 Sylvain Rey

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

## 2. Kaya board diffuse texture — CC0 1.0

- Local asset: `KataGO_Android/app/src/main/assets/board/kaya_diff.jpg`
  - 731,155 bytes, 2048×1732 JPEG, copied byte-for-byte from Masame
    `public/assets/board3d/kaya_diff.jpg`.
  - SHA-256: `9C0D229064D7557F4D1991C1A91B112BC33001E9EEB23BFB5AD71D25A37093B2`.
- Upstream asset: **ambientCG — Wood095**, <https://ambientcg.com/view?id=Wood095>.
- License: **Creative Commons CC0 1.0 Universal**, <https://docs.ambientcg.com/license/>.
  Verified on 2026-12-25: ambientCG states that all assets are CC0, may be copied, modified and
  redistributed, including commercially and as raw files inside a project. Attribution is not required.
- Processing trail: Masame's `THIRD_PARTY_NOTICES.md` and `public/assets/board3d/CREDITS.md` identify
  `kaya_diff.jpg` as a derived golden-kaya diffuse built from Wood095 by `scripts/kaya-textures.py`
  (stacked/mirrored straight-grain strips with feathered seams and fibre-contrast grading).
  The Android renderer uses this derived diffuse only; it does **not** bundle the normal or roughness
  maps. At runtime it rotates the texture 90° and centre-crops it so fibres run player-to-player.
- Third-party status: CC0 source and derived asset can be redistributed; the MIT notice above applies to
  Masame's code, not as a restriction on this CC0 texture.

## 3. Masame components intentionally not reused

These were reviewed in Masame's `THIRD_PARTY_NOTICES.md` but none is copied into KataGO Android by this
change:

| Component | Masame's stated license | Status here |
|---|---|---|
| Three.js 0.186.1 | MIT, © three.js authors | Not added; native Android Canvas replaces it. |
| React / Tauri / Rust crates / protobuf / Abseil / goban-engine | MIT / Apache-2.0 / BSD-3-Clause or dual licenses as listed by Masame | Not added. |
| Manrope, Cormorant Garamond fonts | SIL OFL 1.1 | Not copied; coordinates use Android's built-in sans-serif typeface. |
| Poly Haven HDRIs | CC0 1.0 | Not copied; lighting is drawn with native gradients. |
| Freesound placement/click/bowl recordings | CC0 1.0 | Not copied; current stone impacts are original generated assets (section 6). |
| Joseki database and KataGo networks | KataGo Neural Network License / MIT-style exception as listed by Masame | Not copied or redistributed. |

## 4. Verification notes

- Source commit: `git -C G:\masame-reference log -1 --format=%H` returned
  `ef3a6f5aab1f20a03201f678986d44d084911f60`.
- Local asset hash matched the reference before and after copying.
- Masame's own `LICENSE` was read in full and is reproduced in section 1.
- ambientCG's asset page and license page were fetched and checked directly; the repository's
  `THIRD_PARTY_NOTICES.md` and asset `CREDITS.md` were read in full for the derivation chain.

## 5. Native CPU engine rebuild — Eigen 3.4.0

The 16 KB page-size compatible `KataGO_Android/app/src/main/jniLibs/arm64-v8a/libkatago.so` was rebuilt
from the vendored KataGo source with its Eigen CPU backend. The build used unmodified Eigen 3.4.0
headers (header-only), not vendored into this repository:

- Source: [Eigen 3.4.0](https://gitlab.com/libeigen/eigen/-/tree/3.4.0); upstream archive
  `https://gitlab.com/libeigen/eigen/-/archive/3.4.0/eigen-3.4.0.zip`.
- License: **Mozilla Public License 2.0** (`COPYING.MPL2` in the Eigen archive), with the separate
  BSD/MINPACK/other notices shipped in that archive for the corresponding files.
- Requirement: MPL-2.0 is file-level copyleft; unmodified Eigen headers remain available from the
  upstream source above. No Eigen source file was modified or added to this repository.
- The rebuilt CPU library also contains the KataGo engine code already covered by KataGo's own MIT
  license and notices in the project; this section only records the Eigen build dependency.

## 6. Project stone-placement audio — original procedural assets

The six bundled stone-drop sounds are original, non-musical synthetic effects generated for this project:

- Files: `KataGO_Android/app/src/main/res/raw/stone_place.wav` and `stone_place_2.wav` through
  `stone_place_6.wav`. All six are distinct, uncompressed 16-bit PCM WAV files: mono, 44.1 kHz, with a
  44-byte RIFF header and durations between 0.116 and 0.141 seconds.
- Generator: `build-tools/generate-stone-sound.py`. It uses only the Python standard library (`math`,
  `random`, `struct`, `wave`, `pathlib`) and deterministic per-variant seeds (`20261226 + index`).
  Each impact is synthesized from damped wood/shell modes and contact noise; the script reads no recorded
  samples, loops, sound fonts or other external audio.
- Provenance and license: these WAV files are original project assets, not Freesound recordings or copies
  of Masame audio. They are distributed under the project's MIT license (root `LICENSE`, packaged at
  `assets/licenses/KataGO-Android-MIT.txt`). No third-party attribution or royalty is required for these
  six files.

## 7. Android runtime libraries

The following third-party libraries are declared or resolved for the app runtime. Versions are pinned in
`KataGO_Android/gradle/libs.versions.toml` and `KataGO_Android/app/build.gradle.kts`; Compose artifacts are
resolved through the Compose BOM. Each library remains under its own license and copyright notices.

| Component | Version | License | Upstream / license reference |
|---|---|---|---|
| AndroidX Core KTX (`androidx.core:core-ktx`) | 1.13.1 | Apache-2.0 | [AndroidX](https://developer.android.com/jetpack/androidx) |
| AndroidX Activity Compose | 1.9.3 | Apache-2.0 | [AndroidX](https://developer.android.com/jetpack/androidx) |
| AndroidX Lifecycle Runtime Compose / KTX | 2.8.7 | Apache-2.0 | [AndroidX Lifecycle](https://developer.android.com/jetpack/androidx/releases/lifecycle) |
| Jetpack Compose (UI, Foundation, Material3 and transitive Compose artifacts) | Compose BOM 2025.06.01 | Apache-2.0 | [Jetpack Compose](https://developer.android.com/jetpack/androidx/releases/compose) |
| AndroidX WorkManager Runtime KTX | 2.10.0 | Apache-2.0 | [WorkManager](https://developer.android.com/jetpack/androidx/releases/work) |
| Kotlin standard library and runtime | 2.2.20 | Apache-2.0 | [Kotlin](https://github.com/JetBrains/kotlin) |
| kotlinx.coroutines Android | 1.9.0 | Apache-2.0 | [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines) |
| Compose Fluent UI (`fluent`, `fluent-icons-extended`) | v0.1.0 | Apache-2.0 | [compose-fluent-ui](https://github.com/compose-fluent/compose-fluent-ui) |
| Cropify (`cropify`) | 0.5.2 | Apache-2.0 | [MoyuruAizawa/Cropify](https://github.com/MoyuruAizawa/Cropify/blob/master/LICENSE) |

AndroidX/Jetpack and Compose transitive artifacts (for example Annotation, Collection, Concurrent Futures,
Startup, Room, SQLite, ExifInterface and Lifecycle modules) are distributed under the licenses declared
in their respective Maven metadata, which are predominantly Apache-2.0. A copy of the Apache License 2.0
text is packaged at `assets/licenses/Apache-2.0.txt` and is also present in the repository at
`vulkan-build/clvk/LICENSE` and `build-tools/opencl-headers/LICENSE`.

## 8. Native engines, graphics libraries and build-time C/C++ code

| Component | Version / baseline | License and notices |
|---|---|---|
| KataGo | 1.19.0 vendor copy with local Android patches | MIT for original KataGo code; separately licensed components under `KataGo/cpp/external` and embedded third-party notices remain under their own terms. See `KataGo/LICENSE` and the notices beside those components. |
| clvk | upstream `main` vendor copy with local Adreno compatibility patches | Apache-2.0. See `vulkan-build/clvk/LICENSE`. The offline built-in `libOpenCL.so` is built from this component. |
| Khronos OpenCL Headers | `build-tools/opencl-headers` vendor copy | Apache-2.0. See `build-tools/opencl-headers/LICENSE`. Used to build the OpenCL-related native code and clvk; not a separate user-facing library API. |
| Eigen | 3.4.0 (header-only) | MPL-2.0 with the additional BSD/MINPACK notices described in section 5. Linked into the CPU engine `libkatago.so`; upstream source is available from the link in section 5. |

The standard package's `libOpenCL.so` forwarding stub and `build-tools/opencl-shim` are project code.
Proprietary vendor OpenCL drivers that a user may already have on a device, or may download/install
separately, are not redistributed inside the standard package and remain subject to their vendors' terms.

## 9. Build and test-only components

Gradle, the Android Gradle Plugin, the Kotlin compiler/plugin and other build tools are used only to
build the project and remain under their own licenses. JUnit 4.13.2 (Eclipse Public License 1.0) and
org.json 20240303 (Public Domain) are declared as `testImplementation` dependencies for unit tests and are
not distributed in the release APK. KataGo's upstream test configurations, fixture models and logs, when
present in the vendor tree, are governed by KataGo's own notices.

## 10. Full texts and obtaining source

- Project MIT license: root `LICENSE`, packaged in the app as `assets/licenses/KataGO-Android-MIT.txt`.
- Masame MIT license: full text in section 1 and packaged as `assets/licenses/masame-MIT.txt`.
- Apache License 2.0: full standard text in `vulkan-build/clvk/LICENSE`, `build-tools/opencl-headers/LICENSE`
  and packaged as `assets/licenses/Apache-2.0.txt`.
- MPL-2.0 and other native third-party texts: see the upstream links and vendored license files identified in
  sections 5 and 8.
