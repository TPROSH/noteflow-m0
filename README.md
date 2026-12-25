# Noteflow M0 — Ink Feel & Planner PDF Proof-of-Concept

Built for **Motorola Moto Pad 60 Pro (Android 16 / API 36)** using 100% open-source Apache-2.0 libraries:
- **Jetpack Ink 1.0.0** (`InProgressStrokes` + `CanvasStrokeRenderer` + `input-motionprediction`)
- **Android 16 native `PdfRenderer`** with `getGotoLinks()` detection
- **Hardware-level Palm Rejection** (blocks finger/palm touches on canvas while keeping toolbar finger-tappable)

## How to Build the APK on Your Tablet (Free, Zero Laptop)

1. Open **github.com** in Chrome on your tablet and create a new repository (e.g. `noteflow-m0`).
2. Extract `NoteflowM0.zip` on your tablet and upload the files (or open the repo in **GitHub Codespaces** in Chrome and drag-and-drop the zip, then `unzip NoteflowM0.zip && git add . && git commit -m "M0" && git push`).
3. Open the **Actions** tab in your GitHub repo (either in Chrome or the GitHub Play Store app).
4. Wait ~2-3 minutes for **Build Noteflow M0 APK** to turn green, then tap **Artifacts -> NoteflowM0-debug-apk** to download the zip containing `app-debug.apk`.
5. Tap `app-debug.apk` on your Moto Pad 60 Pro to install and run the M0 Pass/Fail test!

## M0 Pass/Fail Checklist
- [ ] **Ink Lag:** Write quickly with Moto Pen Pro — strokes follow the pen tip smoothly at 144Hz.
- [ ] **Palm Rejection:** Rest your full palm on the screen while writing — 0 stray dots.
- [ ] **Planner PDF Load:** Tap **Open PDF**, pick `2027 Planner, Sunday Start, Blue Striped Cover.pdf`, flip to page 2 (Planner Dashboard), and check the `Links:` counter in the top bar (confirms Android 16 `getGotoLinks()` detects your planner's hyperlinks!).
