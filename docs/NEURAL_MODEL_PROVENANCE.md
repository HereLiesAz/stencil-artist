# Provenance of the optional neural stroke models

**Retired.** The brush-mark option and these models' importers were removed from the app. This is kept as the record of the conversion run.

The app imports three ONNX files only if their SHA-256 matches the value pinned in `NeuralModelPart`
(`composeApp/src/commonMain/kotlin/com/hereliesaz/stencilartist/app/Inference.kt`). No weights are in this
repository or in any build.

| File the app imports | Bytes | SHA-256 | Converted from (recorded source) |
|---|---|---|---|
| `paint-transformer.onnx` | 36,370,066 | `619ab734a2ce2729d5e7d3df30c76d3095c1916cdc8115b65a414eff6ccfcfb9` | `paint_best.pdparams` (`e1cc8e89…`), revision `a5ceece46166665dbed3cb61a0f334f759e3a79e` |
| `compositional-region.onnx` | 44,698,719 | `f84138ffbdd3c426f7e4d3b61b22bbe6659c45434c18eef1ade2d38afcaad1f9` | `compositor.pkl` (`042e7b60…`), revision `f306cab09eb53e1ab99aa619dda558b051be1218` |
| `compositional-painter.onnx` | 44,772,597 | `9bbbd0af82364363996bb9646ac7007f2500abec43a96f4059e8410e79f7e4ea` | `painter.pkl` (`10b9a14d…`), revision `f306cab09eb53e1ab99aa619dda558b051be1218` |

## The records in `model-conversion-progress/`

`model-conversion-progress/neural-painters-onnx-v1/events/` holds the eleven checkpoint records written by an
external Colab conversion run on 2026-11-24 (commits "StencilArtist Colab converter checkpoint"): one per stage,
with artifact sizes, hashes, source revisions and, for the three validated models, the input and output port
shapes and the maximum absolute error against the source model. They are the only record in this repository of
how the pinned files were made, so they are kept. They are stored with Git LFS (`git lfs pull` to read them).
Paths in them point into the converter's own storage, not into this repository.

The records do not name the upstream repositories, and **the converter itself is not in this repository**. So
the files cannot be reproduced from this repository alone, and when the app refuses a file whose hash differs
it says "The app does not include a tool that makes it."
