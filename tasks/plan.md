# Implementation Plan: Diwani Redesign + Offline Arabic Invoice OCR

## Overview
Redesign the existing Arabic debt-ledger Android app (ديوني) with a calm, premium "ledger" visual system, make Cairo the real Arabic UI typeface, replace the online Gemini invoice scanner with a fully offline Tesseract OCR pipeline (Arabic + English + digits), and produce an installable debug APK.

## Architecture Decisions
- Keep the existing Room data layer as the **Model**.
- Make `MainController` the explicit **Controller** (lifecycle-aware state + actions), with a compatibility alias for existing tests.
- Keep Compose screens as the **View** layer.
- Use Tesseract4Android with bundled `ara.traineddata` + `eng.traineddata`; no network at runtime.
- Parse OCR text with a pure-Kotlin `InvoiceTextParser` so it can be unit tested without native libraries.
- Bundle real Cairo Arabic weights instead of the current Latin-only subset.

## Task List

### Phase 1: Correctness + Foundation
- [ ] Build baseline and record failures.
- [ ] Replace Latin-only Cairo with Arabic-capable Cairo weights (400/600/700/800).
- [ ] Add Tesseract4Android dependency + JitPack repository; remove Gemini/OkHttp/Internet permission.
- [ ] Add Arabic + English traineddata to assets and copy to app-private storage on first scan.

### Phase 2: Offline OCR + MVC
- [ ] Implement `InvoiceOcrEngine` (orientation, scaling, grayscale/contrast, Tesseract `ara+eng`).
- [ ] Implement `InvoiceTextParser` for Arabic receipt labels, Arabic-Indic digits, amounts, dates, receipt numbers.
- [ ] Wire Controller/ViewModel to offline OCR, expose progress + raw text, improve scan dialog.
- [ ] Introduce explicit Controller naming (MVC) with no test breakage.

### Phase 3: Redesign
- [ ] New premium ledger palette, shapes, typography, and subtle background.
- [ ] Redesign dashboard hero/summary, quick actions, scan entry, cards.
- [ ] Redesign top bar/drawer/bottom navigation for consistency.
- [ ] Redesign scan dialog states (empty, scanning, review, error).
- [ ] Refresh launcher icon/adaptive icon.

### Phase 4: Verification
- [ ] Add parser unit tests (Arabic labels, Arabic-Indic digits, dates, totals).
- [ ] Run unit/Robolectric tests and focused build.
- [ ] Build release-ready debug APK and verify artifact.
- [ ] Smoke-test on emulator/device if available; otherwise document installation.

## Risks and Mitigations
| Risk | Impact | Mitigation |
|------|--------|------------|
| Tesseract native dependency not resolvable | High | Verify JitPack resolution before UI work; fallback to tess-two if needed |
| OCR accuracy on low-quality photos | Medium | Preprocess, label-aware parser, editable review fields, raw-text expander |
| Large APK from traineddata | Medium | Bundle only `ara` + `eng`, use standard models, report size |
| Refactor breaks existing tests | High | Keep compatibility aliases; run tests before APK |
| Build environment lacks SDK/JDK | High | Use existing `/tmp/opencode/toolchain` JDK 21 + SDK 36 |

## Open Questions
- None blocking. Assumption: gallery + camera capture are both local, and OCR is on-device only.
