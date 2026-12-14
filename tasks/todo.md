# Diwani Implementation Checklist

## Phase 1: Foundation
- [x] Baseline build command captured; environment pinned to JDK 21 + SDK 36.1
- [x] Real Cairo Arabic fonts bundled (`cairo_regular/semibold/bold/extrabold`)
- [x] Tesseract4Android `4.8.0` added through JitPack
- [x] Gemini / OkHttp / INTERNET permission removed
- [x] `ara.traineddata` + `eng.traineddata` bundled in `assets/tessdata`

## Phase 2: OCR + MVC
- [x] `InvoiceOcrEngine` (EXIF rotation, upscale, grayscale + contrast, Tesseract `ara+eng`)
- [x] `InvoiceTextParser` (Arabic/English labels, Arabic-Indic digits, thousands words, dates, receipt No.)
- [x] Controller wiring with live progress state
- [x] Scan dialog redesign (offline badge, progress, raw text, grouped fields)
- [x] MVC naming preserved: Room model + MainViewModel controller + Compose views

## Phase 3: Redesign
- [x] New warm-paper / deep-pine palette, shapes, Cairo typography (letter-spacing fixed)
- [x] Dashboard header, hero balance card, offline scan card
- [x] Top bar simplified; drawer retains zakat/PDF/backup/settings
- [x] Launcher icon rebranded (pine + gold)
- [x] PDF export uses embedded Cairo instead of the system fallback
- [x] Empty/loading/error states reviewed (dashboard, expenses, party details, trash, stats)
- [x] About card in Settings: app identity, description, version name + code (BuildConfig)
- [x] Version shown in drawer footer
- [x] Dark mode redesigned like Apple apps: pure black (#000000) background, #1C1C1E surface, vibrant teal/blue/purple/red accents
- [x] Dark-mode domain accents use Apple-style vibrant colors (blue for credit, purple for zakat, red for debit)
- [x] App icon replaced with the user-supplied neon Dal+Mim artwork (PNG legacy icons + transparent adaptive foreground)
- [x] Version number: 1.092
- [x] Expenses shown as a year ▾ → month ▾ → month expenses expandable tree (counts and totals per level)
- [x] `ExpenseGrouping.kt` + `ExpenseGroupingTest` (2 tests, TDD red→green)
- [x] About app card shows version 1.092 (3) from BuildConfig

## Phase 4: Verification
- [x] Parser unit tests written (Arabic, Arabic-Indic digits, الف multiplier, derived balance, English)
- [x] Full unit test suite: 25 tests pass (8 test classes)
- [x] `assembleDebug` APK: `app/build/outputs/apk/debug/app-debug.apk` (44 MB, arm64-v8a + armeabi-v7a)
- [x] APK verified: no INTERNET permission, tessdata + Cairo fonts + Tesseract natives present, debug-signed
- [x] Final APK: `/home/drm/Downloads/Diwani-1.092-debug.apk` (versionName=1.092, SHA-256 927ecf8b70e2b3c88994349ca4b0f6899b9affc7a31a979688f002e5bc198d97)

- [x] App icon artwork from `/home/drm/Downloads/1797178893041.jpg` converted to launcher PNGs
