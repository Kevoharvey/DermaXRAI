# Overnight queue v2 (data cleaning test). YouTube frames carry heavy label noise (55% of them are labelled
# psoriasis vs 8.5% elsewhere, and many "psoriasis" frames show moles or melanomas). This queue trains
# without YouTube and compares against the full data, then scores every model on the full validation set
# and on the validation set without YouTube. A run with an existing model file is skipped; a crashed run is
# reported and the queue continues. Results: overnight_summary_v2.csv
import timm
import traceback

new_runs = [
    {"run_name": "convnext_tiny_noyt_v1", "model_name": "convnext_tiny", "batch": 32, "accumulate": 1, "no_youtube": True},
    {"run_name": "convnext_small_22k_noyt_v1", "model_name": "convnext_small.fb_in22k_ft_in1k", "batch": 32, "accumulate": 1, "no_youtube": True},
    {"run_name": "convnext_small_22k_full_v1", "model_name": "convnext_small.fb_in22k_ft_in1k", "batch": 32, "accumulate": 1, "no_youtube": False},
]
old_runs = {"convnext_tiny_v2": 224, "convnext_tiny_v2_seed7": 224, "convnext_tiny_288_v1": 288}
cache_folders = {224: Path(r"D:\dermaxrai_cache"), 288: Path(r"D:\dermaxrai_cache_288")}
epochs_per_run = 6


def load_cache(size):
    location = {}
    for name, rows in [("train", training_pool), ("validation", full_validation_data)]:
        saved = pd.read_csv(cache_folders[size] / (name + "_files.csv"), keep_default_na=False).iloc[:, 0].tolist()
        assert saved == rows["filename"].tolist(), "Cache does not match the current split: " + name
        array = np.load(cache_folders[size] / (name + ".npy"), mmap_mode="r")
        assert array.shape[1:] == (size, size, 3)
        for position, filename in enumerate(rows["filename"]):
            location[filename] = (array, position)
    return location


cache_location = load_cache(224)
training_transform = transforms.Compose([
    transforms.RandomHorizontalFlip(),
    transforms.RandomRotation(10, interpolation=transforms.InterpolationMode.BILINEAR, expand=True, fill=(124, 116, 104)),
    transforms.Resize((224, 224)),
    transforms.ColorJitter(brightness=0.1, contrast=0.1),
    transforms.ToTensor(),
    normalization
])


def weights_for(rows):
    counts = rows["label"].value_counts()
    assert all(counts.get(name, 0) > 0 for name in class_names), "A class has no training images"
    values = torch.tensor([1 / math.sqrt(counts[name]) for name in class_names], dtype=torch.float32)
    return values / values.mean()


def make_network(architecture, pretrained):
    if architecture == "convnext_tiny":
        network = convnext_tiny(weights=ConvNeXt_Tiny_Weights.IMAGENET1K_V1 if pretrained else None, stochastic_depth_prob=0.3)
        network.classifier[2] = nn.Linear(network.classifier[2].in_features, len(class_names))
    else:
        network = timm.create_model(architecture, pretrained=pretrained, num_classes=len(class_names), drop_path_rate=0.3)
    return network.to(device).to(memory_format=torch.channels_last)


