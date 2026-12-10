# Part 1. File: `backend/server.py`

## Purpose

- **Role:** the HTTP server between the Android app and the skin-disease model.
- **`POST /predict`:** the app sends one photo; the server passes the bytes to the model and returns the most likely
  diseases as JSON.
- **`GET /health`:** reports whether the model is loaded.

| | |
|---|---|
| Responsibility | Receive an image over HTTP, validate it, run the model, return a JSON answer |
| Depends on | `model/dermaxrai_predictor.py` (class `DermaXRAIPredictor`), FastAPI, Starlette, Pillow, Uvicorn |
| Used by | The Android app (`core/data/remote/DermaApi.kt`, Part 9) and the tests (`backend/test_server.py`, Part 2) |
| Started by | `python backend/server.py` (the `main()` function) or `uvicorn server:app` |

The file has four layers:

1. **Configuration helpers:** `weights_from_env`, `load_predictor`, `display_name`.
2. **Application factory:** `create_app`, which defines the two endpoints.
3. **Module-level `app`:** the object Uvicorn serves.
4. **Command-line entry point:** `main`.

---

## Code walkthrough

### 1. Lines 1–20 — Module docstring

```python
"""DermaXRAI backend: HTTP API between the Android app and the skin-disease classifier.

The app sends one photo to `POST /predict` (the raw image bytes as the request body) and
gets the most likely classes back as JSON. The model code is `model/dermaxrai_predictor.py`.

Privacy: the app tells users their photo is analysed and never stored. The image is only
held in memory for the request; it is never written to disk, and the logs hold no image
data and no prediction.

Run from the repository root:
    pip install -r backend/requirements.txt
    python backend/server.py --host 0.0.0.0 --port 8000

Configuration (command-line flags take priority over environment variables):
    DERMAXRAI_WEIGHTS         weight files, separated by commas (default: the two final models in model/)
    DERMAXRAI_DEVICE          auto, cpu, cuda or mps (default: auto = cuda if available, else cpu)
    DERMAXRAI_MAX_UPLOAD_MB   largest accepted image in MB (default: 15)

Research model, not a medical diagnosis.
"""
```

- **Explanation:** A triple-quoted string at the top of a module is its *docstring*. It documents the API contract,
  the privacy promise, how to start the server and the three environment variables.
- **How it works:** Python stores it in `server.__doc__`; it is not executed. Tools such as `help(server)` print it.
- **Why:** The privacy statement is a design rule the rest of the file follows: the image is kept in a
  `bytearray` in memory (line 129), and the log line (line 152) records only an ID and a duration.
- **Interaction:** The Android onboarding screens promise the same thing to the user (`TransparencyPage.kt`, Part 10).
- **Note:** The docstring lists `mps` (Apple GPU) as a device. The value is passed to `torch.device`, so `mps` works
  when given explicitly, but `auto` only chooses between `cuda` and `cpu` (Part 3, line 122).

### 2. Lines 21–29 — Standard-library imports

```python
import argparse
import logging
import os
import sys
import threading
import time
import uuid
from contextlib import asynccontextmanager
from pathlib import Path
```

| Module | Used for |
|---|---|
| `argparse` | Parsing `--host`, `--port`, `--weights`, `--device`, `--max-upload-mb` in `main()` |
| `logging` | The `dermaxrai` logger: model loading and per-scan timing |
| `os` | Reading the three `DERMAXRAI_*` environment variables |
| `sys` | `sys.path.insert` so `dermaxrai_predictor` can be imported from `model/` |
| `threading` | `threading.Lock`, which lets only one prediction run at a time |
| `time` | `time.perf_counter()`, a high-resolution clock for measuring durations |
| `uuid` | A random ID for each scan |
| `asynccontextmanager` | Turns the `lifespan` generator into FastAPI's startup/shutdown hook |
| `Path` | Object-oriented file paths that work on Windows, macOS and Linux |

