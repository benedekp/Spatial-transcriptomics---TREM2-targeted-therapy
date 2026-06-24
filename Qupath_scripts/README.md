# QuPath Scripts

QuPath Groovy scripts used for spatial co-registration of Visium spots with fluorescence-based plaque segmentation on adjacent tissue sections.

## Workflow

1. **QuPath-Visium spot wizard.groovy** — Imports and aligns 10x Visium spot coordinates onto the H&E whole slide image using fiducial markers from the .gpr slide layout file. Spot diameter is scaled by 1.25× relative to the .gpr specification. Adapted from a script by Pete Bankhead (MIT License, 2020).
2. **TRANSFER.groovy** — Transfers the aligned Visium spot detections from the H&E image to the adjacent fluorescence section using the Warpy non-rigid registration pipeline (Chiaruttini et al., 2022).
3. **Plaque_detection.json** — QuPath pixel classifier (OpenCV ANN-MLP) trained on Gaussian-smoothed Cy5 and DAPI channels at 1.816 µm/pixel resolution to segment amyloid plaques. Plaques are classified as "Plaque" or "TREM2+Plaque".
4. **Plaque_surr.groovy** — Generates a 10 µm annular expansion around each segmented plaque to define peri-plaque regions.
5. **Measure_areas.groovy** — Computes per-spot plaque and peri-plaque areas (in µm²) via geometric intersection: Plaque Area, AB+Plaque Area, Plaque_10um Area, and AB+Plaque_10um Area.
6. **QuPath-Visium spot wizard.groovy (export)** — Exports the enriched spot-level measurements (barcodes, coordinates, plaque areas) to a TSV file for downstream analysis.