def train_run(settings):
    run = settings["run_name"]
    if Path(run + "_model.pth").exists():
        print("Skipping (already trained):", run)
        return
    rows = training_pool[training_pool["source"] != "youtube"] if settings["no_youtube"] else training_pool
    print(run, "training images:", len(rows))
    torch.manual_seed(42)
    loader = DataLoader(SkinDataset(rows, training_transform), batch_size=settings["batch"], shuffle=True)
    validation = DataLoader(SkinDataset(full_validation_data, validation_transform), batch_size=32)
    loss_function = nn.CrossEntropyLoss(weight=weights_for(rows).to(device), label_smoothing=0.1)
    network = make_network(settings["model_name"], pretrained=True)
    head = [p for n, p in network.named_parameters() if n.startswith("head.")]
    backbone = [p for n, p in network.named_parameters() if not n.startswith("head.")]
    optimizer = torch.optim.AdamW([{"params": backbone, "lr": 1e-4}, {"params": head, "lr": 1e-3}], weight_decay=0.05)
    steps_per_epoch = math.ceil(len(loader) / settings["accumulate"])
    total_steps, warmup_steps = epochs_per_run * steps_per_epoch, steps_per_epoch

    def factor(step):
        if step < warmup_steps:
            return (step + 1) / warmup_steps
        return 0.5 * (1 + math.cos(math.pi * (step - warmup_steps) / max(1, total_steps - warmup_steps)))

    scheduler = torch.optim.lr_scheduler.LambdaLR(optimizer, factor)
    scaler = torch.amp.GradScaler(device.type, enabled=device.type == "cuda")
    run_history, best = [], -1
    for epoch in range(epochs_per_run):
        network.train()
        correct, seen = 0, 0
        optimizer.zero_grad()
        for batch_number, (images, labels) in enumerate(tqdm(loader, desc=f"{run} epoch {epoch + 1}")):
            images = images.to(device, non_blocking=True).to(memory_format=torch.channels_last)
            labels = labels.to(device)
            with torch.autocast(device.type, dtype=torch.float16, enabled=device.type == "cuda"):
                outputs = network(images)
                loss = loss_function(outputs, labels) / settings["accumulate"]
            scaler.scale(loss).backward()
            if (batch_number + 1) % settings["accumulate"] == 0 or batch_number + 1 == len(loader):
                scaler.unscale_(optimizer)
                torch.nn.utils.clip_grad_norm_(network.parameters(), 1.0)
                scaler.step(optimizer)
                scaler.update()
                optimizer.zero_grad()
                scheduler.step()
            correct += (outputs.argmax(1) == labels).sum().item()
            seen += len(labels)
        probabilities, actual, validation_loss = predict_probabilities(network, validation)
        predicted = probabilities.argmax(1)
        row = {"epoch": epoch + 1, "training_accuracy": correct / seen,
               "validation_accuracy": accuracy_score(actual, predicted), "validation_loss": validation_loss,
               "macro_f1": f1_score(actual, predicted, average="macro")}
        run_history.append(row)
        pd.DataFrame(run_history).to_csv(run + "_history.csv", index=False)
        print(f"{run} epoch {epoch + 1}: train acc {row['training_accuracy']:.3f} | val acc {row['validation_accuracy']:.3f} | macro F1 {row['macro_f1']:.3f}")
        if row["macro_f1"] > best:
            best = row["macro_f1"]
            torch.save({"weights": network.state_dict(), "classes": class_names, "epoch": epoch + 1, "macro_f1": best,
                        "architecture": settings["model_name"], "image_size": 224, "training_seed": 42,
                        "no_youtube": settings["no_youtube"]}, run + "_model.pth")
            print("Saved best model")
    del network, optimizer
    torch.cuda.empty_cache()


for settings in new_runs:
    try:
        train_run(settings)
    except Exception:
        print("FAILED:", settings["run_name"])
        traceback.print_exc()
        torch.cuda.empty_cache()

# Score every saved model on its own image size, then the ensembles.
all_runs = dict(old_runs)
for settings in new_runs:
    if Path(settings["run_name"] + "_model.pth").exists():
        all_runs[settings["run_name"]] = 224

run_probabilities = {}
for run, size in all_runs.items():
    checkpoint = torch.load(run + "_model.pth", map_location=device, weights_only=True)
    assert checkpoint["classes"] == class_names
    network = make_network(checkpoint.get("architecture", "convnext_tiny"), pretrained=False)
    network.load_state_dict(checkpoint["weights"])
    cache_location = load_cache(size)
    validation = DataLoader(SkinDataset(full_validation_data, validation_transform), batch_size=32)
    probabilities, actual, _ = predict_probabilities(network, validation)
    run_probabilities[run] = probabilities
    predictions = full_validation_data.copy()
    predictions["predicted_label"] = [class_names[number] for number in probabilities.argmax(1)]
    predictions["correct"] = predictions["label"] == predictions["predicted_label"]
    predictions.to_csv(run + "_validation_predictions.csv", index=False)
    report = classification_report(actual, probabilities.argmax(1), labels=range(len(class_names)),
                                   target_names=class_names, output_dict=True, zero_division=0)
    pd.DataFrame(report).T.drop(index="accuracy", errors="ignore").to_csv(run + "_report.csv")
    del network
    torch.cuda.empty_cache()


not_youtube = (full_validation_data["source"] != "youtube").to_numpy()


def score(names):
    predicted = (sum(run_probabilities[name] for name in names) / len(names)).argmax(1)
    return {"models": " + ".join(names), "count": len(names),
            "accuracy": round(accuracy_score(actual, predicted), 4),
            "macro_f1": round(f1_score(actual, predicted, average="macro"), 4),
            "accuracy_no_youtube": round(accuracy_score(actual[not_youtube], predicted[not_youtube]), 4),
            "macro_f1_no_youtube": round(f1_score(actual[not_youtube], predicted[not_youtube], average="macro"), 4)}


new_names = [s["run_name"] for s in new_runs if s["run_name"] in run_probabilities]
rows = [score([name]) for name in run_probabilities]
rows.append(score(list(old_runs)))
if new_names:
    rows.append(score(new_names))
    rows.append(score(list(run_probabilities)))
summary = pd.DataFrame(rows)
summary.to_csv("overnight_summary_v2.csv", index=False)
print(summary.to_string(index=False))
