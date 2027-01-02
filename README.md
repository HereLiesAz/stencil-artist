# Stencil Artist

Turn any image into stencil layers to make stencils of ANY size.

A Compose Multiplatform app: Android, desktop (Windows, macOS, Linux), and an installable web app. The stencil tool began in
[GraffitiXR](https://github.com/HereLiesAz/GraffitiXR) and was carried over without OpenCV, so the
same Kotlin makes the same stencil on every target.

Status and roadmap: [`tasks/todo.md`](tasks/todo.md) (open checkpoints are listed there). Latest CI outcome: [![CI](https://workflows.hereliesaz.workers.dev/outcome/1467921409?workflow=.github%2Fworkflows%2Fci.yml)](https://workflows.hereliesaz.workers.dev/outcome/1467921409?workflow=.github%2Fworkflows%2Fci.yml&view=run)

**Licence:** source available, all rights reserved. The source may be read and commented on; it may not be
used, copied, modified or redistributed without permission. Official builds may be installed and run for your own
personal and artistic use, and what you make with them is yours (see [`LICENSE`](LICENSE)). Third-party components
keep their own licences ([`NOTICE`](NOTICE)). The paint catalogue ships in every build unless built
with `-PpaintsLicenceCleared=false`.

## What it does today

- A single local editing checkpoint resumes the working image, current tool, palette, lighting,
  image adjustments, committed and draft mask/depth corrections, selected sheet, and valid print/cutter
  settings. Android uses an app-private atomic file; the web app uses IndexedDB, not a server.
  Derived output is regenerated before exports become available. A storage failure
  is reported; browser eviction or app-data clearing can remove local work.
- **Canvas-first studio.** One canvas fills the screen. The nav bar at the bottom (at the side on wide
  screens) has four categories: **Subject**, **Light**, **Layers** and **Checks**. Each shows its
  tools as a row of icons above the bar; **Edges** is a subsection of Layers, after the other layer tools. Choosing a tool shows that one adjustment alone, ended with an **X**
  (put it back as it was) or an **O** (keep it). New artwork opens on the full combined stencil. The sheet colours
  run along the top: a swatch shows that sheet, **All** shows the stencil, and a second tap on a
  swatch opens its colour. Holding a swatch tries another colour on that layer: only the picture changes
  until **Keep**, which repaints the layer without re-cutting it (re-cutting drops it). A new picture
  starts with 2 to 4 layers, from its own colours, unless told otherwise; the cut-out subject's colours are offered
  wherever paint is chosen. The top row holds the menu and the sheet colours;
  **1**, **2** and **1/2** show the original, the stencil, or both side by side (beside them on a wide
  screen, under them on a phone). Every other picture and mark appears by itself with the adjustment
  it serves, and goes when that closes: the subject mask in Cut out and Brush; removed areas, the crop
  box and protected areas in theirs; the prepared image in Adjust, After light, Detail and Original
  light (with a wipe against the photo); depth, relief, orbit and shadows in the light tools; paint
  progression in Order; single sheets, cut lines and bridges in Sheet and Cutter; gradient arrows in
  Overspray; the difference tint in Smoothing and Gap closing; cut risks in Risks; the fine paint
  references in Region and Summary. A picture picked with 1, 2, 1/2 or **All** holds until the
  adjustment changes. **Projects**, **Export**, Help and About are in the menu.
  Frontal
  views share source coordinates (the actual printed/exported sheets remain framed).
  **Fine source** and **Fine evaluated** show the virtual paint references before physical
  consolidation, with independently measured appearance and alpha error. Source atoms retain their
  original pixels even after masking and cropping; Checks can inspect disconnected fine regions and
  adjacent boundaries. These diagnostic views are never exported as cut sheets.
  New projects get a labelled provisional stencil before model acquisition (including snapped
  catalogue modes once loaded), then the final evaluated cuts. Provisional and pending-draft
  results cannot be exported. Changing physical width regenerates the cut plan; inspection
  thresholds remain read-only diagnostics. Uncommitted hex/RGB and spray-can carousel choices
  preview live on the combined canvas without replacing exports; Checks shows consolidation
  provenance, lets you hide individual sheets in the preview without changing exports, and lets
  you tap any point to inspect its source/prepared colours, depth, and covering sheets in paint
  order. Risk images and legends are tied to the exact evaluated sheet and scale. Exports recheck their
  captured artwork and relevant layout settings before handoff and after a live save chooser.
  Blank or invalid active print/cutter fields block export rather than silently using an older number.
  Android can recover an explicitly requested frozen export after activity or process recreation.
  Pinch or wheel to zoom, drag to pan, double tap to zoom in; the zoom pill resets the view.
  Subject strokes (Erase, Restore, Erase area, Restore area) and depth strokes draw on frontal
  views and apply on their own a moment after the stroke ends. In Light, use Aim light, Paint depth
  or Paint protected areas to choose the gesture. While a paint colour is open in Layers, tap
  the picture to pick from it; in Checks, tap the picture to inspect that point. Export settings include a resizable combined preview.
  The area selector is deterministic, not a semantic object-recognition model.
- **Undo and redo**, in the top bar, or either side of the name at the foot while an adjustment is open, cover every tool: mask and depth strokes, looks, layer count,
  light, edges and paint colours. The menu (three bars) opens **Projects**, which keeps named versions of the work with thumbnails;
  each can be opened, renamed or deleted, and a delete can be taken back for a moment.
- **Looks** (Natural, Bold, Two tone, Pop) set mode, layer count and adjustments in one tap.
  A new image opens with defaults suited to it, so most pictures need no settings at all.
- **By tone** is how a new project starts, on a black base. **Tones** draws the picture's tonal contour with a numbered arrowhead for each layer. Each
  layer collects the tones nearest its arrowhead; drag or tap to move one.
- Pressing and holding a layer gives a long vibration: drag it, or let go for its options. Dragging gives a short
  one as it sets off and at each new place.
- **A layer's colour is paint only.** Once the stencil is made, changing a colour never cuts it again; the
  paint stays with its layer when the stencil is remade.
- **New stencil** shows the picture's colours, each with its nearest spray can under it (all chosen; tap one to
  drop it), with **−** and **+** at the ends of the row for the number of layers (one per chosen can colour unless
  changed), a **Brand** list (All Paint Brands at first) and whether to cut the subject out. **Begin** makes it.
  Size, paper and mounting are set later, in Checks.
- **Checks** holds the cut risks, the size (width or height), **Print** (paper, mounting, and a drawing of
  how the stencil splits into pages and poster boards) and **Cutter**.
- **Projects** on a Play install opens with a sheet, and saving or sharing a Project without GraffitiXR shows it too: the free GraffitiXR and/or a review ask, each with its own button and neither depending on the other (`LibrarySheet.kt`). **Rate it** asks Play for its own rating card; Play decides whether it shows and reports nothing back. Unless GraffitiXR is installed, the sheet then returns to ask whether they did, and offers GraffitiXR again whatever the answer, with a **Go back and rate it!** star. Both sheets are styled like Play's rating card.
- **Export**, in the menu: Project (`.fux`, the default), PNG, ZIP, Print PDF and Cutter. A picture sent by GraffitiXR gets one action, **Send to GraffitiXR**. It waits, with the reason
  shown, until the stencil is ready.
- A first run shows one action, **Open image**. Progress shows in place on the canvas.
- The look is monochrome with a single orange accent, used only for the screen's main action.
  Every labelled button is a Convey act (the menu, preview and history icons and inline text links are plain taps), every choice a Convey chip, every toggle a Convey switch and every number a Convey slider; screens are checked for exactly one main action (Open image on the start and Projects screens) ([Convey](https://github.com/HereLiesAz/convey));
  a debug build fails if a screen shows none or more than one.

- Opens an image, removes its background on the device (U²-Net), and separates the subject into
  sheets, **by tone** (a grey ramp) or **by colour** (the picture's own paint colours).
- Any number of sheets (up to 256 by tone, `TonalSeparator.MAX_SHEETS`, one per 8-bit brightness level; up to 1024 by colour), each with its own colour: greys by default in Tone mode, the colours found
  in the image in Colour mode.
- Depth-assisted background removal combines U²-Net saliency and relative depth around uncertain
  subject edges. It never removes confident segmentation and
  falls back if depth is unavailable.
- Inspect each actual cut sheet at the selected physical width: unsupported-island and fine-opening markers, cut boundaries, and narrow-stock screening against the chosen minimum bridge width. The Inspect view's coloured diagnostic raster and markers are on-screen only: they are never written to any export (PNG, ZIP, .fux, print PDF, SVG, DXF, HPGL, G-code) and never applied as cuts. The print PDF is separate: it prints its own text cutting tips (see Print PDF below), found by the same island and fine-opening detector.
- Explicit RGB/can palettes can be selected before opening an image or choosing a rendering mode. Chosen colours are kept exactly through rendering; changing count retains existing slots up to the new count and supplies editable suggestions for new slots. Automatic palettes remain optional.
- For lighting, depth is read a second time from the subject alone, at 770 px, when the app removed the background: in the whole photograph a
  person comes back as a flat cut-out and the light has nothing to fall on.
- Edit inferred depth in Light (shown whenever Depth relight or 3D scene is on): paint raise/lower/set/smooth/flatten strokes with zoom/pan, strength and hardness; global edge-preserving smoothing, flattening, clamp and gamma remap; depth, false-colour and shaded previews, undo and reset. Strokes apply on their own once drawn. Both flat relighting and the 3D mesh use the corrected field. Subject alpha, original inference and chosen palette remain separate.
- Two independent, non-destructive adjustment stacks: source/skin and final stencil image. Each provides levels/auto-levels, a draggable monotone value curve, exposure, brightness, contrast, gamma, shadows/highlights, saturation, warmth/tint, grayscale/invert, despeckle, edge-preserving smoothing, blur, sharpening, local contrast and hue-preserving value posterization. All lighting paths use the final adjusted pixels; alpha is preserved.
- Depth relight serves the image: depth shades the picture's own light as a smooth, bounded gain (0.6 to 1.4) against the subject's own average light: the side the light reaches is lifted and the other dimmed, the overall brightness stays, a flat subject or Depth range 0 changes nothing, and nothing clips. Depth range widens or narrows the near-to-far gap. Layer edges follow depth jumps; the picture's own tones decide light and dark. Adjustable matte mix, depth reversal and directional controls; no cast shadows in this mode.
- Opt-in 3D relief lighting: closed depth-derived extrusion, up to four independently placed directional, point and spot lights, RGB colour, filtered geometric shadows, key/fill/rim preset, orbit and occlusion inspection, thickness, depth reversal and and an automatic multi-scale treatment of the relief: broad shapes are smoothed and fine detail is sharpened (fixed amount, no control). Choose original-image skinning or a custom solid RGB coating on the entire extrusion. Both materials receive the scene lights and shadows; the fixed frontal combined render creates the stencil. An optional coloured, receive-only backdrop behind the relief catches geometric shadows and deliberately fills the frame. Intrinsic albedo recovery and device validation remain planned. See [design and implementation plan](docs/DEPTH_RELIGHT_DISCUSSION.md).
- Colour separation: the subject's colours are clustered (k-means in Oklab, deterministic, on a
  colour histogram so a 1600 px photo takes under a second on the JVM) into as many flat paint colours
  as there are sheets, up to 1024, and sprayed in an order of your choice: auto (dark base for a
  dark subject, light for a light one), light to dark, dark to light, or largest area first.
  An image with fewer distinct colours than sheets asked for makes that many sheets, not duplicates.
  Free Colour mode has a palette editor: select a sheet swatch and browse the full paint catalogue
  as a grid of uncapped, top-view spray cans. A tap opens a swipeable carousel with the whole can,
  the maker and colour name alongside it, and the edges of adjacent cans visible as navigation cues.
  The colour can be applied to that sheet, regenerating the stencil and subsequent exports. Brand
  filters and search narrow the gallery; the bounded lazy grid scrolls through every can
  without rendering all rows, while the carousel traverses every result. An exact hex field and RGB sliders are available underneath for custom colours;
  duplicate colours are refused. **Use image colours again** restores the image-derived palette.
  The setting is `ColorParams.colors`. Can-based paint modes keep their own selections.
- Paints a stencil from real spray cans. In Colour mode, **Paint** is *Free* (any colours), *Pick for me*
  (you set the layer count and which brands or lines are allowed; the app matches the image's colours to
  distinct cans) or *My cans* (the same can-top grid and swipeable full-can carousel, plus a selected strip; the layers are
  exactly the chosen cans' distinct colours, and two cans of one colour make one layer). A **Paint list**
  shows each layer's can, code and how near it is (Exact, Close, Approximate); a can no pixel uses is
  noted as not needed and left off the lists unless you keep it. The print PDF is given a shopping list
  of the cans for the sheets it prints. Chosen cans, allowed brands and learned barcodes are kept on the
  device (SharedPreferences, `localStorage`).
- **Rack:** the exact uploaded transparent five-top spray-can PNG (724 × 2172)
  is stored byte-for-byte in Compose resources. The rack has ONE white background
  for the entire grid. Each visible can gets its OWN solid RGB colour circle behind
  its unmodified top-view image, drawn from the supplied strip without changing
  source pixels. The five top views cycle across entries.
  Only cans with an actual resolved RGB value appear in the rack or can carousel;
  unknown colours are excluded, not replaced with gray or guessed.
  **MTN 94 full-can carousel:** the other exact original 1122 × 1402 transparent
  PNG remains unchanged and sits over its independent solid paint-colour shoulder
  and white background. Other brands retain their existing side illustrations;
  retailer imagery is not embedded. If a user previously entered an RGB swatch,
  that can is visible until the swatch is cleared.
  Your colour stays in SharedPreferences (Android) or localStorage (web), keyed by the stable can
  identity, and may be corrected or cleared without changing the bundled catalogue. Saved colours
  are identified as user-entered and approximate, including in the print PDF. Retailer swatches (including
  [Spray Planet's MTN 94 selection](https://www.sprayplanet.com/collections/mtn-94)) are approximate
  references, not licensed source artwork or automatically imported colour measurements.
- Smoothing and edge closing for either mode; tonal bias and a forced dark or light base in Tone mode.
- Tools: **Subject** (automatic isolation and the four brushes, crop, auto-trim), **Light** (Original or Depth relight; intensity, Depth range, Detail, protected areas, image adjustments; the 3D scene and the depth views (depth map, false colour, shaded relief, orbit, occlusion) are tools of their own), **Layers** (looks, by colour or by tone, count, paint: free colours, matched spray cans, or only cans you have; hand cuts; under **Edges**: overspray, smoothing from 3 px, gap closing (both leave the fine detail alone, unless you Unprotect it) and tonal bias) and **Checks** (cut risks, size, print, cutter, each sheet, paint list). Choosing paints upfront constrains separation; deciding later lets the artist recolour the existing sheets in Checks without changing cuts.
- Processing never blocks the studio: progress shows in place on the canvas as a percentage, and Export waits (with the reason shown) until the stencil is ready.
- Before and after share one canvas and one view transform (`StudioCanvas.kt`), so the wipe always lines up. Visual and touch behaviour still require device verification.
- Exports the finished stencil as a transparent composite PNG; any selected sheet as its own
  transparent PNG; or every sheet plus the composite in one ZIP; or a [Graffux project](docs/FUX_EXPORT.md)
  with every layer, for GraffitiXR and Graffux. Every PNG uses the same paint
  order, sheet colours and alpha as the preview, at the current working-image pixel dimensions.
- Downloads one actual-size print PDF for the shown sheet or every sheet: a single instructions page,
  then per sheet an assembly map and the tiled pages. Nothing is trimmed: pages are laid left to right, top to
  bottom, each on top of the earlier ones, with the paper edge on thin guide marks the page underneath prints. A fixed
  3 mm border is unprintable, so at every join there is a 3 mm strip of blank paper (the top page's margin);
  the artwork either side is at its true place and cut lines simply continue across the strip. The printout's text tips (ISLAND, fine cut) label trapped islands and
  delicate openings in either cutaway areas or surviving stock, whichever is nearer and safely fits without crossing a cut. Gradient-lift painting notes stay on surviving stock. Tile codes avoid cut lines; a note that cannot safely fit goes to a
  non-cutting reference page beside the affected detail. Pages a sheet cuts nothing on are left
  out and shown as blank on the map (paper only, one is still printed if a later page needs its guide marks), and so are
  boards with nothing on them.
- Optionally mounts the print on poster board (22 x 28 in, or a custom board of at least 18 in a side) with an
  uncut border of at least 1 in (default 2 in) on every side: the piece is divided into boards that butt exactly.
  The pages keep the normal overlap and form one grid over the boards laid edge to edge; where a page crosses a
  board edge it prints a dotted cut line exactly on that edge, and the offcut becomes the first piece of the
  next board. The stencil starts the border distance in from the board's edges.
- PDF export bounds pathological detail counts, diagnoses actual surviving components, and handles
  one stencil sheet at a time to keep memory use predictable.

- Traces every sheet into vector outlines and writes cutter files at a real physical size: SVG,
  DXF (R12), HPGL and G-code, whole or split across a cutting mat or sheet of paper.

Island planning: independent layer cut masks allow black or grey to be painted beneath a
lighter detail that existing later cuts already restore, eliminating unsupported stock islands
without a bridge. If full repainting is impossible, the app can add a negative-stroke bridge
only where later paint conceals its entire footprint. Small missing later-layer paint marks
can also be added when the processed source strongly supports their colour and the later cut creates no additional unsupported stock. Uncertain details remain flagged instead of silently omitted. It also locates
soft source-image gradients on cut edges and labels the appropriate edge for controlled
stencil lifting in the print PDF, with scrap-test guidance.

## Units

The stencil's size is shown and typed in cm, in, ft or m, picked from a segmented pill where the size is set.
The choice is remembered. Paper, cutter and bridge measurements stay in millimetres.

## Printed tips

The [stencil tips](docs/STENCIL_TIPS.md) are scattered over the printed templates, up to two a page, only on stock that
stays and clear of cuts and cutting notes. The same stencil always prints them in the same places. The same tips are what you read while
the app works.

## Overspray

**Layers → Edges → Overspray** (off by default) lets a controlled mist stand in for layers you did not cut. It
imagines more layers between each pair of real ones (**Layers simulated**, 1–6, default 2). Wherever one of them
would have painted, the upper layer is **cut smaller**, and the card left there is marked to be misted at that step's
strength, so the fade makes up the difference. More layers leave less open and spray more of the picture. Soft rims along hard edges
are left alone, and the base coat never fades. The combined preview shows the result, a single layer shows the zones stippled, and the printed
templates carry grey dots (bigger means more paint) and numbered coin circles with an instruction step: push a pin
through a circle and tape that many coins behind the stencil, so the edge stands off the wall and paint creeps under.
A single layer rings the same spots, one ring per coin. One coin per 7 mm of fade (at most three) is a starting guess, and a taller stack is placed further back from
the cut so the spray never hits it; where there is no room the stack is shorter or left off. Bending a flexible edge away
from the wall also works, less accurately. Test on scrap. Cutter files and image exports carry the smaller cuts; the base
coat is never cut smaller.

## Cutter files

Under **Checks**, set **Size**, then in **Cutter** pick a format and choose **One piece**, a preset mat
or sheet, **Custom mat**, or **Roll**. Custom mats accept width, height, edge margin and tile
overlap in millimetres. Rolls accept width, edge and overlap; length is unlimited, so tiled
roll exports produce full-length strips. The panel reports the number of tiles and disables
Save if a size/overlap is invalid or the plan exceeds its tile limit. Disconnected
pieces of concave shapes and clipped holes use independent closed cutter paths, not retraced
tile-border edges. Save the shown sheet or all sheets.

For **G-code**, select **Laser** or **Router** and set cutting feed, travel feed (mm/min),
controller-specific power/spindle S value, and passes. Router mode also exposes safe and
cut Z positions in millimetres. These settings are passed into actual exported G-code,
including every tile in ZIP exports. Confirm your machine's S range, cut depth and travel
motion; simulate or dry-run the output before enabling the tool. No machine is controlled
directly by the app.

| Format | For |
|---|---|
| SVG | Cricut Design Space, Brother CanvasWorkspace, Silhouette Studio (paid tiers), LightBurn, Inkscape |
| DXF (R12, millimetres) | Silhouette Studio's free tier, CAD/CAM |
| HPGL (`.plt`) | Roll plotters and vinyl cutters |
| G-code | GRBL lasers and routers (outline only; configurable feed, power, passes and router Z) |

Printing on paper is the separate **Print PDF** format in the Export sheet (see below), not a cutter format.

The formats are checked by parsing them back and with outside readers (ezdxf, pypdf, a browser).
**None has been loaded into the cutter applications named above or run on a machine.** Cut a test
piece first. Islands (a region enclosed by a cut) are traced faithfully in the exported cutter
files, which add no bridges of their own. Bridges exist only upstream, in the stencil itself: island
planning (see above) can add concealed negative-stroke bridges, repaint islands from later layers, or
add small later-layer marks before export; whatever remains is flagged, not fixed, and will fall out.

## Print PDF

Set **Physical size**, then in **Print PDF** choose paper (US Letter, Legal, Tabloid, A4, A3, A2 or a
custom size), portrait or landscape, and download the shown sheet or all sheets as one PDF. Size can
also be set as **sheets wide** or **sheets high** (decimals allowed), and **Fit to whole pages** nudges
the width so the last column or row is not a sliver (under 15% of a page). The section shows how many
pages a sheet takes and how many are skipped as blank.

While the **Print** tool is open the canvas is the print layout: the piece on the pages and boards that will actually be
printed. Pinch (or use the mouse wheel) to size it, and drag to place it on its pages or boards, by up to one page or
board and never more than half the piece. Changing the size never remakes the stencil; it takes effect when files are
generated.

**Mount on** chooses *Paper only*, *Poster board 22 x 28* or a *Custom board* (width and height in inches, at
least 18 each) with a *Border* in inches (default 2, at least 1). The piece is divided into boards whose cut
areas (the board less the border; 18 x 24 in for poster board at 2 in) butt exactly, in the orientation that
needs fewer boards (portrait on a tie). Think of a sheet's boards placed edge to edge as one big rectangle: one grid of pages covers it, starting at board 1's
top-left corner with page A1's paper edges on the board's edges, at the normal step (paper less 4 mm, later pages on top,
untrimmed). Where a page crosses a board edge it prints a **dotted cut line** exactly on that edge, across the page's
printed width, labelled once "cut here - board edge". The dots are dark; a board edge always lies in the uncut border,
so they are always on blank paper. Glue the page on its board, then cut the paper along the dotted
line only (the board is not cut), and use the offcut as the first piece of the next board, so a corner page gives pieces for
up to three other boards. The right and bottom edges of the whole rectangle get the same line; that offcut is waste.
Labels name the boards a page touches ("Sheet 2 of 5 - Boards 1+2 - C1"). Page A1 is always printed when anything is.
Painting goes left to right, top to bottom, so a board carries registration **tabs** only on its left and top
border, where it faces a board already painted: one or two 1 in wide, at most 0.5 in deep (never more than half the
border) windows cut to the neighbouring board's artwork for that sheet. Slide the board until the paint on the wall
shows exactly through its tabs; paint that lands through a tab falls where that colour goes anyway. Positions that
hold an edge of the artwork are preferred, since an edge gives something to line up to; a side with no usable
position gets no tab and the map says so. A board with nothing to cut on a sheet is skipped and shown as blank on the map. Use heavyweight poster board or
4-ply or 6-ply railroad board; thin poster board tears. Foam board and tri-fold boards are not offered.

Print at 100% / actual size. Lay the pages left to right, top to bottom, each later page on top of
the earlier ones, and slide it until its paper edge touches the guide marks the page underneath prints (ticks along
the edge, an L where a paper corner lands). Paper-only, sheets advance by the paper size less 4 mm: the top page's
paper edge lies 1 mm inside the under page's printed area, where the guide is. The top page's unprinted 3 mm margin
hides what lies under it, so each join has a 3 mm blank strip; nothing is shifted to hide it. The first page of the
PDF says so, with a diagram and a 100 mm check bar. Checked here with pypdf (strict), PyMuPDF renders and an
overlay of every page in stacking order (mounted: all of a sheet's boards composited with the board edges marked); **not printed on a real printer.**

**Paint list.** When the print is given a shopping list (`PrintOptions.shopping`, one item per layer in paint order), the
instructions gain a "Paint" block: per layer a swatch in the can's colour with a dark outline (so pale cans show), "Layer N",
brand, line and name, the maker's code, the barcode digits when known, and the match as words (exact, close or approximate;
"colour sampled, approximate" for our own samplings), then up to 3 equivalent cans of the same colour ("also: ... and N more").
It says to spray in that order, base first, and a step tells you to check colours against a real can's cap or a swatch card
before buying, since screen colours are approximate. Rows stay on page 1 while it scales no smaller than 0.9; the rest continue
on extra pages titled "Paint, continued" (`PrintPlan.instructionPages` counts them). No list text prints below 7 pt. Accented
Latin-1 letters in names (e-acute, n-tilde, u-umlaut) and curly quotes print; other Latin letters fold to ASCII; other scripts print "?".
Without a list the PDF is byte for byte as before.

## PNG exports

In **Raster PNG**, download the composite, select a swatch to download one sheet, or download
all sheet PNGs and the composite together as `stencil-pngs.zip`. The first sheet is the base
and subsequent sheets follow the paint order. Unpainted pixels are transparent, not white.
Export reuses the final separation, including any depth-assisted background removal or relighting
performed **before** stencil generation; neither export mode reprocesses the image.

PNGs use the current working-image dimensions (up to 1600 pixels on the longest edge), without
upscaling or changing cut geometry. Since the ZIP writer holds files in memory, bundle payloads
over 32 MiB are rejected with a message; the individually selected sheet and composite exports
remain available. The Android Save As chooser is held to one outstanding save at a time.

## Depth model

Depth Anything V2 Small uses the Apache-2.0 quantised ONNX checkpoint from
[onnx-community/depth-anything-v2-small](https://huggingface.co/onnx-community/depth-anything-v2-small).
Its immutable revision and SHA-256 are recorded in `models/depth-anything-v2-small.md`.
Android verifies and persists the download in private app storage; the PWA caches the downloaded
model using its service worker. The model is not included in the app bundle. Depth assistance is
enabled for background removal, so with default settings the first opaque picture opened downloads the model;
lighting is opt-in. If the model cannot load, the standard U²-Net
mask and original unlit source remain available.

Processing order: **source image → depth-assisted background removal → relit base image → separator
(by tone or by colour) → stencil sheets**. Changing the light always regenerates the sheets from the new base.


## Paint catalogue

`models/paints.tsv` lists 3,479 spray cans from 12 brands (Rust-Oleum 635, Montana Cans 580, MTN 543,
Loop Colors 305, Flame 273, Kobra 264, Clash 263, Krylon 229, Molotow 204, Ironlak 102, Liquitex 50,
Dupli-Color 31): brand, line, name, finish, code, colour value and barcode. It is a 134 kB tab-separated
text file that ships by the same route as the models (Android assets, `models/` on the web) and is read
by `core.paint.PaintCatalogue`, which searches it (ignoring case, accents and punctuation, so `rv 252`,
`RV-252` and `rv252` are one code), finds a can by barcode (UPC-A and EAN-13 are the same), and matches the
colours of an image to the nearest cans. Regenerate it with `python3 tools/catalogue/build.py`.

- 2,030 cans have a colour value (1,670 distinct). The other 1,449 (all of MTN, Flame, Molotow and Clash,
  the effect finishes of other makers, and transparent, clear and glaze paints) have none: they can be listed,
  searched and scanned, not matched to a colour. Transparent, clear and glaze paints are never colour-matched,
  whatever their source says, because what they look like depends on what is under them. Colour values are how a screen shows the paint, not the paint; 79 (Liquitex, Dupli-Color) are our
  own sampling of the maker's swatch and are flagged so.
- Licence cleared by the owner for distribution; `models/paints.NOTICE.txt` says where each brand's data came
  from. `-PpaintsLicenceCleared=false` builds without it.
- The scanner is wired into the My cans picker. Unknown barcodes can be linked to a known can in
  the same search/carousel, with that mapping persisted locally.

## Barcode scanner

**Scan a can** (`ScannerPanel`, built on `ScannerView`) reads the EAN-13, EAN-8, UPC-A or UPC-E barcode on a
spray can with the camera, so the cans the user owns can be added to their selection. The camera is used only
while a scan is on, and only after the user taps the button; nothing is recorded or sent anywhere. Every number
read must pass its check digit (`core.paint.GtinCheck`) or it is ignored, since a wrong can is worse than none;
UPC-A is reported as its EAN-13 form and UPC-E is expanded to the UPC-A it stands for; the same number is not reported
again for two seconds while it stays in view. A barcode can also be typed.

- **Permission.** Android asks for the camera the first time a scan starts (`CAMERA`; the camera is declared
  not required, so camera-less devices still install). A browser asks the same way. A refusal is shown as a
  message ("Camera blocked: allow camera access in your browser or app settings"), and typing still works.
- **Secure page.** Browsers only offer a camera to https pages (and localhost). Over plain http the scanner says
  so instead of failing silently. GitHub Pages is https.
- **Web decoding.** The browser's own `BarcodeDetector` is used when it lists all four retail formats (Chrome on
  Android, macOS and ChromeOS). Elsewhere (iPhone Safari, Firefox, Chrome on Windows and Linux) it falls back to
  [zxing-wasm](https://github.com/Sec-ant/zxing-wasm) (MIT, the reader build only; its licence is `zxing/LICENSE` in
  the web build). The fallback is not part of the app bundle: `scanner.js` loads it on the first scan, from `zxing/`
  next to the page, and the service worker keeps it for offline use. Measured 2026-12-02 on the built `composeApp/build/dist` output (`gzip -9`): `zxing/zxing_reader.wasm` is 946,598 bytes (411,418 gzipped) and `zxing/zxing_reader.js` is 37,020 bytes (12,893 gzipped); these will drift with the zxing-wasm version; a browser with a `BarcodeDetector` never downloads it. Frames are
  decoded about 8 times a second, scaled to at most 960 px on the long side.
- **Android decoding.** CameraX and ML Kit's on-device barcode scanner, the bundled model (no Play services download,
  works offline). Size impact, measured 2026-12-02 by listing the contents of the unsigned release APK built 2026-11-23 (85.4 MB total, arm64 and armeabi-v7a, not minified): ML Kit's `libbarhopper_v3.so` is 4.9 MB (arm64) and 3.2 MB (armeabi-v7a) and its three bundled `.tflite` models total 0.9 MB, about 9.1 MB of files in all, not counting its share of the dex. A with/without-ML-Kit A/B build was not run, so the earlier "13.6 MB" figure is withdrawn.
- **Integrated:** The My cans picker scans and accepts manually typed barcodes, adds known cans
  without toggling off already-selected ones, and offers catalogue search to identify unknown codes.
  A recognized can without a colour value cannot form a stencil layer.
- **Tested** with a fake camera (a generated EAN-13, UPC-A and UPC-E picture played as video) in headless Chromium,
  on both decoders' paths as far as that browser allows, and in unit tests. **Not tested:** a real camera or can, an
  Android device, iPhone Safari, or a real `BarcodeDetector`.

## Layout

| Module | What it is |
|---|---|
| `core` | The stencil pipeline. Pure Kotlin (`jvm`, `wasmJs`), no platform dependencies. |
| `composeApp` | The app: UI and state, shared by Android, desktop and the web. Produces the web build. |
| `androidApp` | The Android wrapper: an Activity and a manifest. |
| `desktopApp` | The desktop wrapper: a window, and the native installers (Deb, Msi, Dmg). |
| `models` | Bundled U²-Net subject model and licence, and the paint catalogue; depth ONNX is downloaded on demand. |
| `tools/golden` | Generates the OpenCV fixtures the pipeline is tested against. |
| `tools/catalogue` | Builds `models/paints.tsv` from the research data in `source/`. |

## Build

These commands are for reviewing the code; [LICENSE](LICENSE) permits building and running it for no other purpose.

~~~
./gradlew :core:jvmTest :core:wasmJsNodeTest       # tests
python3 -m unittest discover -s tools/catalogue     # paint catalogue builder tests
./gradlew :composeApp:wasmJsBrowserDevelopmentRun  # web, served locally
./gradlew :composeApp:wasmJsBrowserDistribution    # web, static bundle in composeApp/build/dist
./gradlew :androidApp:assembleDebug                # Android APK
./gradlew :desktopApp:run                          # desktop app, from source
./gradlew :composeApp:desktopTest                  # common tests on the desktop JVM
./gradlew :desktopApp:packageDistributionForCurrentOS  # installer for this operating system
~~~

Android builds need the SDK (`sdk.dir` in `local.properties`, or `ANDROID_HOME`).

## Desktop (Windows, macOS, Linux)

The same app, in a window: Compose Desktop on the JVM, with the platform code in
`composeApp/src/desktopMain` and the entry point in `desktopApp`.

- **Install.** **No desktop installer has been published yet**: no release carries an `.msi`, `.dmg` or `.deb`.
  `.github/workflows/desktop-release.yml` is meant to hand off to the central Multi-Platform App Release workflow,
  but that mapping currently starts no build
  ([pull request 134](https://github.com/HereLiesAz/stencil-artist/pull/134) is open for it). So **the desktop app
  is not yet available to end users**: [LICENSE](LICENSE) lets you run the builds the copyright holder publishes,
  not ones you build yourself. CI builds an unsigned Linux `.deb` to check packaging; it is not published.
- **Installers are unsigned.** Windows SmartScreen says "Windows protected your PC" (choose More info, then
  Run anyway); macOS Gatekeeper says the app "can't be opened" (right-click the app and choose Open, or allow it
  under System Settings, Privacy & Security). The macOS build is for the architecture of the machine
  that built it. Installers are not notarised, and there is no automatic update on desktop: install a newer
  one over the old one.
- **Build (for review only, as LICENSE allows).** `./gradlew :desktopApp:packageDistributionForCurrentOS` makes the installer for the operating
  system you are on (Deb needs `fakeroot` and `dpkg-deb`; Msi needs the WiX Toolset 3; Dmg needs macOS) in
  `desktopApp/build/compose/binaries/main/`. `./gradlew :desktopApp:createDistributable` makes the app folder
  alone. The version is `version.properties` (or `-PversionName=`); installers take its first three numbers, and
  macOS shows 0.x.y as 1.x.y because `jpackage` refuses a version that starts with 0.
- **Run from source (for review only).** `./gradlew :desktopApp:run`. Running and packaging need JDK 21 or newer.
- **How it differs.** Images open and files save through the operating system's own dialogs (PNG, JPEG, GIF and
  BMP open; WebP and HEIC do not). Work, settings and imported models live in your data folder
  (`%LOCALAPPDATA%\StencilArtist`, `~/Library/Application Support/StencilArtist`, `~/.local/share/stencil-artist`);
  the depth model is downloaded on first use into the cache folder, hash-checked, as on Android. U2-Net and the
  paint catalogue are bundled. Models run on ONNX Runtime for the JVM (CPU). Scanning a can needs a camera, which the
  desktop app does not use: the scanner says so and the barcode field is the way in. Project "share" is a save
  dialog. Nothing is uploaded. Not built or tested: the macOS and Windows
  packages (they build only on those systems, and no CI job does).

## Automation

Workflows come from the central [`HereLiesAz/workflows`](https://github.com/HereLiesAz/workflows)
catalog; see `.github/WORKFLOW_POLICY.md`. `.github/workflows/README.md` shows the latest outcome of each. This
repository's own CI is `ci.yml`; the release and deploy files are only hand-offs to central runs, and a green
hand-off does not mean the central run happened or succeeded.

## Android updates

The Android launcher checks for stable GitHub releases using AzNavRail 12.5, except in Play bundles, which receive updates through Google Play. It sends no drawing or model data, and opens the release page only when the user chooses Update. The web build is unchanged.

Play publishing is bound to [the central Play workflow](https://github.com/HereLiesAz/workflows/blob/main/.github/workflows/android-play-release.yml); latest outcome: [![Android Play Release](https://workflows.hereliesaz.workers.dev/outcome/1467921409?workflow=.github%2Fworkflows%2Fandroid-play-release.yml)](https://workflows.hereliesaz.workers.dev/outcome/1467921409?workflow=.github%2Fworkflows%2Fandroid-play-release.yml&view=run). It builds `:androidApp:bundleRelease -PstencilPlayRelease=true`, enabling R8 and producing a real `mapping.txt`; existing GitHub APK builds remain unminified. Signing and Play API credentials belong in the central `stencil-artist` environment. The release profile publishes to the internal, closed (alpha) and open (beta) testing tracks and stages a draft in production, leaving the live production release alone until the draft is rolled out in Play Console. A refused beta or production track is a warning, not a failed release. Local CI builds the same bundle without signing and checks its mapping.


## Branding

The Android adaptive launcher and generated PWA icons use the supplied spray-painter artwork
(`androidApp/src/main/res/drawable-nodpi/stencil_brand.jpg`), with safe-area padding for masked icons.
The shared studio palette uses weathered teal, charcoal and paper white. Image preview checkerboards,
paint swatches, catalogue backgrounds and exports retain their existing colours.

### Private typography

The supplied Prodes Stencil and Cavier faces are non-commercial freeware, not redistributable assets
of this public repository. For a private build only, extract the supplied TTFs into the ignored
`private-branding/font/` directory at the repository root:

- `ProdesStencil-WpjLA.ttf` → `prodes_stencil.ttf` (app wordmark)
- `CavierRegular-3lMoX.ttf` → `cavier.ttf` (studio headings)

Build with `./gradlew :androidApp:assembleDebug -PprivateBrandFonts=true` or
`./gradlew :composeApp:wasmJsBrowserDevelopmentRun -PprivateBrandFonts=true`.
The private option requires both files; public builds use the original system typography and never
package private font files. Do not distribute private builds without appropriate font permission.
Small controls, numerical readouts and export text are unchanged.
