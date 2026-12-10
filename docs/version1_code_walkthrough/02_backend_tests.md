# Part 2. File: `backend/test_server.py`

## Purpose

- **Role:** checks the HTTP behaviour of `backend/server.py` without the real model.
- **How:** replaces `DermaXRAIPredictor` with a small `FakePredictor`, so the tests run in seconds and need none of the
  350 MB weight files.

| | |
|---|---|
| Responsibility | Automated tests for `/health` and `/predict`: success, validation and every error code |
| Depends on | `backend/server.py` (`create_app`), `model/dermaxrai_predictor.py` (`load_image`), pytest, FastAPI's `TestClient` (which needs `httpx`), Pillow |
| Run with | `pytest backend/` from the repository root (dependencies in `backend/requirements.txt`) |
| Result on 4 Dec 2026 | `11 passed in 3.24s` (10 test functions; one runs twice with different parameters) |

---

## Code walkthrough

### 1. Line 1 — Docstring

```python
"""API tests with a fake model, so they run without the weight files: pytest backend/"""
```

- **Explanation:** States the file's goal and the command that runs it.

### 2. Lines 2–9 — Imports

```python
import io

import pytest
from fastapi.testclient import TestClient
from PIL import Image

from server import create_app
from dermaxrai_predictor import load_image
```

- **Explanation:** `io` builds in-memory files; `pytest` provides fixtures and parameterisation; `TestClient` sends
  HTTP requests to the app without a network; `Image` creates test images; `create_app` is the server factory;
  `load_image` is the real image loader.
- **How it works:** pytest, in its default import mode, puts the test file's folder (`backend/`) on `sys.path`, so
  `import server` works. Importing `server` runs its line 36, which puts `model/` on `sys.path`, so the next import of
  `dermaxrai_predictor` works. The order of these two lines therefore matters.
- **Interaction:** Importing `server` also runs `app = create_app()` (server line 165). That is safe because weights
  load only when the app starts.

### 3. Lines 12–25 — `FakePredictor`

```python
class FakePredictor:
    model_names = ["fake_model"]
    class_names = ["acne", "basal cell carcinoma", "melanoma"]
    device = "cpu"

    def __init__(self):
        self.calls = []

    def predict(self, source, top_k=3):
        self.calls.append(top_k)
        load_image(source)[0].load()  # decode like the real predictor, so bad images fail the same way
        ranked = [("melanoma", 0.7), ("basal cell carcinoma", 0.2), ("acne", 0.1)]
        return {"predictions": [{"label": label, "probability": p} for label, p in ranked[:top_k]],
                "models": self.model_names, "warnings": []}
```

- **Explanation:** A *test double*: an object with the same attributes and `predict` method the server uses, but
  with fixed answers.
- **How it works:**
  - Class attributes `model_names`, `class_names` and `device` are what `/health` reads.
  - `self.calls` records each `top_k`, so a test can check what the server passed in.
  - `load_image(source)[0].load()` runs the real loader and forces Pillow to decode every pixel (`Image.open` is lazy
    and reads only the header). Bad bytes therefore raise the same exceptions as in production.
  - It returns the same dictionary shape as the real `predict`, cut to `top_k` items.
- **Why:** Python uses *duck typing*: the server only needs an object with these attributes, not an actual
  `DermaXRAIPredictor`. This keeps the test about the HTTP layer, not the neural network.

### 4. Lines 28–31 — `jpeg_bytes(size)`

```python
def jpeg_bytes(size=(64, 48)):
    buffer = io.BytesIO()
    Image.new("RGB", size, (180, 120, 100)).save(buffer, "JPEG")
    return buffer.getvalue()
```

- **Explanation:** Makes a valid JPEG of a skin-like solid colour in memory and returns its bytes.
- **How it works:** `io.BytesIO()` is a file-like object in RAM; `Image.save(buffer, "JPEG")` encodes into it;
  `getvalue()` returns everything written.

### 5. Lines 34–42 — Fixtures

```python
@pytest.fixture
def fake():
    return FakePredictor()


@pytest.fixture
def client(fake):
    with TestClient(create_app(predictor=fake, max_upload_mb=1)) as test_client:
        yield test_client
```

- **Explanation:** Two *fixtures*, reusable setup objects that pytest passes to tests by parameter name.
- **How it works:** `client` depends on `fake`, so both receive the same `FakePredictor` in one test. The `with`
  block starts the app's `lifespan` (storing the fake and creating the lock) and shuts it down after the test.
  `yield` hands the client to the test and resumes for teardown.
- **Why:** A 1 MB limit lets `test_too_large` send just over 1 MB instead of 15 MB.

### 6. Lines 45–49 — `test_health`

```python
def test_health(client):
    body = client.get("/health").json()
    assert body["status"] == "ok"
    assert body["models"] == ["fake_model"]
    assert body["classes"] == FakePredictor.class_names
```

