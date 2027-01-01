# Stencil Artist — plan

## Overspray cuts, print canvas (2026-12-30)
- [x] Overspray cuts the sprayed layer smaller; the fade fills the difference.
- [x] Print tool shows the layout on the main canvas; pinch sizes, drag places; placement is saved (checkpoint v13).
- [x] Size changes no longer remake the stencil (fixes the out-of-memory crash).
- [x] Pages with nothing to cut, and empty boards, are left off.

Review: core, desktop and Android unit tests, lint, Wasm and APK builds, and the browser smoke pass; Print and
overspray checked in a browser. Not checked on a phone or on paper. Island reinforcement is sized for the width at
the last generation.

Source: GraffitiXR `StencilTones.kt`, `StencilProcessor.kt`, `SubjectIsolator.kt`, `StencilTonesTest.kt`
(copied; GraffitiXR is not modified).

Status: **full depth/extrusion, lighting, material and stencil-preparation plan approved; continue implementation and verification without another phase approval.** What has not been verified on real hardware is listed under Review.

## Unified studio / progressive consolidation (2026-12-16)

**Current design direction:** [Unified stencil studio: progressive consolidation](../docs/UNIFIED_STENCIL_STUDIO.md). The artist requires the full combined stencil composition to remain available for every editable option, and an initially excessive virtual separation progressively consolidated into the desired physical sheet count. The linked document owns the granular implementation backlog and release-blocking invariants. No implementation checkpoint is complete merely because the plan exists.

**Implementation status (2026-12-16):** global views (inline selector) and actual cumulative paint, progressive fine-colour/value grouping with 4-connected spatial/protected evidence and `ConsolidationProvenance`, dependency-keyed stage caches (`preparedCache`, `separationCache`), provisional composition (including snapped catalogue modes), live uncommitted palette/can-carousel draft preview, view-only sheet visibility (`renderVisible`), source-space `RegionInspectorSection`, scale invalidation, revision-keyed cut diagnostics, and live save/layout guards are implemented in production. Active invalid print/cutter drafts block saves. The linked plan records local source-anchor paint assignment and v6 checkpoint support, with general region graph constraints, full overlays, direct-cut lineage/alternatives and physical-validation work still open. Manual opening/stock brushes, v7 persistence, and removed-subject overlay are implemented; integrated verification remains pending. Previous CI run 49781766976 passed core JVM/Wasm, desktop, Android build/lint and Android emulator jobs. The separate browser-only `artist-workflow` CI job was subsequently removed by explicit decision on 2026-12-24; it is not a release or verification gate. A 2026-12-16 code-closable slice added stage-cache hit/miss instrumentation (P3.3), crop/depth-contour/light overlays (P6.3), bridge/gradient/difference overlays (P6.4), lazy bounded all-sheet risk summaries (P6.5), region-inspector provenance and exact assignment (P7.3), keyboard undo/redo (P7.7), a v7 checkpoint writer and full v7/v8 tail matrix (P8.2), and count-roundtrip property evidence (P5.7). `:core:jvmTest` and `:composeApp:desktopTest` are green locally; no Android/Wasm CI, device screenshots, artist review, physical trial or cold GLEE was run, so no release gate is closed by this slice.

The historical sequential UI requirements below are superseded where they force isolated editing or previews, including the fixed Image → Subject → Palette → Light → Adjust → Edges → Inspect order and blocking processing modal. Their original purposes (lighting-before-separation, constrained paints, coherent generation/export and cutting guidance) remain binding. Existing feature and verification checkpoints remain open or complete as recorded; do not discard prior work.

## Guided studio redesign (2026-11-23)

- [x] Split the one-screen settings column into eight named, focused stages with context explaining each decision; preserve the underlying processing and export code.
- [x] Add an original/result comparison with shared, fitted-image-bounded zoom and pan, plus single-view and explicit zoom controls.
- [x] Show one creation/cutting/painting tip per processing generation, advancing on every start or restart, never on a timer. Keep the blurred workspace behind a modal dialog with determinate progress during work; after success or failure retain the same tip with Continue or tap-anywhere dismissal. Caller: `StencilState.remake` → `LoadingNotice.begin/finish`; App → `dismissLoadingNotice`. Permit cutaway or retained stock for cutting notes and require retained stock for painting notes. Preserve a reference-page fallback for unsafe locations.
- [x] Put advanced lighting and edge-adjustment sliders behind deliberate disclosure; leave depth-lighting behavior unchanged pending design review.
- [ ] Visually inspect both wide web and narrow Android layouts, including keyboard and touch input, and verify pinch-pan, clipped zoom and side-by-side accuracy on devices.
- [x] Approve the 3D extrusion, actual scene lighting and rendered-source stencil architecture. See `docs/DEPTH_RELIGHT_DISCUSSION.md`.

- [x] Choose layer count and arbitrary paint palette before Original/Depth relight/3D scene, then source/render adjustments (the subsequent Subject-first refinement is below). Colour matching is the default; tonal bands also allow custom colours. `FreePaletteEditor` → `StencilState.editablePalette`, `useCustomPalette`, `setSheetColor`, `setSheetCount` → shared separator parameters. Manual palettes are independent of generated sheets; count edits preserve retained slots. Integration and device verification remain open.

- [x] Separate Image → Subject → Palette → Light → Adjust; opening an image leads to Subject. Add manual remove/restore brush, zoom/pan, red overlay/cutout preview, undo, reset, draft and explicit apply. `Workspace` / `SubjectMaskControls` → `updateMaskEdits` → `MaskCorrections.apply` before lighting; explicit exclusions remain out of all cuts unless the artist opts into an opaque scene backdrop.
- [x] Distinguish early paint constraints from deferred colour choices: choose specific paints in Palette to influence layer generation, or assign RGB to existing sheets in Inspect with `recolorSheet` → `Separation.withSheetColor`, preserving ranks, masks and paint order. Rebuilding layers discards late assignments rather than silently remapping them. Can-based paint plans retain their early catalogue selection. Integration/device verification remains open.

## Flat depth relighting and image preparation (2026-11-24)

- [x] Restore flat depth relighting as a separate Light mode. Fix image-relative gradient scaling, foreground-only robust range and alpha-aware differences; add independent matte mix, direction, intensity, ambient, strength and depth reversal. App caller: `StencilState.remake` → `DepthLighting.relight`. Device quality checks remain open.
- [x] Add shared stencil-oriented source/skin and prepared-image adjustments, preserving alpha and the original source. `ImageAdjustmentEditor` → `StencilState.updateSourceAdjustments` / `updatePreparedAdjustments` → `ImageAdjustments.apply` → every separator. Seven isolated JVM fixtures passed; integrated builds and real-photo evaluation remain open.
- [x] Add a per-sheet diagnostic view: actual cut boundaries, unsupported islands, physically fine openings and narrow-stock screening. Uses `Separation.mask` and the existing full-sheet print-tip detector; caller: `CutInspectionView` in Inspect. Read-only; one sheet at a time.
- [x] Add interactive master value curves to both adjustment stacks; `ToneCurveEditor` → `ImageAdjustmentEditor` → existing `StencilState` adjustment setters → `ImageAdjustments.apply`. Fixed input knots, monotone cubic interpolation, independent reset and accessible output slider. Six focused JVM tests pass.
- [ ] Evaluate diagnostic usefulness and physical output quality on real photographs.
- [ ] Verify actual photographs, depth quality and tonal-layer usefulness on Android and Wasm.

## True 3D relief and lighting (approved 2026-11-24)

- [x] Connect the shared closed relief mesh to the MVP scene renderer; app caller: `StencilState.remake` → `ReliefScene.prepare` → `renderSource`. Common geometry and scene tests cover closure, shadows and orbit independence.
- [x] Generate bounded geometry from masked depth, preserving every visible source pixel and working-image resolution in the frontal render. Coarse geometry still needs quality evaluation.
- [x] Render an orbitable 3D scene preview and a separately locked source-aligned orthographic view with directional light, ambient fill, geometric shadows and source-alpha preservation. JVM regression tests pass; device verification below remains open.
- [x] Route the rendered RGBA image into the existing tone/colour separator with original-lighting fallback and generation guards. Full Android/Wasm integration verification remains open.
- [x] Add multiple positioned directional, point and spot lights, front/rear placement handle and accessible controls, key/fill/rim preset, RGB colour/intensity, per-light shadow filtering and shadow-only/combined diagnostic views. App caller: `SceneLightsEditor` → `StencilState.updateLighting` → `ReliefScene.renderSource`; orbit diagnostics do not affect separation. JVM tests cover finite light occlusion and filter behavior; device validation remains open.
- [x] Add an optional image-sized, receive-only backdrop behind the relief with RGB and gap controls. Off by default; explicit opt-in composites the backdrop into the final image. Caller: Light stage → `ReliefScene.renderSource` and `renderOrbit`. CI/device validation remains open.
- [x] Choose source-image skin or a custom opaque solid RGB material independently of geometry and lights. Solid covers front, walls and cap; source transparency is preserved. `SceneRgbEditor` and the Light stage update `LightingParams`, consumed by `ReliefScene.renderSource` and `renderOrbit`.
- [x] Add smoothing, flatten/clamp, depth remapping and artist depth corrections beyond existing thickness, relief strength and depth inversion. Light → `Workspace` / `DepthGeometryControls` → `updateDepthEdits` → `DepthEdits.apply` → `DepthLighting.relight` / `ReliefScene.prepare`. Draft-only strokes and global controls; inference and subject remain unchanged. Android/Wasm visual verification remains open.
- [x] Add optional bounded original-light compensation for flat and textured 3D lighting; preserve hue, alpha, original image and independent scene lights. Light stage → `updateOriginalLightCompensation` → guarded `StencilState.remake` → `DepthLighting.compensateOriginal` → flat relight or textured relief. Uses unedited inferred depth, shared assumed light and hue-preserving bounded gain. This is an approximation, not intrinsic albedo recovery; CI and real-photo validation remain open.
- [ ] Run the controlled material comparison and review its outputs; evaluate licensed real captures using the [material evaluation protocol](../docs/MATERIAL_EVALUATION.md). A synthetic pass cannot close the actual-photo gate.
- [ ] Evaluate actual-photo intrinsic material estimation and shadow/highlight separation against the compensation and solid-coat baselines.
- [x] Add actual cut-boundary and island/cut-risk diagnostics from the committed separation (see Inspect above).
- [ ] Verify Android and Wasm scene rendering, visual comparison, cancellation, transparent/empty/flat inputs, shadow reversal/occlusion, deterministic results, performance and hardware usability.

