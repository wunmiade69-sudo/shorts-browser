# Shorts Browser v9.5.48 — Local Search Suggestions

## Changes
- Adds a compact autocomplete panel to the dedicated search screen.
- Suggestions are derived only from the user's existing on-device recent searches and recently visited page titles/URLs.
- Selecting a suggestion uses the existing search submission path and configured search engine.
- Escape hides suggestions; the existing search history clear action remains available.
- No remote suggestion service, new permissions, SDKs, database migrations, or native activity changes.
- Version code 73 / version name 9.5.48. Application ID and data stores remain unchanged.

## Existing functionality deliberately reused
The source already includes multi-tab WebViews, tab previews/switching, bookmarks, history, a managed download store, Wi-Fi-only download policy, private browsing, and backup/restore. This release does not duplicate or replace those systems.

## Safety
Suggestions are local-only until the user selects one. Labels are rendered with `textContent`, not HTML. No browsing history is sent to a third party by this feature.
