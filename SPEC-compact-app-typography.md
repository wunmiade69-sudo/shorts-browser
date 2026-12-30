# Compact app typography follow-up

User requested Settings and the remaining UI be corrected in one step-by-step pass without further approval questions.

## Scope and order
1. Browser Settings, home, search and help: page titles 20px, section titles 14px, unchanged readable 12px labels; 13px search/field controls. Prevent automatic mobile text inflation without disabling pinch zoom or explicit larger text.
2. Reading-library and game-catalogue chrome: reduce oversized headings only. Preserve scripture/book text sizes, reader A+/A− controls and active game boards.
3. Native screens: compact shared studio headings (20sp page, 22sp hero, 15sp section), 13sp prose/buttons; trim oversized selected utility headings. Preserve system font scaling and glyph/icon sizes. Keep navigation controls at least 48dp.
4. Update studio help to match actual visible tool names and export behavior.

## Implementation and verification
Existing Java/native and HTML/CSS structure, no dependencies, global font-scale clamps or new permissions. Source regressions live in tests/test_compact_app_typography.py. Keep existing source contracts; the final scoped CSS typography block takes precedence where earlier release selectors are intentionally retained.

Run python -B -m unittest discover -s tests, python3 scripts/check_browser_only.py and java tests/java/JavaSyntaxAudit.java android/app/src/main/java. Verify computed browser styles at 360/390px in both themes and with larger text enabled. Run the existing Android Actions build after push. Device/emulator rendering is not available locally and must not be claimed.

## Acceptance
Settings headings, field text and native studio headings use the compact scale. All features and release metadata remain unchanged. No reader-content or game-board font rule is reduced. Touch targets and explicit accessibility font options remain intact.
