# WhatsApp patches: decisions for the first version (2.19.0)

This is the decision log for the first, proof-of-concept WhatsApp release. It is written so a new
session (person or AI) can pick the work up with no other context. The technical detail behind
each point is in [WHATSAPP_RESEARCH.md](WHATSAPP_RESEARCH.md); how to pull in newer upstream code
is in [UPSTREAM_SYNC.md](UPSTREAM_SYNC.md).

## Where things stand

- Released in bundle **2.19.0** (PR #17, merged 2026-12-10, tag `v2.19.0`, commit `9c4b566`).
- 10 WhatsApp patches for `com.whatsapp` 2.26.42 to 2.26.48.72 (list in
  `patches/.../whatsapp/WhatsAppCompatibility.kt`).
- **Every WhatsApp patch is off by default** (`default = false` in each `bytecodePatch`/`resourcePatch`).
- **Nothing has been tested on a phone.** Everything was compile-checked only (branch CI run
  48583786416), because no WhatsApp APK was available to the build environment.
- The work branch `claude/project-thread-z7rx7x` is what PR #17 squash-merged. Its commit
  `21c9d50` ("import MightyMich's patches as-is for research") holds the untouched upstream
  files, if the original code is ever needed again; later commits on it show each step.

## Decisions, in the order they were made

### 1. Start from MightyMichs-Patches, but don't trust it

Logan pointed at [mich111discord/MightyMichs-Patches](https://github.com/mich111discord/MightyMichs-Patches)
(GPL-3.0). Its WhatsApp folder had 20 patches for WhatsApp 2.26.42 to 2.26.48, built against
morphe-patcher 1.14.1, and upstream says most of it was written by AI (Grok). It was copied in as-is
at commit `3ec12a4` (v1.21.0, 2026-12-09) and reviewed before anything shipped.

Finding: only three were real, targeted patches: **Keep deleted messages**, **Read receipts** and
**Usage data** (Falco). They anchor on things that survive R8 obfuscation (log strings, the few
class names WhatsApp keeps). Most of the rest searched for obfuscated method names by keyword
(`isExpired`, `sendPresence`, names containing "view"/"once"...) and would almost certainly change
nothing, while still reporting success. Upstream also warns that some of its users were banned
(its issue #94).

### 2. Port from a tested open-source project rather than ask for APKs

Logan's standing preference: port from a maintained, tested open-source project instead of
reverse-engineering from APKs he has to supply. The Facebook patch was done that way from
Hushfacebook (see [FACEBOOK_PROVENANCE.md](FACEBOOK_PROVENANCE.md)).

For WhatsApp the source chosen is [Dev4Mod/WaEnhancer](https://github.com/Dev4Mod/WaEnhancer)
(GPL-3.0 Xposed module, read at `88f9e7d`, v1.7.0, 2026-12-09). It finds its hooks at runtime by
WhatsApp's own log strings (`app/src/main/java/com/wmods/wppenhacer/xposed/core/devkit/Unobfuscator.kt`),
so its lookups are a tested map of where things live. `WaAnchors.kt` does the same lookups at
patch time and edits the bytecode instead of hooking.

### 3. Rewrite four patches on WaEnhancer's anchors

| Patch | Anchor string |
|---|---|
| Typing indicator | `HandleMeComposing/sendComposing` |
| Freeze last seen | `presencestatemanager/setAvailable/new-state` |
| View once media (received only) | `INSERT_VIEW_ONCE_SQL`, plus `FMessage/getSenderUserJid/key.id` for the message class |
| Remove Meta AI | `Unknown BooleanField` (server-flag getter; flags 7413, 8025, 6251 forced false) |

Rule adopted: **a missing anchor stops the build with an error**, rather than quietly patching
nothing. The kept patches that still search loosely now log how many methods they changed and warn
at 0.

### 4. Keep the three real patches, with one change

- **Read receipts** (anchor `ReadReceipts/sendReceiptForIncomingMessage ignoring key=` and
  `SendReadReceiptJob`) and **Usage data** (`WAFalcoLoggerImpl` methods) kept as ported.
- **Keep deleted messages** (anchor `msgstore/revoke: Failed to re-insert revoked message:`) now
  only keeps *other people's* deletes; a revoke whose key is fromMe goes through, as WaEnhancer does.
- Resource-only halves kept: **App icon**, **Black AMOLED theme (resources)**, **Enable local
  backup (manifest)**. Their name-matched "gates" halves were dropped.

### 5. Drop the rest

Dropped: Bypass software expired, Raise linked devices limit, Scheduled messages, Spoof shared
location, HD media, MicroG compatibility, and the Mods settings entry/resources. Reasons: they
couldn't work as written, the server enforces the limit anyway, WhatsApp already has the feature,
or it isn't a Flyboy goal.

**The force-update bypass will not be rebuilt.** Logan sees running an expired build as part of
ban evasion, and it is the clearest signal to WhatsApp that a client is modified.

### 6. Ban risk: inform, don't evade

Any re-signed WhatsApp carries modification-related enforcement risk. The exact current
registration/authenticity checks have not been established here (clarified 2026-12-22).
Flyboy will **not** forge authenticity proofs or bypass integrity protections. Everything defaults to off, the
README and patch descriptions say to use a number you can lose, and the research doc separates
patches that only change your own screen (lower extra risk) from ones that change what your client
sends (read receipts, typing, presence: higher).

### 7. Ship early, iterate

Logan's release habit is that a merge to `main` publishes a release, and it is fine to ship an
untested, off-by-default first version and fix it from phone feedback. That is why 2.19.0 went out
compile-checked only.

### 8. Bookkeeping choices

- Package renamed from `mightymich.morphe.patches.com.whatsapp` to `app.morphe.patches.whatsapp`.
- Every ported file starts with a header naming the source file and commit, and says
  "Modified for Flyboy Patches" where changed. `WaAnchors.kt` names the WaEnhancer commit and files.
- NOTICE and README credit both sources. Upstream's preview PNGs under `icons/` were not copied;
  the icon patch embeds its images in `WhatsAppIconAssets.kt`.
- Upstream built on morphe-patcher 1.14.1; the files compiled unchanged on this repo's 2.5.0.

## Open items for the next version

1. Get a WhatsApp APK (it has to come from Logan; see the environment notes in
   [UPSTREAM_SYNC.md](UPSTREAM_SYNC.md)) and check which anchors hit, e.g. an androguard dump of
   strings, classes and the methods each patch touches.
2. Phone-test on a spare number: the four rewrites first, then Keep deleted messages (check the
   revoke is still acknowledged, so the server doesn't keep resending it).
3. Remove Meta AI: WaEnhancer also turns off the `bonsai_meta_ai_button_setting_enabled` pref;
   not done here yet. Flag ids can move between versions.
4. Once something is confirmed working, consider turning it on by default (screen-only patches first).

## Multi-photo sharing follow-up (2026-12-22)

Work is on `claude/whatsapp-multi-share`, using the supplied 2.26.49.97 APK. The new patch has its
own experimental compatibility entry and remains off by default. Logan's test order is
installation, login with a separate number, multi-photo sharing, then validation of the existing
Keep deleted messages patch. See [WHATSAPP_RESUME.md](WHATSAPP_RESUME.md) for implementation state
and [WHATSAPP_TEST_PLAN.md](WHATSAPP_TEST_PLAN.md) for account-risk evidence and gates.
