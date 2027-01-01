# Lessons

Rules written after corrections. Read at the start of every session on this repository.

## 2026-11-22 — Do not stop between phases

- **What happened:** after an approved multi-phase plan, I ended the turn at phase boundaries to
  report, leaving the next phase unstarted until prompted. Az: "Continue until all are finished.
  I should never catch you waiting around for a result."
- **Rule:** once a plan is approved, run it to the end in one go. Report progress in passing, in a
  line, and keep working. A phase boundary is not a stopping point.
- **Rule:** never idle on something slow (a build, a download, CI). Start it, do other work, come
  back to it.
- **Still stop for:** a decision that is genuinely Az's and blocks everything that remains; an
  action that is destructive or hard to reverse; access that was deliberately withheld.
- _(My reading, not Az's words:)_ the up-front plan check-in still stands; it is the mid-plan
  pauses that were the problem.

## 2026-11-22/23 — Print guidance must not change cuts

- **Clarified 2026-11-23:** Cutting tips may occupy either removed openings **or** surviving stencil stock, wherever safely legible. Earlier stock-only placement was overly restrictive; its original purpose was to prevent annotations crossing or interfering with cuts, **not** to ban notes in removable areas. Painting tips about soft-gradient overspray still prefer uncut stock.
- Check the entire note's physical bounding rectangle plus safety clearance against the full
  sheet's cut mask. A cutting note must fit entirely within one region, not cross its boundary. If it cannot fit, use an adjacent detail on a non-cutting reference page.
- Never draw a pointer, leader, frame, or marker across a cut. Detect islands on the complete
  sheet, not separately on each tile, because tile borders are not physical cut lines.
- Keep the tip adjacent to a cropped depiction of its original cut issue on that reference
  page. Never silently limit or discard detected problem annotations.

## 2026-11-22 — PDF review findings

- Debounced stencil changes invalidate any previously exportable separation **synchronously**;
  a previous cancelled job must not clear the current busy flag.
- Print tips are anchored to pixels on the detected connected component. The chosen component
  pixel also uniquely identifies it across tiled pages; a bounding-box center is insufficient.
- Never retain cut masks and integral-image clearance buffers for every sheet at once. Analyze
  one sheet at a time, then retain only encoded PDF data.
- Bound pathological detail counts before searching for available annotation space. Reject an
  impossible export with a clear error instead of hanging or omitting warnings.
- Calculate candidate safe text positions once per page, not once for every tip.

## 2026-11-22 — Depth serves the source image, not the stencil layers

- Depth-assisted background removal happens before tonal separation. Use U²-Net's confident mask
  seeds to orient relative depth on each image; refine *uncertain* edge pixels only, with a no-depth
  fallback to the original mask.
- Lambert/ambient relighting happens to the source image after masking, **before** generation of
  any stencil sheet. Lighting parameter changes must regenerate all sheets and exported geometry.
- Keep depth model weights out of the package. Pin and verify the on-demand download on Android;
  let the PWA cache the requested model. No user should need depth to use basic stencil tools.
- Never claim a model is benchmarked because a build compiled. Measure runtime and visual quality
  on representative devices before checking off performance tasks.

## 2026-11-24 — Real 3D extrusion is the approved lighting architecture

- The depth model shapes the front of a closed relief solid; the subject mask defines its silhouette and inferred walls/back. Render lights and occlusion in a real 3D scene, then pass the rendered image to the existing separator.
- Keep the source-aligned output camera independent of the interactive orbit view. Do not label image-space height-field shading as 3D scene lighting or infer unseen geometry as fact.
- Preserve the no-depth path, source alpha/framing, generation guards and the single completed separation consumed by exports. Mesh geometry resolution is not the stencil/export resolution.
- A tested mesh without an application caller is a foundation, not a completed feature. Do not retire the old renderer until the new path is integrated and verified.

## 2026-11-24 — Paint choices precede image rendering

- Offer image, subject isolation, layer count and optional arbitrary paint selection before the image/3D choice. Never require a completed separation just to choose paints.
- Colour matching is the initial mode. Tonal separation is a brightness-to-paint mapping, not a restriction to black, white or grey; arbitrary chosen RGB is valid.
- Keep a locked palette independent of scene lighting, source texture, material and adjustments. A count edit retains the selected slots that fit, not an automatic reset. All outputs use the same committed separation.

## 2026-11-24 — Subject correction and the two meanings of choosing paint

- Image first, then isolate/correct the subject, then select layer count and the palette policy before choosing image or extrusion.
- Early chosen colours constrain separation. Deferred colours are assignments to already-generated cut sheets; never rerun the separator or reorder geometry for a late assignment.
- Manual foreground restores original alpha; manual background remains excluded from every sheet even when automatic silhouette closing fills holes. An explicitly enabled opaque receiver is a new background, not a failed mask.
- Preserve source, generation guards, cut masks, paint order and export snapshot identity.

## 2026-11-24 — Loading advice belongs to one processing generation

- Advance the tip on every process start or restart, even if the previous overlay is still visible. Never advance on a timer. The same tip remains through that process's completion.
- Superseded 2026-12: there is no blocking modal. Its removal was deliberate (`todo.md` E7): progress shows in place on the canvas, the studio stays usable and Export waits, with its reason shown, until the current generation is done. Do not bring the modal back. A stale completion must still not publish or unlock anything.

## 2026-11-24 — Depth editing shapes geometry, not paint or segmentation

- Keep original inferred depth for automatic masking. Apply artist corrections only after the subject mask is committed; never feed the altered map back into inference or isolation.
- Share the corrected relative depth between flat relighting and extrusion; preserve original image, alpha, palette and fixed frontal camera. A depth map is not a physical distance measurement.
- Reuse image-space brush coordinates, keep editing local until Apply, invalidate separation synchronously and guard generation publication.

## 2026-11-24 — Entire depth/stencil plan approved

- Continue approved implementation and verification without requesting phase approval. Track real remaining work in the repository; distinguish implementation, CI, visual and physical validation.
- Separate assumed source light from the new scene lights. Never claim unique intrinsic albedo from a single image. Preserve source, alpha, fixed camera, palette and export contracts.

## 2026-11-22 — Raster output must stay identical to the stencil preview

- Encode per-sheet PNG pixels through `Separation.render(sheet)` and composite through
  `Separation.render()`. No second separation path, no opaque white backdrop, no invented
  greyscale palette. Transparent gaps stay transparent; sheets retain their ARGB alpha.
- Export only completed separations. Debounced parameter edits invalidate pending exports;
  the Android document chooser must hold the save lock until its result callback.
- Use the existing Android/Skia PNG encoders and ZIP writer rather than duplicating codecs.
  Bound in-memory archive size, and keep individual sheet export available when an archive
  is too large.

## 2026-11-24 — Wasm loading modal accessibility

- History only: the blocking dialog this describes has since been removed (`todo.md` E7).
- CI screenshot and accessibility evidence contradicted each other: Continue dismissed the canvas dialog, but Compose's accessibility tree stayed frozen on that dialog (CMP-10623). Use a native HTML top-layer loading dialog on Wasm and keep the Android Compose dialog. Preserve the guarded one-tip lifecycle; do not bypass modal or export assertions to make browser CI green.

## 2026-12-09 — Light first, in the tools and in the pipeline

- "Light first" means both: the pipeline lights the picture before any separator sees it (its test, `PipelineOrderTest`, only compared source text and was removed by the 2026-12-25 audit), and the Light tab comes before the Colour tab (`StudioToolsTest`), because what colours are possible depends on the light. I first read the artist's "what colours are possible without light?" as an argument for colour first and left the tabs alone; they repeated "light first". When a question is rhetorical, take it as the answer it implies.
- When a request reads as a UI change but the code already satisfies it, say so and pin it with a test instead of rearranging screens.
- A single control for a quality that spans several stages (Detail: relief grid, depth filter, fine-detail boost) must reproduce the previous output exactly at its default, so saved projects and existing tests do not move.
- Empty space is never print area: derive the frame from the pixels that are drawn, after every edit that can change them, and let every size, tile and export read the framed result. Do not add a second code path for "trimmed" exports.
- Prefer an optional checkpoint tail to a format version when a field is absent for most files; it keeps old files byte-identical.
- Before claiming a feature was lost, unshallow the clone (`git fetch --unshallow`): a shallow history hides the earlier implementation.

- A mask that must reach several stages (lighting, separation, bridging) is computed once from authored strokes in source space and cropped with the picture to the frame; pass the same array down rather than re-deriving it per stage.
- Brush coordinates are in the pixels of the bitmap shown: paint protection on the whole source, not on the framed result.

## Depth serves the image
- Depth is not a place to go. It shades the picture's own light (gain against a flat surface's shade, bounded 0.5..1.4) and it tells the separators where the near detail is. A control that stacks depth behind the subject helps no one: "Depth range" widens or narrows near-to-far.
- Test: a flat subject, and depth range 0, leave the picture untouched; no mid-grey is ever blown to white or crushed to black.
## 2026-12-09 — A scrub needs room to scrub

