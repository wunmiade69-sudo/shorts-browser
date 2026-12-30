# Media Studio upgrades

## Approved capability map
| Module id | Responsibility | Depends on |
|---|---|---|
| media-studio-home | Choose a creative tool; find file utilities and help | — |
| photo-editor | Simplify preview, tool discovery, undo and saving | — |
| video-editor | Simplify timeline, editing tools and export | — |
| animation-editor | Simplify scene setup, layers, motion and export | — |

Build order approved in conversation: media-studio-home → photo-editor → video-editor → animation-editor.
Each editor retains its existing activity entry point. Later modules get their own specifications.

## Objective: media-studio-home
Help a beginner immediately choose Edit photo, Edit video or Create animation without changing how the editors work.

## Assumptions
- Continue the existing native Android Java UI and dark/gold studio identity.
- Preserve existing projects, editor capabilities, archive tools and help navigation.
- Upgrade only this launcher in the first implementation slice, not the shared editor appearance.
- No new dependencies, music, permissions or release-version changes.

## Success criteria
- Three primary cards use action-led labels: Edit photo, Edit video and Create animation, with a short plain-language description.
- Existing PhotoStudioActivity, VideoStudioActivity and AnimationStudioActivity destinations remain intact.
- ZIP & APK tools remain available in a visually separate file-utilities section.
- A brief Choose a tool introduction explains the next step without a tutorial wall.
- Back and Help controls have explicit accessibility labels, keyboard focus and at least 48dp touch targets.
- Cards wrap copy rather than truncate it; vertical scrolling accommodates smaller screens and larger system fonts.
- Card spacing is at least 12dp; no decorative scroll tracks.
- Entry motion continues to respect the existing reduced-motion behavior.
- Existing regression tests remain intact; new tests verify labels, destinations, utilities separation and accessible navigation.

## Stack and structure
- Native Java Android activities using existing StudioUi helpers; no web mockup substituted for native verification.
- Launcher: android/app/src/main/java/com/shorts/downloader/MediaStudioActivity.java.
- Shared helpers: android/app/src/main/java/com/shorts/downloader/StudioUi.java (read/reuse; avoid global changes in this slice).
- Regression tests: tests/test_media_studio_home.py.

## Commands
Run from the repository root:
- Targeted tests: python -B -m unittest discover -s tests -p 'test_media_studio_home.py' -v
- Full regression: python -B -m unittest discover -s tests
- Asset contracts: python3 scripts/check_browser_only.py
- Syntax audit: java tests/java/JavaSyntaxAudit.java android/app/src/main/java
- Android build: existing .github/workflows/android.yml after authorized push; do not change signing or CI configuration.

## Code style
Retain four-space Java indentation, existing StudioUi helpers and explicit Intent destinations:
```java
startActivity(new Intent(this, PhotoStudioActivity.class));
```
Use small launcher-local helpers rather than duplicating shared UI infrastructure.

## Testing and verification
Add failing source-contract regressions before implementation, then run the targeted and full suites and Java syntax audit. Source contracts do not prove rendering or touch behavior. Verify a native APK on an Android device/emulator where available; otherwise explicitly disclose that small-screen, large-font and TalkBack visual/interaction checks remain pending.

## Boundaries
- Always: preserve routes/features, originals and regression contracts; keep changes scoped to this page.
- Ask first: new dependencies, shared editor redesign, permissions, signing/CI changes or release identity changes.
- Never: remove tests to hide failures, overwrite user work, claim browser screenshots verify native UI, or change editing/export behavior in this launcher slice.

## Review status
Capability map and first-page specification approved in conversation. User requested execution of all four pages without further approval stops.
