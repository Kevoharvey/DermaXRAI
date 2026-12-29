# DermaXRAI documentation

Version 2 was updated on 11 December 2026. Version 1 was written on 4 December 2026 for branch
`feature/disease-medicine-dataset` at commit `798a966`.

| Document | For | Contents |
|---|---|---|
| [Version 2: Project overview](version2_project_overview.md) | Reviewers, presentations | Purpose, requirements, technologies, architecture, history and data in numbers, features, how to run, testing, challenges, status |
| [Version 1: Line-by-line code walkthrough](version1_code_walkthrough/00_scope_and_reading_guide.md) | Developers | Every source file in order (Parts 1–11), then architecture, algorithms, bugs, documentation contradictions, suggestions and glossary (Part 12) |

## 1. Where to start

- **To present the project:** Version 2, sections 1, 4, 5 and 7.
- **To change the code:** Version 1, Part 12, then the part for the file you are changing.

## 2. Conventions

- **Code excerpts:** copied exactly from the repository; line numbers refer to commit `798a966`.
- **Facts vs suggestions:** suggestions appear only in Version 1 Part 12, section 9, and in Version 2's next
  steps.
- **"(inferred)":** a conclusion the code or history does not state directly.

**Note:** the training notebook has changed since `798a966` (new cleaning steps, more runs, the ranking in
section 17.5). Section numbers and data sizes in Version 1 describe that commit. In today's notebook, Part 1 is sections 1–11,
Part 2 (Swin-T, ResNet18 and ConvNeXt) is sections 12–21 and Part 3 (medicines) is section 22.