## Approved continuation and acceptance gates (2026-11-24)

The artist has approved the entire depth/stencil plan and instructed continuous implementation, not a fresh approval at each phase. Preserve Image → Subject → Palette → Light → Adjust → Edges → Inspect → export. Depth remains optional inside Light; the original-image workflow must not require inference. See [approved architecture and material plan](../docs/DEPTH_RELIGHT_DISCUSSION.md). The original plan's implementation checkpoints remain above.

- [ ] Restore green JVM/Wasm regression and Android build/lint CI; verify each failure rather than weakening assertions. It passed on 2026-12-02 (run 46870894952, commit d0727d8) and regressed afterwards. On 2026-12-25 the last completed `main` run (51604613142, commit 479eb26) failed only in the Android emulator job, on an export read before it was fully written; the gate now waits for a complete file, not yet proven by a CI run. See the workflow badge for the current outcome.
- [x] Remove the browser-only `artist-workflow` CI job on 2026-12-24 as explicitly directed. Do not restore it. The Android emulator job and its script were removed on 2026-12-27; do not restore them either.
- [ ] Improve shadow quality where controlled fixtures expose acne, striping or bias; test finite and directional lights, opacity, self/cast visibility and source framing. Keep coarse mesh limits explicit.
- [ ] Collect opt-in pipeline timing records and real device memory observations using [the performance protocol](../docs/PERFORMANCE.md); CI's small synthetic browser fixture is a telemetry smoke test, not a performance baseline.
- [ ] Benchmark real photographs on representative Android and browser devices, then improve preview responsiveness and working-image/full-resolution processing as evidence warrants. Report actual latency and memory separately from build status.
- [ ] Generate and inspect the controlled tonal/colour physical kit from CI, then record actual cut, registration and paint outcomes using [the physical validation protocol](../docs/PHYSICAL_VALIDATION.md). Digital evidence alone does not close this gate.
- [ ] Assess physical stencil cuts, registration, island repairs and fine detail on real coloured and tonal artwork; continue the existing island/stroke synthesis work where findings justify changes. Do not mark hardware verification complete without evidence.

## Decisions (answered)

- GraffitiXR keeps its stencil tool untouched; this is a copy.
- v1 = port + adjustable sheets + per-sheet PNG + tiled true-scale PDF + CNC vector export +
  depth map with adjustable lighting.
- Subject isolation: u2netp ONNX on both targets.
- PWA hosted on GitHub Pages.
- Islands/bridging: deferred, to be designed later.
- **Colour stencils are coming, and the sheet count is the user's to set.** Nothing may assume
  sheets are greys or that there are three (or any fixed number) of them.

## Architecture

~~~
stencil-artist/
  core/         KMP library, commonMain only, no platform deps
                tone/     StencilTones (N sheets), k-means thresholds, dark/light call
                raster/   median blur, morphological close, flood fill   (replaces OpenCV)
                light/    depth + mask -> relief mesh -> scene render -> separation
                vector/   contour trace, simplify, islands
                export/   PNG planes, PDF writer + tiler, SVG, DXF, HPGL, G-code
  composeApp/   Compose Multiplatform UI and state: commonMain + androidMain + wasmJsMain
                expect/actual: image pick + decode, pixels -> ImageBitmap; later ONNX, save/share
  androidApp/   Activity + manifest (AGP 9 keeps the application plugin out of KMP modules)
  tasks/        todo.md, lessons.md
~~~

- Android application ID and launcher namespace: `com.hereliesaz.stencil_artist`. Shared app and core Kotlin packages retain `com.hereliesaz.stencilartist` as their prefix.
- **No OpenCV.** Median, close and flood fill are rewritten in pure Kotlin so one implementation
  serves Android and Wasm. The only platform code is ONNX inference and file I/O.
- Pipeline is byte/int-array in, byte/int-array out; the UI owns bitmaps.
- **`Separation` is the seam.** It is a list of `Sheet(color: ARGB)` in paint order plus a
  per-pixel sheet index. Preview, PNG, vectoriser and every exporter read only that. How it was
  made is the separator's business: `TonalSeparator` today, a colour separator later, sharing
  nothing but the output type. The numeric caps are `TonalSeparator`'s 256 (the levels 8-bit
  brightness has) and `ColorSeparator`'s 1024 (a guard on memory and time, not a stencil limit).
  `ColorSeparator` exists now and the claim held: see phase 13.
- `core` targets `jvm` (consumed by Android, fastest tests) and `wasmJs`.

## Phases

Each phase is a commit series on `ccr-14f6f879-ovc7dn`, one draft PR, verified before the next.

- [x] **0. Scaffold (core)** — Gradle 9.9.1, Kotlin 2.4.21, `:core` KMP module, version catalog.
      App modules, README and workflow request land with phase 3 / 11.
- [x] **1. Core port** — `Tones` + pure-Kotlin `Raster` (median, close, hole fill);
      `StencilTonesTest` ported to `commonTest`; raster ops held to fixtures generated by OpenCV
      itself (`tools/golden/generate.py`).
- [x] **2. Adjustable sheets** — any sheet count, any sheet colours (`TonalParams`): smoothing,
      edge closing, tonal bias, forced dark/light base. Defaults reproduce GraffitiXR's
      `StencilProcessor` pixel for pixel on a dark and a light cut-out subject (golden test against
      a transcription of it running on real OpenCV).
- [x] **3. App shell** — pick image, preview, sheet strip (All + one swatch per sheet), sheet
      stepper, base, smoothing, closing, bias. Monochrome dark UI. Web build driven in headless
      Chromium; Android builds (`assembleDebug`) but has not been run on a device.
- [x] **4. Subject isolation** — u2netp (`models/`, one copy, packaged into both builds). Pre- and
      post-processing in `core` (`Saliency`, `Resample`, held to OpenCV fixtures); inference behind
      `Inference` (ONNX Runtime on Android, ONNX Runtime Web loaded on first use). On by default;
      no subject or no runtime falls back to the whole frame with a note. Verified in headless
      Chromium. Android inference compiles and packages but has not been run on a device.
- [x] **5. Depth + lighting** — Depth Anything V2 Small (Apache-2.0, quantised ONNX) is
      downloaded and cached on first use. U²-Net's ambiguous background-removal boundaries are
      refined with depth; normals drive Lambert + ambient lighting on the **base image before**
      stencil separation. Controls: azimuth, elevation, intensity, ambient, depth strength,
      depth-assisted mask toggle, and processed-base preview. Shared tests verify preprocessing,
      alpha preservation, silhouette refinement and light direction. A CI CPU benchmark confirmed
      both Depth Anything V2 Small and MiDaS Small ONNX models and non-square depth inputs.
      **Not device-verified:** Android/model loading and PWA browser inference; tracked under review.
- [x] **6. Raster export** — native-resolution, transparent PNG for a selected sheet or the
      finished composite, plus one ZIP containing all sheet PNGs in paint order and the composite.
      Uses existing `Separation.render`, Android Bitmap and web Skia encoders, the existing
      `Zip.store` archive writer, and the platform save/download interface. ZIP payloads are
      bounded at 32 MiB; individual PNGs are always available. Existing geometry/alpha render
      tests are extended with opaque and semi-transparent, non-grey and non-three-sheet fixtures.
      Export is disabled while separation regeneration is pending or a save chooser is open.
- [x] **7. Vectorise** — `core/vector`: exact pixel-edge tracing with holes and nested islands,
      Douglas-Peucker simplify, speck filter, Chaikin smoothing. Tracing round-trips masks exactly.
- [x] **8. Cutter export** — `core/export`: SVG (filled or dark cut lines), DXF R12, HPGL, G-code;
      true physical size (PDF is the single Print PDF, phase 9); split across 12x12/12x24 mats, Letter, A4, A3 (custom and
      roll exist in core, not in the UI). Each text format is parsed back in tests; DXF opened
      with ezdxf, PDF with pypdf, SVG rendered in Chromium. Downloaded from the running web app
      and re-validated. **Not loaded into any cutter application or run on a machine.**
