# Unified stencil studio: progressive consolidation

Decision date: 2026-12-16. Status: design direction approved; first implementation slice in progress. Runtime and visual validation remain open. This is the controlling implementation plan for the interaction model and the new separation architecture. Historical plans remain evidence of prior work, not a mandate to retain the old interaction sequence.

## 1. The problem and the non-negotiable outcome

Stencil creation is a simultaneous visual decision process even though physical fabrication and software computation have an order. An artist judges a silhouette by its eventual negative space, light by the resulting paint regions, colours by their neighbours and overlap, and cuts by how they affect the entire painted piece. Asking the artist to complete one of these decisions without seeing the others is not an artistic workflow.

The artist's requirement: "the entire app--every single step, and every single tweakable option in that step--needs to ALWAYS (be able to) show AT LEAST what the combined stencil layers will be."

The artist's architectural direction: "the original image is processed into a large, implausible number of stencil layers. Each option of each step works to bring the number of layers down to the desired number of stencil layers."

**The application is a visual stencil sculptor, not an input wizard. Begin with excessive fidelity and progressively consolidate it into an achievable painting.** The complete combined stencil composition is a global capability and the default working surface. It is never owned by a particular editing tool or workflow stage. All applicable controls act on the same authored project and have visible downstream consequences. No navigation, Apply gate, or mental reconstruction is required merely to see the result of a decision.

"Always" begins as soon as a decodable image exists. Before a first candidate has been calculated, show the source explicitly labelled as source and an honest initialisation state; do not label a photograph as combined stencil output. Offer a fast initial candidate before optional inference; thereafter keep the last valid composite during updates, labelled with its status. Image replacement must never display the previous image as if it belongs to the new project. Empty studio, file picker and unrelated system dialogs are not artistic decisions. In-app editors, including palette pickers, advanced settings and export configuration, must preserve a visible composite or a readily available live comparison without dismissing the editor, losing a draft or committing a decision.

## 2. Existing implementation and decisions