- A scrub field is changed by dragging its number sideways. Right-aligned at the screen edge it had a few dp to travel rightward, so an increase moved the value by almost nothing (and the system back gesture lives there). Any control operated by a drag needs travel on both sides; check where the finger can go, not only that the gesture is wired.
- Never measure depth shade against a flat surface's shade: at a high light it only darkens, at a low light it only brightens, and the clamp turns that into black or white. Measure against the subject's own average and squash the swing smoothly (tanh), so there is no hard threshold for the separator to flip into speckle.
- Never mark a third of the subject as "keep detail" from depth: without smoothing the knit of a sweater becomes speckle. Depth keeps edges only; tones come from the image.

## 2026-12-24 — Kotlin KDoc comments nest

- Kotlin block comments nest. A literal `/*` inside KDoc is parsed as a nested comment even inside backticks; `image/*` left the outer comment unterminated and made the declaration below it disappear. Use prose such as “image MIME type” in KDoc, and inspect the first parser diagnostic before treating unresolved references as missing source files.
- Tests for format-specific identity must select that format explicitly. The default FUX export is not sheet-scoped, so a PNG per-sheet assertion must set `ExportFormat.PNG` first.
- In the mobile browser smoke test, Compose can expose a wrapper and its nested toggle under the same accessible name. Select the inner match for duplicated controls. Compose Web's custom `verticalScroll` may not respond to DOM `scroll_into_view_if_needed()`; hover a visible chip inside the same menu and send a real mouse-wheel gesture before waiting for the lower choice to become visible. Keep the visibility assertion and real pointer click.
- Kotlin trailing-lambda syntax binds to the final function parameter. Keep injected builder lambdas last in APIs that are called as `shareStencilPack { ... }`; place optional labels before them.

