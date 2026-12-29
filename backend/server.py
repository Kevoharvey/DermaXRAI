"""DermaXRAI backend: HTTP API between the Android app and the skin-disease classifier.

The app sends one photo to `POST /predict` (the raw image bytes as the request body) and
gets the most likely classes back as JSON, with the generic medicines approved for the top
class (looked up in `medicine/`, built by section 22 of the notebook). The model code is
`model/dermaxrai_predictor.py`.

Privacy: the app tells users their photo is analysed and never stored. The image is only
held in memory for the request; it is never written to disk, and the logs hold no image
data and no prediction.

Run from the repository root:
    pip install -r backend/requirements.txt
    python backend/server.py --host 0.0.0.0 --port 8000

Configuration (command-line flags take priority over environment variables):
    DERMAXRAI_WEIGHTS         weight files, separated by commas (default: the two final models in model/)
    DERMAXRAI_DEVICE          auto, cpu, cuda or mps (default: auto = cuda, else mps, else cpu)
    DERMAXRAI_MAX_UPLOAD_MB   largest accepted image in MB (default: 15)

Research model, not a medical diagnosis.
"""
import argparse
import csv
import logging
import os
import sys
import threading
import time
import uuid
from contextlib import asynccontextmanager
from pathlib import Path

from fastapi import FastAPI, HTTPException, Query, Request
from PIL import Image, UnidentifiedImageError
from starlette.concurrency import run_in_threadpool

REPO_ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(REPO_ROOT / "model"))
from dermaxrai_predictor import DermaXRAIPredictor  # noqa: E402

DEFAULT_WEIGHTS = [
    REPO_ROOT / "model" / "convnext_base_22k_cleandata_v2_model.pth",
    REPO_ROOT / "model" / "convnext_base_22k_cleandata_noyt_v2_model.pth",
]
DEFAULT_MAX_UPLOAD_MB = 15
MEDICINE_DIR = REPO_ROOT / "medicine"

DISCLAIMER = "Research model, not a medical diagnosis. Consult a dermatologist."
MEDICINE_DISCLAIMER = ("Generic medicines approved for this condition in repoDB. General information, "
                       "not a prescription: ask a doctor or pharmacist before using any medicine.")

log = logging.getLogger("dermaxrai")


def weights_from_env():
    value = os.environ.get("DERMAXRAI_WEIGHTS", "").strip()
    if not value:
        return DEFAULT_WEIGHTS
    return [Path(part.strip()) for part in value.split(",") if part.strip()]


def load_predictor(weight_files, device):
    missing = [str(path) for path in weight_files if not Path(path).is_file()]
    if missing:
        raise FileNotFoundError(
            "Weight file(s) not found: " + ", ".join(missing)
            + ". Put the .pth files there, or pass --weights / set DERMAXRAI_WEIGHTS."
        )
    log.info("Loading %d model(s) on %s ...", len(weight_files), device)
    started = time.perf_counter()
    predictor = DermaXRAIPredictor(weight_files, device=device)
    log.info("Loaded %s in %.1f s", ", ".join(predictor.model_names), time.perf_counter() - started)
    for warning in predictor.load_warnings:
        log.warning(warning)
    return predictor


def display_name(label):
    return label[:1].upper() + label[1:]


def load_medicines(folder):
    """Disease label -> generic medicines, from the tables built by notebook section 22.

    Returns None (and the API answers `"medicines": null`) when the tables are missing.
    """
    rows_path = Path(folder) / "disease_medicines.csv"
    summary_path = Path(folder) / "disease_medicine_summary.csv"
    if not (rows_path.is_file() and summary_path.is_file()):
        log.warning("Medicine tables not found in %s; predictions will have no medicines", folder)
        return None
    table = {}
    with summary_path.open(newline="", encoding="utf-8") as file:
        for row in csv.DictReader(file):
            table[row["label"]] = {"items": [], "note": row["note"]}
    with rows_path.open(newline="", encoding="utf-8") as file:
        for row in csv.DictReader(file):  # rows are sorted exact, related, broader within a label
            entry = table.setdefault(row["label"], {"items": [], "note": ""})
            entry["items"].append({"generic_name": row["generic_name"], "scope": row["scope"]})
    return table


def medicines_for(table, label):
    """The generic medicines for one predicted label, most specific matches first."""
    if table is None:
        return None
    entry = table.get(label, {"items": [], "note": "No medicine table entry for this label."})
    return {"label": label, "items": entry["items"], "note": entry["note"], "disclaimer": MEDICINE_DISCLAIMER}


