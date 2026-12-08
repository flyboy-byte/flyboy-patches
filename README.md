# Flyboy Patches

Personal patch bundle for YouTube, YouTube Music and Reddit, forked from
[Morphe Patches](https://github.com/MorpheApp/morphe-patches) (itself based on
[ReVanced](https://github.com/ReVanced)).

This is an independent, modified version and is **not** the official Morphe
project. It is not affiliated with or endorsed by Morphe.

## Changes from upstream
- Rebranded bundle metadata (name, author, source).
- Gboard: **Typing capture (local)** patch (`patches/.../gboard/capture/`, extension in `extensions/gboard/`). Off by default. Logs masked typing statistics on the phone only; see below.
- Custom additions live in `patches/src/main/kotlin/app/morphe/patches/youtube/custom/`.
- Full change history is in the Git log.

The upstream patch list is kept in `docs/UPSTREAM_README.md`.

## License
GPLv3 with the additional Section 7 terms from the upstream project.
See [LICENSE](LICENSE) and [NOTICE](NOTICE). Both must stay with any copy
you distribute, and the "Morphe" name and logos may not be used for this fork.

## Gboard typing capture (prototype)
Pin Gboard `18.5.4.993608717-release-arm64-v8a` (original APK from a source you trust). Select
**Typing capture (local)** together with **Clone app** so the patched copy installs beside Play Gboard.
The log is in the clone's private storage (`files/capture/cap-YYYYMMDD.jsonl`) and is deleted after 7 days.
It skips password, email, URL, number, name, address and incognito fields, and stores word length and
case shape rather than the words. The patch adds a **Typing capture** app icon with a summary, **Export to
Downloads now** (writes `Downloads/gboard-capture/gboard-capture-YYYYMMDD.txt`), Pause, an optional hourly
auto-export (off by default) and Delete all. Only use it on a phone whose owner knows it is running.
Status: not yet run on a device. Design notes: flyboy-byte/tokalot `tools/gboard-capture-mod/`.
