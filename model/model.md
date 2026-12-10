# DermaXRAI: understanding the neural network

A beginner's guide to the ResNet18 and Swin-Tiny models of Part 2 in [mainmodel.ipynb](mainmodel.ipynb). The
ConvNeXt model the backend uses is described in [convnext_experiments.md](convnext_experiments.md).

---

## 1. What the model does

**Image classification:** one skin photograph in, **one of 20 disease classes** out.

- **Choosing the model:** `modelName` in section 2 is `"resnet18"` or `"swin_t"` (`"convnext"` uses the ConvNeXt cells of the same part,
  see [convnext_experiments.md](convnext_experiments.md)).
  - **ResNet18:** a convolutional neural network (CNN); it learns visual patterns by passing the image through many small
    filters. Sections 2–7 below.
  - **Swin-Tiny:** a vision transformer; it splits the image into patches and relates them with attention. Section 8.
  - Both give one score per class.
- **Inputs:** image pixels only. Captions, symptoms, patient history and disease names are not inputs.
- **Not done:** the model does not outline the lesion or draw a box around it.

---

## 2. ResNet18 at a glance

Read top to bottom. Blue parts keep their pretrained weights; the last feature stage and the classifier are adapted
during training.

```mermaid
flowchart TD
    A["Skin photograph<br/>3 color channels, 224 × 224 pixels"]
    B["First convolution + normalization + ReLU<br/>64 feature maps, 112 × 112"]
    C["Max pooling<br/>64 feature maps, 56 × 56"]
    D["Stage 1: layer1<br/>2 residual blocks<br/>64 feature maps, 56 × 56"]
    E["Stage 2: layer2<br/>2 residual blocks<br/>128 feature maps, 28 × 28"]
    F["Stage 3: layer3<br/>2 residual blocks<br/>256 feature maps, 14 × 14"]
    G["Stage 4: layer4<br/>2 residual blocks<br/>512 feature maps, 7 × 7"]
    H["Global average pooling + flatten<br/>512 numbers"]
    I["Dropout: 40%<br/>Active during training only"]
    J["Linear classifier<br/>512 inputs → 20 class scores"]
    K["Prediction<br/>Choose the highest-scoring class"]
    A --> B --> C --> D --> E --> F --> G --> H --> I --> J --> K
    classDef frozen fill:#eaf2ff,stroke:#3973ac,color:#15324f;
    classDef tuned fill:#fff2d8,stroke:#bd7b19,color:#593b10;
    classDef head fill:#e6f5eb,stroke:#338258,color:#194b32;
    class B,C,D,E,F frozen;
    class G tuned;
    class I,J head;
```

The same in plain text (for viewers without Mermaid):

```text
RGB image (224 × 224)
          │
          ▼
First convolution → Max pooling
          │
          ▼
Stage 1 → Stage 2 → Stage 3 → Stage 4
          │
          ▼
Average each of the 512 final feature maps
          │
          ▼
512 numbers → Dropout → Linear layer → 20 scores
                                           │
                                           ▼
                              Highest score = prediction
```

The drawing groups many operations into stages; each residual block has two main convolutions (section 4).

---

## 3. Inside each part

### The input

- **Size:** the photo is fitted into a **224 × 224** square with padding.
- **Channels:** red, green, blue, normalised with the ImageNet mean and standard deviation the pretrained model expects.
- **Batch shape:** `[N, 3, 224, 224]`, where `N` is the number of images (32 in a full batch). Each image still gets
  its own prediction.

### Convolution: looking for patterns

- **What it is:** a small learned filter slides across the image, checking for one visual pattern at every position.
- **Feature map:** each filter's output grid, showing where its pattern responds.
- **Early vs deep layers:** early layers respond to simple edges and colour changes; deeper layers combine them into
  more complex features. This is intuition, not a promise that a filter means a named medical feature.
- **First convolution:** a **7 × 7** window with stride 2 (moves two pixels at a time, halving the size); 64 feature
  maps.

### Batch normalization and ReLU

- **Batch normalization:** rescales intermediate values with a learned scale and offset and stored statistics. Here
  every BatchNorm layer stays in evaluation mode during training, so its running statistics never change. The scale
  and offset inside `layer4` can still learn once that stage is unfrozen.