- **Why:** All are standard library, so they add no installation step.

### 3. Lines 31–33 — Third-party imports

```python
from fastapi import FastAPI, HTTPException, Query, Request
from PIL import Image, UnidentifiedImageError
from starlette.concurrency import run_in_threadpool
```

- **Explanation:**
  - `FastAPI`: builds the web application.
  - `HTTPException`: returns an HTTP error with a message.
  - `Query`: declares and validates a URL query parameter.
  - `Request`: gives access to headers and the raw body.
  - `Image` (for `Image.DecompressionBombError`) and `UnidentifiedImageError` from Pillow: the exceptions raised by
    unreadable images.
  - `run_in_threadpool`: runs blocking code on a worker thread.
- **How it works:**
  - FastAPI is built on Starlette, an ASGI (Asynchronous Server Gateway Interface) toolkit.
  - An ASGI server such as Uvicorn runs an event loop and calls the application for each request.
  - Code that blocks the loop (like a 0.2-second neural-network forward pass) would freeze every other request, so it
    is moved to a thread pool.
- **Interaction:** The Pillow exceptions come from `load_image` in `dermaxrai_predictor.py` (Part 3).

### 4. Lines 35–37 — Making the model package importable

```python
REPO_ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(REPO_ROOT / "model"))
from dermaxrai_predictor import DermaXRAIPredictor  # noqa: E402
```

- **Explanation:** Finds the repository root and adds `model/` to Python's module search path, then imports the
  predictor class.
- **How it works:**
  - `__file__` is this file's path; `.resolve()` makes it absolute and follows symbolic links.
  - `.parent` is `backend/`; `.parent.parent` is the repository root.
  - `sys.path` is the list of folders Python searches on `import`; inserting at index 0 gives `model/` the highest
    priority.
- **Why:** `model/` is not an installed package. This lets the server run from any working directory without
  `pip install`. `# noqa: E402` silences the linter rule "import not at top of file", which this deliberately breaks.
- **Interaction:** Makes `dermaxrai_predictor` importable for `test_server.py` too, because that file imports
  `server` first (Part 2, line 8).
- **Example:** With the repo at `/home/u/DermaXRAI`, `REPO_ROOT` is `/home/u/DermaXRAI` and
  `/home/u/DermaXRAI/model` is searched first.

### 5. Lines 39–45 — Constants

```python
DEFAULT_WEIGHTS = [
    REPO_ROOT / "model" / "convnext_base_22k_v1_model.pth",
    REPO_ROOT / "model" / "convnext_base_22k_cap16_v1_model.pth",
]
DEFAULT_MAX_UPLOAD_MB = 15

DISCLAIMER = "Research model, not a medical diagnosis. Consult a dermatologist."
```

- **Explanation:** The two default checkpoints form the deployed ensemble; uploads above 15 MB are refused; every
  response carries a disclaimer.
- **How it works:** The `/` operator on `Path` objects joins path parts.
- **Why:**
  - These two ConvNeXt-Base models were the best pair on validation (`model/convnext_experiments.md`).
  - Their averaged prediction scored 0.6152 accuracy and 0.5671 macro F1.
  - The weight files are not in git, so they must be copied into `model/` or passed with `--weights`.
- **Interaction:** The checkpoint format is written by `fit_convnext` in the notebook (Part 6) and read by
  `DermaXRAIPredictor.__init__` (Part 3).

### 6. Line 47 — Logger

```python
log = logging.getLogger("dermaxrai")
```

- **Explanation:** Creates (or fetches) a named logger.
- **How it works:** Loggers form a tree by name. Messages go to the handlers configured by `logging.basicConfig`
  (line 185). If the server is imported by Uvicorn instead, the messages follow Uvicorn's or Python's defaults.
- **Why:** A named logger lets the output be filtered or redirected separately from library logs.

### 7. Lines 50–54 — `weights_from_env()`

