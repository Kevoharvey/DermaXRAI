"""API tests with a fake model, so they run without the weight files: pytest backend/"""
import io

import pytest
from fastapi.testclient import TestClient
from PIL import Image

from server import MEDICINE_DIR, create_app, load_medicines, medicines_for
from dermaxrai_predictor import load_image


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


def jpeg_bytes(size=(64, 48)):
    buffer = io.BytesIO()
    Image.new("RGB", size, (180, 120, 100)).save(buffer, "JPEG")
    return buffer.getvalue()


@pytest.fixture
def fake():
    return FakePredictor()


@pytest.fixture
def client(fake):
    with TestClient(create_app(predictor=fake, max_upload_mb=1)) as test_client:
        yield test_client


def test_health(client):
    body = client.get("/health").json()
    assert body["status"] == "ok"
    assert body["models"] == ["fake_model"]
    assert body["classes"] == FakePredictor.class_names


def test_predict_returns_ranked_classes(client, fake):
    response = client.post("/predict?top_k=2", content=jpeg_bytes(), headers={"Content-Type": "image/jpeg"})
    assert response.status_code == 200
    body = response.json()
    assert [p["label"] for p in body["predictions"]] == ["melanoma", "basal cell carcinoma"]
    assert body["predictions"][1]["display_name"] == "Basal cell carcinoma"
    assert len(body["scan_id"]) == 8
    assert body["disclaimer"]
    assert fake.calls == [2]


def test_predict_default_top_k_is_three(client, fake):
    client.post("/predict", content=jpeg_bytes())
    assert fake.calls == [3]


@pytest.mark.parametrize("top_k", [0, 21])
def test_top_k_out_of_range(client, top_k):
    assert client.post(f"/predict?top_k={top_k}", content=jpeg_bytes()).status_code == 422


def test_not_an_image(client):
    response = client.post("/predict", content=b"this is not an image")
    assert response.status_code == 400
    assert "not a supported image" in response.json()["detail"]


def test_truncated_image(client):
    response = client.post("/predict", content=jpeg_bytes((400, 400))[:300])
    assert response.status_code == 400


def test_empty_body(client):
    assert client.post("/predict", content=b"").status_code == 400


def test_too_large(client):
    response = client.post("/predict", content=b"\xff" * (1024 * 1024 + 1))
    assert response.status_code == 413


def test_form_upload_is_rejected_with_a_clear_message(client):
    response = client.post("/predict", files={"image": ("a.jpg", jpeg_bytes(), "image/jpeg")})
    assert response.status_code == 415


def test_curl_default_content_type_is_accepted(client):
    # `curl --data-binary @photo.jpg` without -H sends application/x-www-form-urlencoded
    response = client.post("/predict", content=jpeg_bytes(),
                           headers={"Content-Type": "application/x-www-form-urlencoded"})
    assert response.status_code == 200


def test_medicines_for_the_top_prediction(client):
    medicines = client.post("/predict", content=jpeg_bytes()).json()["medicines"]
    assert medicines["label"] == "melanoma"  # the fake model's top class
    names = [item["generic_name"] for item in medicines["items"]]
    assert len(names) == 10 and "Dabrafenib" in names
    assert {item["scope"] for item in medicines["items"]} == {"exact"}
    assert "not a prescription" in medicines["disclaimer"]


def test_label_without_medicines_explains_why():
    table = load_medicines(MEDICINE_DIR)
    rosacea = medicines_for(table, "rosacea")
    assert rosacea["items"] == [] and "rosacea" in rosacea["note"].lower()
    assert medicines_for(table, "not a label")["items"] == []


def test_missing_medicine_tables(fake, tmp_path):
    with TestClient(create_app(predictor=fake, medicine_dir=tmp_path)) as test_client:
        assert test_client.post("/predict", content=jpeg_bytes()).json()["medicines"] is None
        assert test_client.get("/health").json()["medicines_loaded"] is False