- **ReLU:** negative values → 0, positive values unchanged. Lets the network learn more than repeated linear
  operations could.

### Pooling: a smaller summary

- **Max pooling (first):** keeps the largest value in each small window, shrinking the maps while keeping strong
  responses.
- **Global average pooling (last):** averages each whole feature map: 512 maps → 512 numbers, then flattened into one
  vector per image.

### The four feature stages

Each stage has two residual blocks. Deeper stages have smaller maps and more channels.

| Part | Output for one image (channels × height × width) | Role |
|---|---|---|
| Input | `3 × 224 × 224` | Colour pixels |
| First convolution, BatchNorm, ReLU | `64 × 112 × 112` | Initial visual features |
| Max pooling | `64 × 56 × 56` | Smaller feature maps |
| `layer1` | `64 × 56 × 56` | First residual stage |
| `layer2` | `128 × 28 × 28` | More channels, smaller maps |
| `layer3` | `256 × 14 × 14` | Further feature combinations |
| `layer4` | `512 × 7 × 7` | Final feature stage |
| Average pooling and flatten | `512` | One compact image representation |
| Dropout | `512` | Regularization during training |
| Linear classifier | `20` | One score per disease class |

These shapes follow the notebook's ResNet18 implementation; they can be checked in the
[Torchvision ResNet source](https://docs.pytorch.org/vision/main/_modules/torchvision/models/resnet.html).

---

## 4. What makes ResNet "residual"

A residual block has two paths that are **added** together: one learns a change, the other (the shortcut) carries the
input forward.

```mermaid
flowchart TD
    X["Input features: x"]
    C1["3 × 3 convolution → BatchNorm → ReLU"]
    C2["3 × 3 convolution → BatchNorm"]
    S["Shortcut<br/>Keep x, or resize its shape if needed"]
    ADD["Add the two paths"]
    R["ReLU → output features"]
    X --> C1 --> C2 --> ADD --> R
    X --> S --> ADD
```

```text
                    learned changes
                   /               \
input features ────                   + ──── ReLU ──── output
                   \               /
                    shortcut input
```

- **The idea:** keep the existing information and learn useful changes to it.
- **Training benefit:** shortcuts give gradients a more direct route through the network. This is the central idea of
  the [original ResNet paper](https://arxiv.org/abs/1512.03385).
- **When shapes change** between stages, the shortcut uses a **1 × 1 convolution + BatchNorm** so both paths match
  before adding.
- **Why "18":** 1 initial convolution + 16 main convolutions in eight residual blocks + 1 final linear layer.
  Normalization, activation, pooling and shortcut projections are not counted.

---

## 5. What was changed for DermaXRAI

```python
model = resnet18(weights=ResNet18_Weights.DEFAULT)
model.fc = nn.Sequential(
    nn.Dropout(dropoutRate),
    nn.Linear(model.fc.in_features, 20)
)
```

- **New classifier:** the pretrained network's 1,000-class ImageNet classifier is replaced by one for our 20 classes.
- **Transfer learning:** the backbone starts from learned ImageNet weights instead of from scratch; the new classifier
  starts newly initialised.
- **Dropout (`dropoutRate = 0.40`):** during training, about 40 % of the incoming feature values are set to zero and
  the rest rescaled, so the classifier cannot rely on just a few features. All features are used at evaluation and
  prediction time.
- **Linear layer (512 → 20):** combines the 512 features into 20 class scores; 10,260 trainable parameters
  (`512 × 20` weights + 20 biases).
- **Class order:** output positions follow `classNames`, sorted alphabetically. The order is saved with the model and
  must be kept when loading it.

---

## 6. How the model learns

### Two phases

| Phase | What can learn? | Starting learning rate |
|---|---|---|
| Epochs 1–2 | New linear classifier | `warmupLearningRate = 0.001` |
| From epoch 3 | `layer4` | `backboneLearningRate = 0.00005` |
| From epoch 3 | New linear classifier | `headLearningRate = 0.0003` |

- **Frozen:** the first convolution and `layer1`–`layer3` compute features, but their values never change.
- **`warmupEpochs = 2`:** two epochs of classifier-only training. It does **not** mean a gradual learning-rate ramp.
- **New optimizer at epoch 3:** a fresh AdamW for `layer4` and the classifier; the warmup optimizer's momentum is not
  carried over.

### One training step (per batch)

1. **Forward pass:** images → model → 20 scores per image.
2. **Loss:** compare the scores with the correct labels.
3. **Backpropagation:** work out how each trainable parameter affected the loss.
4. **Clip gradients:** limit their combined norm to 1.0, against unusually large updates.
5. **Optimizer step:** AdamW updates the trainable parameters.

- **Epoch:** one pass through that epoch's training images.
- **Learning rate:** the size of each update, not an accuracy target.

### The loss

- **Cross-entropy:** penalises a low score for the correct class relative to the others. Raw scores go straight in; no
  softmax layer is needed before it.
- **Label smoothing (`labelSmoothing = 0.1`):** the target is 0.9 for the true class with 0.1 spread over the others,
  so the model trusts single (possibly wrong) labels less.

**Balanced sampling (`balancedSampling = True`, the default):**

- Each image gets a sampling weight of `1 / images in its class`, drawn with replacement: every class gets equal
  **expected** exposure (actual counts vary).
- An epoch can repeat some images and skip others; every training image stays available.
- The loss is **unweighted**, so balancing is not applied twice.
- **Class-frequency correction (`adjustForClassFrequency = True`):** when scoring, the log training frequency of each
  class is added to the model's outputs, so predictions reflect the real class mix again. Training uses the raw outputs.
- Validation images are never oversampled or reweighted.

**`balancedSampling = False`:** the earlier approach: shuffled images and a **weighted** cross-entropy loss. Rarer
classes get larger weights:

```text
initial weight = square root(total images / (20 × images in that class))
final weight   = initial weight / average of all initial weights
```

- This changes how much each class counts in the loss; it adds no images and does not force equal predictions.
- Validation loss never uses these weights.

### AdamW and weight decay

- **AdamW:** adjusts each update using running estimates of the gradients and their squares.
- **Weight decay (`weightDecay = 0.05`):** also shrinks the trained parameters. With dropout and label smoothing it
  reduces overfitting.
- Both architectures use AdamW; SGD and language models (such as BERT) are not used.

### Learning-rate schedule and stopping

From epoch 3, `ReduceLROnPlateau` watches validation **macro F1** (higher is better; every class counts equally).

| Setting | Value | Meaning |
|---|---|---|
| `learningRateFactor` | `0.5` | A reduction halves every learning rate |
| `learningRatePatience` | `1` | After a best score exists, two checks without enough improvement trigger a reduction |
| `minimumImprovement` | `0.0001` | The absolute gain that counts as "enough" for the scheduler and early stopping |
| `earlyStoppingPatience` | `4` | Training ends after four fine-tuning epochs without enough improvement |
| `numberOfEpochs` | `50` | The longest a run can be |

- **Scheduler start:** initialised with the best warmup macro F1 before the first fine-tuning epoch is scored.
- **Checkpoint rule:** a checkpoint is saved whenever macro F1 beats the previous best, **even by less** than
  `minimumImprovement`. So the best checkpoint and the early-stopping counter use slightly different rules.
- **Safety check:** the notebook requires `earlyStoppingPatience ≥ learningRatePatience + 2`, so a lower learning rate
  is always tried before stopping.

Reference: [PyTorch ReduceLROnPlateau](https://docs.pytorch.org/docs/stable/generated/torch.optim.lr_scheduler.ReduceLROnPlateau.html).

### Starting, resuming and naming runs

- **`runName`:** every file of a run starts with it (default `modelName + "_cleandata_v1"`). Use a new name for each
  fresh experiment; the notebook refuses to overwrite an existing run.
- **`resumeTraining = True`:** continues the run from its best saved checkpoint. The settings, classes and split must
  match the saved ones, and `numberOfEpochs` must be above the saved epoch.
- **`fastMode = True`:** fewer images per epoch and a small validation sample, for quick tests only.

---

## 7. How a trained model predicts

Prediction uses the same sizing and normalization, without random augmentation. The notebook reloads the best saved
weights and switches to evaluation mode.

```text
Photograph
    ↓
224 × 224 normalized RGB image
    ↓
ResNet18 feature extractor
    ↓
512 image features
    ↓
Linear classifier; dropout is inactive
    ↓
20 raw scores, also called logits
    ↓
Softmax, when probabilities are requested
    ↓
Highest-scoring class, or the top five classes
```

- **Softmax:** turns the 20 raw scores into non-negative values that add up to 1. The largest raw score and the largest
  softmax value give the same class. Validation picks from raw scores; the prediction cells compute softmax for
  display.
- **No "unknown" answer:** the model must pick one of its 20 classes; there is no rejection threshold.

**Note:** a high softmax value is a preference among these 20 classes, not a medically verified probability, and not
proof that the photo belongs to a supported class.

---

## 8. The Swin-Tiny alternative

Set `modelName = "swin_t"`. Its files start with its own `runName` (`swin_t_cleandata_v1` by default), separate from
ResNet18's. Restart the kernel and run from the start when switching models.

- **Pretrained:** starts from ImageNet weights.
- **Patches and attention:** the image is split into patches; **attention** learns relationships between patches inside
  small windows.
- **Shifted windows:** alternate blocks shift the windows so information crosses window borders.
- **Patch merging:** shrinks the spatial grid while adding channels.

```mermaid
flowchart TD
    A["RGB image<br/>224 × 224 pixels"]
    B["Patch embedding: 4 × 4 patches<br/>56 × 56 positions, 96 channels"]
    C["Transformer stage 1: 2 blocks<br/>56 × 56 positions, 96 channels"]
    D["Patch merging + stage 2: 2 blocks<br/>28 × 28 positions, 192 channels"]
    E["Patch merging + stage 3: 6 blocks<br/>14 × 14 positions, 384 channels"]
    F["Patch merging + stage 4: 2 blocks<br/>7 × 7 positions, 768 channels"]
    G["Final LayerNorm + average pooling<br/>768 numbers"]
    H["Dropout 40% + linear classifier<br/>768 inputs → 20 class scores"]
    A --> B --> C --> D --> E --> F --> G --> H
```

In text: **image → patches → four transformer stages → pooled features → classifier**.

- **Training phases:** the classifier trains alone for the first two epochs; from epoch 3 the final transformer stage
  (`features[-1]`) and the final LayerNorm also learn.
- **Frozen stages:** stay in evaluation mode, which also turns off stochastic depth in them.
- **LayerNorm:** normalizes features without BatchNorm's running statistics.
- **Learning rates:** the same three settings as ResNet18 (`warmupLearningRate`, `backboneLearningRate`,
  `headLearningRate`). They are starting experiment values, not proven best values for Swin.
- **Same preparation for both models:** padding, input size, augmentation, normalization and the saved validation
  split. This is an experiment choice; it differs from Swin's published resize-and-centre-crop preset
  ([Torchvision Swin-Tiny reference](https://docs.pytorch.org/vision/main/models/generated/torchvision.models.swin_t.html)).
- **Saved split:** `splitReferenceRun` picks an earlier run's training and validation manifests. The notebook checks
  their filenames, labels, groups and image hashes against the cleaned data before using them.
- **Summary file:** evaluation writes `<runName>_summary.csv` (model, sampling mode, best epoch, validation metrics) and
  `<runName>_views.csv` (scores on every validation view).

---

## 9. Glossary

| Term | Simple meaning |
|---|---|
| Parameter / weight | A number the network can learn |
| Feature | A numerical representation of a visual pattern |
| Backbone | The part that turns pixels into features |
| Classifier / head | The part that turns features into class scores |
| Frozen | Used in calculations, but its parameters are not updated |
| Fine-tuning | Adapting pretrained parameters to a new task |
| Batch | A small group of images processed together |
| Gradient | A signal describing how a parameter affects the loss |
| Overfitting | Learning training examples better than unseen examples |
| Checkpoint | Saved model weights and the information needed to interpret them |
