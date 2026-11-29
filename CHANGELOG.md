# Changelog

MindfulKey for Android (`android/`). Versions follow semver; `versionCode = 100000 + major*10000 + minor*100 + patch`.
OpenKey's own history is in `OpenKey/CHANGELOG.md`.

## 0.1.0 - 2026-11-29

First MindfulKey release, based on HeliBoard 4.2 with the OpenKey Vietnamese engine, aiming at Laban Key's feature set.

### Typing
- Vietnamese input through the OpenKey engine: Telex, simple Telex, VNI, old or new tone placement, quick start and end consonants, text shortcuts.
- Re-toning an existing word from the cursor ("toi" + s -> "tói").
- English words restored automatically when they are not Vietnamese syllables.

### Suggestions
- Vietnamese dictionary (about 19,000 words, built from the Leipzig corpora) with next-word predictions and typing without marks.
- Sentence-start suggestions ("Vâng", "Dạ", "Em", ...) learned from the user's own sentence starts.
- Emoji suggestions for Vietnamese words, phrase suggestions, 3 or 5 suggestion slots.
- Shop, brand and place names for capitalized words, from a bundled offline list (OpenStreetMap, name-suggestion-index).
- "Xoá từ đã học" and optional sync of learned words through the user's own Google Drive (hidden app folder).

### Keyboard
- Laban-like defaults, number row modes, VNI mark hints on the number row, 3x3 number pad.
- Keyboard modes: normal, one-handed, floating, raised ("Trên cao"); split keyboard "automatic by screen size".
- Language key and space-bar picker that only cycle MindfulKey's own languages.
- Emoji button always on the suggestion strip, symbol and fancy-text tabs, notes, clipboard and shortcuts panel.
- Built-in themes, theme creator with photo background, 10 key sounds and 6 touch effects.

### App
- Vietnamese and English interface, following the phone's language by default, switchable on the first setup page.
- Two-step setup with a try-typing page, settings reset, About page with licences.
- No Android cloud backup; the network is only used by the optional learned-words sync.
