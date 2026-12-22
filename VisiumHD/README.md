# Visium HD — Amyloid Plaque Microenvironment Analysis

Spatial transcriptomics analysis of TREM2-related Alzheimer's disease biology in mouse brain using 10x Visium HD. The analysis characterises amyloid plaque microenvironments across 4 sagittal brain sections (2 treated, 2 control), mapping microglia activation states and treatment-induced transcriptomic changes at 2 µm resolution.

## External Inputs

The following data must be available to run the pipeline from scratch:

| Input | Description |
|---|---|
| Space Ranger outputs | 10x Visium HD Space Ranger output directories (2 µm bins) for 4 samples (NCBI GEO) |
| IF full-resolution images | Immunofluorescence TIFF images for plaque detection (NCBI GEO, microscope images) |
| `gene_enblID.txt` | ENSEMBL-to-gene-name mapping (78,299 mouse genes) |
| `sc_reference/` | Allen Brain Cell Atlas single-cell RNA-seq reference (chunked h5ad + metadata.csv) |
| `Banksy_py/` | BANKSY spatial domain detection package (https://github.com/prabhakarlab/Banksy_py, commit `902bb75`), used by notebook 08; not installable from PyPI, see below |
| `<sample>_Plaque_binned.zarr` | the 4 plaque-binned SpatialData stores read by notebook 04 (`visium_hd_plaque_binned.tar` on Zenodo; extract into `output/`, see Notes) |

**BANKSY.** Notebook 08 imports `banksy` and `banksy_utils` from a clone of the BANKSY repository (we used commit `902bb75`, 2 Aug 2024), which is not part of the conda environment:

```bash
git clone https://github.com/prabhakarlab/Banksy_py.git
git -C Banksy_py checkout 902bb75
export PYTHONPATH="$PWD/Banksy_py:$PYTHONPATH"   # before starting Jupyter, in the same shell
```

**Data availability.** Sequencing data, Space Ranger outputs and IF microscope images: [GSE356751](https://www.ncbi.nlm.nih.gov/geo/query/acc.cgi?acc=GSE356751) at NCBI GEO. The GEO files are named `<sample>_<file>`; notebook 01 expects the standard Space Ranger folder layout (`spaceRanger_data/<sample>/`) and `IF_fullres/<sample>.tif`, so the files need to be arranged accordingly. Analysed objects (`Plaque_all_samples.zarr`, `all_samples_15um_harmony_nichedata.h5ad`): `visium_hd_analysed.tar` on Zenodo ([10.5281/zenodo.24740958](https://doi.org/10.5281/zenodo.24740958)).

## Notebook Pipeline

Notebooks are numbered sequentially. Each notebook reads outputs from previous steps.

```
01 → 02 → 03 → 04 → 05 → 06
                 ↓
                 04 → 07
                 ↓
                 08 → 09 → 10 → 11
```

| Notebook | Description | Environment | Figures |
|---|---|---|---|
| `01_generate_spatialdata` | Load Space Ranger + IF images into SpatialData zarr (2 µm bins; 16 µm bins for BANKSY) | SpatialData_3.0 | — |
| `02_plaque_segmentation` | Amyloid plaque detection via random walker | SpatialData_3.0 | Fig 4a |
| `03_plaque_binning` | Aggregate 2 µm bins within 15 µm-expanded plaque regions | sopa_pynb | — |
| `04_plaque_DEG` | Leiden clustering of plaque niches, Wilcoxon DEG, plaque area (µm²) LME, plaque morphology per niche | SpatialData_3.0 | Fig 4b–d, ExtData 5a–c, 5f |
| `05_pseudobulk` | Pseudobulk DESeq2 (treated vs control per niche) | SpatialData_3.0 | Fig 4f, ExtData 5g |
| `06_plaque_GSEA` | GSEA prerank + Louvain functional pathway grouping | SpatialData_3.0 | Fig 4g, ExtData 5h |
| `07_cell2location` | Cell2location deconvolution + microglia abundance LME | SpatialData_3.0 | Fig 4e, ExtData 5d–e |
| `08_banksy_region_annotation` | BANKSY spatial domain detection on 16 µm bins | SpatialData_3.0 | — |
| `09_banksy_to_region` | Map BANKSY domains to anatomical brain regions, transfer to plaque data | sopa_pynb | — |
| `10_plaque_DEG_harmony` | Harmony batch correction by brain region, re-clustering | sopa_pynb | ExtData 5i–k |
| `11_pseudobulk_harmony` | Pseudobulk DESeq2 on Harmony-corrected clusters | sopa_pynb | ExtData 5l |

**Notes**

- Notebooks 02 and 03 are run sample by sample (set `sample` in the notebook and check the result visually; four samples). Notebook 03 writes the plaque table into `output/sdata/<sample>.zarr`, which notebook 09 reads.
- **Two ways to run from notebook 04 onwards.**
  - *Exact reproducibility (recommended for the published figures):* use the frozen plaque-binned stores deposited on Zenodo (`visium_hd_plaque_binned.tar`). Extract it into `output/` so that the four `<sample>_Plaque_binned.zarr` stores are in `output/sdata/`; notebook 04 reads them as is. They hold the 5,660 plaques behind all results from notebook 04 onwards, and starting from them reproduces the published UMAP, clusters and marker genes exactly.
  - *Re-running 02 and 03 yourself:* the segmentation and binning can be regenerated from the raw data with the same method, and notebooks 09–11 use the resulting `output/sdata/<sample>.zarr` written by notebook 03 (5,238 plaques in the Harmony analysis). Plaque segmentation and binning are sensitive to small software and parameter differences: in our re-run 5,302 of the 5,660 plaques were obtained (identical counts for the shared plaques, slightly different plaque set), so a clustering started from a fresh 02/03 run is expected to differ in detail from the published one. Notebook 04 reads the `<sample>_Plaque_binned.zarr` name; to use a fresh 03 output instead, point the load in notebook 04 (cell 7) at `<sample>.zarr` (not tested end to end).
- `notebooks/plaque_morphology.py` is a helper module imported by `04_plaque_DEG` (ExtData 5f). It re-segments the plaques without the 15 µm expansion and computes shape descriptors; it does not need to be run directly.
- The plaque tables store polygon area in image pixels². Notebooks 04 and 07 convert it to µm² using the per-sample pixel size (2 µm divided by the side length of a 2 µm bin polygon, in pixels). The original value is kept as `area_px2`; figures and statistics use `area_um2`, the area of the 15 µm-expanded plaque region.

### Run order

The notebooks form the graph shown above, not a single line. Everything is written to and read from `output/` (`output/sdata/`, `output/adata/`, `output/Pseudobulk_DEGs/`, `output/banksy_regions/`):

1. `01` writes `output/sdata/<sample>.zarr` (2 µm bins plus the IF image) and `output/sdata/<sample>_16um_binned.zarr` (16 µm bins) for the four samples.
2. `02` and `03` are run once per sample and update `output/sdata/<sample>.zarr` (plaque segmentation, then the plaque table `Plaque_15um`).
3. `04` reads `output/sdata/<sample>_Plaque_binned.zarr` (the deposited plaque-binned stores, see Notes) and writes `output/adata/all_samples_15um_raw`, `output/adata/all_samples_15um` and `output/sdata/Clustered/Plaque_all_samples.zarr`.
4. `05` reads the two `output/adata/all_samples_15um*` objects and writes `output/Pseudobulk_DEGs/bulk_cluster<k>_treatment_vs_control.csv`; `06` reads the `cluster1` table. These tables are also read by Visium-treatment-effect notebook 05 and Xenium notebooks 06 and 07.
5. `07` reads `Plaque_all_samples.zarr` and the `output/adata/` objects of `04` and writes the cell2location results to `output/cell2loc/`.
6. `08` needs only the 16 µm stores of `01`. It writes `output/banksy_regions/banksy_niche_merged_<setting>.csv`; `09` reads the `uniform_pc50_nc0.80_r0.25` table, adds the region annotation to the plaques of `output/sdata/<sample>.zarr` and writes `output/sdata/<sample>_Plaque_niches.zarr`.
7. `10` reads the `Plaque_niches.zarr` stores and writes `output/adata/all_samples_15um_{raw,harmony}_nichedata.h5ad`; `11` reads these and writes `output/Pseudobulk_DEGs/harmony/`.

## Environments

Two conda environments are used. YAML files for exact reproduction are in `environments/`.

| Environment | Notebooks | Key packages |
|---|---|---|
| **SpatialData_3.0** | 01, 04, 05, 06, 07, 08 | spatialdata 0.5.0, scanpy 1.11.0, gseapy, pydeseq2, cell2location, statsmodels |
| **sopa_pynb** | 02, 03, 09, 10, 11 | sopa 2.2.1, spatialdata 0.7.2, scanpy 1.11.5, zarr 3.1.5, harmonypy |

```bash
conda env create -f environments/SpatialData_3.0.yml
conda env create -f environments/sopa_pynb.yml
```

The environment files are exports from the Linux x86-64 system on which the analysis was run (exact package builds). They are intended for Linux x86-64; on other platforms, install the packages listed in them at the stated versions.

## Samples

| Sample ID | Mouse | Condition |
|---|---|---|
| H1-G2NKVG7_A1_M02 | M02 | Treated (P1AG4524) |
| H1-G2NKVG7_D1_M09 | M09 | Control (PD47PGLALA) |
| H1-NYGY6XZ_A1_M13 | M13 | Treated (P1AG4524) |
| H1-NYGY6XZ_D1_M20 | M20 | Control (PD47PGLALA) |