def create_app(predictor=None, weights=None, device=None, max_upload_mb=None, medicine_dir=None):
    """Build the API. Pass `predictor` to skip loading weights (used by the tests)."""
    if max_upload_mb is None:
        max_upload_mb = float(os.environ.get("DERMAXRAI_MAX_UPLOAD_MB", DEFAULT_MAX_UPLOAD_MB))
    max_bytes = int(max_upload_mb * 1024 * 1024)

    @asynccontextmanager
    async def lifespan(app):
        app.state.predictor = predictor if predictor is not None else load_predictor(
            weights or weights_from_env(), device or os.environ.get("DERMAXRAI_DEVICE", "auto"))
        # One prediction at a time: PyTorch already uses every CPU core for a single image,
        # and parallel requests would only add memory use.
        app.state.lock = threading.Lock()
        app.state.medicines = load_medicines(medicine_dir or MEDICINE_DIR)
        yield

    app = FastAPI(
        title="DermaXRAI API",
        version="1.0.0",
        description="Skin-disease classifier for the DermaXRAI Android app. " + DISCLAIMER,
        lifespan=lifespan,
    )

    @app.get("/health")
    def health(request: Request):
        state = request.app.state
        return {
            "status": "ok",
            "models": state.predictor.model_names,
            "device": str(getattr(state.predictor, "device", "unknown")),
            "classes": state.predictor.class_names,
            "medicines_loaded": state.medicines is not None,
        }

    @app.post(
        "/predict",
        openapi_extra={"requestBody": {
            "required": True,
            "description": "The image file itself (JPEG, PNG or WebP) as the request body.",
            "content": {"image/*": {"schema": {"type": "string", "format": "binary"}}},
        }},
        responses={400: {"description": "Not a readable image"}, 413: {"description": "Image too large"},
                   415: {"description": "Sent as a form instead of raw bytes"}},
    )
    async def predict(request: Request, top_k: int = Query(3, ge=1, le=20)):
        """Classify one skin photo. Returns the `top_k` most likely classes."""
        # Any content type is accepted (curl --data-binary sends a form type by default);
        # only a multipart form is refused, because its body is not the image itself.
        if request.headers.get("content-type", "").startswith("multipart/"):
            raise HTTPException(415, "Send the image bytes as the request body, not as a form.")

        declared = request.headers.get("content-length")
        if declared and declared.isdigit() and int(declared) > max_bytes:
            raise HTTPException(413, f"Image is larger than {max_upload_mb:g} MB.")
        data = bytearray()
        async for chunk in request.stream():
            data += chunk
            if len(data) > max_bytes:
                raise HTTPException(413, f"Image is larger than {max_upload_mb:g} MB.")
        if not data:
            raise HTTPException(400, "The request body is empty; send an image.")

        state = request.app.state
        scan_id = uuid.uuid4().hex[:8].upper()
        started = time.perf_counter()

        def run():
            with state.lock:
                return state.predictor.predict(bytes(data), top_k=top_k)

        try:
            result = await run_in_threadpool(run)
        except (UnidentifiedImageError, Image.DecompressionBombError) as error:
            raise HTTPException(400, "This file is not a supported image (use JPEG, PNG or WebP).") from error
        except (OSError, SyntaxError) as error:  # truncated or corrupt image data
            raise HTTPException(400, "The image could not be read; it may be damaged or incomplete.") from error

        log.info("scan %s: %.2f s", scan_id, time.perf_counter() - started)
        return {
            "scan_id": scan_id,
            "predictions": [{**item, "display_name": display_name(item["label"])}
                            for item in result["predictions"]],
            "models": result["models"],
            "warnings": result["warnings"],
            "disclaimer": DISCLAIMER,
            # Only for the top class: the lookup follows the single most likely disease.
            "medicines": medicines_for(state.medicines, result["predictions"][0]["label"]),
        }

    return app


app = create_app()  # for `uvicorn server:app`; weights load when the server starts


def main():
    parser = argparse.ArgumentParser(description="DermaXRAI backend server")
    parser.add_argument("--host", default="0.0.0.0", help="0.0.0.0 lets phones on the same network connect")
    parser.add_argument("--port", type=int, default=8000)
    parser.add_argument("--weights", nargs="+", type=Path, help="weight files (default: DERMAXRAI_WEIGHTS or the final models)")
    parser.add_argument("--device", help="auto, cpu, cuda or mps")
    parser.add_argument("--max-upload-mb", type=float)
    arguments = parser.parse_args()

    import uvicorn
    uvicorn.run(
        create_app(weights=arguments.weights, device=arguments.device, max_upload_mb=arguments.max_upload_mb),
        host=arguments.host, port=arguments.port, log_config=None,
    )


if __name__ == "__main__":
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
    main()
