# Visium Treatment Effect — Bone Marrow Transplant Study

Spatial transcriptomic analysis of anti-TREM2 treatment effects in bone marrow transplant APPswe-PS2 transgenic mice using 10x Genomics Visium CytAssist. This analysis contributes to Figure 3, Extended Data Figures 3, 4 and 6 of the manuscript.

## Study design

- **Samples:** 15 FFPE sagittal brain sections from 8-month-old APPswe-PS2 mice (18 processed, 15 retained after QC)
- **Treatment groups:** P1AG4524 (treated, n = 8) vs PD47PGLALA (control, n = 7), all at 60 mg/kg
- **Platform:** 10x Genomics Visium CytAssist
- **Spots retained after QC:** 53,224 across 15 samples

## Repository structure

```
Visium-treatment-effect/
├── environment.yml          # Conda environment (SpatialData_3.0)
├── Data/
│   └── IF_plaque/           # IF-derived plaque area per Visium spot (15 samples)
└── notebooks/
    ├── 01_Preprocessing_Clustering.ipynb
    ├── 02_Pseudobulk_DEG.ipynb
    ├── 03_GSEA.ipynb
    ├── 04_Deconvolution.ipynb
    └── 05_Signature_Scoring.ipynb
```

## Pipeline overview

| Notebook | Description | Figures |
|---|---|---|
| 01 | QC filtering, normalization, Leiden clustering (14 clusters → 9 regions) | Fig 3c; ExtData 3a |
| 02 | Batch assessment (permutation test, kBET), pseudobulk DESeq2 DEG | Fig 3b, 3d; ExtData 3b, 3c, 3e |
| 03 | GSEA preranked (GO Biological Process 2023), all-region and per-region | ExtData 3d |
| 04 | Cell2location deconvolution (PS2APP scRNA-seq reference, GSE181786) | Fig 3e; ExtData 3f, 4 |
| 05 | VisiumHD-derived upregulated signature scoring, effect size analysis | Fig 4h; ExtData 6 |

### Run order

Run the notebooks in numerical order (01 → 05):

- `01` writes `output/anndata/Anndata_all`, which `02`, `04` and `05` read.
- `02` writes the pseudobulk DE tables to `output/csv/`; `03` (GSEA) reads them.
- `04` writes the cell2location results to `output/cell2loc/` (`reference_signatures/`, `cell2location_map/sp.h5ad`).
- `05` also reads the VisiumHD pseudobulk table `VisiumHD/output/Pseudobulk_DEGs/bulk_cluster1_treatment_vs_control.csv`, so **VisiumHD notebook 05 must be run before Visium-treatment-effect notebook 05**.

Notebooks 02 and 05 read the IF plaque-area tables in `Data/IF_plaque/`. To skip the early steps, start from the deposited `Anndata_all` and `sp.h5ad` (see below).

## External data dependencies

The notebooks require the following inputs not included in this repository:

| Input | Used by | Description |
|---|---|---|
| Raw Visium AnnData (`V43*.h5ad`, 15 files) | NB 01, 04 | Per-sample AnnData (Zenodo, `visium_treatment_effect_inputs.tar`) |
| PS2APP scRNA-seq (GSE181786) | NB 04 | Single-cell reference for cell2location deconvolution |
| VisiumHD DEG table | NB 05 | `bulk_cluster1_treatment_vs_control.csv`, produced by VisiumHD notebook 05 |

- **Inputs and analysed objects:** Zenodo ([10.5281/zenodo.24740958](https://doi.org/10.5281/zenodo.24740958)): `visium_treatment_effect_inputs.tar` (raw AnnData) and `visium_treatment_effect_analysed.tar` (`Anndata_all` and cell2location `sp.h5ad`, to start at notebook 02).
- **Sequencing data, Space Ranger outputs and IF microscope images:** [GSE356693](https://www.ncbi.nlm.nih.gov/geo/query/acc.cgi?acc=GSE356693) at NCBI GEO.

IF-derived plaque area measurements are included in `Data/IF_plaque/`. Paths in the notebooks reference the original analysis directory and should be updated to match your local setup.

## Environment setup

```bash
conda env create -f environment.yml
conda activate SpatialData_3.0
python -m ipykernel install --user --name SpatialData_3.0 --display-name "SpatialData_3.0"
```

The environment files are exports from the Linux x86-64 system on which the analysis was run (exact package builds). They are intended for Linux x86-64; on other platforms, install the packages listed in them at the stated versions.

All notebooks use the `SpatialData_3.0` kernel. Key packages: Scanpy 1.11.0, pyDESeq2 0.5.0, GSEApy 1.1.8, cell2location 0.1.4, scib-metrics 0.6.0. All stochastic operations use `seed=42`.