```python
def weights_from_env():
    value = os.environ.get("DERMAXRAI_WEIGHTS", "").strip()
    if not value:
        return DEFAULT_WEIGHTS
    return [Path(part.strip()) for part in value.split(",") if part.strip()]
```

- **Explanation:** Returns the weight files to load: those listed in `DERMAXRAI_WEIGHTS`, or the defaults.
- **How it works:**
  - `os.environ.get(name, "")` returns the variable or an empty string; `.strip()` removes spaces and newlines.
  - The list comprehension splits on commas, trims each part and drops empty parts.
  - **Example:** `"a.pth, ,b.pth,"` becomes `[Path("a.pth"), Path("b.pth")]`.
- **Why:** Environment variables configure a server without changing code, which suits Docker or a cloud host.
- **Interaction:** Called in `lifespan` (line 86) only when neither `predictor` nor `weights` was passed.

### 8. Lines 57–70 — `load_predictor(weight_files, device)`

```python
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
```

- **Explanation:** Checks that every weight file exists, loads them into a `DermaXRAIPredictor`, logs how long that
  took and any warnings, and returns the predictor.
- **How it works:**
  - Line 58 collects every path for which `Path.is_file()` is false.
  - Lines 59–63 stop the server with one message listing all missing files and the two ways to fix it.
  - Line 64 uses lazy `%` formatting: the logger formats the string only if the message is actually emitted.
  - Lines 65–67 time the load with `perf_counter()`, a monotonic clock that is not affected by system clock changes.
  - Lines 68–69 log each warning from the predictor, for example an unknown file hash (Part 3, line 129).
- **Why:** Loading two 350 MB models takes seconds. Doing it once at startup, and failing early with a clear message,
  is better than failing on the first user request.
- **Interaction:** Calls `DermaXRAIPredictor` (Part 3) and reads its `model_names` and `load_warnings` attributes.

### 9. Lines 73–74 — `display_name(label)`

```python
def display_name(label):
    return label[:1].upper() + label[1:]
```

- **Explanation:** Capitalises the first letter of a label, leaving the rest unchanged.
- **How it works:** `label[:1]` is the first character (or `""` for an empty string, so it never fails), `.upper()`
  capitalises it, and `label[1:]` is the rest.
- **Why:** Python's `str.capitalize()` would lowercase the remaining letters; slicing keeps them as they are.
- **Example:** `display_name("basal cell carcinoma")` returns `"Basal cell carcinoma"`. The test on line 57 of
  `test_server.py` checks exactly this.

### 10. Lines 77–81 — `create_app(...)` and the upload limit

```python
def create_app(predictor=None, weights=None, device=None, max_upload_mb=None):
    """Build the API. Pass `predictor` to skip loading weights (used by the tests)."""
    if max_upload_mb is None:
        max_upload_mb = float(os.environ.get("DERMAXRAI_MAX_UPLOAD_MB", DEFAULT_MAX_UPLOAD_MB))
    max_bytes = int(max_upload_mb * 1024 * 1024)
```

- **Explanation:** A *factory function* that builds and returns a configured FastAPI application. Its first step
  works out the upload limit in bytes.
- **How it works:** The priority is: argument, then environment variable, then the 15 MB default. `float()` accepts
  `"15"` and `"2.5"`; multiplying by 1024 × 1024 converts megabytes (MiB) to bytes.
- **Why:** A factory makes the app testable: the tests pass a fake `predictor` and a 1 MB limit, so they need no
  weight files and can test the size limit with a small body.
- **Interaction:** `max_bytes` and `max_upload_mb` are captured by the nested `predict` function (a *closure*).
- **Example:** `max_upload_mb=1` gives `max_bytes = 1,048,576`.

### 11. Lines 83–90 — `lifespan`: load once at startup

