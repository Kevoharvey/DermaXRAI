# Experiment: ConvNeXt V2 Base (FCMAE pre-training, then ImageNet-22K and 1K fine-tuning), full training data.
# The ONLY change vs convnext_base_22k_v1 is the pretrained weights / architecture version (V1 -> V2);
# same recipe, same seed, same training and validation sets.
# Run after sections 1 to 11 of mainmodel_convnext.ipynb:   %run -i train_convnextv2_base.py
import math
import traceback
import timm

run_name = "convnextv2_base_22k_v1"
reference_run = "convnext_base_22k_v1"
model_name = "convnextv2_base.fcmae_ft_in22k_in1k"
cap_per_video = None  # None = full training data, no cap
batch, accumulate, epochs_per_run = 16, 2, 6
cache_224 = Path(r"D:\dermaxrai_cache")


def capped_training_rows(pool, cap, seed=42):
    order = pd.Series(np.random.default_rng(seed).random(len(pool)))
    rank = order.groupby(pool["group"].to_numpy()).rank(method="first").to_numpy()
    keep = (pool["source"] != "youtube").to_numpy() | (rank <= cap)
    return pool[keep]


def load_cache(size, folder):
    location = {}
    for name, rows in [("train", training_pool), ("validation", full_validation_data)]:
        saved = pd.read_csv(folder / (name + "_files.csv"), keep_default_na=False).iloc[:, 0].tolist()
        assert saved == rows["filename"].tolist(), "Cache does not match the current split: " + name
        array = np.load(folder / (name + ".npy"), mmap_mode="r")
        assert array.shape[1:] == (size, size, 3)
        for position, filename in enumerate(rows["filename"]):
            location[filename] = (array, position)
    return location


def make_network():
    network = timm.create_model(model_name, pretrained=True, num_classes=len(class_names), drop_path_rate=0.3)
    return network.to(device).to(memory_format=torch.channels_last)


def subset_table(frame, reference):
    rows = []
    for subset in ["all", "without youtube", "youtube only"]:
        if subset == "all":
            mask = frame["source"].notna()
        elif subset == "without youtube":
            mask = frame["source"] != "youtube"
        else:
            mask = frame["source"] == "youtube"
        part = frame[mask]
        row = {"subset": subset, "n": len(part),
               "accuracy": round(accuracy_score(part["label"], part["predicted_label"]), 4),
               "macro_f1": round(f1_score(part["label"], part["predicted_label"], average="macro"), 4)}
        if reference is not None:
            ref = reference[mask.to_numpy()]
            row["ref_accuracy"] = round(accuracy_score(ref["label"], ref["predicted_label"]), 4)
            row["ref_macro_f1"] = round(f1_score(ref["label"], ref["predicted_label"], average="macro"), 4)
            row["diff_accuracy"] = round(row["accuracy"] - row["ref_accuracy"], 4)
            row["diff_macro_f1"] = round(row["macro_f1"] - row["ref_macro_f1"], 4)
        rows.append(row)
    return pd.DataFrame(rows)


