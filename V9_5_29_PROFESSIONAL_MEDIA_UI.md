# Shorts Browser v9.5.29 — Professional Media Studio UI refresh

## What changed

- Introduced one shared native design system for the media tools: matching charcoal/teal/gold colours, consistent rounded surfaces, clearer type hierarchy, reusable hero headers, action buttons, fields and status panels.
- Reworked the Media Studio home into three clearly differentiated tool cards: Photo Studio, Video Studio, and ZIP & APK tools. Each card states the actual capability before the user opens it.
- Added a photo preview empty state, a more deliberate preview frame, grouped editing controls, stronger metadata labels and consistent light/colour sliders. The source picture remains unchanged, and Save a copy/edit controls stay disabled until a readable photo is loaded.
- Reworked Video Studio with a proper preview placeholder, separate start/end fields, an explicit audio option, and a visible explanation that fast stream-copy cuts align to a nearby keyframe. Trim/export controls stay disabled until Android reads the selected video metadata successfully.
- Reworked ZIP & APK tools with a labelled archive picker, clearer safe-extraction messaging, file-type tiles, readable long filenames and safer initial action states. Extract buttons are enabled only after archive inspection; APK installation still requires explicit user action.
- Removed fragile action lookup based on a fixed child index and stored the actual Extract controls directly.
- Increased Android versionCode to 54 and versionName to 9.5.29. Updated the embedded browser/reader cache versions.

## Validation

Run `python -m unittest discover -s tests -q`, `python scripts/check_browser_only.py`, `python scripts/check_scripture_assets.py`, and the Java source syntax audit described in the Termux guide. These checks do not replace a real Gradle/APK build or testing on a physical Android phone. The full KJV chapter/verse content is still expected to be prepared by the repository's GitHub Actions workflow; a local asset scan reporting 0/66 complete KJV books is not proof that the final APK contains the complete Bible.

## Feature limitations kept explicit

- Video editing remains a lightweight preview-and-trim workflow, not a multitrack editor. Trimming is keyframe-aligned and can differ from the exact requested time. There is no added music timeline, transition system, or frame-by-frame editor in this release.
- Photo edits use a sampled working bitmap on very large images to limit memory use. Save a copy to preserve the original.
- ZIP extraction is bounded by size and entry count limits and asks the user to choose a destination folder. Android controls APK installation confirmation.
