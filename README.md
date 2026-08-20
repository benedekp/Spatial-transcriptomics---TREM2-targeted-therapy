# Spatial Transcriptomics Reveals TREM2-Targeted Therapy Modulates Plaque Microenvironments in Alzheimer's Disease Mouse Models

<!-- TODO: Update title to match final manuscript title -->

[![DOI](https://img.shields.io/badge/DOI-pending-lightgrey)]()
<!-- TODO: Replace with Zenodo DOI badge once deposited -->

This repository contains the analysis code accompanying:

> **[Manuscript title]**
> [Author list]
> *Nature Neuroscience* (2026). DOI: [pending]

<!-- TODO: Update citation when published -->

## Overview

Spatial transcriptomic analysis of TREM2-targeted therapy effects on amyloid plaque microenvironments, combining three 10x Genomics platforms (Visium, Visium HD, Xenium) with QuPath-based fluorescence image analysis on adjacent tissue sections.

## Repository Structure

| Module | Platform | Description | Notebooks |
|--------|----------|-------------|-----------|
| [Visium-mouse-model/](Visium-mouse-model/) | Visium | Plaque microenvironment characterisation in untreated APPswe-PS2 mice | 8 |
| [Visium-treatment-effect/](Visium-treatment-effect/) | Visium | Treatment vs control differential expression and deconvolution | 5 |
| [VisiumHD/](VisiumHD/) | Visium HD | High-resolution plaque-proximal transcriptomics with BANKSY spatial domains | 11 |
| [Xenium/](Xenium/) | Xenium | Single-cell in situ analysis of interferon-responsive glial subtypes | 7 |
| [Qupath_scripts/](Qupath_scripts/) | QuPath | Groovy scripts and pixel classifier for Visium spot alignment and plaque segmentation | — |

Each module has its own README with a detailed pipeline description, figure mapping, and dependency list.

## Data Availability

### Raw data (Zenodo)

Raw and processed spatial transcriptomics data are deposited on Zenodo:

> **Zenodo DOI:** [pending — update before publication]

This includes SpaceRanger outputs, IF images, SpatialData zarr archives, and cell2location model outputs.

<!-- TODO: Add Zenodo DOI and update link -->

### Public reference datasets

| Dataset | Accession | Used by |
|---------|-----------|---------|
| PS2APP scRNA-seq (Zhou et al.) | [GEO: GSE181786](https://www.ncbi.nlm.nih.gov/geo/query/acc.cgi?acc=GSE181786) | Visium-treatment-effect (deconvolution) |
| Allen Brain Cell Atlas (Yao et al. 2021) | [Allen Brain Map](https://portal.brain-map.org/atlases-and-data/rnaseq) | VisiumHD (cell2location reference) |

### Data included in this repository

Small input files are included in each module's `Data/` directory:

- **Visium-mouse-model:** sample metadata, IF-derived plaque areas (4 samples)
- **Visium-treatment-effect:** IF-derived plaque areas (15 samples)
- **VisiumHD:** Ensembl gene ID mapping
- **Xenium:** IF image, alignment matrix, cell type colour palette

## Reproducing the Analysis

### Prerequisites

- Conda or Mamba (for environment management)
- Raw data downloaded from Zenodo (see above)
- Public reference datasets downloaded (see above)

### Setup

Each module includes a conda environment file. For example:

```bash
conda env create -f Visium-mouse-model/environment.yml
conda activate spatialdata_3.0
```

### Running the notebooks

1. Update the `RAW_DATA_DIR` path in each notebook's configuration cell to point to your local copy of the Zenodo data
2. Run notebooks **in numerical order** within each module (later notebooks depend on earlier outputs)
3. Cross-module dependencies: VisiumHD must be run before Visium-treatment-effect notebook 05 and Xenium notebooks 03, 06, 07

### Output

Pipeline outputs are written to `<module>/output/` (gitignored). Figures are saved as publication-quality SVGs.

## System Information

All analyses were run on:

- **OS:** Red Hat Enterprise Linux 8
- **Python:** 3.12.9 (conda-forge)
- **Key packages:** Scanpy 1.11.0, SpatialData 0.2.x, pyDESeq2, GSEApy, cell2location
- **Random seed:** 42 (used throughout for reproducibility)

Full package versions are listed in each module's environment file.

## License

This project is licensed under the [MIT License](LICENSE).

## Citation

If you use this code, please cite:

```bibtex
@article{pesti2026trem2spatial,
  title   = {TODO: manuscript title},
  author  = {TODO: author list},
  journal = {Nature Neuroscience},
  year    = {2026},
  doi     = {TODO}
}
```

<!-- TODO: Update BibTeX entry when published -->
