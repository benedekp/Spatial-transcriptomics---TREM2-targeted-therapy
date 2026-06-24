# TREM2 Spatial Transcriptomics

Analysis notebooks, scripts, and output for the TREM2 spatial transcriptomics study, combining Visium, Visium HD, and Xenium platforms with QuPath-based image analysis of amyloid plaques on adjacent tissue sections.

## Project Structure

- **VisiumHD/** — Visium HD spatial transcriptomics analysis
- **Visium-mouse-model/** — Visium analysis of TREM2 mouse model
- **Visium-treatment-effect/** — Visium analysis of treatment effects
- **Xenium/** — Xenium in situ transcriptomics analysis
- **Qupath_scripts/** — QuPath Groovy scripts and pixel classifier for Visium spot alignment, plaque segmentation, and per-spot area quantification on adjacent fluorescence sections (see [Qupath_scripts/README.md](Qupath_scripts/README.md) for the full workflow)
