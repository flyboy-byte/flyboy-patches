# WhatsApp patches: research notes

Status: released in bundle 2.19.0, every patch off by default, none tested on a phone yet.

The decisions behind this first version are summarised in [WHATSAPP_DECISIONS.md](WHATSAPP_DECISIONS.md),
and how to update for new WhatsApp, WaEnhancer or Morphe versions is in [UPSTREAM_SYNC.md](UPSTREAM_SYNC.md).

## Where the code came from

`patches/src/main/kotlin/app/morphe/patches/whatsapp/` is a copy of the WhatsApp patches in
[MightyMichs-Patches](https://github.com/mich111discord/MightyMichs-Patches) (GPL-3.0) at commit
`3ec12a45a219b7ad35b2431e84419aee7a841ff4` (v1.21.0, 2026-12-09), path
`patches/src/main/kotlin/mightymich/morphe/patches/com.whatsapp/`. Changes here:

- package renamed to `app.morphe.patches.whatsapp`, with a header on every file naming the source;
- the 12 "soft-success" patches now log how many methods they changed, and warn when it is 0,
  so a patch that silently does nothing shows up in the Morphe log;
- **Typing indicator**, **Freeze last seen**, **View once media** and **Remove Meta AI** were rewritten (see below);
- dropped: Bypass software expired, Raise linked devices limit, Scheduled messages, Spoof shared
  location, HD media, MicroG compatibility, Mods settings entry/resources, and the name-matched
  "gates" halves of Enable local backup and Black AMOLED theme (see the triage below);
- Keep deleted messages only keeps other people's deletes now (a revoke whose key is fromMe
  goes through);
- every patch is off by default;
- the preview PNGs under `icons/` were not copied (the patch embeds its icons in
  `WhatsAppIconAssets.kt`).

Upstream builds against morphe-patcher 1.14.1; this repo uses 2.5.0. The files compiled
unchanged on 2.5.0 (branch CI run 48572677731).