```python
    @asynccontextmanager
    async def lifespan(app):
        app.state.predictor = predictor if predictor is not None else load_predictor(
            weights or weights_from_env(), device or os.environ.get("DERMAXRAI_DEVICE", "auto"))
        # One prediction at a time: PyTorch already uses every CPU core for a single image,
        # and parallel requests would only add memory use.
        app.state.lock = threading.Lock()
        yield
```

- **Explanation:** Code before `yield` runs when the server starts; code after it (none here) would run at shutdown.
  It stores the predictor and a lock on `app.state`, an object shared by all requests.
- **How it works:**
  - `@asynccontextmanager` turns an async generator into an async context manager.
  - FastAPI enters it once when the ASGI server sends the "startup" event and leaves it on "shutdown".
  - `weights or weights_from_env()` uses the explicit list if one was given; `device or os.environ.get(...)` does the
    same for the device.
- **Why:**
  - **Load at startup, not at import:** importing `server.py` (as the tests and line 165 do) does not load 700 MB of
    weights.
  - **The lock runs one prediction at a time:** PyTorch already spreads one forward pass across all CPU cores, so two
    at once would mostly double memory use without making either faster.
- **Interaction:** `predict` (line 141) acquires `state.lock`; `health` reads `state.predictor`.

### 12. Lines 92–97 — Creating the FastAPI application

```python
    app = FastAPI(
        title="DermaXRAI API",
        version="1.0.0",
        description="Skin-disease classifier for the DermaXRAI Android app. " + DISCLAIMER,
        lifespan=lifespan,
    )
```

- **Explanation:** Builds the application object and attaches the startup hook.
- **How it works:** `title`, `version` and `description` appear in the automatic OpenAPI documentation that FastAPI
  serves at `/docs` (Swagger UI) and `/openapi.json`.
- **Why:** The generated docs let teammates try the API from a browser.

### 13. Lines 99–107 — `GET /health`

```python
    @app.get("/health")
    def health(request: Request):
        state = request.app.state
        return {
            "status": "ok",
            "models": state.predictor.model_names,
            "device": str(getattr(state.predictor, "device", "unknown")),
            "classes": state.predictor.class_names,
        }
```

- **Explanation:** Returns a small JSON object confirming the server is up, which models are loaded, which device
  they run on, and the class list.
- **How it works:**
  - `@app.get("/health")` registers the function for HTTP GET on that path.
  - FastAPI converts the returned `dict` to JSON.
  - `getattr(obj, "device", "unknown")` reads an attribute with a fallback; `str()` turns a `torch.device` into text
    such as `"cpu"`.
- **Why:** A health check lets the app, a developer or a hosting platform confirm the server is ready before sending
  photos. It is a plain `def`, so FastAPI runs it in a thread pool automatically.
- **Example response:** `{"status":"ok","models":["convnext_base_22k_v1","convnext_base_22k_cap16_v1"],"device":"cpu","classes":["acne", …]}`.

### 14. Lines 109–120 — `POST /predict` declaration

```python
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
```

- **Explanation:** Registers `predict` for HTTP POST on `/predict`, documents the request body and the error codes,
  and declares the `top_k` query parameter.
- **How it works:**
  - The function reads the raw body itself instead of declaring a parameter, so FastAPI would not document the body.
    `openapi_extra` adds that description to the OpenAPI schema by hand.
  - `responses` adds the 400, 413 and 415 errors to the docs.
  - `Query(3, ge=1, le=20)` means: default 3, must be ≥ 1 and ≤ 20. FastAPI validates it before the function runs
    and answers **422 Unprocessable Entity** for `top_k=0` or `top_k=21` (tested in `test_server.py` line 70).
  - `async def` makes it a coroutine that runs on the event loop.
- **Why:** Raw bytes in the body are simpler for the app than a multipart form: `DermaApi` writes the photo bytes straight to the connection (Part 9).
- **Interaction:** The Android client sends `POST /predict?top_k=…` with the photo bytes (Part 9).

### 15. Lines 121–124 — Refusing form uploads

