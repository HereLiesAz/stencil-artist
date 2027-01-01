# Graffux project export

## Graffux `.fux` export

Stencil Artist can also save a Graffux project (`.fux`, MIME `application/vnd.hereliesaz.fux+zip`): a ZIP of
`project.json` and the PNGs it names, with one raster layer per sheet in paint order. The same `project.json` carries
a stencil `design` (the composite and each sheet's name, colour and visibility) that GraffitiXR reads, as a new project.
GraffitiXR keeps saving `.gxr`; the `.fux` is how stencil layers reach it.

## GraffitiXR handoff (Android)

GraffitiXR's Stencil tool shares the user's picture to Stencil Artist (`ACTION_SEND`, `image/*`, a granted
`content://` URI; Stencil Artist declares the intent filter). The picture opens as the image to make the stencil from.
When the picture came from GraffitiXR (the launching app is `com.hereliesaz.graffitixr`), the Export sheet offers one action, **Send to GraffitiXR**, and it goes
straight back to GraffitiXR with no chooser; GraffitiXR imports every layer as a new project. Anything else, or any other
sender, opens the usual chooser.
