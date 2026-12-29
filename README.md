<img width="1920" height="1080" alt="Derma-X-R{AI}" src="https://github.com/user-attachments/assets/d84b52d2-d3ba-4569-837f-0fe47adb7a0a" />

# Derma-X-R{AI}

**The new step for image-diagnosing models.**

<img src="https://custom-icon-badges.demolab.com/badge/Status-Completed-brightgreen?logoColor=fff" alt="Status: Completed">
<p align="center">
  <img src="https://custom-icon-badges.demolab.com/badge/Kotlin-7F52FF?logo=kotlin&logoColor=fff" alt="Kotlin" height="50">
  <img src="https://custom-icon-badges.demolab.com/badge/Android-3DDC84?logo=android&logoColor=fff" alt="Android" height="50">
  <img src="https://custom-icon-badges.demolab.com/badge/PyTorch-EE4C2C?logo=pytorch&logoColor=fff" alt="PyTorch" height="50">
  <img src="https://custom-icon-badges.demolab.com/badge/Scikit--learn-F7931E?logo=scikit-learn&logoColor=fff" alt="Scikit-learn" height="50">
  <img src="https://custom-icon-badges.demolab.com/badge/NumPy-013243?logo=numpy&logoColor=fff" alt="NumPy" height="50">
  <img src="https://custom-icon-badges.demolab.com/badge/Pandas-150458?logo=pandas&logoColor=fff" alt="Pandas" height="50">
  <img src="https://custom-icon-badges.demolab.com/badge/Matplotlib-71D291?logo=matplotlib&logoColor=fff" alt="Matplotlib" height="50">
  <img src="https://custom-icon-badges.demolab.com/badge/Seaborn-4C72B0?logo=seaborn&logoColor=fff" alt="Seaborn" height="50">
  <img src="https://custom-icon-badges.demolab.com/badge/OpenCV-5C3EE8?logo=opencv&logoColor=fff" alt="OpenCV" height="50">
  <img src="https://custom-icon-badges.demolab.com/badge/Pillow-3776AB?logo=pillow&logoColor=fff" alt="Pillow" height="50">
</p>

An AI skincare app: take a photo of a skin problem and get the most likely skin conditions back.

---

## Infograph

<p align="center">
  <img width="2560" height="1440" alt="image" src="https://github.com/user-attachments/assets/c936ce73-4cb7-4b72-bbaa-25ba6ee5b731" />
</p>

---

## 1. About the project

**Derma-X-R{AI}** is an Android app that runs a deep-learning model on the phone. From a skin photo it gives the most
likely of **20 skin conditions**, their probabilities, and generic medicines for the top one. It needs no internet
connection, and photos are never sent to a server. A chat, also on the phone, answers questions about these conditions.

- **Deep learning:** a ConvNeXt classifier trained on the Derm1M dataset.
- **Android:** a Kotlin + Jetpack Compose app with a camera and a photo-quality check.
- **Chat:** Gemma 4 E2B answers from 9,217 Derm1M case texts, found with EmbeddingGemma for Biomedicine.
- **Server (optional):** a FastAPI backend with the same model, for testing on a computer. The app does not use it.
- **Medicine tables:** generic medicines per condition, from repoDB.
- **UI/UX design:** Google Stitch and Figma.
- **Evaluation:** accuracy, macro F1, per-class reports and cross-validation.

**Note:** Derma-X-R{AI} is an educational/research project, **not a medical diagnosis**. Its predictions do not
replace a dermatologist.

More detail: [project overview](docs/version2_project_overview.md) and the [documentation index](docs/README.md).

---

## 2. Project goals

- Train a deep-learning model that classifies selected skin conditions.
- Let users take or choose a skin photo in the Android app.
- Evaluate the model with suitable metrics.
- Connect the trained model to the app.
- Build a clear, accessible mobile interface.
- Build an end-to-end AI app, from the dataset to the phone.

---

## 3. How the project is built

```text
Dataset → Data preparation → Model → Evaluation → Optimization
→ App integration → Photo → Skin analysis → Results
```

### Deep learning

The model analyses skin photos and predicts one of the supported conditions. The work covers:

- Dataset research and collection
- Data cleaning
- Preprocessing
- Data augmentation
- Model development and training
- Evaluation and optimization
- Converting the model to run inside the app

- **Framework:** PyTorch

- **Supported conditions:** chosen by the quality, availability and licence of the data.

### Dataset

The project uses **Derm1M** and, where possible, other public dermatology datasets.

**Note:** every dataset must be used under its licence. Derm1M is CC BY-NC 4.0 (non-commercial only).

### Android app

The app lets users give a skin photo and see the model's prediction. It covers:

- The app interface
- Camera input and gallery selection
- Model predictions (on the phone, offline)
- Prediction results
- Questions about the result (chat, on the phone, offline)
- Analysis history
- User guidance and limits

---

## 4. Project structure