```python
        # Any content type is accepted (curl --data-binary sends a form type by default);
        # only a multipart form is refused, because its body is not the image itself.
        if request.headers.get("content-type", "").startswith("multipart/"):
            raise HTTPException(415, "Send the image bytes as the request body, not as a form.")
```

- **Explanation:** If the client sent a multipart form, the server answers **415 Unsupported Media Type** with a
  helpful message.
- **How it works:** A multipart body wraps the file in boundaries and headers, so its bytes are not a valid image.
  Raising `HTTPException` makes FastAPI return `{"detail": "<message>"}` with that status.
- **Why:**
  - Without this check, a form upload would reach Pillow and fail with a confusing "not a supported image".
  - Other content types are allowed because `curl --data-binary @photo.jpg` sends
    `application/x-www-form-urlencoded` by default.

### 16. Lines 126–135 — Reading the body with a size limit

```python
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
```

- **Explanation:** Refuses an oversize body (**413 Payload Too Large**) and an empty body (**400 Bad Request**),
  collecting the bytes in memory otherwise.
- **How it works:**
  - Lines 126–128 trust the declared `Content-Length` first: an oversize request is refused before any byte is read.
    `isdigit()` guards against a malformed header.
  - Lines 129–133 read the body in chunks with `request.stream()` (an async iterator). The running total is checked
    after each chunk, because a client can lie about `Content-Length` or use chunked transfer encoding without one.
  - `bytearray` is a mutable byte buffer; `+=` appends in place.
  - `{max_upload_mb:g}` formats `15.0` as `15` and `2.5` as `2.5`.
- **Why:** The limit protects the server from running out of memory. The image is only held in this buffer, which
  matches the "never written to disk" promise.

### 17. Lines 137–143 — Preparing the prediction

```python
        state = request.app.state
        scan_id = uuid.uuid4().hex[:8].upper()
        started = time.perf_counter()

        def run():
            with state.lock:
                return state.predictor.predict(bytes(data), top_k=top_k)
```

- **Explanation:** Generates a short scan ID, starts a timer and defines the blocking work as an inner function.
- **How it works:**
  - `uuid.uuid4()` makes a random 128-bit UUID; `.hex` is its 32-character hexadecimal form.
  - The first 8 characters are kept and upper-cased, for example `"3F9A01C2"`.
  - `with state.lock:` takes the lock and always releases it, even if `predict` raises.
  - `bytes(data)` makes an unchangeable copy for Pillow.
- **Why:** The scan ID lets a log line be matched to an app request without logging any personal data. The ID is not
  guaranteed unique (8 hex characters give about 4.3 billion values), which is enough for log correlation.
- **Interaction:** Calls `DermaXRAIPredictor.predict(source, top_k)` (Part 3), which accepts bytes.

### 18. Lines 145–150 — Running the model and translating errors

```python
        try:
            result = await run_in_threadpool(run)
        except (UnidentifiedImageError, Image.DecompressionBombError) as error:
            raise HTTPException(400, "This file is not a supported image (use JPEG, PNG or WebP).") from error
        except (OSError, SyntaxError) as error:  # truncated or corrupt image data
            raise HTTPException(400, "The image could not be read; it may be damaged or incomplete.") from error
```

- **Explanation:** Runs the prediction on a worker thread and turns image errors into 400 responses.
- **How it works:**
  - `await run_in_threadpool(run)` sends `run` to Starlette's thread pool and suspends this coroutine until it
    finishes, so the event loop keeps serving other requests (for example `/health`).
  - `UnidentifiedImageError`: Pillow cannot recognise the format (random bytes).
  - `DecompressionBombError`: the image claims an enormous pixel count, a known denial-of-service trick.
  - `OSError`: truncated data ("image file is truncated"). `SyntaxError`: Pillow raises it for some corrupt headers.
  - `raise … from error` keeps the original exception as the cause, which helps debugging.
