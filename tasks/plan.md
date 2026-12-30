# Plan: beginner-friendly Media Studio

User approved dark/gold direction and requested completing all pages without further questions.

## Design
Keep native Java, sans-serif UI and existing tokens: background #0b131b, cards #182431, gold #ecc981, text #f5f7f6, muted #b4c2cf, teal #82cfb7. Left-align copy; preview leads editor screens. Prefer task labels and visible tool groups to hidden horizontal choices. Avoid adding decorative animation or dependencies.

## Ordered slices
1. Launcher: action-led cards, separate file utilities, accessible 48dp navigation.
2. Photo: visible two-column tool chooser, concise workflow hint, tappable empty state, accessible panel close/selection, maintain save/undo.
3. Video: visible tool chooser, simple trim terminology, tappable empty state, accessible panels, maintain existing timeline/export behavior.
4. Animation: task-based home and grouped editor controls (add/draw, motion, project), visible layer access and clear workflow hints, preserve every existing callback and autosave.
5. Run full regressions, asset checker, Java audit and APK build. Review diff before push. Explicitly disclose any lack of Android rendering/install verification.

Dependency direction: shared tool-grid helper → photo/video; animation and launcher independent. No changes to media processing, music generation, project format or release identity.

## Risks
- Reparenting controls can break layout: reuse existing panel objects, replace only the tool-selector container.
- Source tests cannot prove native visuals: run build and native instrumentation if tooling exists; otherwise leave device checks pending.
- Large font wrapping: avoid fixed text heights and use two-column or stacked controls with 48dp minimum targets.

Tasks tracked in tasks/todo.md.

## Follow-up: app-wide typography
User subsequently requested compact Settings and remaining screens. Continue with SPEC-compact-app-typography.md: browser chrome → reading/game catalogue chrome → native studio/utility headings → full verification. Do not replace the existing pending APK verification task.