- **Checks:** `/health` returns `"ok"` and the predictor's model names and classes.

### 7. Lines 52–60 — `test_predict_returns_ranked_classes`

```python
def test_predict_returns_ranked_classes(client, fake):
    response = client.post("/predict?top_k=2", content=jpeg_bytes(), headers={"Content-Type": "image/jpeg"})
    assert response.status_code == 200
    body = response.json()
    assert [p["label"] for p in body["predictions"]] == ["melanoma", "basal cell carcinoma"]
    assert body["predictions"][1]["display_name"] == "Basal cell carcinoma"
    assert len(body["scan_id"]) == 8
    assert body["disclaimer"]
    assert fake.calls == [2]
```

- **Checks:** A valid JPEG returns 200; predictions stay in ranked order and are cut to `top_k`; `display_name` is
  capitalised; the scan ID has 8 characters; a disclaimer is present; the server passed `top_k=2` to the model.

### 8. Lines 63–65 — `test_predict_default_top_k_is_three`

```python
def test_predict_default_top_k_is_three(client, fake):
    client.post("/predict", content=jpeg_bytes())
    assert fake.calls == [3]
```

- **Checks:** Without `?top_k`, the default from `Query(3, …)` is used.

### 9. Lines 68–70 — `test_top_k_out_of_range` (parameterised)

```python
@pytest.mark.parametrize("top_k", [0, 21])
def test_top_k_out_of_range(client, top_k):
    assert client.post(f"/predict?top_k={top_k}", content=jpeg_bytes()).status_code == 422
```

- **How it works:** `parametrize` runs the test twice, once per value. Both are outside `ge=1, le=20`, so FastAPI's
  validation returns 422 before the endpoint runs.

### 10. Lines 73–76 — `test_not_an_image`

```python
def test_not_an_image(client):
    response = client.post("/predict", content=b"this is not an image")
    assert response.status_code == 400
    assert "not a supported image" in response.json()["detail"]
```

- **Checks:** Text bytes raise `UnidentifiedImageError` in Pillow, which the server maps to 400 with its message.

### 11. Lines 79–81 — `test_truncated_image`

```python
def test_truncated_image(client):
    response = client.post("/predict", content=jpeg_bytes((400, 400))[:300])
    assert response.status_code == 400
```

- **How it works:** The first 300 bytes of a 400 × 400 JPEG hold a valid header but not the pixel data, so opening
  succeeds and decoding raises `OSError`; the server maps it to 400.

### 12. Lines 84–85 — `test_empty_body`

```python
def test_empty_body(client):
    assert client.post("/predict", content=b"").status_code == 400
```

- **Checks:** The `if not data` branch (server line 134).

### 13. Lines 88–90 — `test_too_large`

```python
def test_too_large(client):
    response = client.post("/predict", content=b"\xff" * (1024 * 1024 + 1))
    assert response.status_code == 413
```

- **Checks:** One byte over the 1 MB limit gives 413. `TestClient` sends a `Content-Length`, so the early header
  check (server line 127) catches it.

### 14. Lines 93–95 — `test_form_upload_is_rejected_with_a_clear_message`

```python
def test_form_upload_is_rejected_with_a_clear_message(client):
    response = client.post("/predict", files={"image": ("a.jpg", jpeg_bytes(), "image/jpeg")})
    assert response.status_code == 415
```

- **How it works:** `files=` makes `httpx` send `multipart/form-data`, which the server refuses with 415.

### 15. Lines 98–102 — `test_curl_default_content_type_is_accepted`

```python
def test_curl_default_content_type_is_accepted(client):
    # `curl --data-binary @photo.jpg` without -H sends application/x-www-form-urlencoded
    response = client.post("/predict", content=jpeg_bytes(),
                           headers={"Content-Type": "application/x-www-form-urlencoded"})
    assert response.status_code == 200
```

- **Checks:** The server ignores the content type except for multipart, so a quick `curl` test works.

---

## Coverage summary

| Server behaviour | Test |
|---|---|
| `/health` fields | `test_health` |
| Ranked predictions, `top_k`, `display_name`, `scan_id`, disclaimer | `test_predict_returns_ranked_classes` |
| Default `top_k` | `test_predict_default_top_k_is_three` |
| `top_k` validation (422) | `test_top_k_out_of_range` ×2 |
| Unreadable image (400) | `test_not_an_image` |
| Truncated image (400) | `test_truncated_image` |
| Empty body (400) | `test_empty_body` |
| Oversize body (413) | `test_too_large` |
| Multipart form (415) | `test_form_upload_is_rejected_with_a_clear_message` |
| Any other content type accepted | `test_curl_default_content_type_is_accepted` |

**Not covered by these tests:**

- the real model and its accuracy;
- startup with missing weight files;
- the streaming size check when no `Content-Length` is sent;
- concurrent requests.
