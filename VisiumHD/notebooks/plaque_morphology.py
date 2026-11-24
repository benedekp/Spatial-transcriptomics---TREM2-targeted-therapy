"""Per-plaque morphology features from the *unexpanded* plaque segmentation.

Used by ``04_plaque_DEG.ipynb`` (Extended Data Fig. 5f). The segmentation repeats
the approach and parameters of ``02_plaque_segmentation.ipynb`` (red-channel
markers < 40 / > 100 from Otsu, chunked random walker with beta = 10, objects
< 100 px removed) but stops *before* the 15 um label expansion, so shape
descriptors reflect the plaque itself and not the expanded region.
"""
from __future__ import annotations

import os
import numpy as np
import pandas as pd


def pixel_to_um_ratio(sdata_zarr: str, sample: str) -> float:
    """Pixel size in um per image pixel.

    2 um divided by the side length (in pixels) of the first 2 um bin polygon of
    ``sample`` (read-only, first row only). Checked on all four samples against
    the nearest-neighbour bin pitch (agreement < 0.1 %).
    """
    import pyarrow.parquet as pq
    import shapely

    f = os.path.join(sdata_zarr, "shapes", f"{sample}_square_002um", "shapes.parquet")
    wkb = pq.ParquetFile(f).read_row_group(0, columns=["geometry"]).column("geometry")[0].as_py()
    xmin, _, xmax, _ = shapely.from_wkb(wkb).bounds
    return 2.0 / (xmax - xmin)


def load_red_channel(sdata_zarr: str, sample: str) -> np.ndarray:
    """Full-resolution red channel (the plaque stain) as a uint8 array.

    Only the ``images`` group is read: other elements of the original SpatialData
    stores are written in a format this environment's ``read_zarr`` cannot parse.
    """
    import spatialdata as sd

    img = sd.read_zarr(sdata_zarr, selection=("images",)).images[f"{sample}_full_image"]["scale0"]
    return img.sel({"c": "r"}).variables["image"].values


def _segment_chunk(chunk, markers_chunk, beta=10, mode="cg"):
    from skimage.segmentation import random_walker

    return random_walker(chunk, markers_chunk, beta=beta, mode=mode)


def parallel_random_walker(image, markers, chunk_size=(512, 512), overlap=50,
                           beta=10, mode="cg", n_jobs=8):
    """Chunked random-walker segmentation (as in ``02_plaque_segmentation``)."""
    from joblib import Parallel, delayed

    height, width = image.shape
    ch, cw = chunk_size
    chunks, mks, coords = [], [], []
    for i in range(0, height, ch - overlap):
        for j in range(0, width, cw - overlap):
            y0, y1, x0, x1 = i, min(i + ch, height), j, min(j + cw, width)
            chunks.append(image[y0:y1, x0:x1])
            mks.append(markers[y0:y1, x0:x1].copy())
            coords.append((y0, y1, x0, x1))
    results = Parallel(n_jobs=n_jobs)(
        delayed(_segment_chunk)(c, m, beta, mode) for c, m in zip(chunks, mks)
    )
    out = np.zeros_like(image)
    for (y0, y1, x0, x1), r in zip(coords, results):
        out[y0:y1, x0:x1] = r
    return out


def segment_plaques(red: np.ndarray, n_jobs: int = 8) -> np.ndarray:
    """Unexpanded plaque label image (0 = background, 1..N = plaques)."""
    from skimage.measure import label
    from skimage.morphology import remove_small_objects

    markers = np.zeros(red.shape, dtype=np.uint)
    markers[red < 40] = 1
    markers[red > 100] = 2
    rw = parallel_random_walker(red, markers, n_jobs=n_jobs)
    return label(remove_small_objects(rw > 1.5, 100))


def compute_morphology(labels: np.ndarray, um_per_px: float, min_shape_px: int = 300) -> pd.DataFrame:
    """Shape descriptors per plaque, indexed by label id.

    Columns: ``area_um2, perimeter_um, circularity, aspect_ratio, solidity,
    centroid_x, centroid_y, touches_border, shape_reliable``.

    Perimeter uses the Crofton estimator; circularity = 4*pi*A / P^2 (capped at 1);
    aspect ratio = major / minor axis of the fitted ellipse; solidity = area /
    convex-hull area. Plaques smaller than ``min_shape_px`` pixels get
    ``shape_reliable = False`` because shape ratios on a few pixels are
    dominated by pixelation.
    """
    from skimage.measure import perimeter_crofton, regionprops

    H, W = labels.shape
    rows = []
    for rp in regionprops(labels):
        y0, x0, y1, x1 = rp.bbox
        a = rp.area * um_per_px ** 2
        per = perimeter_crofton(rp.image, directions=4) * um_per_px
        rows.append(dict(
            label=rp.label,
            area_px=int(rp.area),
            area_um2=a,
            perimeter_um=per,
            circularity=min(1.0, 4 * np.pi * a / per ** 2) if per > 0 else np.nan,
            aspect_ratio=(rp.major_axis_length / rp.minor_axis_length
                          if rp.minor_axis_length > 0 else np.nan),
            solidity=rp.solidity,
            centroid_y=rp.centroid[0],
            centroid_x=rp.centroid[1],
            touches_border=bool(y0 == 0 or x0 == 0 or y1 == H or x1 == W),
            shape_reliable=bool(rp.area >= min_shape_px),
        ))
    return pd.DataFrame(rows).set_index("label")


def decode_cell_id(cell_id: pd.Series) -> pd.Series:
    """Decode a sopa-style plaque id (``aaaaaaab-1``) to an integer.

    The 8 letters a..p are hexadecimal digits 0..f (``aaaaaaab`` -> 1). The
    plaque label id in the segmentation is this value + 1 (verified against
    polygon areas).
    """
    import re

    def f(x):
        m = re.match(r"^([a-p]{8})", str(x))
        return int("".join("0123456789abcdef"[ord(c) - 97] for c in m.group(1)), 16) if m else np.nan

    return cell_id.astype(str).map(f).astype(float)
