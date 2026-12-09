"""Create the 16-bit cropped CD3/Moab2 immunofluorescence images used by 05_annotation_to_IF.ipynb.

Each full-slide scan (``CD3_Moab2_<animal>_<scan>.er.qptiff``, 4 channels, 16-bit) is cut to the
region that covers the Xenium section. The crop windows were located once by template matching
against a downsampled export and are stored below as pixel offsets, so no other file is needed.

Usage
-----
    python make_crop16_IF.py SCAN_DIR OUT_DIR [--samples M13 M2 M5 M6 M9]

``SCAN_DIR`` holds the full-slide ``.er.qptiff`` files. For every sample the script writes
``OUT_DIR/CD3_Moab2_<animal>_<scan>_cropped_16bit.ome.tif`` (lossless, pyramidal OME-TIFF with
channel names and pixel size), which is the folder that ``IMAGE_DIR`` in notebook 05 points to.
"""
import argparse
import os
import time

import numpy as np
import tifffile
import zarr

# animal -> (scan name, offset (y, x) of the crop in the full-resolution scan, crop height, crop width)
CROPS = {
    "M13": ("Scan2", (9612, 8668), 14328, 27528),
    "M2": ("Scan2", (5131, 9275), 23850, 13834),
    "M5": ("Scan1", (2346, 6170), 28572, 13452),
    "M6": ("Scan1", (13174, 4082), 25708, 12918),
    "M9": ("Scan1", (8925, 1000), 14954, 26623),
}
CHANNELS = ["DAPI (color=white)", "Sample AF (color=700)", "Opal 480 MSI", "Opal 520"]
UM_PER_PX = 0.49647


def full_res_array(path):
    """Lazy handle on the full-resolution (C, Y, X) array of a qptiff."""
    series = tifffile.TiffFile(path).series[0]
    z = zarr.open(series.levels[0].aszarr(), mode="r")
    return z if hasattr(z, "shape") else z["0"]


def pyramid(crop, levels=3):
    out = [crop]
    for _ in range(levels):
        a = out[-1]
        h, w = (a.shape[1] // 2) * 2, (a.shape[2] // 2) * 2
        out.append(a[:, :h, :w].reshape(a.shape[0], h // 2, 2, w // 2, 2).mean((2, 4)).astype(np.uint16))
    return out


def make_crop(animal, scan_dir, out_dir):
    scan, (y, x), h, w = CROPS[animal]
    src = os.path.join(scan_dir, f"CD3_Moab2_{animal}_{scan}.er.qptiff")
    dst = os.path.join(out_dir, f"CD3_Moab2_{animal}_{scan}_cropped_16bit.ome.tif")
    t0 = time.time()
    scan_arr = full_res_array(src)
    assert scan_arr.shape[0] == len(CHANNELS), f"{src}: expected {len(CHANNELS)} channels, found {scan_arr.shape[0]}"
    assert 0 <= y and 0 <= x and y + h <= scan_arr.shape[1] and x + w <= scan_arr.shape[2], "crop window outside the scan"
    crop = np.ascontiguousarray(scan_arr[:, y:y + h, x:x + w]).astype(np.uint16, copy=False)
    print(f"[{time.time() - t0:5.0f}s] {animal}: cropped {crop.shape} from {scan_arr.shape}", flush=True)
    levels = pyramid(crop)
    opt = dict(tile=(512, 512), compression="zlib", predictor=True)
    os.makedirs(out_dir, exist_ok=True)
    with tifffile.TiffWriter(dst, bigtiff=True, ome=True) as tw:
        tw.write(levels[0], subifds=3, metadata={
            "axes": "CYX", "Channel": {"Name": CHANNELS},
            "PhysicalSizeX": UM_PER_PX, "PhysicalSizeY": UM_PER_PX,
            "PhysicalSizeXUnit": "µm", "PhysicalSizeYUnit": "µm"}, **opt)
        for a in levels[1:]:
            tw.write(a, subfiletype=1, **opt)
    print(f"[{time.time() - t0:5.0f}s] {animal}: wrote {dst}", flush=True)


if __name__ == "__main__":
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("scan_dir")
    ap.add_argument("out_dir")
    ap.add_argument("--samples", nargs="+", default=list(CROPS), choices=list(CROPS))
    args = ap.parse_args()
    for m in args.samples:
        make_crop(m, args.scan_dir, args.out_dir)