- **Why:** These are client mistakes, so they deserve a 4xx code with a readable message, not a 500 server error.
  Any other exception (a real bug) is not caught and becomes a 500.
- **Note:** `UnidentifiedImageError` is a subclass of `OSError` in Pillow, so the order matters: the more specific
  message is returned because its `except` comes first.

### 19. Lines 152–160 — Logging and the response

```python
        log.info("scan %s: %.2f s", scan_id, time.perf_counter() - started)
        return {
            "scan_id": scan_id,
            "predictions": [{**item, "display_name": display_name(item["label"])}
                            for item in result["predictions"]],
            "models": result["models"],
            "warnings": result["warnings"],
            "disclaimer": DISCLAIMER,
        }
```

- **Explanation:** Logs only the scan ID and duration, then returns the JSON answer.
- **How it works:** `{**item, "display_name": …}` copies each prediction dictionary (`label`, `probability`) and adds
  a capitalised display name.
- **Example response:**

```json
{
  "scan_id": "3F9A01C2",
  "predictions": [
    {"label": "melanoma", "probability": 0.7, "display_name": "Melanoma"},
    {"label": "basal cell carcinoma", "probability": 0.2, "display_name": "Basal cell carcinoma"}
  ],
  "models": ["convnext_base_22k_v1", "convnext_base_22k_cap16_v1"],
  "warnings": [],
  "disclaimer": "Research model, not a medical diagnosis. Consult a dermatologist."
}
```

- **Interaction:** The Android data classes in `DermaApi.kt` mirror these field names (Part 9).

### 20. Lines 162–165 — Returning the app and the module-level `app`

```python
    return app


app = create_app()  # for `uvicorn server:app`; weights load when the server starts
```

- **Explanation:** `create_app` returns the configured application. Line 165 builds one at import time so that
  `uvicorn server:app` can find it.
- **Why:** Because loading happens in `lifespan`, this line is cheap. It does read `DERMAXRAI_MAX_UPLOAD_MB`
  immediately, so a non-numeric value fails at import (see Part 12).

### 21. Lines 168–181 — `main()`: command-line entry point

```python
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
```

- **Explanation:** Parses the command-line flags, builds an app with them and runs it with Uvicorn.
- **How it works:**
  - `--host 0.0.0.0` listens on every network interface, so a phone on the same Wi-Fi can reach the laptop.
    `127.0.0.1` would accept only local connections.
  - `nargs="+"` accepts one or more weight paths; `type=Path` converts each.
  - Flags left out are `None`, so `create_app` falls back to the environment variables and defaults. This is how
    "flags take priority over environment variables" is implemented.
  - `import uvicorn` inside the function means the tests, which never call `main()`, do not need Uvicorn.
  - `log_config=None` stops Uvicorn from replacing the logging set up on line 185.
- **Example:** `python backend/server.py --port 9000 --device cpu --weights a.pth b.pth`.

### 22. Lines 184–186 — Script guard

```python
if __name__ == "__main__":
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
    main()
```

- **Explanation:** Runs only when the file is executed directly, not when imported.
- **How it works:** Python sets `__name__` to `"__main__"` for the script being run. `basicConfig` attaches a console
  handler showing INFO and above with a timestamp.
- **Example log:** `2026-12-04 15:10:02,113 INFO scan 3F9A01C2: 0.48 s`.

---

## Request lifecycle summary

1. `python backend/server.py` → `main()` parses flags → `create_app(...)` → `uvicorn.run(...)`.
2. Uvicorn starts → `lifespan` loads `DermaXRAIPredictor` and creates the lock.
3. The phone sends `POST /predict?top_k=3` with JPEG bytes.
4. FastAPI validates `top_k`; `predict` checks the content type, the size and emptiness.
5. `run_in_threadpool(run)` → lock → `DermaXRAIPredictor.predict(bytes)` → probabilities.
6. Image errors become 400; success returns JSON with `scan_id`, `predictions`, `models`, `warnings`, `disclaimer`.