- [x] **9. Print PDF** — one exporter (`PrintPdf`) for the whole set: an instructions page, then per
      sheet an assembly map, true-size vector tile pages and reference pages for cutting tips that
      cannot be placed. Fixed 3 mm printer border. Nothing is trimmed: later pages lie on top of earlier
      ones (left to right, top to bottom), sheets advancing by paper size less 4 mm so the top page's paper
      edge is 1 mm inside the under page's printed area, where the under page prints guide marks (ticks and
      Ls) just outside the edge; each join has a 3 mm blank strip (the top page's margin), artwork stays at
      its true place; blank tiles are skipped. Sizing by width, sheets wide or sheets
      high, with a sliver snap. The raster "Print with cutting tips" exporter and the old vector PDF
      (single-page whole-piece and tiled) are gone; the tip detection lives on.
- [x] **9b. Mount on board** — `PrintOptions.mount` (`MountOptions(Board, borderMm)`): the piece is split
      into boards (cut area = board less the border; poster board 22 x 28 in at 2 in gives 18 x 24 in; board at
      least 18 in a side, border at least 1 in), in the orientation needing fewer boards. A sheet's boards laid
      edge to edge form one rectangle covered by ONE page grid from board 1's top-left corner, at the normal
      step (paper less 4 mm, later pages on top, untrimmed). A page crossing a board edge prints a dotted cut
      line exactly on the edge (dark, or white clipped to dark fills by sheet luminance); the user glues, cuts
      the paper along it and reuses the offcut on the next board; outer right/bottom edges are waste. Blank
      skipping is over the whole rectangle; the top-left page is always printed. Labels read
      "Sheet 2 of 5 - Boards 1+2 - C1"; the map shows the rectangle, grid and dotted lines; the instructions
      add board, glue and cut steps with a board diagram. `PrintSizing` gained boards wide/high and a board-aware
      snap. Boards register against each other on the wall by tabs: each board has up to two small windows in its left
      and top border (only where a board already painted lies that way), cut to the neighbour's artwork for the
      sheet, edge-bearing positions preferred; pages holding a tab are printed. Not tested on a real board or wall.
- [x] **10. PWA** — manifest, icons, service worker (shell network-first; WebAssembly, ONNX runtime
      and models cache-first on first use), offline start, installable. Deployed at
      https://hereliesaz.com/stencil-artist/ and checked there in headless Chromium: worker
      active, a photo isolated and stencilled, a fresh page starting offline from cache.
      Not checked: the install prompt on a real phone.
- [x] **11. Release wiring** — `github-pages-deploy` bound and deploying (file identical to
      photo-unroll's, so no catalog change). CI runs here with `ci-report`. Android: trigger file
      added and a profile proposed in HereLiesAz/workflows#216 (`raw-jks`, as camera-unroll);
      **merge that first**. The app version comes from `-PversionName`/`-PversionCode`, else
      `version.properties`. Release APKs are ARM-only (72 MB; all four ABIs was 153 MB).
      Not exercised: the central signing/publishing run, which happens only after merge.
- [x] **12. Review** — see Review below.
- [x] **13. Colour separation** — `ColorSeparator` (`core`) makes the same `Separation` as `TonalSeparator`.
      `ColorParams(sheets, smoothing, closing, order, colors)`: 1..1024 sheets, `ColorOrder` AUTO / LIGHT_TO_DARK /
      DARK_TO_LIGHT / LARGEST_FIRST, optional exact `colors` (nearest-colour assignment, no clustering). Same
      silhouette as the tonal stencil (shared `Subject`); per-channel median of the straight colour; weighted
      k-means in Oklab (own arithmetic-only conversion, so JVM and Wasm agree) on a 5-bit colour histogram with
      deterministic greedy seeding; every pixel assigned exactly; all sheets closed at once as a grey-scale closing
      of the index (proved equal to `Raster.close` per sheet in a test). `Raster.medianBlur` now tracks its median
      instead of scanning (same output, held by the OpenCV fixtures). App: "Separate by" Tone / Colour, each mode
      keeps its own settings, "Order" in Colour mode, "Base" and "Tonal bias" in Tone mode only; the sheet strip's
      number is black or white by contrast. `StencilState.setSheetColor` and `ColorParams.colors` are ready;
      **done in follow-up: the Free Colour-mode editor now browses top views of all catalogue cans
      in a bounded lazy grid with search/brand filters and the existing full-can swipe carousel
      (adjacent can edges peek).
      A valid can colour calls `StencilState.setSheetColor`; hex/RGB editing, duplicate-colour
      rejection and reset to image-derived colours remain.**
      Verified: 26 new tests on JVM and Wasm (flat regions of 2/5/9/24 colours, determinism, given colours,
      every order, invariants for 1..60 sheets on dark and light subjects, fewer colours than sheets, null cases,
      Oklab round trip, and a colour separation through the vectoriser, SVG/DXF/HPGL/G-code and `PrintPdf` with
      and without mounting). The web build was driven in headless Chromium on the astronaut photo (4 and 8
      sheets, one sheet, composite PNG, SVG: fills are the sheet colours). Separating a 1600 px cut-out takes
      about 0.6 s on the JVM at 4 to 100 sheets. **Not verified:** Android on a device or emulator, timing in a
      browser on a phone, Colour mode with depth lighting or on photographs other than the astronaut, a sheet
      colour edited by hand on a real device (the editor is now wired).
- [x] **14. Paint catalogue (foundation)** — `models/paints.tsv` (134 kB, 3,479 cans of 12 brands, built by
      `tools/catalogue/build.py` from the research files in `tools/catalogue/source/`; deterministic, validates hex and
      GS1 check digits, prints counts) is packaged by the same route as the models (assets on Android, `models/` on the
      web), and the service worker caches `.tsv` cache-first (VERSION bumped to v3). `core.paint`: `PaintCatalogue.parse`
      (about 3 ms for the whole file), search (case, accent, punctuation tolerant; exact code, code prefix, name prefix,
      word, substring), lookup by key / code / barcode (`GtinCheck`, UPC-A and EAN-13 are one), `UserBarcodes` (a learned
      barcode beats the catalogue), `Selection.distinctColours()` (cans of one colour value become one layer, because
      `ColorParams.colors` must be as many as sheets and all different), `bestCans` / `pickFor` (nearest in Oklab, no two
      layers the same colour), `unusedLayers`, and `ShoppingList` (Exact / Close / Approximate, sampled flag). App side:
      only `CatalogueLoader` (`rememberCatalogueLoader`, `loadPaintCatalogue`) so far.
      Rows per brand: Rust-Oleum 635, Montana Cans 580, MTN 543, Loop Colors 305, Flame 273, Kobra 264, Clash 263,
      Krylon 229, Molotow 204, Ironlak 102, Liquitex 50, Dupli-Color 31. **1,422 cans have no colour value** (all of MTN,
      Flame, Molotow and Clash; 16 Montana; 87 Rust-Oleum; 34 Krylon; 2 Liquitex): they can be listed, searched and
      scanned but not matched to an image colour. 79 values (Liquitex, Dupli-Color) are our own sampling, flagged.
      Superseded: the owner has since cleared the licence to distribute it, and every build ships it unless built with `-PpaintsLicenceCleared=false` (see `models/paints.NOTICE.txt`).
      **Next: the picker UI (brands, search, selection, "pick for my image"), the PDF shopping list, the barcode scanner.**
      Verified: 35 new tests on JVM and Wasm, including every row of the real file on both.

- [x] **14b. Paint list in the print PDF** — `PrintOptions.shopping` (items from `ShoppingList.of`, already limited to the
      exported sheets, in paint order) adds a "Paint" block to the instructions (swatch with dark outline, layer, brand/line/name, code,
      barcode, match words, sampled flag, up to 3 equivalents) and a "CHECK THE COLOURS" step. Rows fill page 1 while its scale stays
      >= 0.9; the rest go on "Paint, continued" pages at 1.1; list text is never under 7 pt. `PrintPlan.instructionPages` (default 1).
      `PdfText` now writes Latin-1 and WinAnsi marks (octal escapes, file stays 7-bit), folds Latin Extended-A, else "?". With no list
      the output is byte-identical (FNV-1a golden test of four inputs). Tests: `PrintShoppingTest`. Rendered with PyMuPDF; pypdf strict.
      **Not verified:** a real printer; legibility of 7 pt on paper; names in a single word wider than the page (not broken);
      the picker UI passing the list (other agent). With a 6-layer list on Letter only 2 rows fit page 1 beside the diagram.

- [x] **15. Can picker** - Colour mode gets a **Paint** section: Free / Pick for me / My cans (`PaintMode`).
      `core.paint.PaintPlan` holds the testable logic (layers per mode, `separate` with exactly the cans' colours,
      `SnappedLayer` used/unused per sheet, shopping list numbered by sheet, shared-colour notes, available colour
      count), `CanFilter` (brand/line chips) and `PaintPersistence` (cans by `canKey`, brands; unknown dropped).
      `StencilState` loads the catalogue on first need, persists through the new `KeyValueStore` (expect/actual:
      SharedPreferences, `localStorage` in try/catch), recomputes layers off the main thread under the existing
      debounce, and has the scanner hooks `addCanByBarcode(gtin)` and `learnBarcode(gtin, can)` (no scanner UI).
      UI (`PaintPanel.kt`, `CanArt.kt`): layer stepper (up to the distinct colours the allowed cans have), brand then line
      chips, inline collapsible picker: search, brand chips and a bounded lazy grid of the original spray-can top PNG
      over an individual per-can colour circle and one white rack background; colourless cans are omitted.
      Tapping a top opens a carousel (HorizontalPager, whole
      can drawn side-on with maker, colour name, code, barcode, match quality in Pick for me; neighbours peek; arrows,
      keyboard arrows, touch and mouse drag); Selected strip of small tops with remove, shared-colour
      note, Paint list with match quality and Keep/Drop for unused layers, one-line data caveat. Sheet strip wraps
      up to 48 sheets. The print PDF gets `PrintOptions.shopping` for the sheets exported (empty when not snapped).
      Verified: new `PaintPlanTest` on JVM and Wasm; the web build driven in headless Chromium (astronaut photo):
      Pick for me 6 layers from Montana Cans, My cans search "frog" and typing, carousel by arrows, keys and mouse drag, three chosen cans give exactly
      three layers, selection survives a page reload, composite PNG has exactly the three cans' colours, the print
      PDF lists the cans. **Not verified:** Android (builds and lints only; SharedPreferences untested), a very
      large selection (30+ cans) in the browser, touch input, `addCanByBarcode`/`learnBarcode` (no UI calls them).

- [x] **16. Barcode scanner** - `ScannerView` (expect/actual: camera preview, reticle, decode while active, release on
      stop or leaving the screen) and the self-contained `ScannerPanel` (Scan a can, live square view, one status line,
      Stop / Scan again, last number, "or type the barcode" with the check-digit message). Every read goes through
      `core.paint.BarcodeScan` (check digit verified, UPC-A as its EAN-13 form, UPC-E expanded) and `ScanDebouncer`
      (same number ignored for 2 s while in view); a mis-read is dropped, never reported. Web: `getUserMedia` into a
      `<video>` laid over the canvas (`scanner.js`, loaded on first scan); the browser's `BarcodeDetector` when it lists
      all four retail formats, else zxing-wasm (reader build, MIT, 411 kB wasm + 13 kB JS gzipped, in `zxing/`, cache
      first in `sw.js`). Android: CameraX + ML Kit bundled barcode model, runtime camera permission. Errors:
      `PermissionDenied`, `NoCamera`, `DecoderUnavailable`, `Unsupported` (an http page has no camera API).
      Verified: `BarcodeScanTest` on JVM and Wasm; the web glue and the real Kotlin `ScannerView` in headless Chromium
      with a fake camera (EAN-13, UPC-A, UPC-E decoded, a corrupted check digit never reported, permission denied,
      insecure origin, no device, camera tracks ended on dispose); service worker tests. **Wired:** My cans embeds `ScannerPanel` through the Paint section in `App.kt`.
      Known barcode scans add a colour-valued can without removing it on repeat; an unknown barcode can
      be identified in the existing can search/carousel and saved with `learnBarcode`. The paint
      catalogue restore/retry paths also now rebuild correctly (PR #9 feedback).
      **Not verified:** anything on an Android
      device, a real `BarcodeDetector` (headless Chromium on Linux has none: the native path ran against a stand-in), a
      real camera, a real can, iPhone Safari.

## Verification

- Phase 5: model CPU inference comparison is reproducible in
  `tools/depth/benchmark.py` and the `depth-comparison` job in `.github/workflows/ci.yml` (its own workflow until 2026-12-25). On-device
  model loading and visual quality still require hands-on Android and PWA checks.
- `commonTest` on JVM and Wasm for everything in `core`.
- Exporters: parse-back tests (SVG/DXF/HPGL/G-code round-trip to the same polylines; print PDF page
  count, media boxes, marks and content bounds).
- Wasm build driven in headless Chromium (Playwright): load image, cycle sheets, export, screenshots.
- Android: `assembleDebug` + unit tests. No emulator in this container — on-device behaviour is
  **not** verifiable here and will be reported as such.

## Known limits (to fix in the phase named)

- Smoothing and closing remain measured in working-image pixels (longest edge 1600). Phase 6
  PNG exports intentionally use those native pixel dimensions, with no upscaling. Reprocessing
  the original full-resolution file at different pixel sizes remains unsupported because image
  picking currently downsizes to the working limit.
- On the web the pipeline runs on the only thread; the UI holds still while it works. A Web Worker
  is the fix if it proves slow on phones (phase 10).
- The web ONNX runtime is a 14.8 MB WebAssembly file (plus the 4.6 MB model), fetched only when a
  background is first removed. The service worker should cache both (phase 10).
- The release APK is still 72 MB, nearly all of it ONNX Runtime's two ARM libraries. An App Bundle
  (one ABI per device) would halve that again if it goes to Play.
- Kotlin's Wasm tooling pulls Karma from a GitHub tarball; the root build pins the npm release
  instead (unused either way).

## Open questions

1. **Islands and stroke synthesis.** In progress: Az's black-base/grey/white
   references establish that essential details must be reproducible from the supplied
   cuts, even if the painter previously reconstructed them by hand. The first stage
   adds independently overpainted cuts, exact island removal when already-placed
   later layers restore the entire detail (black to white or black to grey and
   white), and negative-stroke bridges only where later paint fully conceals them.
   Small missing grey/white paint marks can now be composed when the source
   strongly supports the colour and no later-layer stock is detached. Exposed
   or ambiguous details remain unresolved, not silently deleted. Full
   directional stroke-trajectory synthesis, physical-width checking and
   real-world validation remain.
   Brush size is adjustable (1–24 working-image pixels) in the Edges stage.
   Separate areas narrower than the chosen brush keep their original solid
   shapes. This is a pixel setting, not a calibrated physical spray width.
   The opt-in Brush strokes mode now reconstructs wide later-layer regions as
   narrow additive, flow-guided paint ribbons (with bounded deviation and a
   retained-stock island check), leaving thin details and Classic available.
   Semantic stroke grouping, context-sensitive island reconstruction and hardware
   validation remain.
   GraffitiXR originally assumed overpaint and never bridged; a *cut* sheet still
   drops any region fully enclosed by a cut. See `docs/STROKE_ISLANDS.md`.
2. **Depth model.** Depth Anything V2 Small (quantised, on demand) selected and benchmarked
   against MiDaS v2.1 Small on the same CI CPU runner; see `models/depth-anything-v2-small.md`.
   Device-specific latency and segmentation-quality evaluation remain for phase 12. The shared
   `Inference` interface permits a future replacement.

## Resolved

- **Cutting machines.** Phase 8 targets knife cutters first, lasers/routers second:
  - SVG — Cricut Design Space, Brother CanvasWorkspace (ScanNCut), Silhouette Studio (paid
    tiers), Sure Cuts A Lot, LightBurn, Inkscape.
  - DXF (R12 polylines) — Silhouette Studio Basic (free tier takes DXF, not SVG), CAD/CAM.
  - HPGL / PLT — Graphtec, Roland, USCutter, Vevor and other roll plotters.
  - PDF (vector) — Graphtec/Roland plugins, print shops.
  - G-code — GRBL lasers and routers (feed/power/passes configurable).
  - Proprietary containers (.studio3, .fcm, Cricut projects) are not written; their apps import
    the above.
  - Cutter-aware output: closed paths only, min feature size and min bridge width in mm,
    knife-offset-safe corner handling, **mat/roll tiling** (12x12, 12x24, A4, A3, custom, roll
    width) with registration marks — the vector twin of the print PDF in phase 9.
- **Pages deploy.** `github-pages-deploy.yml` already exists in `HereLiesAz/workflows` (profile:
  `build_command`, `site_dir`, `java_version`, `node_version`, `pages_branch`). No new workflow
  needed. Also reused: `android-github-release`, `multi-platform-app-release`. CI runs in this
  repository (catalog policy), reporting via the `ci-report` action.

## Review

**Verified here**

- Print PDF tests pass on JVM and on Wasm (see the last report for counts) (`:core:jvmTest`, `:core:wasmJsNodeTest`).
- Raster ops and resampling match fixtures generated by OpenCV; default tonal output matches a
  transcription of GraffitiXR's `StencilProcessor` running on OpenCV, pixel for pixel.
- Web: local build and the deployed site driven in headless Chromium: open a photo, remove the
  background, stencil, change sheets, download every cutter format whole and tiled, and the print PDF, start offline.
- Android: debug and release APKs build, lint passes, version comes from the release arguments.

**Not verified (needs hardware or a person)**

- Anything on an Android device: image picking, model loading and inference, saving files.
- Depth + lighting in a browser beyond what phase 5's own checks covered.
- Cutter files in real cutter software or on a machine; the print PDF on a real printer (the 3 mm border and the marks are assumed, not measured); the PWA install prompt on a phone.
- The central Android release run (after HereLiesAz/workflows#216 merges).

**Left open by decision or for later**

- Island bridging is partly implemented (only fully concealed negative strokes, with visible islands explicitly left unresolved). Free Colour sheets have a can-top palette browser using
  the same full-can peeking carousel as My cans, with fallback hex/RGB editing through
  `ColorParams.colors` and `StencilState.setSheetColor`. The rack and carousel exclude
  every can lacking a resolved RGB colour, even when an entry otherwise matches search.
  Previously saved local #RRGGBB approximations still count as resolved for display;
  their source is marked as user-entered, not official paint measurement.
  The top-view rack uses the user's original five-top transparent spray-can asset
  unmodified, with a separate solid circle in each can's colour layered underneath,
  and one white background beneath the entire rack. The MTN 94 carousel uses the
  other original user-provided upright transparent packshot, unmodified, with
  an independent colour shape behind its translucent shoulder and white behind.
  Node SHA-256 checks protect both PNGs and verify layer order; other can brands
  retain the existing side-on vector representation. MTN maker RGB values remain
  unavailable when no user approximation has been supplied. A live site/reference is not a redistribution license for its imagery or swatch
  database. Visual/touch checks on actual devices remain outstanding.
- Custom mat and roll sizes, overlap/margin validation, and G-code laser/router settings
  (feed, travel, power, passes, safe/cut Z) are now exposed in the Cutter files UI. Invalid
  entries and oversized tiling plans block downloads; settings flow into the exporter.
  The resulting machine files still require dry-run verification on hardware.
- Fixed tiled cutter clipping: SVG, DXF, HPGL and G-code now clip each shape's outer
  ring and holes as one region, emitting disconnected pieces as separate closed paths
  rather than retracing tile-boundary edges. Full-shape paths remain unchanged.
  Physical cutter validation is still outstanding.
- The web pipeline still runs on the page's only thread.



## Workspace checkpoint and contextual previews

- [ ] Verify local checkpoint restoration after reload, Android activity recreation and process death; test corrupt data, blocked storage and interrupted writes.
- [ ] Verify contextual tabs, mask/depth draft retention, paint/transform gesture exclusivity, fitted coordinate mapping and sheet diagnostics on actual Android and web devices.
- [ ] Verify restored late sheet colours never migrate to different cut geometry, export settings persist, and pending generations remain non-exportable.

## UI simplification: dropdown stages, relevant controls only, non-blocking updates, smooth extrusion

Decisions (user): keep 3D scene but smooth the extrusion; depth relight is the default light mode; remove the second row of view tabs and move real alternatives into each stage as a small "Show" choice.

- [x] Stage tabs become one dropdown menu naming the current stage (App.kt)
- [x] Second tab row removed; each stage shows one fitting picture; alternatives live as a "Show" choice in that stage (App.kt)
- [x] Controls show only what the chosen options need, on every stage (App.kt)
- [x] Adjusting a setting never covers the preview with a tip; the previous image stays visible with a small "Updating" indicator; tips only for the first, heavy load (LoadingNotice, StencilState, Platform actuals)
- [x] Light stage shows a live wireframe light and cone over the preview while a slider is moved, even when the render lags (new LightGuide.kt)
- [x] 3D extrusion is smooth: edge-preserving depth smoothing before extrusion (core ReliefScene/DepthLighting + tests)

## Convey adoption (whole UI)

Decisions: use HereLiesAz/convey (JitPack `com.github.HereLiesAz.convey:convey`, version `0.6.0` in `composeApp/build.gradle.kts` (first adopted at commit `c91ef3e`)) for the Compose UI, following the Conveyance Manifesto. The library's wasmJs Compose resources (Azrienoch font) do not reach our web dist (JitPack limitation), so the font is bundled in our own composeResources.

- [x] Spike: dependency resolves; wasm compile + dist and Android assemble pass
- [x] Root: `ConveySystem` with logging `onViolation` (never throw on web), grammar of <=8 meanings (`StencilConveySystem` in `ConveyBindings.kt`: seven meanings, `maxPrimaryWeight = 2`; `App.kt` wraps the whole UI in it)
- [x] Shell and stage chrome: `ConveyAction` for every button (Hero, Primary, or `SecondaryAction`/`TextAction` at Secondary weight), `ConveyYield` for busy, `ConveyEscorted` for the blocked Export sheet. One Hero per screen: Export in the menu (audited with `HeroAudit("Menu")`), Open image on Start and Projects. `ConveyConventionTest` bans plain Material controls and sliders and requires the audits.
- [x] Paint panel and scanner: chips are `ConveyChip` (`Choice` and the paint chips), toggles are `ConveySwitch` (`ToggleRow`), removal uses `ConveyReversal`, scanner buttons are `SecondaryAction`.
- [ ] Verify: core tests, web build, browser-smoke, artist-workflow-diagnostic, CI incl. emulator

## Audit remediation (six glee audits; everything gets fixed)

Source: core, Android/app, security/CI, claims/docs, UI slop, design audits. Tick when merged to the work branch with a test or a stated reason it has none.

### A. Core (`:core`)
- [x] A1 Tracer hole→owner assignment is O(holes×outers): index it (`vector/Tracer.kt:152-162`)
- [x] A2 Cap `smoothing`/`closing` in `TonalParams`/`ColorParams`; fix `Raster.kt:211` Int overflow
- [x] A3 Inline/avoid boxing in `box.pass` (`Raster.kt:267`)
- [x] A4 `MaskCorrections` reuse buffers across region strokes
- [x] A5 Guard `StrokeStyler`/`IslandPlanner` memory on oversize input
- [x] A6 `IslandPlanner` mark islands adjacent to a carved bridge as supported (`:374-384`)
- [x] A7 `refineMask` aliasing; `Tiling` infinite height consistency
- [x] A8 `export/Clip.kt` check() robustness, -0.0 equality, O(n·k) contains
- [x] A9 Replace tautological assert (`StencilPrintTipsTest.kt:74`)
- [x] A10 Remove dead code `fitCount`, `shadowLength`

### B. Security, privacy, release
- [x] B1 Paint catalogue: gated, then the owner cleared the licence — ships by default; `-PpaintsLicenceCleared=false` leaves it out
- [x] B2 Rewrite PRIVACY_POLICY (camera, model download, update check, backup, ML Kit)
- [x] B3 Backup rules; `allowBackup` data-extraction exclusions
- [x] B4 Pin convey (then by full SHA, now release `0.6.0`); dependency verification metadata
- [x] B5 Gradle wrapper `distributionSha256Sum`; wrapper validation in every job
- [x] B6 Pin `ci-report` to SHA; drop unneeded `id-token: write`; version comments
- [x] B7 Web depth model SHA-256 check
- [x] B8 CSP meta on web build
- [x] B9 Service worker: automated versioning, awaited/caught cache.put
- [x] B10 Drop source map from public dist; SRI/lock for ort/zxing
- [x] B11 NOTICE/LICENSE, bundle OFL + ORT licences, OSS licence screen
- [x] B12 CI assertion: no private fonts or source maps in public artifacts (the paint catalogue ships, by the owner's clearance, and is not asserted absent)
- [x] B13 `if-no-files-found: error` on gate artifact uploads; ci-report summaries carry real result
- [x] B14 versionCode comment/maths

### C. App layer robustness
- [x] C1 Export save survives activity recreation; `configChanges`
- [x] C2 `produceState` guards in MASKING/DEPTH previews
- [x] C3 Catch `Throwable` (rethrow cancellation) in remake/restore/save
- [x] C4 Model import failure never reported as success
- [x] C5 Workspace save: image in own file, debounce, no per-tick rewrite
- [x] C6 `WorkspaceCodec` tolerant read (enum fallback, clamp), `.bak`, round-trip + v1 fixture tests
- [x] C7 Scanner: Android message, stop camera on error, dispose race
- [x] C8 Temp-file/tensor/cache leaks (depth download, `runNamed`, `stencil-shares`)
- [x] C9 EXIF rotation API 26-27 divergence; ORT version doc drift
- [x] C10 Android R8 release build verified

### D. Claims, docs, tests
- [x] D1 README: bridges claim, neural stroke engines + import requirement, diagnostics wording
- [x] D2 todo.md Convey items/version
- [x] D3 Size/perf figures: mark as dated manual measurements or measure in CI
- [x] D4 Structural asserts for G-code/HPGL/DXF in browser diagnostic
- [x] D5 composeApp tests (bundle limit, ZIP/state logic)
- [x] D6 In-app neural-engine copy says the model must be imported

### E. UI slop
- [x] E1 Delete stage-intro paragraphs; phone controls reachable
- [x] E2 Single "Open image"; tagline
- [x] E3 DecisionCard → chips, no restating text
- [x] E4 Labels: sentence case, drop redundant Section wrappers
- [x] E5 Helper text pruned/rewritten; dev notes removed; two-finger hint once
- [x] E6 Terminology: colour, sheet/layer, Export, Check cuts, preview pair names
- [x] E7 Loading tip: remove modal
- [x] E8 Saved status, contentDescription fixes, visible-name match
- [x] E9 Disabled states explained; shapes/spacing from theme scale
- [x] E10 Print/Cutter copy; "Minimum bridge width"

### F. Design overhaul
- [x] F1 Canvas-first studio, 5 tools, tray
- [x] F2 Single before/after canvas with wipe
- [x] F3 Global undo/redo + versions; live mask/depth strokes
- [x] F4 Direct manipulation gestures
- [x] F5 Defaults on import + Looks; depth/3D under Advanced
- [x] F6 First run: empty state, in-place progress
- [x] F7 Export sheet (one tap)
- [x] F8 Convey: Hero=Export, reversal for undo, violations fail in debug
- [x] F9 Monochrome visual direction
- [x] F10 Projects gallery
- [x] F11 Delete list (Image stage, dropdown, banners, Compare/Single, six mask chips, four-way paint choice)

Notes on F (2026-12-02):
- Decision: mask and depth strokes apply on their own 250 ms after a stroke ends (and once the stencil is
  idle). The explicit Apply/Discard buttons are gone; the global Undo and Redo take any stroke back.
- Strict Convey: debug Android builds (FLAG_DEBUGGABLE) and the web app on localhost, 127.0.0.1 or `?debug=1`
  throw on a screen with no Hero or more than one (`HeroAudit`) and on any library violation; release builds log.
  Hero is Export in the studio and Open image on the start and Projects screens. Deleting a version uses
  ConveyReversal ("Undo delete"); a blocked Export escorts to the reason on the canvas (EXPORT_GATE).
- Cut-risk overlay colours (teal, red, yellow, orange) stay: they are diagnostic data, not UI accent.
- Not verified here: android-artist-workflow.py was updated but not run (no emulator in this environment);
  physical touch, pinch and drag-to-light feel need a device.

## Convey 0.6.0 and review follow-up (#105, #107, #108)

- [x] Convey 0.5.2 -> 0.6.0 in `composeApp/build.gradle.kts`. The 0.6.0 entries (`convey`, `convey-android`, `convey-desktop`, `convey-wasm-js`) are now in `gradle/verification-metadata.xml`; the unused 0.5.2 entries are still listed there.
- [x] #105: smoothing shows and takes the real kernel size (odd, step 2); extrusion thickness in hundredths; backdrop gap keeps "% of image edge"; `ScrubField` takes explicit `step` and `decimals`. Integer-readout controls (degrees, mm, px) still snap to whole units by design.
- [x] #105: 1/2 preview selects the stencil view.
- [x] #107: workspace format v4 stores relief detail and smoothing (v3 reads with defaults); zero smoothing skips the detail filter; DetailTest checks the whole broad profile.
- [x] #108: menu rows are full-width targets; Projects header wraps into rows; Hero audit also runs when its screen leaves early; `ConveyConventionTest` strips comments, resolves wildcard/alias imports, allows spaced calls, and ties each audit to one Hero.
- [ ] Verify in CI (nothing here was compiled or run).

## Four changes (2026-12-09)

Findings (read-only investigation first):
- `remake` already lights before it separates (`original_light_ms`, `lighting_ms`, `prepared_adjustments_ms`, then `separation_ms`); the Colour tool comes before Light in the UI because colour is considered first (lessons 2026-11-24). Decision (user): keep the tool order; lighting stays ahead of layer-making. Pinned by `PipelineOrderTest`.
- Relief detail was lost by design: a fixed 128-cell relief grid, a depth filter at full strength, and a "detail" parameter with no control.
- Print area was the whole raster's size, so empty margin was paper. No crop existed.
- "1/2" was a clipped reveal of one picture; before `daffc93` the studio drew two labelled whole panes under one zoom and pan.

Done (UNBUILT and UNRUN: Gradle cannot resolve plugins in the authoring sandbox; CI is the first compile and the first test run):
- [x] 1. Lighting before layers: no code change needed. (`PipelineOrderTest`, added here to guard stage order, only compared source text and was removed by the 2026-12-25 audit.)
- [x] 2. One Detail control (Light tray, 0 to 100%, both renderers). `LightingParams.meshEdge` (64 to 320 cells; 128 at the default 0.5) and `filterStrength` (smoothing softened above 0.5 detail, strengthened below); 0.5 reproduces the previous output exactly, zero smoothing stays raw. `ReliefMesh.MAX_EDGE` follows `MESH_MAX`. Tests: `DetailControlTest`.
- [x] 3. Crop and frame. `CropRect` and `Framing` in core; `StencilState.crop` (drawn in the Subject tool, undoable, saved as an optional checkpoint tail with no version bump) is applied with the mask; `StencilState.frame` trims everything downstream to the drawn pixels plus a margin wide enough for the silhouette closing (`Subject.GAP_CLOSING`, 5 px), so print size, tiling, vector and PNG exports, and every sheet cover the subject alone. Outside the crop is excluded from every sheet even if closing would fill it. Tests: `FramingTest`, codec crop tests, `PipelineOrderTest`, state test.
- [x] 4. Side by side: "1/2" shows two labelled whole panes (Original | result) under one shared view; painting, light and colour tools act on the result pane. Test: `CanvasGeometry.sideBySide`.
- [ ] Verify in CI. Visual and touch checks need a device: the crop drag, the dimming overlay, two-pane pinch and pan, and a face lit at Detail 100% against 50%.
- [ ] Not done on purpose: the stencil exports of an old project made before the frame existed are unchanged until the project is reopened (the frame is derived each time the stencil is made).

## Protected areas (2026-12-09)

User: mark areas whose detail must survive; prioritised when bridges and layers are made; never smoothed by depth and extrusion. Chosen: paint with a brush; lighting unsmoothed, layers keep detail, bridges routed around.

Done (UNBUILT and UNRUN; CI is the first compile and test run):
- [x] `ProtectedAreas` (core): strokes to a mask (`restore` protects, last stroke wins) and an overlay wash.
- [x] Lighting: `DepthLighting.relight` and `ReliefScene.prepare` keep raw depth under protection; a protected relief uses the finest grid.
- [x] Layers: `TonalSeparator`, `ColorSeparator` and `PaintPlan.separate` skip layer smoothing and edge closing on protected pixels.
- [x] Bridges: `IslandPlanner.repair` neither carves nor bridges through protected pixels; an island that needs one is left and reported.
- [x] App: `StencilState.protectStrokes` and `updateProtect` (undoable, in the snapshot); the mask is cropped to the frame with the picture; Light tray "Protect detail" (brush, size, protect/unprotect, clear) painting on the whole source with a wash; saved in the optional tail (`crop` flag, box, protect strokes).
- [x] Tests: `ProtectedAreasTest`, codec round trips and tail layout, state test.
- [ ] Verify in CI. Device only: the Protect brush on a face at Detail 100%, and the bridges around it.

- [x] Undo and redo moved to the far right of the top row, beside the 1/2 buttons, at every width (status stays in the row on wide screens, on its own row on narrow). Device check: the swatch strip is narrower on a phone.

## Depth serves the image (2026-12-09) — PLAN, awaiting go

User: depth must ADD to the image's own light and manipulate it; depth must INFORM how the stencil is made from the image, never be its own thing; "3D extrusion" must widen or narrow the gap between nearest and furthest parts of the subject, not stack depth behind it.

Findings (read, not run):
- `DepthLighting.relightPrepared`: out = rgb * (ambient + intensity * diffuse), slope scale `.35 * depthStrength * max(w,h) / range`. Replaces the photo's light; at strength 3 it clips to white and black, then the separator posterises the clip, and the face goes.
- `ReliefScene` (3D): re-renders the subject as a solid on a backdrop. `extrusionThickness` is a slab behind a flat cap. It changes nothing about the subject's own near/far spread.
- Depth reaches the separators only through that re-lit picture. Nothing in `TonalSeparator`/`ColorSeparator` knows depth.
- UI: "Show" (Depth map, False colour, Shaded relief) and "3D scene" make depth a destination.

Proposed:
- [ ] Relight becomes a delta on the photo's luminance: gain = shade / flat-shade, mean-preserving, bounded (about 0.5..1.6), blended by intensity. Same params, so saved workspaces load.
- [ ] "Extrusion thickness" becomes "Depth range": remaps depth about its median by a factor (0 flat, 1 as inferred, up to 3 exaggerated), feeding relight, relief and separation alike. Slab and backdrop removed from the UI.
- [ ] Separators take an optional per-pixel depth: nearer pixels keep detail (finer tonal bands, less closing), layer edges snap to depth discontinuities. One "Depth" amount, default modest.
- [ ] Drop "Show" depth views and the separate 3D scene mode from the tray; keep the relief preview only as a lit result of the same pipeline.
- [ ] Core tests: relight keeps mean luminance, never clips a mid-grey face to white; depth-range 0 equals no relight; separator with depth keeps a near feature a far one loses.
- [ ] Codec: unchanged layout; old extrusion/receiver values read and ignored.

## Depth serves the image (2026-12-09) — built on main after #121 (UNBUILT; CI is the first run)
- [x] Relight is a bounded gain against a flat surface's shade (`DepthLighting`); flat subject or range 0 = unchanged.
- [x] "Extrusion thickness" is now "Depth range" (stored in the old field; default unchanged); the slab is fixed (`LightingParams.SLAB`).
- [x] Depth informs layers and bridges: `ProtectedAreas.nearest` keeps the nearest 35% like a painted area.
- [x] 3D scene and the Show views moved under Advanced (Light tray).
- [ ] Verify in CI; on a device, the portrait that blew out. Layer edges follow depth jumps: `ProtectedAreas.depthEdges` joins the keep mask (built after the first pass).

## Beam and a calmer Light tray (2026-12-09)
User: the light's cone can't be scaled as one; it must grow across and down separately. The Light tray stacked every setting: usability near zero.
- [x] `LightingParams.beamWidth/beamHeight` (shares of the picture, 2 = open): an elliptical pool centred on the subject; relight multiplies the light, not the ambient.
- [x] Gizmo draws the footprint with its own radii; `BeamPad` sets both at once (drag the corner).
- [x] Codec: optional second tail (four floats), nothing before it changes.
- [x] Light tray: Light (Intensity, Depth range, Detail), Beam; the rest behind Groups (Protect detail, Adjust image, Fine tuning, Depth editor) and Advanced (views, 3D scene, original light).
- [ ] Verify in CI; on a device, the pad and the tray.

## Glee audit fixes (2026-12-25)
User: every finding gets fixed. Each fix carries a regression test where one can exist.

### Fix first: wrong output or lost work

| # | Finding | Where | Mark | Fix |
|---|---|---|---|---|
| 1 | Every vector export (PDF, SVG, DXF, HPGL, G-code) slices corners off the cut shape; a square becomes an octagon and islands near a frame fall outside it. Found twice, independently. | `CORE/vector/Vectorizer.kt:14`, `vector/Smooth.kt:21` | R ✓ | Default `smoothing = 0`, or cap the corner cut at ~0.5 px. Update the tests that assert the chamfer; regenerate goldens. |
| 2 | Autosave deletes the source image behind the "unreadable" backup: `names()` returns only `source-*`, so the backup list is always empty. | `APP/WorkspacePersistence.kt:78` | R ✓ | Read the backup entry by name. |
| 3 | An unreadable gallery index is treated as empty; the next save overwrites version 1 and prunes every older image. | `APP/ProjectLibrary.kt:55` | R | Refuse to save over an unreadable index, or back it up. |
| 4 | "Couldn't keep the previous work" is erased at once and the work is replaced anyway. | `APP/App.kt:304` | R ✓ | Abort the open. |
| 5 | A shared image on cold start can be overwritten by the workspace restore. | `APP/App.kt:224`, `:314` | T | Accept incoming images only once `ready`. |
| 6 | Android: a recreated activity imports the shared picture again, replacing edits. | `androidApp/.../MainActivity.kt:17` | T | `accept(intent)` only when `savedInstanceState == null`. |
| 7 | Two or more linked islands always score as failing (0.1 N), so the planner cuts needless bridges. | `CORE/StencilInspection.kt:343` | R | Credit support from anchored ends. |
| 8 | The island planner can throw and lose the whole stencil (about 1 in 40–80k random inputs). | `CORE/IslandPlanner.kt:226`, `:665` | R | Compare against `renderedBefore` in `lossError`. |
| 9 | Island correction and brush styling both ignore protected areas. | `CORE/IslandPlanner.kt:355`, `StrokeStyler.kt:38` | T | Pass `protect` through. |
| 10 | Paper-only printing drops pages that are solid stock; a later page can lose its only alignment marks. | `CORE/export/PrintPdf.kt:571` | R | Print every tile that contains stock. |
| 11 | The page label prints across a cut and disappears. | `CORE/export/PrintPdf.kt:982`, `:1177` | R | Test clearance against the exported outline. |
| 12 | Transparent red, green and black paints are catalogued as `#ffffff`. | `models/paints.tsv:828`, `:1586` | R | Drop or exclude transparent, clear and glaze colours in `build.py`. |

### Broken controls and feedback

| Finding | Where | Mark |
|---|---|---|
| Drag-to-reorder layers does nothing in Colour mode (the default); the separator re-sorts. Swatch, sheet and lock indices then disagree. | `CORE/ColorSeparator.kt:217`, `APP/PaintPanel.kt:1018` | R |
| In Check, long-press or drag on "Paint colours" remakes all cuts and drops late colours. | `APP/ToolTrays.kt:613` | T |
| Top-bar layer swatches almost vanish on phones (32 dp at 360 dp wide). | `APP/App.kt:510` | T (computed) |
| Spray-can mode: top bar shows the wrong layers; "Lock sheet 5" cannot switch on. | `APP/App.kt:487` | T |
| Locks do not stop moves through, or count cuts past, a locked sheet. | `APP/StencilState.kt:1052` | R |
| Tapping the already-selected engine chip discards late paint assignments. | `APP/StencilState.kt:126` | R |
| Manual cut brush silently does nothing after a late recolour. | `APP/StencilState.kt:695` | T |
| After a failed generation the canvas says "Making the stencil…" forever. | `APP/App.kt:1313` | T |
| Errors and confirmations never show outside the studio. | `APP/App.kt:1319` | T |
| Repeated messages are suppressed for 2 minutes. | `APP/App.kt:624` | T |
| Depth painting stays active after lighting is switched off. | `APP/ToolTrays.kt:280` | T |
| "Marked areas are washed on the picture" is false in the default view. | `APP/ToolTrays.kt:339` | T |
| Protect brush is 1 px after a restart. | `APP/App.kt:1435` | T |
| Print page count ignores "All sheets". | `APP/PrintAndSheets.kt:292` | T |
| Android Back is unhandled; it leaves the app from any overlay. | app-wide | T |
| Tapping a top-bar swatch does nothing visible in four tools. | `APP/App.kt:491` | T |
| Cutting tips are about 1.3:1 contrast on mid-grey sheets. | `CORE/export/PrintPdf.kt:1021` | R |
| Identical-looking near-blacks are labelled "approximate match". | `CORE/paint/ShoppingList.kt:9` | R |
| Bridge diagnostic overlay is always blank (inverted condition). Ticked done in `docs/UNIFIED_STENCIL_STUDIO.md` P6.4, P7.5. | `CORE/DiagnosticOverlays.kt:78` | R ✓ |
| Gallery rename: no error handling, no lock. | `APP/ProjectsGallery.kt:100`, `ProjectLibrary.kt:67` | T/P |
| **Disputed:** deleting a version then leaving the gallery. One agent traced that it is not deleted; another ran a replica and saw it delete. Test on the app. | `APP/ProjectsGallery.kt:142` | P |

### Platform

| Finding | Where | Mark |
|---|---|---|
| Desktop "Share Graffux project" always fails (`.stencilpack` only). | `composeApp/src/desktopMain/.../Files.desktop.kt:44` | T ✓ |
| The "came from GraffitiXR" flag outlives the picture; an unrelated project is sent there with no chooser. | `androidMain/.../IncomingShare.kt:25` | T |
| Any edit during the first depth download discards it; web starts duplicate fetches and leaks sessions. | `APP/StencilState.kt:1246` | T |
| "Depth range 0" still shades depth edges. | `CORE/DepthLighting.kt:128` | R (arithmetic) |
| A failed export with an `Error` disables exports until restart. | `APP/ExportSheet.kt:101` | R |
| A transient background-removal failure is never retried and its warning vanishes. | `APP/StencilState.kt:1346` | T |
| A failed checkpoint read claims a backup that was not made. | `APP/WorkspacePersistence.kt:28` | T |
| Neural model import demands exact hashes and cites conversion instructions that are not in the tree. | `androidMain/.../Inference.android.kt:77` | T |
| PWA likely fails offline after one visit (no `.wasm` precached). | `wasmJsMain/resources/sw.js:22` | P |
| Desktop exit gives the last save a fixed 400 ms. | `desktopApp/.../Main.kt:37` | P |
| A PNG's own transparency is overwritten by the cut-out mask. | `CORE/Saliency.kt:84` | P |

### Build, CI, claims, legal

| Finding | Where | Mark |
|---|---|---|
| `main` failed its last 7 completed CI runs; releases still published. | GitHub Actions | R ✓ |
| `README.md` says the latest `main` run passed on 2026-12-02. | `README.md:9` | ✓ |
| No CI job compiles the web app or checks its artifacts. | `.github/workflows/ci.yml` | T |
| CI reports "no paint catalogue" for an APK that ships it. | `ci.yml:100`, `tools/ci/assert-public-artifacts.sh:9` | R |
| Promised desktop installers have never appeared in a release. | `README.md:355` | R |
| Play publishing has failed 6 times running; latest cause is in the central workflow repo. | GitHub Actions | R |
| Privacy policy: the 27 MB depth model downloads on any opaque photo, not only on using depth lighting. | `PRIVACY_POLICY.md:19` | T |
| Missing notices: ONNX Runtime (APK), Skia (web). | `NOTICE` | R |
| `LICENSE` grants end users no right to run released builds. | `LICENSE` | P (legal judgement) |
| Emulator gate reads exports before they finish writing (flaky). | `tools/tests/android-artist-workflow.py:169` | P |
| Unpinned pip in a job with `id-token: write`; second local workflow. | `.github/workflows/depth-model-comparison.yml:19` | T |
| `environment.yml` publishes a local Windows user path in a public repo. | `environment.yml:7` | R |
| Catalogue build does not enforce the promised barcode uniqueness. | `tools/catalogue/build.py:119` | T |

### Tests that cannot catch what they claim

- No test drives `StencilState.open`, restore, edit or autosave.
- `PipelineOrderTest`, `ScrubRoomTest`: compare source text, not behaviour.
- `VectorizerTest`, `SmoothTest`: assert the corner slicing (finding 1).
- `DiagnosticOverlaysTest`, `SheetReorderTest`: pass with a blank overlay.
- `PrintPdfTest` label test checks the mask, not the printed path; `PrintMountTest` dot test covers a branch production never takes (the white dots are never visible).
- `DepthLightingTest` beam test passes with no beam.
- `service-worker-cache.mjs`: still passes with offline fallbacks removed.

### Rot

- Stale comments: `PaintCatalogue.kt:24`, `BarcodeScan.kt:34`, `ProtectedAreas.kt:75`, `ProjectLibrary.kt:21`, `StencilState.kt:661` and `:1047`, `StencilInspection.kt:376`, `Tones.kt:59`, `Tutorial.kt:37`, `androidApp/build.gradle.kts:21` and `:69`, `README.md:157`.
- `tasks/todo.md` disagrees with the tree at lines 59, 220, 413, 441, 449, 511.
- `tasks/lessons.md` still demands a blocking loading modal; `todo.md` E7 records its removal as deliberate.
- Unused: `state.preview`, `coneHalfAngleDeg`, `conePolygon`, `heightNormals`, 11 LFS pointers under `model-conversion-progress/`.

### Not verified

- No Compose UI, Android device, browser, or full Gradle build was run. Nothing was printed or loaded into cutter software.
- Slice 5 ran no Kotlin: Gradle failed dependency verification offline, and auto mode blocked a retry with verification off.
- `core` JVM tests and the 144 host tests passed in scratch copies (other agents' runs).

### Work split
- [x] A: core separation and geometry
- [x] B: core export, paint, catalogue, depth/relief maths
- [x] C: app common code (state, persistence, UI)
- [x] D: platform code (Android, desktop, web)
- [x] E: build, CI, docs, licences, tools
- [x] Integrate and run tests locally
- [x] CI green on the PR (pull request 136, merged)

### Review (2026-12-25)
- Outside this repository (central `HereLiesAz/workflows`): releases are not gated on CI; Play publishing fails on
  `target_run_id: unbound variable`; the desktop tracker maps to the wrong source (PR 134).
- Owner's call: the end-user grant in `LICENSE`.
- Narrowed rather than changed: a locked sheet refuses repaint, move, removal and hand cuts, but global geometry
  settings still reshape its openings.
- Not verified: any device or emulator, a physical print or cut, a real UPC-E scan, a real depth download on web.

## Depth relight does not work (2026-12-27)

The user: in its current state it does not work at all. New images start on Original as a stopgap.

- [ ] Diagnose why relight flattens the picture: inspect the real depth map, normals and per-pixel gain on a photograph in the running app.
- [ ] Fix relighting of the original image, with a regression test.
- [ ] Make Depth relight the default for new images again (`StencilState.open`).

## Studio layout: controls follow what the person is doing (2026-12-27)

- [x] One top bar: menu, undo, redo, Show. Sheet swatches stay at the top, one row, with All.
- [x] Tap a swatch: that sheet. All: the stencil. Tap the shown swatch again: its colour. Remove the second strip.
- [x] Show panel (in the tool tray's place) replaces Views, Overlays, 1 / 2 / 1/2 and Compare; specialist items under Diagnostics.
- [x] Marks follow the tool: removed areas in Subject, light arrow in Light, cut risks in Check.
- [x] The bottom sheet folds away on a phone.
- [x] Tests, browser smoke, tutorial and README match.

## Colours from the original (asked 2026-12-27, approved)
- [x] Simplify the cut-out subject's colours (`SubjectColours`); their count proposes 2 to 6 layers on import
- [x] Offer them when choosing paint (layer editor and try-on); can matching uses the same count
- [x] Hold a swatch to try a colour: draft only until Keep, which repaints without re-cutting; Remove moved there

## Cut-out drops the lit side of legs (2026-12-27)
u2netp scores the sunlit thighs as background; lowering the threshold, two-pass cropping and GrabCut do not
recover them. Measured on the reported photo: ISNet int8 (44 MB, about 1 GB peak memory) unioned with u2netp fixes
arm, hand, heads and the right-hand legs, not the left thighs. MODNet and u2net_human_seg are worse. BiRefNet-lite
gets everything but needs 7.5 GB.
- [x] No second model: the depth model already loaded has the whole silhouette. `refineMask` only moved
      pixels u2netp was half-sure of; `recoverByDepth` now adds what depth shows standing with the subject

## Phone screenshots, 2026-12-26
- [x] Swatches show the draft's colours while the stencil is made
- [x] One short draft status instead of a banner over the picture
- [x] Messages at the foot of the picture; view names without figures
- [x] Controls take less of the phone screen
- [ ] Ask: should picking a tool leave specialist views? (tests currently require they stay)
- [ ] Cut-out keeps the mushroom cloud

## Black base, 2026-12-27
- [x] Auto (colour and tone) starts with a black base silhouette; only the user's own colours, order or Light base change it.
- [x] "Pick for me" asks for a black can at the base. "My cans" is left as chosen.
- [ ] Cut-out loses most of the second figure on the user's photo, so the silhouette is incomplete.

## Studio redesign: what the user has said (2026-12-27, not built)
- [ ] The canvas always shows the resulting stencil layers. The original image appears only when the user selects "1".
- [ ] Relighting and colour act only on the original image, together; their effect is seen in the resulting layers.
- [ ] The stencil (cut-out, black base, layers, edges, bridges) is made all at once from that image.
- [ ] Paint colour shown on a layer is preview only; it never changes the layer.
- [ ] The result must not look or work like the current UI.

## Editor layout, 2026-12-27
- [x] Nav bar, icon tool row, one adjustment at a time with X and O.
- [x] View, compare and mark choices are drop-down lists.
- [x] Convey 0.8.16.
- [x] A paint given as RGB alone stays opaque (the layer being coloured no longer vanishes).

## 2026-12-27: undo the stencil pipeline changes
- [x] Engine as it was before 2026-12-25's audit fixes (cut-out, light, separation, islands, brush, relief, vector).
- [x] Kept: the opaque recolour and the user's own paint order (saved projects store it).
- [ ] Known faults that came back with it: island planning can refuse a repair ("changed an unapproved detail").

## 2026-12-27: sliders
- [x] Every number is a Convey slider (brush size, light, edges, print settings, RGB channels).

## 2026-12-27: six changes
- [x] Smoothing starts at 3 px (gap closing stays 5).
- [x] A tool's view and marks go when it is left (light guide, cut risks, depth and 3D views, cut overlay).
- [x] Edges is a subsection of Layers, with the hand-cut Sheet tool; four tabs.
- [x] New-project screen: stencil count, colours, width or height, paper, poster board, cut-out.
- [x] Checks: Size, Print (with the page and board split), Cutter. Export button only there.
- [x] Adjustments verified to reach the layers from the original picture.
- [ ] Decide: "After light" adjusts the relit picture, not the original. Remove it?
- [x] Layer colours are paint only; project creation offers the same choices as Layers.
- [x] By tone: a tonal graph with one numbered arrowhead per layer, setting the tones each collects.
- [x] By tone is the default.
- [x] A long vibration when a layer is picked up by a long press; short ones as it is dragged.
- [x] GraffitiXR handoff: layer colours are already in the .fux (stencilSheets[].color), tested by FuxExportTest.

## Remove brush marks
- [x] Openings tool, Brush look, stroke styler, neural engines and importers removed; old checkpoints still decode.
- [x] Build, tests, lint and browser smoke pass locally.

## Overspray suggestions
- [x] Core pass: per layer, graded kept stock beside a cut (range in mm).
- [x] Preview composite, stippled single-layer view, PDF dots and instruction; on/off and range; saved with the project.
- [x] Tests and docs.
- [ ] Try on a wall: dot size, range default, lifted-edge technique.
- [x] Coin marks: numbered circles on templates, rings on single layers.
- [ ] Calibrate fade per coin (`Overspray.MM_PER_COIN`) with a test spray.
- [x] Outline with writing prompts: docs/STENCIL_TIPS_OUTLINE.md (Az writes the tips).
- [x] Stencil tips: scattered on printed templates and shown while loading (source: docs/STENCIL_TIPS.md).
- [x] K for Done; cm/in/ft/m pill on size; View and Export in the menu; Overspray under Layers → Edges.
- [x] Relight: depth read from the subject alone, so limbs and clothes have form. Faces are still shallow; unverified on a phone.
- [x] Overspray covers where 1–6 in-between layers would paint; a layer count replaced the mm range. Unverified on a phone or a wall.

## Free GraffitiXR for Play buyers (2027-01-01)

- [x] About screen button (`PromoClaim`), hidden until `PROMO_SERVER_URL` and `PROMO_CLOUD_PROJECT` are set
- [ ] Not compiled or run; try a claim from a Play testing track

## Views follow the tool (2027-01-01)

- [x] View item and its lists deleted; Projects first in the menu; colours on the menu button's row.
- [x] 1 / 2 / 1/2 restored.
- [x] Every former view and mark appears only with its adjustment.
- [ ] Which picture belongs to which adjustment is a judgement: check on a phone.
