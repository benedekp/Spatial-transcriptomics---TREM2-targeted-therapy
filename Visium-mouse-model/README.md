# Visium Mouse Model — Plaque Microenvironment Analysis

Spatial transcriptomic characterisation of amyloid plaque microenvironments in 7-month-old APPswe-PS2 transgenic mice using 10x Genomics Visium (standard resolution). This analysis contributes to Figure 2 and Extended Data Figure 2 of the manuscript.

## Study design

- **Samples:** 4 sagittal brain sections from untreated 7-month-old female APPswe-PS2 mice
- **Platform:** 10x Genomics Visium Spatial Gene Expression
- **Spots retained after QC:** 7,303 across 4 samples

## Repository structure

```
Visium-mouse-model/
├── environment.yml          # Conda environment (SpatialData_3.0)
├── Data/
│   ├── metadata.tsv         # Sample-level annotations
│   └── IF_plaque/           # IF-derived plaque area per Visium spot (4 samples)
└── notebooks/
    ├── 01_QC_Filtering.ipynb
    ├── 02_Normalization_HVG.ipynb
    ├── 03_BatchCorrection_Clustering.ipynb
    ├── 04_Annotation_Validation.ipynb
    ├── 05_IF_Plaque_Integration.ipynb
    ├── 06_Pseudobulk_DEG.ipynb
    ├── 07_GSEA.ipynb
    └── 08_PIG_robustness.ipynb
```

## Pipeline overview

| Notebook | Description | Figures |
|---|---|---|
| 01 | QC filtering (sample-adaptive thresholds) | ExtData 2a |
| 02 | Normalization, HVG selection (4,527 genes) | — |
| 03 | Harmony batch correction, Leiden clustering | — |
| 04 | Brain region annotation (26 clusters → 10 regions) | Fig 2a, 2b; ExtData 2c, 2d |
| 05 | IF plaque area integration, gene–plaque correlation | Fig 2c; ExtData 2b, 2e |
| 06 | DESeq2 pseudobulk DEG, volcano plot, PIG heatmap | Fig 2e, 2f |
| 07 | GSEA, functional pathway grouping | Fig 2h; ExtData 2g |
| 08 | PIG signature robustness (subsampling, ≥90% recovery filter), overlap with published PIG lists, LOOCV | Fig 2g; ExtData 2f |

### Run order

Run the notebooks in numerical order (01 → 08); each one reads the output of the previous step from `output/`:

`01` → `output/intermediate/filtered_<sample>.h5ad` → `02` → `normalized_hvg.h5ad` → `03` → `clustered.h5ad` → `04` → `annotated.h5ad` → `05` → `with_plaque.h5ad` → `06` → `output/results/bulk_untreated_3_{max,mean,min}_vs_Noplaque.csv`.

Notebook 07 (GSEA) reads the `max` table from `06`; notebook 08 (PIG robustness) reads `with_plaque.h5ad` and the same `max` table. Notebook 05 also reads the IF plaque-area tables in `Data/IF_plaque/`. The sheets of Supplementary Table 2 are the tables written to `output/results/` (DE tables of `06`, GSEA tables of `07`, `PIG_robustness.csv` of `08`). This module does not depend on the other modules. To skip the early steps, start from the deposited `with_plaque.h5ad` (see below).

## External data dependencies

The notebooks require Napari-filtered Visium AnnData files (h5ad) as starting input for notebook 01.

- **Inputs:** `visium_mouse_model_inputs.tar` on Zenodo ([10.5281/zenodo.24740958](https://doi.org/10.5281/zenodo.24740958)). Extract it so that `Anndata/Spotselect/` sits inside the directory set as `RAW_DATA_DIR` in the notebooks.
- **Analysed object:** `visium_mouse_model_analysed.tar` contains `with_plaque.h5ad` (output of notebook 05); place it in `output/intermediate/` to start at notebook 06.
- **Sequencing data and Space Ranger outputs:** [GSE356309](https://www.ncbi.nlm.nih.gov/geo/query/acc.cgi?acc=GSE356309) at NCBI GEO.

Paths in the notebooks should be updated to match your local setup.

## Environment setup

```bash
conda env create -f environment.yml
conda activate SpatialData_3.0
python -m ipykernel install --user --name SpatialData_3.0 --display-name "SpatialData_3.0"
```

All notebooks use the `SpatialData_3.0` kernel. Key packages: Scanpy 1.11.0, pyDESeq2 0.5.0, GSEApy 1.1.8, NetworkX 3.4.2. All stochastic operations use `seed=42`.
