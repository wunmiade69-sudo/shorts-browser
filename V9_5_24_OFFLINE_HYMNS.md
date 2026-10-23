# Shorts Browser v9.5.24 — Offline Hymn Packs

## Offline access
- The English public-domain hymn texts and original Yoruba hymn texts bundled in `android/app/src/main/assets/reading/hymns-en.json` and `hymns-yo.json` work offline immediately.
- C&S source websites require internet. The C&S Hymns rights holder has explicitly advised that its collection cannot be shared or redistributed. The official C&S collection is not bundled. Do not import, export, or distribute its collection unless you have separate authorization that covers the intended use. The generic `Shorts Browser Hymn Pack` feature is for content you are authorized to store and use; it does not grant permission.
- Once an authorized pack is imported, the hymns are stored in this WebView's on-device local storage and can be opened and searched with no network connection.
- Import and export use Android's document picker. Exported packs are unencrypted. Only import/share content you have permission to store offline or redistribute.

## JSON pack format
Create UTF-8 JSON with this structure. Each `id` must be unique within the collection. `collection` may be `cs`, `english`, or `yoruba`. The lyrics and translations must be public-domain, original, or licensed for your intended use. The example `rightsNotice` is only a placeholder and is not evidence of permission.

```json
{
  "format": 1,
  "app": "Shorts Browser Hymn Pack",
  "collection": "cs",
  "language": "Mixed",
  "rightsNotice": "Used with permission for offline use",
  "hymns": [
    {
      "id": "cs-001",
      "number": "C&S 001",
      "title": "Hymn title",
      "language": "Yoruba",
      "author": "Optional attribution",
      "rights": "Permission/reference information",
      "stanzas": ["First stanza text", "Second stanza text"]
    }
  ]
}
```

The content strings above are placeholders, not actual hymn lyrics. Import supports up to 1,500 hymns and a 2 MB file size limit.

## Version and release
Version name: `9.5.24`, version code: `49`. Run tests and the browser/source consistency scripts before pushing. GitHub Actions must still verify Android Gradle compilation; source checks are not a substitute for an APK build.
