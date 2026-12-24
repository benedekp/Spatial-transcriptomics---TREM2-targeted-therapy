# Multiresolution spatial transcriptomics reveals niche-specific interferon responses to plaque-directed TREM2 modulation

[![Code DOI](https://zenodo.org/badge/DOI/10.5281/zenodo.25606673.svg)](https://doi.org/10.5281/zenodo.25606673)
[![Data DOI](https://zenodo.org/badge/DOI/10.5281/zenodo.24740958.svg)](https://doi.org/10.5281/zenodo.24740958)

This repository contains the analysis code accompanying:

> **Multiresolution spatial transcriptomics reveals niche-specific interferon responses to plaque-directed TREM2 modulation**
> Benedek Pesti, Roberta Lauria, Nadine Kumpesa, Solveig Badillo, Sabrina Kehm, Nicolas Giroud, Marion Richardson, Annie Girardeau, Verena Doblmayr, Livia Takacs, Christophe Schweitzer, Eva Mracsko, Jens Niewoehner, Sven Rottenberg, Marc Sultan, Alma Andersson, Markus Britschgi, Kerstin Hahn, Alberto Valdeolivas

Citation details will be added upon publication.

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

### Sequencing data and platform outputs (NCBI GEO)

FASTQ files, Space Ranger / Xenium Onboard Analysis outputs and microscope images are deposited at NCBI GEO:

| Dataset | GEO accession | Contents |
|---|---|---|
| Visium, untreated mouse model | [GSE356309](https://www.ncbi.nlm.nih.gov/geo/query/acc.cgi?acc=GSE356309) | FASTQs, filtered count matrices, spatial files |
| Visium, treatment effect | [GSE356693](https://www.ncbi.nlm.nih.gov/geo/query/acc.cgi?acc=GSE356693) | FASTQs, filtered count matrices, spatial files, IF microscope images |
| Visium HD | [GSE356751](https://www.ncbi.nlm.nih.gov/geo/query/acc.cgi?acc=GSE356751) | FASTQs, 2 µm count matrices, spatial files, IF microscope images |
| Xenium | [GSE356645](https://www.ncbi.nlm.nih.gov/geo/query/acc.cgi?acc=GSE356645) | Transcripts, morphology images, cell matrices and segmentation |

GEO records are private until their public release date.

### Analysis inputs and analysed objects (Zenodo)

AnnData and SpatialData objects needed to run the notebooks, and the fully analysed objects, are deposited on Zenodo ([10.5281/zenodo.24740958](https://doi.org/10.5281/zenodo.24740958)). The files are under embargo until the embargo date shown on the record. The folder layout inside each archive matches the module folders of this repository.

| Archive | Contents |
|---|---|
| `visium_mouse_model_inputs.tar` | 4 spot-selected Visium AnnData files (input of Visium-mouse-model notebook 01) |
| `visium_mouse_model_analysed.tar` | analysed object `with_plaque.h5ad` |
| `visium_treatment_effect_inputs.tar` | 15 raw Visium AnnData files (input of Visium-treatment-effect notebooks 01, 04) |
| `visium_treatment_effect_analysed.tar` | analysed object `Anndata_all` and cell2location result `sp.h5ad` |
| `visium_hd_plaque_binned.tar` | 4 plaque-binned SpatialData stores `<sample>_Plaque_binned.zarr` (input of VisiumHD notebook 04; Plaque_15um table, plaque polygons and images) |
| `visium_hd_analysed.tar` | analysed objects `Plaque_all_samples.zarr` and `all_samples_15um_harmony_nichedata.h5ad` |
| `xenium_proseg_inputs.tar` | 5 Proseg-segmented SpatialData stores (input of Xenium notebooks 01, 04) |
| `xenium_analysed.tar` | 5 annotated SpatialData stores |
| `CD3_Moab2_<animal>_<scan>.er.qptiff` (5 files) | full-slide CD3/Moab2 immunofluorescence scans of the Xenium animals (input of `Xenium/notebooks/make_crop16_IF.py` for notebook 05) |

The morphology image was removed from the Xenium stores to reduce size; it is available from GEO.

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
- **Xenium:** IF-to-Xenium alignment matrices, cell type colour palette

## Reproducing the Analysis

### Prerequisites

- Conda or Mamba (for environment management)
- Input data downloaded from GEO and Zenodo (see Data Availability above)
- Public reference datasets downloaded (see above)

### Setup

Each module includes a conda environment file. For example:

```bash
conda env create -f Visium-mouse-model/environment.yml
conda activate SpatialData_3.0
```

### Running the notebooks

1. Update the `RAW_DATA_DIR` path in each notebook's configuration cell to point to your local copy of the input data
2. Run notebooks **in numerical order** within each module (later notebooks depend on earlier outputs)
3. Each module README has a **Run order** section that lists which output each notebook reads from the previous one
4. Cross-module dependencies: VisiumHD must be run before Visium-treatment-effect notebook 05 and Xenium notebooks 06, 07 (Xenium notebook 03 calls the interferon-responsive states from published signatures and does not depend on VisiumHD)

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

If you use the analysis code in this repository, please cite the accompanying manuscript (citation details will be added upon publication) and the archived code release:

Code (v1.0.0): https://doi.org/10.5281/zenodo.25606673

If you use the analysis-ready datasets, please also cite the corresponding Zenodo data record:

Data: https://doi.org/10.5281/zenodo.24740958