Upstream says most of its patches were written by AI (Grok), and warns that some users were
banned (its issue #94).

## How each patch finds its target

WhatsApp is shrunk with R8, so most classes and methods have short generated names (`C7a`, `A00`).
A few classes keep their real names (for example `SendReadReceiptJob`, `WAFalcoLoggerImpl`), and
log strings survive. A patch is only reliable if it anchors on something that survives.

| Patch | How it finds code | Fails loudly? | Expected to work? |
|---|---|---|---|
| Keep deleted messages | log string in the revoke store, then method shape | yes | yes, if the shape holds |
| Read receipts | log string + `SendReadReceiptJob` class + call shape | yes | yes |
| Usage data | `WAFalcoLoggerImpl` by name, method names | partly | yes, if method names are kept (interface methods usually are) |
| View once media | keyword strings, then methods whose **name** contains view/once and whose instruction text contains "once" | no | very unlikely: names are obfuscated, and dexlib2 instructions don't print their operands, so the text test fails |
| Typing indicator | keyword strings, then instruction text contains "compos" | no | very unlikely, same instruction-text problem |
| Freeze last seen | keyword strings, then method **names** like `sendPresence` | no | unlikely |
| Bypass software expired | keyword strings, method names like `isExpired`, `showForceUpgrade` | no | unlikely; also risky to want |
| Remove Meta AI | keyword strings, names containing meta/ai/bot | no | unlikely, and the `ai` substring is very broad |
| MicroG compatibility | keyword strings, names like `isPlayServicesAvailable` | no | maybe, only where Google library classes keep names |
| Raise linked devices limit | names like `canLink`, `maxDevices` | no | unlikely, and the server enforces the limit anyway |
| HD media | names like `isHd`, `shouldCompress` | no | unlikely |
| Scheduled messages | names containing schedule/enabled | no | unlikely, and `is...enabled` is very broad |
| Spoof shared location | names like `isFromMock` | no | unlikely |
| Enable local backup | manifest `allowBackup=true` (works) + name-matched gates | no | the manifest half works |
| Black AMOLED theme | resource colour rewrite (works) + name-matched night gates | no | the resource half works |
| App icon | resource replacement | yes | yes |
| Mods settings entry/resources | adds strings only | n/a | adds nothing visible |

All of this is from reading the code. It still needs checking against a real APK
(WhatsApp 2.26.48.72), which this environment can't download.

## Rewrites, anchored the WaEnhancer way

[WaEnhancer](https://github.com/Dev4Mod/WaEnhancer) (GPL-3.0, v1.7.0, 2026-12-09) is a maintained
Xposed module for WhatsApp. It finds its hooks at runtime by WhatsApp's own log strings, which
survive obfuscation. Its lookups are a tested map of where things live, the way Hushfacebook was
for the Facebook patch. `WaAnchors.kt` does the same lookups at patch time:

| Patch | Anchor | Change |
|---|---|---|
| Typing indicator | method with `HandleMeComposing/sendComposing` and an int parameter | returns at once (hides typing and recording) |
| Freeze last seen | method with `presencestatemanager/setAvailable/new-state` | returns at once |
| Remove Meta AI | the boolean server-flag getter (`Unknown BooleanField`) | flags 7413, 8025 and 6251 read false. WaEnhancer also turns off the `bonsai_meta_ai_button_setting_enabled` pref, which is not done here yet |
| View once media | method with `INSERT_VIEW_ONCE_SQL` → the two-method interface it calls → `(I)V` setters on FMessage classes implementing it; FMessage found by `FMessage/getSenderUserJid/key.id` | flag 1 becomes 0 when the message key's fromMe is false |

All four now stop the build with an error if an anchor is missing, instead of silently doing
nothing. They are compile-checked only (no APK in this environment) and default to off.

## Triage: useful to an average user × likely to work

| Patch | Useful | Feasible to do properly | Plan |
|---|---|---|---|
| Read receipts | high (but WhatsApp already has a setting, minus the "you can't see theirs" rule) | high | keep, verify |
| Keep deleted messages | high | high | keep, verify; check that the revoke is still acknowledged |
| View once media | high | medium | rewritten, needs a phone test |
| Typing indicator | medium-high | high | rewritten, needs a phone test |
| Remove Meta AI | high | medium (flag ids can move between versions) | rewritten, needs a phone test |
| Freeze last seen | medium (WhatsApp has partial built-in settings) | high | rewritten, needs a phone test |
| Usage data | low visible value | high | keep |
| App icon, AMOLED (resources) | medium | high | keep the resource halves |
| HD media | medium | low; WhatsApp now has an HD toggle | drop |
| Bypass software expired | low; running an expired build is the riskiest thing you can do | n/a | drop |
| Linked devices limit, scheduled messages | low; server-enforced | low | drop |
| Spoof location | not a Flyboy goal | n/a | drop |
| MicroG, local backup | niche (degoogled phones) | manifest half yes | keep manifest half only |

## Account bans

What is public:

- WhatsApp's help page says a "Temporarily banned" message can mean you are using an
  unofficial app, and that not switching back can lead to a permanent ban
  ([WhatsApp FAQ](https://faq.whatsapp.com/1848531392146538)).
- 2015: WhatsApp blocked users of WhatsApp+, WhatsApp Reborn and OGWhatsApp until they
  uninstalled ([TechCrunch](https://techcrunch.com/?p=1128480)).
- 2019 and 2021: further waves against GBWhatsApp and similar mods, first as 24-hour and longer
  temporary bans with repeat offenders banned for good
  ([TechCabal, 2021](https://techcabal.com/2021/07/08/times-up-as-whatsapp-threatens-to-block-gb-whatsapp-users/),
  [WABetaInfo, 2021](https://wabetainfo.com/whatsapp-bans-the-reasons-how-to-protect-your-account-and-flaws-in-their-systems/)).

Why a patched APK is visible to WhatsApp at all: Morphe has to re-sign the APK with a new key,
and the code changes. The official client proves to the server, at registration and login, that
it is the genuine build (open-source reimplementations such as yowsup documented that the
registration token is derived from the official signature and app code). A re-signed build can't
produce the genuine value on its own. GB-style mods stayed usable only by faking that proof, and
WhatsApp kept closing the gap, which is why they died out. Flyboy is not going to try to fake
it: that is an arms race against Meta's anti-abuse systems, and it breaks their terms outright.

What that means in practice:

- Any patched WhatsApp carries some ban risk, whatever the patches do. Use a number you can lose.
- Patches that only change what your own phone shows (icon, theme, hiding Meta AI, keeping a
  deleted message on screen) add the least on top of that.
- Patches that change what your client sends (read receipts, typing, presence, linked devices,
  skipping the force-update) make your traffic differ from a real client, which is a second,
  behavioural signal.
- Running an expired version is the clearest signal of all.
- Keep deleted messages needs a check: if the stub stops WhatsApp acknowledging the revoke, the
  server may keep resending it, which would look unusual.

## Login in practice (checked 2026-12-21)

Read from MightyMichs-Patches' issue tracker, which covers the patches this port started from. Nothing
here was tested by Flyboy.

- [#79](https://github.com/mich111discord/MightyMichs-Patches/issues/79): patched 2.26.46.82 and
  2.26.47.82 show "Something is wrong with your version of WhatsApp" at the SMS code step, and no
  code arrives. Upstream's bypass patch (which Flyboy dropped) did not fix it.
- [#94](https://github.com/mich111discord/MightyMichs-Patches/issues/94): one user was told to
  install the Play Store version. Another got the same, logged in as a linked device instead, and
  the account was flagged a day or two later, after which verification codes stopped arriving.

So expect a patched WhatsApp not to log in. No report of a lasting login was found on those pages.

Also checked: upstream v1.24.0 changes only its typing indicator (still matched by method name) and
settings strings, so nothing was taken. WaEnhancer 1.7.1 adds 2.26.49; our targets stop at
2.26.48.72.

## Trying it

A patch run needs no account, and every anchored patch stops with an error if its anchor is
missing, so it is a free check of the anchors:

1. In Morphe Manager, pick a WhatsApp 2.26.48.72 APK and select the WhatsApp patches.
2. Patch, and keep the log whether it passes or fails. "Usage data" and "Black AMOLED theme" only
   warn or skip, so read their log lines too.
3. Stop there unless you have a number you can lose. Installing means removing the Play Store
   WhatsApp first (the signatures differ), which deletes chats that are not backed up.

## Next steps

1. Get WhatsApp 2.26.48.72 and check which patches hit anything (androguard dump of strings,
   classes, and the methods each patch would touch).
2. Phone-test everything, starting with the four rewrites and Keep deleted messages.
3. Test on a spare number only.