def main():
    if Path(run_name + "_model.pth").exists():
        print("Stopped: model file already exists, not overwriting:", run_name + "_model.pth")
        return
    global cache_location
    cache_location = load_cache(224, cache_224)

    rows = training_pool if cap_per_video is None else capped_training_rows(training_pool, cap_per_video)
    youtube_rows = rows[rows["source"] == "youtube"]
    assert set(rows["label"]) == set(class_names)
    print(run_name, "| training images:", len(rows), "of", len(training_pool),
          "| youtube frames kept:", len(youtube_rows), "of", int((training_pool["source"] == "youtube").sum()))

    torch.manual_seed(42)
    loader = DataLoader(SkinDataset(rows, training_transform), batch_size=batch, shuffle=True)
    validation = DataLoader(SkinDataset(full_validation_data, validation_transform), batch_size=32)
    counts = rows["label"].value_counts()
    weights = torch.tensor([1 / math.sqrt(counts[name]) for name in class_names], dtype=torch.float32)
    loss_function = nn.CrossEntropyLoss(weight=(weights / weights.mean()).to(device), label_smoothing=0.1)
    network = make_network()
    head = [p for n, p in network.named_parameters() if n.startswith("head.")]
    backbone = [p for n, p in network.named_parameters() if not n.startswith("head.")]
    optimizer = torch.optim.AdamW([{"params": backbone, "lr": 1e-4}, {"params": head, "lr": 1e-3}], weight_decay=0.05)
    steps_per_epoch = math.ceil(len(loader) / accumulate)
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
        for batch_number, (images, labels) in enumerate(tqdm(loader, desc=f"{run_name} epoch {epoch + 1}")):
            images = images.to(device, non_blocking=True).to(memory_format=torch.channels_last)
            labels = labels.to(device)
            with torch.autocast(device.type, dtype=torch.float16, enabled=device.type == "cuda"):
                outputs = network(images)
                loss = loss_function(outputs, labels) / accumulate
            scaler.scale(loss).backward()
            if (batch_number + 1) % accumulate == 0 or batch_number + 1 == len(loader):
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
        pd.DataFrame(run_history).to_csv(run_name + "_history.csv", index=False)
        print(f"{run_name} epoch {epoch + 1}: train acc {row['training_accuracy']:.3f} | val acc {row['validation_accuracy']:.3f} | macro F1 {row['macro_f1']:.3f}")
        if row["macro_f1"] > best:
            best = row["macro_f1"]
            torch.save({"weights": network.state_dict(), "classes": class_names, "epoch": epoch + 1, "macro_f1": best,
                        "architecture": model_name, "image_size": 224, "training_seed": 42,
                        "no_youtube": False, "cap_per_video": cap_per_video}, run_name + "_model.pth")
            print("Saved best model")

    # Score the best epoch on the full validation set and on the subsets (same method as the earlier runs).
    checkpoint = torch.load(run_name + "_model.pth", map_location=device, weights_only=True)
    assert checkpoint["classes"] == class_names
    network.load_state_dict(checkpoint["weights"])
    probabilities, actual, _ = predict_probabilities(network, validation)
    predictions = full_validation_data.copy()
    predictions["predicted_label"] = [class_names[number] for number in probabilities.argmax(1)]
    predictions["correct"] = predictions["label"] == predictions["predicted_label"]
    predictions.to_csv(run_name + "_validation_predictions.csv", index=False)
    report = classification_report(actual, probabilities.argmax(1), labels=range(len(class_names)),
                                   target_names=class_names, output_dict=True, zero_division=0)
    pd.DataFrame(report).T.drop(index="accuracy", errors="ignore").to_csv(run_name + "_report.csv")
    reference = None
    if Path(reference_run + "_validation_predictions.csv").exists():
        reference = pd.read_csv(reference_run + "_validation_predictions.csv", keep_default_na=False)
        assert reference["filename"].tolist() == predictions["filename"].tolist()
    summary = subset_table(predictions, reference)
    summary.to_csv(run_name + "_summary.csv", index=False)
    print("Best epoch:", checkpoint["epoch"], "| reference run:", reference_run)
    print(summary.to_string(index=False))

    # Probabilities for later ensembles, then ensembles with the saved Base probabilities (equal average).
    if not Path(run_name + "_validation_probabilities.npy").exists():
        np.save(run_name + "_validation_probabilities.npy", probabilities)
    not_youtube = (full_validation_data["source"] != "youtube").to_numpy()
    saved = {"base": "convnext_base_22k_v1", "cap16": "convnext_base_22k_cap16_v1"}
    parts = {"v2": probabilities}
    for short, name in saved.items():
        file = Path(name + "_validation_probabilities.npy")
        if file.exists():
            parts[short] = np.load(file)
            assert parts[short].shape == probabilities.shape, "Saved probabilities do not match: " + name
        else:
            print("missing (ensemble skipped):", file)
    combos = [["v2"], ["base"], ["base", "v2"], ["base", "cap16"], ["base", "cap16", "v2"]]
    table = []
    for combo in combos:
        if all(name in parts for name in combo):
            predicted = (sum(parts[name] for name in combo) / len(combo)).argmax(1)
            table.append({"models": " + ".join(combo),
                          "accuracy": round(accuracy_score(actual, predicted), 4),
                          "macro_f1": round(f1_score(actual, predicted, average="macro"), 4),
                          "acc_no_youtube": round(accuracy_score(actual[not_youtube], predicted[not_youtube]), 4),
                          "f1_no_youtube": round(f1_score(actual[not_youtube], predicted[not_youtube], average="macro"), 4)})
    table = pd.DataFrame(table)
    table.to_csv(run_name + "_ensemble_summary.csv", index=False)
    print(table.to_string(index=False))
    del network, optimizer
    torch.cuda.empty_cache()


try:
    main()
except Exception:
    print("FAILED:", run_name)
    traceback.print_exc()
    torch.cuda.empty_cache()