## 2026-12-24 — Host-JVM tests must inject platform encoders

- FUX archive tests must inspect ZIP entries, not decode the ZIP byte stream as UTF-8.
- Android host-JVM tests cannot invoke the Android `Bitmap` PNG encoder. Inject deterministic PNG payloads when testing archive/manifest structure; leave the real platform encoder on the production path.
- Browser smoke tests that target Compose semantic overlays over a canvas must use the established forced-pointer helper consistently; a normal Playwright click can be intercepted by the canvas even when the accessibility node is visible.


## 2026-12-24 — Verify the central workflow path, not just the tracker run

- A successful target-side handoff proves only that the tracker job ran. It does not prove the gateway found a registered workflow or started a central build.
- For generalized workflows, `central-source-path` must name the actual central workflow implementation. Stencil Artist's desktop installer profile is keyed to `.github/workflows/multi-platform-app-release.yml`, not a nonexistent central `.github/workflows/desktop-release.yml`.
- Verify the manifest mapping, central run, target commit status, and actual release assets. A successful handoff with no target status and no release asset is a skipped build, not a release.
## 2026-12-24 — Remove the browser-only artist-workflow CI job

- The browser-only `artist-workflow` job was explicitly removed. Do not restore it, rename it, or recreate it as another CI workflow/job. The failing narrow-viewport Playwright test was not an Android emulator test.
- The Android emulator job is gone too (2026-12-27): the user said it should have been deleted, and the earlier note here to keep it was wrong. Do not restore either. Core JVM/Wasm, Android build/lint and desktop jobs stay.
- When removing a CI job, remove the entire job block and its setup, diagnostics, artifacts and reporting together. Do not spend more cycles repairing a job the user has directed us to remove.

