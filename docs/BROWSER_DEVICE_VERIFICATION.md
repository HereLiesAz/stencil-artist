# Browser and device verification

## Automated browser baseline

Run from the repository root after building the distribution:

```sh
./gradlew :composeApp:wasmJsBrowserDistribution
python3 -m pip install playwright==1.57.0 Pillow==12.0.0
python3 -m playwright install --with-deps chromium
python3 tools/tests/browser-smoke.py --distribution composeApp/build/dist --artifacts build/browser-smoke
```

Use `--url https://hereliesaz.com/stencil-artist/` instead of `--distribution` to check a published build. Use `--chromium /path/to/chromium` for a locally installed browser. The baseline uses a transparent synthetic image so no model download is needed. It runs at 1280 × 900 and 390 × 844. It changes the layer count in Colour, then checks that Undo and Redo in the top bar restore it, visits every tool, saves a PNG from the Export sheet, reloads and compares the restored export, and saves, deletes and undeletes a version in Projects (opened from the menu). A missing semantic control, failed file chooser, a modal dialog during processing, incorrect export, or uncaught page exception fails the test. Debug and loopback builds audit Convey strictly, so a screen with no main action or more than one fails too. Screenshots and downloaded PNGs are written to the artifact directory. A narrow browser viewport with touch enabled is not a physical Android device.

## Photograph-to-stencil browser acceptance

**CI does not run this check.** The browser artist-workflow job was removed on 2026-12-24. CI builds the Compose Wasm distribution, checks its files and loads it once to look for Content-Security-Policy violations (`tools/tests/csp-check.py`); it clicks nothing. To run the acceptance by hand (no deployed site is required):

```sh
./gradlew :composeApp:wasmJsBrowserDistribution
python3 -m pip install playwright==1.57.0 Pillow==12.0.0 scikit-image==0.25.2 pypdf==6.4.0
python3 -m playwright install --with-deps chromium
python3 tools/tests/artist-workflow-diagnostic.py --distribution composeApp/build/dist --artifacts build/artist-workflow
```

It runs at 1280 × 900 and 390 × 844. On each it draws an erase stroke on the canvas and undoes it, drags the light, applies a look, shows cut risks, then saves every format from the Export sheet. The opaque photograph must produce an isolated multicolour stencil, and the real Save controls must produce a PNG archive, StencilPack with independently recomposited sheets, PDF and whole-piece SVG/DXF/HPGL/G-code. Captures are digital evidence only, not proof of physical cutting or painting.

## Native Android acceptance

The Android artist workflow CI job builds a debug APK (including the emulator's x86_64 ABI), boots API 35 at phone dimensions, imports an opaque photograph using the native image chooser, waits for Export to become enabled and taps the actual Compose controls: every tool, a layer change and its undo, then each format and its Save in the Export sheet, through the system Save As dialogs. It pulls the PNG, ZIP, StencilPack, PDF and cutter files from Downloads, and checks them with independent readers. Screenshots, accessibility XML, exported files and logcat are retained even on failure. Cutter saves must retain the exact `.plt` and `.gcode` extensions: Android requests the platform MIME associated with those suffixes (or an opaque document), rather than allowing DocumentsUI to append a second extension. On save failure the test records the Downloads directory listing without accepting a renamed file.

On a disposable emulator with adb connected, run:

```sh
./gradlew :androidApp:assembleDebug
python3 -m pip install Pillow==12.0.0 scikit-image==0.25.2 pypdf==6.4.0
python3 tools/tests/android-artist-workflow.py --apk androidApp/build/outputs/apk/debug/androidApp-debug.apk --artifacts build/android-artist-workflow
```

The test clears app data and its named output files. It is not a physical phone, printer, cutter or painting test. Do not mark physical acceptance passed from this run.

## Print identification

The PDF includes a viewer page label for every instruction, assembly map, cutting tile and reference page. The identifier for a cutting tile uses lowercase paper coordinates and uppercase board coordinates. Printed labels remain on retained stock only; the PDF viewer label and the ordered assembly map identify a tile when no safe printed label fits. Empty and wholly removed tiles are omitted, not treated as usable stock. Print geometry and label-placement checks remain separate from native/browser interaction tests. CI retains the four no-shopping-list PDF golden candidates with the physical validation kit so they can be independently rendered and hashed before golden changes are accepted.

## Manual acceptance matrix (not yet verified)

Record commit, browser/OS/device, viewport, input image, result, and screenshot or downloaded file for each row. Use an actual photograph as well as transparent artwork; compare matching regions of the original and prepared preview. Do not mark a row passed on compilation alone.

| Area | Exercise and expected result |
| --- | --- |
| Image and subject | Import an opaque photo; use automatic isolation with and without depth assistance, then remove and restore missed regions. Strokes draw live and apply a moment after they end; Undo in the top bar takes each back. |
| Colour | Try each look. Choose non-grey paints before separation; change layer count and retain existing slots. Assign different colours after separation; cut geometry and ordering remain unchanged. |
| Flat lighting | Load depth, change light direction, reverse depth, test matte mix; transparency and framing remain fixed. |
| Relief | Edit depth with brush and global controls; undo and reset; compare textured and solid surfaces. Place directional, point and spot lights, reverse light direction, inspect soft and hard occlusion and opt-in backdrop. Orbit never changes the frontal stencil. |
| Adjust and edges | Adjust source and stencil image, including curves; compare classic and brushstroke cuts. Inspect narrow stock and islands on individual sheets. |
| Loading | Progress shows in place on the canvas as a percentage. Nothing blocks the studio; Export waits with a reason until the stencil is ready. |
| Navigation and accessibility | Wide and narrow browser, keyboard, physical Android touch. Check all five tools, the 1 and 2 preview buttons, the menu (Projects, About), remembered zoom, pinch/drag bounds, drag-to-light, tap-to-pick and keyboard focus. Undo, Redo and Projects (open, rename, delete and undo delete). |
| Exports | From the Export sheet, save transparent composite and sheet PNG, ZIP, StencilPack, true-scale PDF and SVG/DXF/HPGL/G-code. Verify dimensions, paint order, transparency and matching cut boundaries with independent readers. |
| Offline and failure | Fresh and cached launch, missing depth model, failed image import, empty subject, denied file access; original-image workflow remains usable. |

Performance and real cutting/painting require separate measured evidence. Do not substitute headless checks for those results.

### Browser loading-modal regression

CI run 45400821464 showed the Subject screen after Continue in the screenshot, while the accessibility snapshot still contained only the dismissed Compose dialog. This matches JetBrains [CMP-10623](https://youtrack.jetbrains.com/issue/CMP-10623). The Wasm loading notice now uses a native HTML top-layer dialog; Android retains the Compose modal. Native `showModal()` makes background content inert, Escape is suppressed, and the state owner remains responsible for rejecting premature dismissal. Superseded (UI audit E7): the loading modal and its tips were removed; progress now shows in place and the browser tests assert that no dialog appears. No coordinate-only workaround or skipped export assertions.