Baseline inspected: [7cd18452](https://github.com/HereLiesAz/stencil-artist/tree/7cd18452b6992c0824b13dad5e8177fe494735a4). Paths below use A = composeApp/src/commonMain/kotlin/com/hereliesaz/stencilartist/app and C = core/src/commonMain/kotlin/com/hereliesaz/stencilartist/core. File and line references identify the baseline, not future implementation.

| Existing evidence | Finding / consequence |
|---|---|
| A/StudioTools.kt:6-19 | Historical stage numbers serve as persisted tool identifiers; retain compatibility, not workflow order. |
| A/ToolTrays.kt:178-204 | shownView chooses view from tool and ToolTray renders only active controls. Decouple; active controls may remain compact. |
| A/App.kt:1012-1032 | openTool resets colour selection and changes view; newImage opens on masking. Replace automatic view switching and start on composite. |
| A/App.kt:633-655, 664-824, 828-878 | Composite, mask, depth, light, orbit and risks occupy mutually exclusive branches; cropped and full-source images use different fitted rectangles; selected sheet drives the composite variable. Separate gesture, base view, overlay, selection and transform. |
| A/App.kt:192, 244-259 | Physical width is copied through a side effect; brush drafts wait for busy to clear and a debounce. Replace with revisioned authored edits and explicit dependency invalidation. |
| A/StencilState.kt:1028-1072, 1129-1205, 1250-1336 | Existing generation cancellation and sequential source preparation; intermediate state published independently and old separation retained during updates. Preserve guarded work, publish coherent snapshots and distinguish stale display from authoritative output. |
| A/ToolTrays.kt:532-553 | Risk inspection, physical width and bridge width confined to Check, often only one sheet. Make accessible across studio. |
| C/Separation.kt:20-78, 107-131 | Actual openings may overlap and differ from visible final colour. Keep this shared export seam; never infer cuts from visible colour ranks. |
| C/IslandPlanner.kt:26-46 | Cross-layer reconstruction and concealed bridges already exist. Reuse them; expose provenance and tradeoffs. |
| C/StencilInspection.kt:4-35, 69-99 | Read-only per-sheet risk raster and estimated posterboard model. Keep diagnostics separate from cuts and distinguish prediction from physical validation. |
| A/ExportSheet.kt:62-91 | Export captures a separation and checks identity; busy and draft/current revision must also guard every export path. |
| A/WorkspaceCodec.kt:8-121 | Versioned authored checkpoint already stores source separately in current format, with backwards compatibility. Extend/migrate rather than invent a second project store. |

Superseded: the old mandatory Image → Subject → Palette → Light → Adjust → Edges → Inspect sequence, the tool-specific preview requirement, and the old processing modal requirement when it would prevent concurrent edits. The original motivation was to explain dependencies, constrain paint choices before rendering, and prevent stale or partially generated exports. Preserve those outcomes through an always-available combined preview, explicit authored constraints and revision guards, not navigation barriers. Light still precedes colour assignment computationally because available colours depend on illumination; presenting Light before Colour in a toolbar is not an editing prerequisite. A user may change any upstream or downstream choice at any time.

Retain the existing genuine closed-relief lighting architecture (fixed frontal output independent of orbit), original-image/no-depth fallback, source alpha, source-space edits, locked palette independence, two meanings of paint choice, framed export dimensions, print annotation safety, accessibility and Convey conventions. Do not replace these merely to implement consolidation. See [lighting decisions](DEPTH_RELIGHT_DISCUSSION.md), [lessons](../tasks/lessons.md), [physical validation](PHYSICAL_VALIDATION.md), [performance protocol](PERFORMANCE.md), [stencilpack contract](STENCILPACK_V1.md), and [stroke/island work](STROKE_ISLANDS.md).

## 3. Proposed data and processing architecture

The type names and exact optimization technique below are design candidates; inspect existing code and search by behaviour before introducing any new symbol. Use common Kotlin with platform inference/file adapters. No new external dependency is assumed.

### 3.1 Distinguish information, paint and fabrication

- Source: immutable working RGBA plus original source identity, dimensions and existing inference inputs. Never replace it with a quantized preview.
- Fine separation: a high-fidelity virtual stencil stack (excessively many candidate paint bands/colours) represented by a source-space label plane, compact colour/feature statistics and spatially connected atomic regions or runs. A virtual layer represents paint candidates, not a manufactured sheet. A region is a spatial unit; disconnected regions may ultimately share one paint/sheet. Do not allocate a full bitmap per virtual layer or region. Keep excluded pixels representable for restore; transparent source remains transparent.
- Evaluated features: source/adjusted colour, luminance, depth and confidence where available, local contrast/edge evidence, spatial relationships, protected-detail and exclusion flags, source versus current appearance, authored intent. These are separable from atom identity. Missing depth is absence, never synthetic certainty.
- Consolidation intent: target sheet count; mode, palette policy and locked colours; importance/protection; per-region preferences, joins/splits and exclusions; appearance/shape controls; physical size and material assumptions; paint order and manual cut constraints. Store edits as reversible constraints in the shared project, not destructive copies of intermediate outputs.
- Candidate partition: region-to-paint assignment, merge hierarchy/provenance, current requested and achieved counts, explicit conflicts and estimated appearance error. Keep enough residual source information to refine a region again. This is not a stack of actual stock masks.
- Fabrication plan: ordered physical sheets, actual openings, repair provenance, unresolved issues, gradient/lift guidance and material assumptions. It materializes from the candidate partition using the existing Separation seam.
- Evaluated revision: immutable bundle of source identity, authored revision, fidelity status, coordinate/frame metadata, prepared appearance, partition, Separation, paint mapping, diagnostics and relevant settings. Derived caches are disposable; authored state is the authority.

Proposed dependency flow:

    source -> fine virtual separation / immutable pixel evidence
                -> mask/crop + adjusted source + optional depth/lighting
                -> feature refresh / local refinement
                -> constrained consolidation <--- count, palette, protection, shape, local intent
                -> physical cut planning <--- paint order, size, material, manual cut constraints
                -> actual ordered Separation -> combined artwork / individual sheets / exports
                -> diagnostics and alternative proposals -> artist intent (new revision)

Physical feedback is a bounded evaluation/proposal loop, not unbounded mutual invalidation. Each iteration evaluates complete candidate cuts and the actual painted result. The artist may accept alternatives; no hidden destructive rewrite.

### 3.2 Initialise at deliberately excessive fidelity

On import, build deterministic fine colour and value evidence from the entire working source before destructive reduction or mask exclusion. Start with a much larger virtual paint vocabulary than the physical target where the source warrants it. For a prototype, test fine OKLab/luminance bins plus connected runs against a spatial oversegmentation variant; prefer the simplest meeting quality and budget. Reuse existing colour transforms, source preparation and raster operations. Measure reconstruction error of the virtual composite against the source; preserve source samples/residuals for exact local refinement when virtual bins approximate an edge or colour. Flat images and small numbers of actual colours must not gain fabricated detail merely to meet an arbitrary initial count.

Construct the virtual stack lazily from labels and paint values; implement access to its composite and regions without producing thousands of masks. Initial budget is measured, not a hard-coded promise of a particular layer count. Use an explicitly bounded graph/run representation; for pathological checkerboards or noise, compact pixels/runs with a recoverable source-backed fallback. Never silently discard fine source evidence. Import fast provisional target-count output using the same fine representation and consolidation semantics, then refine in the background. Optional U²-Net/depth/relief must not block basic use.

### 3.3 Consolidate through shared constraints

For each revision:
1. Evaluate source-space eligibility, crop, adjustments and current illumination; reuse cached inference and unchanged evidence. Relighting or local edits can split/refine atoms where old bins hide newly relevant distinctions. Atoms have stable source lineage, not immutable colour.
2. Compute current feature statistics and boundary/adjacency information. Keep physical adjacency distinct from global paint similarity; nonadjacent regions can share paint without inventing a connecting shape.
3. Seed candidate assignments from the fine stack and active constraints. In tone mode group by ordered value evidence; in colour mode use perceptual colour distances (existing OKLab where appropriate). Offer free colours, constrained custom palette and catalogue matching; never invent an unavailable locked paint.
4. Evaluate feasible merges/assignments. Prototype deterministic weighted costs for perceptual appearance error, edge/contrast loss, protected-feature loss, depth-edge discontinuities, spatial fragmentation and cutability. Use hard constraints for exclusions, explicit locks and required paint identities; do not hide those as soft penalties. Normalize documented terms; retain component costs for inspection. Tune against real artwork, not invented weights presented as findings.
5. Prefer merges within low-importance or similar regions while preserving distinctive silhouettes, edges, contrast and intentional marks. Use global paint grouping as needed to meet sheet count. Geometry simplification, noise removal and gap closing must remain reversible authored effects. Fine region count and physical sheet count are different quantities.
6. Stop at the requested feasible sheet count. Report actual versus requested; never silently change the user's target, invent redundant sheets or override locks. If fixed constraints are incompatible, identify the conflict, show the best valid/provisional candidate with status and offer explicit alternatives. Do not export an infeasible candidate as a completed plan.
7. Materialize actual masks, respecting paint order, exclusions and local cut intent. Evaluate island repair, gradient guidance, physical risk and composite error. Retain unresolved warnings and evidence; compare alternatives without mutating the accepted project. Use bounded candidate search and reject any proposal that violates hard intent.
8. Publish one coherent generation. Recompute or refine from original evidence on changed constraints; decreasing count is a consolidation, increasing it is recovery of distinctions, not interpolation of a flattened stencil.

A merge tree/priority queue with stable tie-breaking is one candidate, not a requirement that every future setting share one static dendrogram. Changing light, palette or shape can change merge priorities and topology; invalidate affected work. Never chain edits onto lossy results. Identical authored state must produce identical output for a fixed algorithm/model version, independent of the order in which independent settings were changed. Where constraints are intentionally order-dependent (e.g. brush strokes), store their order explicitly.

Hard conflict priority: explicit source exclusions and crop; explicit artist locks/protected geometry and accepted manual edits; actual required paint constraints; requested count; then optimizable appearance/physical tradeoffs. Conflicting hard constraints produce a conflict, not a silent priority override. Explicit backdrop opt-in remains a separate background, clipped by crop. The application may propose a change to any constraint; only the artist authorizes violating an explicit lock. The exact objective weights, graph budgets and physical tolerances remain experimental design choices.

### 3.4 Controls influence consolidation, not an artificial monotonic counter

"Each option works to bring the number down" means every appearance-affecting control changes the evidence, constraints or tradeoffs used to reach the desired physical stack. It does not mean that moving a light or a slider must always decrease the count. At a fixed target, a light movement may redistribute the same number of sheets; raising detail may split one region while consolidating another; changing a paint may change boundaries; changing material may alter actual masks even when visible colours remain the same. View-only controls and export layout controls do not pretend to change separation. Their combined preview remains available.

## 4. Unified interaction and visual specification

### 4.1 Workspace

Default canvas = full combined final stencil rendered from the actual ordered masks. Keep a persistent view selector, overlay selector, layer strip, target/actual count, update status, undo/redo, and reachable tools. Wide layouts use side panels; narrow layouts use collapsible/scrollable trays with usable canvas area. Preserve existing menu/Export Hero and Convey grammar unless the layout is separately approved. The earlier mockup is conceptual, not a mandate to relocate Export or introduce new visual branding.

Independent base views: original, prepared/relit, combined artwork, selected actual cut sheet, cumulative paint progression, optional virtual-fidelity reference, and 3D orbit. Compare any compatible frontal views side by side or via wipe; shared source-space focal point, scale and aligned origin. In diagnostic/3D/individual views, offer persistent combined inset or one-action comparison/toggle that leaves all current controls/drafts intact. Prefer side-by-side/inset where direct visual judgement requires both. Never auto-switch merely by opening a tool or changing an option. No modal settings sheet hides the only access to the combined view. If a tool is not meaningful in orbit, keep the tool available and route its spatial interaction to the frontal pane, with an explicit explanation; do not silently reinterpret orbit coordinates.

Independent overlays: subject/removed area, crop, depth contours/false colour, light direction and beam, protected detail, selected-region boundaries, actual cut boundaries, islands, narrow stock/openings, bridges (concealed/exposed/weak), gradient zones, and candidate-versus-reference difference. Opacity and visibility are independent; legends and accessible labels explain each. No overlay enters artwork, separator inputs or exported cut data. Where only a selected sheet's risk data is loaded, identify that sheet and distinguish not-yet-assessed from safe.

Tools select gestures: mask erase/restore/area, crop, depth brush, protect, light placement, paint sampling, region select, cut open/close, bridge edit, or pan. Do not derive gesture from displayed bitmap. Use source-space coordinates with explicit frame offsets; convert to selected sheet coordinates only at the data boundary. Drawing outside the current framed crop must still support restoring previously removed source pixels via a source-space overlay/inset. Maintain separate orbit camera, frontal focus and comparison layout. Define conflict handling for one-finger edit, two-finger pan/zoom, mouse/stylus, keyboard and accessible alternatives. Existing brush cancellation on multi-touch must remain intentional, not accidentally commit a partial stroke.

### 4.2 Layer and region interaction

Persistent stack rows/swatches show actual paint, order, selection, visibility/isolation, lock state and risk summary. Keep three independent concepts: selected region/sheet, view-only visibility, and actual authored inclusion/locking. Toggling visibility cannot change export. Selecting a layer never forces isolation. Show selected layer's actual opening over complete art; optionally show only its contribution or cumulative painting through it. Use actual masks, never final colour index, to simulate progression.

Target count control moves between virtual fidelity and practical sheets with requested/achieved counts displayed; optional local importance controls protect distinctions while other areas consolidate. Free palette, tonal mapping and available cans remain editable regardless of selected view. Preserve colour slot locks across count changes where feasible. Explicit early palette assignment influences consolidation; explicit late replacement preserves current masks and order, with re-evaluation of appearance/risks and no quiet reassignment to changed geometry. Preserve or visibly invalidate a late assignment by exact mask identity and lineage; never attach by stale numeric index. Reorder previews must show actual overlap, changed concealment and repairs before committing. Distinguish rearranging paint policy (replan) from rearranging fixed masks (recompose, validate, then offer repairs).

Region context inspector: tap a point/area to see source/current colour, local depth/confidence, illumination, all covering sheets in paint order, visible paint, related cut risks, protection/lock state, and consolidation provenance. Offer merge, keep distinct, split/refine, reassign paint, protect, remove/restore, and relevant physical remedies. Preview alternatives against the full piece before applying. Stale selections resolve by source lineage or visibly become unselected; never silently retarget.

Direct cut editing: draw retained stock (bridge) or paint openings into a selected actual sheet, optionally propose corresponding changes in later sheets. Preview full composite plus sheet; mark exposed repair, recompute risk, honour crop/subject exclusions. Record source-space constraints with stable layer provenance and explicit conflict on regeneration, rather than a destructive mutation of an obsolete bitmap. Offer undo/redo and reject unsafe or infeasible automatic changes; unresolved manual choices must be visible. Do not claim material safety based only on a heatmap.

### 4.3 Physical and export controls

Project-wide physical dimensions, material assumptions, minimum stock/bridge and opening widths, and paint order affect cut evaluation from the beginning. Keep a single authoritative scale derived from final drawn frame, preserve aspect and actual-size print. Material and size changes invalidate the affected plan immediately; UI-only inspection thresholds must be explicitly distinguished if intentionally not planning inputs. Existing model parameters are estimates until physically measured. Present localized alternatives: reinforce/relocate bridge, reconstruct through later paint, simplify detail, redistribute colour, alter contour, or increase physical size. Show both geometry and visual cost. Show cut/registration warnings in export, never suppress them.

Print paper, orientation, mounting board, tiling, margins/overlap and cutter bed/toolpath controls may affect fabrication layout rather than art. Keep full artwork available alongside true-scale sheet/layout preview. If vector simplification or toolpath changes geometry, show the actual derived path and any divergence; do not claim vector paths are byte-identical to raster. Physical overspray/paint appearance are estimates, not guarantees. Preserve annotations and gradient guidance as reference, not cut instructions crossing actual cut boundaries.

## 5. Rendering, scheduling and storage

- One authored state owner and one revisioned scheduler. Classify an interaction as authored change, view-only, export layout or external catalogue/model availability event. Capture every relevant input at revision start, including width, material, palette, paint order, masks and draft identity. No late reads from live mutable controls in a job. All state changes that affect an output synchronously invalidate its export eligibility, including uncommitted drafts.
- Cache stages by explicit immutable dependency keys: source/decode and inference; isolation; authored corrections; depth and source adjustment; geometry; light and prepared appearance; fine evidence/refinement; partition; actual masks and repair; diagnostics; preview; export layout. Reuse stage results only with identical inputs, including frame metadata and algorithm versions. Inference never receives corrected depth as input. Orbit, zoom, overlays and selection must not run separation.
- Interactive changes supersede previous work without blocking unrelated controls. Use latest-wins cancellation, cooperative cancellation inside heavy loops and bounded worker/queue capacity; drop obsolete completions by source and revision. A draft gesture updates an inexpensive candidate using the same constraint semantics (possibly coarser computation), marked provisional. On release/debounce, calculate authoritative resolution. Keep last valid composition clearly labelled stale when a new candidate cannot yet be drawn; never flash to an unrelated prepared image. First import may use a provisional candidate without depth. An error preserves the last valid picture for reference, identifies the failed change, and permits retry or undo; no stale export.
- Atomic publication: a rendered candidate, frame, actual masks, palette, risk and provenance must belong to one revision. Expensive diagnostics may arrive lazily, keyed to that exact revision/physical configuration; show pending rather than mixing old heatmaps with new geometry. Distinguish current exact, current provisional, stale previous, failed, and no result. Export from a frozen current exact snapshot only, including layout/scale identity; if changes occur while building/choosing a file, reject or explicitly restart rather than handing out stale output.
- Use bounded memory; keep source/pixel labels and compact statistics, sparse adjacency/runs, lazy mask generation and per-sheet diagnostics. Avoid O(pixels × virtual layers), dense all-pairs region graphs, and per-region full masks. Avoid copying huge arrays on every drag. Measure peak memory and latency on JVM/Android/Wasm; use existing profiling hooks, disclose preview fidelity and fallback. Do not lower authoritative working/export resolution to hide a performance regression.
- Persist authored constraints, palette and stable selection, source identity, versioned consolidation algorithm and relevant view/overlay preferences using existing WorkspaceCodec/WorkspaceStore/ProjectLibrary. Derived caches and jobs are not checkpoint authority. Preserve prior checkpoint byte compatibility where feasible; add versioned fields or optional tails with explicit decoding and migration fixtures. An old project initially retains its existing exact output semantics via legacy compatibility or explicitly reviewed conversion; never silently reinterpret a saved work. New projects use progressive consolidation once gates pass. Provide a non-destructive upgrade preview and saved original checkpoint. Undo/redo spans all authored changes, including physical properties and direct cuts; view toggles are not artwork undo steps. Coalesce gestures into one undo transaction and restore all coupled authored values. Autosave drafts consistently even during calculation.

## 6. Granular implementation backlog

Items remain open until their full acceptance evidence is recorded. Checked items below are implementation-complete by source inspection; this does not certify integrated CI or release readiness.

**Checklist reconciliation (2026-12-16):** P1.1 — `App.kt:1294–1297` and tool tab caller at `App.kt:671`; `StudioToolsTest.switchingToolsPreservesTheExplicitViewAndPaletteSelection` covers view, palette selection and zoom, and legacy stage tests cover identifiers. P1.3 — image picker calls `newImage` at `App.kt:287`, default combined view at `App.kt:1306–1317`, global selector at `App.kt:608–632`; `StudioToolsTest.aNewImageStartsOnTheCombinedView`. P1.7 — `Tutorial.kt:23–36` explains arbitrary tool order, combined comparison and cutting; `App.kt` calls `tutorialScreenFor` and visits the current tutorial screen. P7.2 — `Separation.kt:87–130` implements isolated and cumulative actual-mask rendering; `App.kt` calls `renderThrough` and `render` in the sheet bitmap path; `SeparationTest` asserts literal pixel arrays for independent and nested masks. All other items remain unchecked where acceptance is broader than the inspected implementation, including P0.5 (migration boundary exists but the full documentation/caller audit is not established). Test execution and cold GLEE were not available during this documentation reconciliation.

 The first slice changes tool/view independence, the combined reference, frontal source alignment, gesture routing and the export preview. A second slice implements an appearance-only hierarchy over occupied fine colour/value cells, enabled for newly opened projects and persisted separately from legacy projects. It rebuilds from the prepared source, not a permanently cached original region graph; explicit paints retain exact legacy assignment. A third slice creates a non-exportable provisional composite before model acquisition for new free-paint projects, commits brush drafts without waiting for an older generation, prevents export during pending drafts and replans when physical width changes. A fourth slice adds a global view selector, shared sheet strip for sheet-specific views, actual cumulative paint previews, full-composite comparison with any frontal diagnostic, and separate frontal/orbit pan and zoom. Existing browser export fixtures are updated to verify the established drawn-frame contract rather than the source extent. A fifth slice keys risk raster and legend to exact committed cuts, physical dimensions and inspection threshold, and captures export evaluator/layout identity through asynchronous generation and live platform save dialogs. Android recreation/process-death continues the explicitly requested frozen export, preserving the existing system chooser recovery contract. Invalid active print numeric drafts now block export and participate in layout identity; hidden fields do not block unrelated layouts. A sixth slice replaces the popup view menu with inline chips, puts `Subject` brush tools above `Crop` for narrow viewports, adds 4-connected spatial region counting, boundary contrast and protected-pixel weighting with `ConsolidationProvenance`, adds dependency-keyed stage caching (`preparedCache`, `separationCache`) and catalogue provisional previews (`PICK_FOR_ME` / `MY_CANS`) in `StencilState`, previews uncommitted hex/RGB and can-carousel paint drafts live on the combined canvas, adds view-only layer visibility (`Separation.renderVisible`) without changing exports, and wires source-space point inspection (`inspectPoint` / `RegionInspectorSection`) in `Check`. A seventh slice separates the committed full reference from hidden-sheet and draft-colour previews, blocks export during a palette draft, and introduces independent cut-boundary and protected-area overlays with shared source coordinates and adjustable opacity. An eighth slice reuses the existing deterministic source flood selection to persist local exact-paint assignments in v6 checkpoints and replay them before cut planning. Matching existing paints permits local joins and separation from a previous paint group. Undo/redo uses authored snapshots; missing or ambiguous paint identities and detected repair conflicts block the evaluated output, including repair that erases constrained pixels. The inspector retains a clear action even when a conflict prevents generating cuts. This is not yet a persistent atomic-region graph, automatic new-paint allocation or general split/merge constraint solver. A ninth slice adds manual opening/retained-stock brush strokes on actual masks, exact unique paint identity, source-coordinate replay and exclusion guards, v7 persistence and history, and a removed-subject overlay. Manual strokes run after automatic repair and are checked against local paint constraints; final-sheet inspection is required and automatic repair statistics do not certify manual cuts. This first manual-cut path is limited to 16 sheets, does not support late-recoloured sheet identities, and does not yet offer general geometry lineage, precommit alternatives or all overlay modes. A tenth slice adds v8 exact local opening/stock identity guards for manual strokes, targeted last-cut removal during conflicts, transparent cut-risk overlays independent of base view, full-reference access while overlays are visible, and suppression of obsolete pre-manual repair counts. Legacy v7 strokes decode without identity evidence; broad upstream geometry lineage and independent overlay opacity remain incomplete. An eleventh slice gives each diagnostic overlay independent opacity, clips diagnostics to the result side of comparison wipes, labels unavailable risk assessments, adds source-region protection/unprotection and individual local assignment removal, and rejects manual strokes whose footprint changes after reframing. Physical fabrication trials remain open. Dependencies indicate engineering order, not an order the artist must follow. Each slice must have production callers, independent expected results, documentation, and integrated regression tests. Do not check a box for a detached core prototype alone. Start with baseline capture; avoid an all-at-once rewrite. Keep the existing viable pipeline until the replacement has proven parity.

### P0 — Baseline, contracts, inventory

- [ ] P0.1 Pin current main, review outstanding roadmap and lessons; inventory every reachable control including advanced, nested paint/can dialogs, export, onboarding and accessibility alternatives; record file:line, state mutation, downstream dependency and test ID.
- [ ] P0.2 Capture representative existing project/checkpoint fixtures and current outputs for no-depth, tonal/colour, locked palettes, independent masks, 3D and all export formats; retain historical expected bytes independently.
- [ ] P0.3 Record actual Android/desktop/PWA screen captures and timing/memory baselines per existing protocols; distinguish measured baselines from targets.
- [ ] P0.4 Write release-blocking invariant tests that initially expose tool-forced view changes, stale drafts and mismatched frames. Keep failures explicitly tracked until fixed.
- [ ] P0.5 Establish a feature migration boundary in existing project state; no new public workflow or external service. Audit documentation assertions against actual callers.

### P1 — Independent view, selection and gestures (depends P0)

- [x] P1.1 Refactor StudioUi/StudioTool/shownView/openTool so tool selection does not change base view, overlay, selected sheet or zoom. Preserve saved stage identifiers.
- [ ] P1.2 Split selected sheet, palette editor selection, view-only visibility and actual sheet inclusion; composite always means all physical sheets.
- [x] P1.3 Default new image to combined art; keep original, prepared, sheet and diagnostics selectable globally.
- [ ] P1.4 Extract gesture resolution from CanvasHost display branches into shared routing; reuse existing CanvasGesture and editors; make brush/light/pick/crop/protect available against composition.
- [ ] P1.5 Place view controls and live composite comparison outside ToolTray; support nested settings, can chooser, advanced editors, print/cutter configuration without losing the draft.
- [ ] P1.6 Keep touch targets, scrub travel, keyboard navigation, semantic labels, and Convey Hero audits; verify wide/narrow layouts and orientation changes.
- [x] P1.7 Update tutorial to explain independent tools/views and no required edit order, retain useful cutting guidance.

### P2 — Spatial alignment (depends P1)

- [ ] P2.1 Extend CanvasGeometry with explicit source↔frame↔view transforms, offsets, clipping and focal point. Use one transform for frontal base, overlays, hit tests and comparison.
- [ ] P2.2 Preserve source-coordinate strokes through crop, restore, frame shrink/expand, zoom, rotations of device and different panel sizes.
- [ ] P2.3 Implement comparison (any supported pair, side-by-side/wipe) with aligned source point and independent overlay configuration.
- [ ] P2.4 Add source extent display when restoring outside frame; crop rectangle and brush overlays must align before and after regeneration.
- [ ] P2.5 Isolate orbit camera from output camera and frontal edit mapping; add tests for odd aspect, nonzero frame offsets, transparent borders and multi-touch cancellation.

### P3 — Revisioned evaluator (depends P1/P2)

- [ ] P3.1 Define immutable authored and derived revision contracts in existing state model; include physical constraints and pending drafts.
- [ ] P3.2 Replace scattered draft/busy coordination with revisioned latest-wins scheduler, debounce/coalescing, cancellation and guarded status.
- [ ] P3.3 Split remake into dependency-keyed existing computation stages without changing baseline output; cache immutable stage outputs; instrument cache hits, latency and memory.
- [ ] P3.4 Publish prepared appearance, frame, masks, paint mapping and provenance coherently; lazy diagnostics keyed to revision.
- [ ] P3.5 Keep last valid composition labelled, current provisional preview and exact commit; handle failures, empty images, image swap, inference unavailable and out-of-memory.
- [ ] P3.6 Harden ExportController, share, PDF/cutter/raster and file chooser lifecycles against stale draft, revision, scale or layout. Tests with controlled blocked workers, not sleeps.
- [ ] P3.7 Verify no-depth, source-alpha, fixed camera, locked palette and existing export compatibility.

### P4 — Fine virtual separation (depends P3)

- [ ] P4.1 Prototype compact deterministic fine colour/value quantization with recoverable source pixels, alpha and stable lineage; compare alternative spatial segmentation on representative art.
- [ ] P4.2 Create connected-region/runs and sparse adjacency; derive feature stats and boundary weights; profile adversarial noise/flat/transparent inputs.
- [ ] P4.3 Represent virtual paint layers without full masks; render virtual composite and quantify source reconstruction independently.
- [ ] P4.4 Refresh features and refine local atoms on mask/lighting/adjustment changes; keep excluded source evidence for restoration. Preserve raw depth and independent optional relight.
- [ ] P4.5 Add bounded cache and deterministic IDs/tie-breaking; verify same source/options produce reproducible virtual results on supported targets.
- [ ] P4.6 Wire into real import and current project revision behind migration boundary; provide actual provisional target-count result without waiting on inference.

### P5 — Progressive consolidation (depends P4)

- [ ] P5.1 Define constraints, target/actual count, feasible/infeasible outcome and explanatory merge provenance.
- [ ] P5.2 Prototype cost terms and deterministic candidate queue/assignment; validate synthetic regions with hand-computed expected relationships.
- [ ] P5.3 Support tonal ordering, free colours, custom locked slots, catalogue-only selection, available cans and explicit late paint assignment. Reuse existing colour and paint logic where possible.
- [ ] P5.4 Implement adjustable count and detail, source/prepared feature refresh, local protection and shape constraints; test reduction and recovery against source.
- [ ] P5.5 Handle disconnected regions sharing paint, hard conflicts, duplicates, too few distinct colours and empty subject. No fabricated sheets or silent lock breaking.
- [ ] P5.6 Materialize actual masks via Separation; compare actual full composition against target appearance and legacy baseline, with explicit tradeoffs.
- [ ] P5.7 Wire every existing appearance control to shared consolidation intent/evaluation; retain fallback/compatibility until parity. Add property tests for independent edit-order equivalence, reset, undo and count roundtrip.

### P6 — Physical planning and overlays (depends P2/P5)

- [ ] P6.1 Unify authored physical dimensions, material/bridge/opening policy and export scale; replace width side-effect-only propagation with explicit invalidation.
- [ ] P6.2 Reuse IslandPlanner, StencilInspection and soft-gradient guidance. Record before/after mask differences, repair provenance and actual visual changes; bounded search and explicit skipped/unresolved results.
- [ ] P6.3 Generate per-sheet cut contours, mask/protect/crop/depth/light overlays and transparent risk overlays in aligned coordinates.
- [ ] P6.4 Add bridge/gradient/difference overlays, accessible legends, opacity and visibility; diagnostics must not modify art or masks.
- [ ] P6.5 Prioritize selected sheet/visible region; compute aggregate risk summaries lazily with not-assessed state. Keep memory bounded for high actual counts.
- [ ] P6.6 Re-evaluate on material/size/paint order changes; show contextual repair alternatives, full composite and actual cuts before acceptance. Preserve print annotation clearance.
- [ ] P6.7 Independently verify actual geometry/scale and that repair/diagnostic data never leaks into PNG, StencilPack, PDF cut lines, SVG, DXF, HPGL or G-code.

### P7 — Stack, region and direct-cut editing (depends P5/P6)

- [ ] P7.1 Persistent layer stack with colour/order/lock/visibility/selection and risk. Preserve palette picker access on all platforms.
- [x] P7.2 Implement cumulative paint and isolated actual sheet views using actual openings; full composite remains available. Test concealed underpaint and non-nested masks.
- [ ] P7.3 Implement source-space region inspector with all covering sheets, provenance, appearance, risk and selectable constraints.
- [ ] P7.4 Add non-destructive local merge/split/keep/reassign/protect actions and preview-before-commit for conflicting changes.
- [ ] P7.5 Implement reorder preview for fixed masks and replan policy, including bridge visibility changes.
- [ ] P7.6 Add direct opening/retained-stock/bridge edits, stable provenance, validation and explicit conflict resolution on upstream changes.
- [ ] P7.7 Ensure undo/redo, keyboard/touch/stylus and per-control live full composition across all actions. Verify manual cuts never migrate silently to a different layer.

### P8 — Persistence, migration and rollout (depends P3/P5/P7; implement incrementally earlier)

- [ ] P8.1 Extend existing checkpoint and history for all authored constraints; ensure transient view state and derived jobs do not pollute artwork history.
- [ ] P8.2 Add versioned decoding fixtures for every supported legacy version and optional-tail combination; retain original blob on failed migration.
- [ ] P8.3 Add deterministic upgrade preview and recoverable legacy project copy/compatibility path; no silent visual changes on opening old work.
- [ ] P8.4 Verify project gallery, save/restore, reopen, crash recovery, source identity, stale draft and catalogue/model unavailable cases on all targets.
- [ ] P8.5 Retire old tool-forced view and duplicated processing paths only after caller audit and parity; update docs/KDocs and keep migration tests.

### P9 — Verification and release (depends all)

- [ ] P9.1 Complete every-control matrix; automated tests cover all reachable controls and fail for newly added unclassified controls. Exercise each on a fixture where its effect is expected, or explicitly assert view-only/no-op.
- [ ] P9.2 Run common JVM/Wasm tests, app host/desktop tests, Android builds/lint, browser and Android artist-workflow tests; inspect actual centralized results, not hand-off trackers.
- [ ] P9.3 Verify real screenshots/recordings on narrow Android, wide desktop and PWA, including editing while computation is underway, nested palette dialogs and export settings. Inspect the images, not merely accessibility success.
- [ ] P9.4 Compare actual photos and artist-provided/licensed artwork across modes, sizes and palette choices; quantify latency/memory with existing protocol. Establish measurable targets from baseline and agree any quality/performance tradeoff; no fabricated measurements.
- [ ] P9.5 Physically cut, register and paint representative tonal and colour work, at multiple scales and materials, using actual exported geometry. Record weak bridges, loss of detail, misregistration and visible repairs per existing physical protocol. Digital checks cannot close this.
- [ ] P9.6 Cold adversarial GLEE review of the implementation and independent verification of each finding; correct proven issues. If unavailable, record as unavailable, not passed.
- [ ] P9.7 Release only after invariant matrix, migration, export parity and actual visual/physical gates; record remaining limitations with evidence. Use centralized workflows, no duplicate action implementations.

## 7. Control-by-control verification matrix (initial inventory)

For each group below, enumerate individual controls at P0, including conditional and advanced branches, accessibility alternatives and picker subdialogs. Every row requires a production caller, observable test, current combined composition access while editing, and expected revision effect. No group-level test substitutes for testing each option. The following is a concrete starting inventory from baseline App, ToolTrays, Editors, PaintPanel, PrintAndSheets and ExportSheet, not a claim that every dynamic picker was exhaustively exercised.

| Group | Controls to enumerate and exercise | Expected dependency / visual proof |
|---|---|---|
| Import and project | Open/replace, saved versions, restore, rename/delete/undo delete | New source has own candidate; metadata actions do not mutate art; restore recovers exact intended composition. |
| Subject | Cutout toggle, depth assistance, erase/restore brush and area, brush size, reset, removed overlay, crop drag/reset | Mask/crop regenerate current assignment and actual cuts; brush size/overlay alone change gesture/view; erased pixels do not return via closing. |
| Palette | Looks, by tone/colour, count, first coat, colour order, arbitrary RGB/hex/channel editors, custom/automatic palette, add/remove/move sheet, image colour sample, late replacement | Show global reassignment; locked paint retained; late replacement keeps mask; no view switch on selection. |
| Paint catalogue | Match cans, only owned, pick count, brand/line filters, selected cans, barcode, unknown-code mapping, user colour correction/clear, keep/drop unused, search/browse/detail/retry | Changes that affect chosen paints recompute; pure browsing does not; preview remains available inside picker; catalogue failure explicit. |
| Lighting mode | Original/depth/3D, direct light placement, intensity, depth range, detail, beam size, azimuth/elevation, ambient, matte mix, depth reversal | Prepared appearance and target assignment change together, optional depth fallback, combined accessible throughout. |
| Protection | Protect/unprotect, brush radius, stroke, reset | Same protection mask reaches all relevant stages and bridge planning; visual overlay alone does not regenerate. |
| Source & prepared adjustment stacks (each separately) | Reset, auto levels, exposure, brightness, contrast, gamma, black/white points, shadows/highlights, greyscale, invert, saturation, warmth/tint, despeckle, edge smoothing, blur, sharpen, local contrast, posterisation/bands, every value-curve knot/drag/output/reset | Re-evaluate correct stage and propagate to actual masks and combined art; preserve alpha and unrelated authored settings. |
| Original light compensation | Amount, assumed azimuth/elevation/ambient, strength, reverse | Source compensation before new lighting; uses raw inferred depth, not artist-corrected field. |
| Depth | Load/retry, all raise/lower/set/smooth/flatten modes, radius, strength, hardness, target, strokes, smoothing passes/threshold, flatten amount/height, near/far clamp, gamma, reset | Depth geometry only, feeds relighting and edge evidence; see final stencil while editing; view-only false-colour/shaded diagnostics do not alter art. |
| 3D material and scene | Source texture/solid RGB, receiver toggle/colour/gap, ambient, depth strength/range/reversal, cast shadows, detail, orbit yaw/pitch, studio preset, add/remove/select light, directional/point/spot type, azimuth/elevation/distance/intensity, cone/aim XYZ, RGB, per-light shadow/softness, placement handles | Fixed frontal result updates with scene edits; orbit and selected light alone do not change cut geometry. |
| Shape | Solid/brush style, engine choice, model import/fallback, brush width, smoothing, closing, tonal bias, local protect/split/merge | Consolidation/cut topology updates without losing recoverable source detail; fallback explicit; model unavailable does not prevent basic stencil. |
| Layer/region/cut (new) | Select, isolate, visibility, progression, lock, reorder, inspect, join/split, assign, draw opening/stock, bridge alternatives, accept/cancel | View-only actions never mutate export; authored actions preview real mask and all-layer effect; conflicts visible. |
| Physical/risk | Print size, bridge/opening minimum, material assumptions, actual sheet risk selection, repair choice, gradient guidance | Replan on authored physical changes; no stale scale or risk; distinguish estimate/inspection from geometry mutation. |
| Views and navigation | Every base, overlay/opacity, comparison, zoom/reset, pan, tool/advanced disclosure, menu, help, history | No authored invalidation except undo/redo; every relevant editor retains global composite access. |
| Print and export | Format, all/one sheet, paper/custom dimensions/orientation, mount mode/board dimensions/borders, tile/overlap/registration, fitting warnings, cutter format/bed/roll/edge/overlap/cut lines, G-code laser/tool feeds/travel/power/passes/Z, save/share/cancel | Composite available during editing; actual layout/path preview where applicable; reject invalid numeric draft, stale revision or mismatched scale; no diagnostic leakage. |

Fixture rules: use asymmetric framed images, nested and independent masks, isolated and weak stock, arbitrary locked paints, near-identical colours, transparent holes and protected details. For each test inspect the actual composite pixels/masks, not merely that a slider emitted a callback. A setting with no effect on the chosen fixture requires a different fixture or a documented intentionally neutral case. Exercise both forward and reverse changes, rapid edits, errors and reset. Expected results must not call the algorithm under test to derive themselves.

## 8. Release-blocking invariants and proof

These are requirements, not claims that the baseline enforces them all.

| ID | Invariant | Existing evidence or missing enforcement; required proof |
|---|---|---|
| U1 | Every artistic option can show the full combined stencil without leaving its context. | Partial: App.kt:607,674–710; PaintPanel.kt:208–216,642. Inline global view selector, combined reference, and live hex/RGB + can-carousel draft previews; per-control screenshots and full CI verification pending. |
| U2 | Tool, view, selection, visibility and authored intent are independent. | Partial: App.kt:677,1149,1164; Separation.kt:103. Tool/view and view-only sheet visibility independent of export; per-sheet authored inclusion/exclusion incomplete. |
| U3 | Consolidation is reversible from high-fidelity source evidence. | Partial: ColorSeparator.kt:150,230,440; TonalSeparator.kt:170; Separation.kt:26. Spatial 4-connected region count, boundary contrast, protected-detail weighting, and `ConsolidationProvenance`; per-region local lock/merge/split overrides remain open. |
| U4 | Every frontal interaction and overlay shares source-space geometry. | Partial: Framing.kt:88–100; App.kt:681,904,1312. Frontal alignment, separate orbit transform, and source-to-frame `inspectPoint`; full overlay layers and multi-device tests open. |
| U5 | Explicit exclusions, locks and intentional source/lighting semantics survive. | Partial: StencilState.kt:1206,1326,1395. Dependency-keyed stage caches and explicit exclusions; comprehensive lock/lighting/camera tests open. |
| U6 | Actual paint order and actual openings are the authority, including hidden underpaint. | Partial: Separation.kt:48–114. Actual openings, cumulative `renderThrough`, view-only `renderVisible`, and `RegionInspectorSection`; cross-format validation pending. |
| U7 | Preview/export use the same authoritative revision; no stale or provisional export. | Partial: ExportSheet.kt:66,77,92. Draft/identity checks before handoff and live chooser; controlled race tests and recreation limits open. |
| U8 | Diagnostics are display/reference data, never cuts. | Partial: App.kt:1137,1145. Read-only diagnostics keyed by cuts, dimensions and threshold; overlay/export parity pending. |
| U9 | Physical scale and repair influence planning without inventing guarantees. | Partial: StencilState.kt:127,1327. Scale replans; material/repair constraints and physical trials incomplete. |
| U10 | Existing projects, accessibility and platform/export capabilities do not regress. | Partial: WorkspaceCodec.kt:223,237. Legacy algorithm retained; cross-platform accessibility and migration matrix open. |

Example end-to-end scenario: open a portrait with detailed hair, choose target count, restore an edge while viewing the combined art, move light while keeping a cut-risk overlay, constrain paints, protect eye detail, increase count and recover source distinctions, reduce it again, change physical width, resolve an island by comparing alternatives, reorder paints with concealed bridge preview, undo, reopen, then export. Assert every edit preserved access to the full composition; independently composite exported actual masks in paint order; compare with the exact committed canvas. Repeat out of order, with fast alternating edits and missing depth; verify no mixed or stale generation is exportable.

Test layers: pure common unit/property tests for graph, constraints and masks; controlled coroutine tests for cancellation and revisions; Compose state/interaction tests for control routing and persistence; existing browser/Android diagnostic harnesses for full user flows, exports and screenshots; desktop smoke; visual artist review; physical tests. Record exact commit, environment, fixtures and results. Never treat an unrun test, a successful compile, a bot summary or a rendered mockup as proof.

## 9. Delivery and open engineering decisions

Work in reviewable vertical slices with tests/KDocs, task IDs and verified non-test callers. Keep migration boundaries until proven; no unrelated dependency or workflow changes. Before each push, audit invariants with concrete enforcing file:line or explicitly mark unenforced. Run cold GLEE where available, verify findings rather than trusting them, follow centralized workflow outcomes and record the actual file list from git status. Update the existing roadmap with real evidence; do not tick a design item as implemented. No new workflow slots for duplicate checks.

Unresolved engineering choices to settle through measured prototypes: initial virtual vocabulary/granularity, sparse data structure, refinement identity, objective weights and candidate search budget, cache residency and interactive resolution, conflict UX, material-specific physical tolerances, and legacy migration algorithm. These are not artist-approved numerical parameters. Preserve full source information and final mask semantics regardless of choices.

The release criterion is simple: an artist can work in any order and judge every decision against the complete evolving stencil, with practical fabrication consequences visible as they happen. The machine computes in sequence; the artist must never be forced to think in sequence.