## 2026-12-25 — Claims of verification must match the recorded outcome

- **What happened:** an audit found docs saying `main` CI passed (dated 2026-12-02) while its last completed runs had failed, installers "built in CI" that nothing built, desktop installers promised in releases that never carried one, publishing described as working while it was failing, and a CI step named "no paint catalogue" for an APK that ships it.
- **Rule:** every claim of CI, release or verification in docs, step names and report summaries must match the recorded outcome. Check the run, the release assets or the artifact before writing it; link the live badge instead of writing a dated "passed"; say "not run" or "not tested" when that is the case. A green hand-off tracker is not a green run, and a ticked box is not evidence.

## A green suite is not a closed finding (2026-12-25)

A second audit of the fixes merged in #136 found findings still open, new faults the fixes introduced, and tests
that passed with the fix removed. All checks had been green.

- Before calling a finding closed, have it re-checked by someone who did not write the fix.
- For each fix, remove it and watch its test fail. A test that stays green guards nothing.
- Try inputs beyond the one the finding named.

## Relight the picture, not a whitewash of it (2026-12-27)

New images opened with a 65% matte mix: the photograph was faded toward white before it was lit, so black became light
grey and the stencil lost its features. Every test passed, because none asked whether the result still looked like the
picture.

- Lighting works on the picture's own pixels. A default must never discard them.
- For a default that shapes output, test what the person sees (black stays black), not only the maths.

## 2026-12-27 — Run the app, not just the tests

- A green suite hid a cut-out that erased heads: `Saliency.input` divided by 255 where U²-Net's reference divides by the image's maximum. Only running the real app with the real model showed it.
- Check an image complaint by running the desktop app under Xvfb on a real picture, and compare each model's preprocessing against its reference implementation. No emulator is needed.
- Filter sizes counted in pixels must scale with the image: the full-size median and closing sides erased faces on a 700 px picture.
- Lay controls out by what the person is trying to do, not by what the code can show. Keep a control they already
  read at a glance (the sheet colours at the top) and fix its behaviour instead of moving it.
- Before proposing a new model, test what the ones already shipped can do. The depth model had the legs the
  cut-out model missed; it was only allowed to nudge uncertain edge pixels.

- Reproduce a user's screenshots in the current build, at their screen size, before saying what is wrong or fixed.
- The stencil starts with a BLACK full-silhouette base. Never derive the base colour from the picture unless the user asks.
- Never put the untouched or adjusted photo on the canvas in place of the layers; the original is only behind "1".

## Editor layout, 2026-12-27
- A list of choices is a drop-down list, never rows of pills.
- A photo editor here means: nav bar at the bottom; its tools as a row of icons above it, reachable only through
  it; the chosen tool's control alone, ended with an X or an O.
- Do not change colours or anything else that was not asked for.
- Use the newest published library release; check the version the app actually builds against before reading
  a newer copy of its source.

## 2026-12-27: stencil pipeline reverted
- Do not change how stencils are made unless that change was asked for, and show its effect on the artist's own
  picture before shipping it. A day of unproven fixes left the stencil worse, and all of them were undone.
- Smoothing starts at 3 px, on request (2026-12-27): heavier made the stencil differ too much from the first preview. Do not raise it unasked.
- A tool's view, overlay or gesture belongs to that tool being open; closing or leaving it removes it.
- Choosing a paint colour, anywhere (project creation included), changes only that layer's colour; it never feeds the cutting (2026-12-27).
- Judge a lighting change by looking at a real photograph through the real depth model, depth map first. Synthetic-array tests passed while people lit as flat cut-outs.

## 2026-12-30: overspray, printing and size
- Overspray replaces part of a cut: the sprayed layer's openings must be smaller than without it, and the mist makes up
  the difference. Adding a fade beside an unchanged cut is not overspray. Test that the openings shrink.
- Size and placement are generation settings. Changing them must never remake the stencil.
- A layout preview belongs on the main canvas, and shows only what will actually be printed.

## 2027-01-01: "fewer things to do" is not "make it look like a list"
- When told a screen should feel like there is nothing to do, that states a goal: have very few things on it. Remove
  things or ask which; do not restyle the controls into a spec sheet of label and value rows.
