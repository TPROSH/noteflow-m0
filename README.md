# Noteflow M1 — Daily Usability, Hyperlinks, Zoom/Lock & Page Manager

Built for **Motorola Moto Pad 60 Pro (Android 16 / API 36)** using 100% open-source Apache-2.0 libraries.

## What's New in M1
- **Autosave & Crash Recovery:** Every stroke (serialized via `androidx.ink.storage`) and page edit writes atomically to local storage on pen-up.
- **Undo / Redo:** Works across both drawing/erasing and Page Manager actions.
- **Stroke Eraser:** Drag across strokes to erase cleanly with visual cursor feedback.
- **Nearby-Page LRU Cache (`±2` pages):** Keeps 454-page planners fast and lightweight in RAM.
- **Clickable PDF Hyperlinks:** Uses Android 16's native `PdfRenderer.Page.getGotoLinks()`. Switch to **Links** in the toolbar to tap `INDEX`, `JAN-DEC`, or `VIEW WEEK` and jump straight to the target page.
- **Zoom-to-Fit, Frame Lock & Go-to-Page:** Bottom-left Notewise-style pill with spring zoom-to-fit, Frame Lock toggle, and bounded Go-to-Page validation (rejects `<= 0` or `> totalPages`).
- **Notewise-Style Page Manager Grid:** Smooth animated thumbnail grid with Duplicate, Rotate 90°, Bookmark, Delete, and a `+` multi-position **Universal Import Pipeline** (New ruled page, Import PDF, Import Images with EXIF conversion — inserted *After current*, *Before current*, *First page*, or *Last page*).

## M1 Pass/Fail Checklist
- [ ] **Crash Recovery:** Write on a page, force-close Noteflow M1 from Recents, reopen — 100% of strokes and pages return.
- [ ] **Hyperlinks:** Import `2027 Planner, Sunday Start, Blue Striped Cover.pdf`, switch to **Links**, tap `MAR` or `VIEW WEEK` — jumps to the exact page.
- [ ] **Go-to-Page Validation:** Tap `Page X / N`, enter `-1` and `999` (both show red invalid-page error), then enter `2` (jumps to page 2).
- [ ] **Zoom & Frame Lock:** Zoom to 150%, toggle **Locked**, verify canvas won't drift; tap **Zoom to Fit** to spring back to 100%.
- [ ] **Page Manager & Multi-Position Import:** Open Grid view, duplicate a page, rotate 90°, bookmark it, and import an image at **First page** and **Last page**.