```text
Derma-X-R{AI}/
│
├──  android/      Kotlin + Jetpack Compose app
├──  backend/      optional FastAPI server and its tests
├──  model/        training notebook, inference code, experiment notes
├──  medicine/     disease → generic medicine tables
├──  dataset/      older 6-class pipeline outputs
├──  docs/         project overview and code walkthrough
└──  README.md
```

---

## 5. Project setup

### 5.1 Clone the repository

In **VS Code**:

1. Open **Source Control**.
2. Select **Clone Repository**.
3. Enter the GitHub repository URL.
4. Choose where to save the project.
5. Open the cloned folder in VS Code.

### 5.2 Switch to `dev`

**`dev`** is the main development branch.

1. Click the branch name in the bottom-left corner.
2. Select **`dev`**.
3. Use **Source Control → Pull** to get the latest changes.

**Note:** do not work directly on `main`.

### 5.3 Set up Python

1. Open the Command Palette.
2. Select **Python: Create Environment**.
3. Select **Venv**.
4. Select the project's Python version.
5. Select `requirements.txt` when asked.

### 5.4 Requirements

`requirements.txt` holds:

```txt
numpy
pandas
matplotlib
seaborn
scikit-learn
jupyter
opencv-python
Pillow
torch
torchvision
torchaudio
```

- **Server and inference:** `pip install -r backend/requirements.txt` (it also installs `model/requirements.txt`).
- **Training extras:** `timm`, `scipy`, `opencv-python`, `seaborn`.

### 5.5 Check PyTorch

```python
import torch

print(f"PyTorch: {torch.__version__}")
print(
    f"Device: {'MPS' if torch.backends.mps.is_available() else 'CUDA' if torch.cuda.is_available() else 'CPU'}"
)
```

### 5.6 Run the project

```bash
python backend/server.py                 # server at http://localhost:8000/docs (needs the two .pth files in model/)
pytest backend/                          # server tests, with a fake model (no weights needed)
jupyter notebook model/mainmodel.ipynb   # training notebook; run it from model/
```

**Android app:** make the model file first; see [`android/README.md`](android/README.md).

---

## 6. Development rules

Everyone follows these rules, so the project stays organized and team members do not overwrite each other.

### 6.1 Always create a new branch

**Never change `main` or `dev` directly.** Before a task:

1. Make sure you are on **`dev`**.
2. Pull the latest changes.
3. Open **Source Control**.
4. Select the current branch.
5. Choose **Create New Branch**.
6. Name the branch after your GitHub Issue.

```text
feature/android-layout
feature/dataset-preprocessing
feature/model-training
feature/camera-integration
fix/image-validation
docs/project-documentation
```

### 6.2 One task = one branch

Each GitHub Issue gets its own branch whenever practical. Do not mix unrelated tasks in one branch.

```text
Issue #5 → feature/model-training → Pull Request → Review → Merge into dev
```

### 6.3 Do not push directly to `main` or `dev`

Every change goes through a **Pull Request**. After final testing, `dev` is merged into `main`.

```text
Your branch → Pull Request → Code review → Approved → dev
```

### 6.4 Keep commits clear

A commit message says what changed.

- **Good:**

```text
feat: add skin image preprocessing
feat: implement camera image selection
fix: handle invalid image input
docs: update dataset documentation
```

- **Avoid:**

```text
update
changes
fix
final
test
asdf
```

### 6.5 Reference the GitHub Issue

Pull Requests and related commits name the Issue they solve, for example `Closes #5`. GitHub then links the work to
the Issue automatically.

### 6.6 Review before merging

- Test the changes.
- Review the code.
- Check the documentation.
- Make sure the Issue is solved.
- Check that nothing that worked before is broken.

### 6.7 Keep the repository clean

Never commit:

- API keys
- Passwords
- Personal or private information
- Large temporary files
- Unneeded generated files
- Local development settings

Use `.gitignore` for these.

### 6.8 Keep changes focused

A Pull Request covers one task or Issue. Do not mix unrelated changes, such as:

```text
Model training
UI redesign
Documentation changes
Random bug fixes
```

unless they belong together.

### 6.9 Update the documentation

If a change affects how the project works, update the documentation. Write it in **English**, clearly enough for
another team member to understand.

### 6.10 Keep your branch up to date

Before opening a Pull Request:

1. Switch to **`dev`** in VS Code.
2. Pull the latest changes.
3. Go back to your feature branch.
4. Merge or rebase the latest `dev` into your branch (**Source Control** options).
5. Resolve any conflicts.
6. Test your changes.
7. Push the updated branch.

---

## 7. Git workflow

```text
GitHub Issue → Branch from dev → Implement → Test → Push
→ Pull Request → Code review → Merge into dev → Integration testing
→ Merge into main → Delete the branch
```

### Branch structure

```text
main                 stable project code
 └── dev             active development and integration
      ├── feature/model-training
      ├── feature/dataset-preprocessing
      ├── feature/android-layout
      ├── feature/camera-integration
      └── fix/image-validation
```
