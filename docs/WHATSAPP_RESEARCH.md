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

Read from MightyMichs-Patches' issue tracker, which covers the patches this port started from.
Nothing here was tested by Flyboy on a phone (the forensic work below, against the real APK, is
Flyboy's own).

- [#79](https://github.com/mich111discord/MightyMichs-Patches/issues/79): patched 2.26.46.82 and
  2.26.47.82 show "Something is wrong with your version of WhatsApp" at the SMS code step, and no
  code arrives. The maintainer's follow-up fix (an expanded "software expired" keyword scan) did
  not resolve it for at least one tester on 2.26.47.82 with v1.19.0.
- [#94](https://github.com/mich111discord/MightyMichs-Patches/issues/94): one user was told to
  install the Play Store version. Another got the same, logged in as a linked device instead, and
  the account was flagged a day or two later, after which verification codes stopped arriving.

No report of a lasting patched login was found on those pages.

## Forensic check against the real APK (2026-12-21)

Logan supplied `com.whatsapp_2.26.48.72` (APKMirror `.apkm`, split APK) from his Drive. This is
the version our `WhatsAppCompatibility` targets. Checked with `androguard` against every one of
its 15 `classes*.dex` files, no account or network needed:

**Our own four WaEnhancer-anchored patches are real.** Every log string `WaAnchors.kt` fingerprints
on is present verbatim in the dex: `HandleMeComposing`/`sendComposing` (classes9.dex),
`presencestatemanager/setAvailable/new-state` (classes.dex), `INSERT_VIEW_ONCE_SQL` (classes5.dex),
`FMessage/getSenderUserJid/key.id` (classes.dex, classes9.dex). The three kept MightyMich patches'
anchors are real too: `SendReadReceiptJob`, `ReadReceipts/sendReceiptForIncomingMessage ignoring
key=`, `msgstore/revoke: Failed to re-insert revoked message:`, `WAFalcoLoggerImpl`. This is a
build-time guarantee the fingerprints will match something on this version; it is not proof the
four rewrites behave as described (that still needs a phone).

**The "software expired" / OTP block, and why keyword patches on it are close to useless.**
`BypassSoftwareExpired`'s *class*-level markers are genuinely present as literal strings in the dex
(`SoftwareExpiration`, `SoftwareExpirationManager`, `CustomForceUpgradeData`,
`CustomForceUpgradeDialog`, `SoftwareExpiredDialogFragment`, `CustomRegistrationBlockActivity`), so
`classDefByStrings(marker)` does find real classes. But the patch then filters *methods inside
those classes* by English words in the method **name** (`"expired"`, `"forceupgrade"`,
`"showcustomfields"`, ...). WhatsApp is R8-shrunk: disassembling
`CustomRegistrationBlockActivity` shows its methods are named `<init>`, `A05`, `onCreate` — no
English survives in a method name anywhere in this class. The keyword-on-method-name step can
only match code that still has a readable method name, which this app mostly doesn't have. That is
consistent with upstream's own experience (the force-upgrade bypass never fully worked for
testers): the class-level anchor is real, the method-level matching mostly is not.

**`CustomRegistrationBlockActivity` only renders an Intent it's handed; traced the real source and
it is the server, not the client.** Disassembling it line by line: every piece of UI text it shows
(headline, button text, button action, even a URL opened via `Uri.parse`) comes from
`Intent.getStringExtra`/`getBooleanExtra` calls in `onCreate`. There is no local check and no
network call in this class; it is a dumb "show me these strings" screen.

Traced one level further, to whoever builds that Intent. `LX/CcT;->A07(Context, LX/DlK)` is the
only place that constructs it (`setClassName` to this exact activity, `putExtra` for
`title_text`/`body_text`/`button_primary_text`/`button_primary_link`/`button_secondary_text`/
`button_secondary_link`), and every one of those extras is read straight off a parameter object,
`LX/DlK`, with no fallback or local string anywhere in `A07`. So the whole message, including its
buttons' labels and the link they open, lives in `LX/DlK` before this code ever runs.

`LX/DlK` objects are built in exactly one place: `LX/DLL;->A00(Map)LX/DlK`, which is called from
`Lcom/whatsapp/registration/core/http/KotlinRegistrationBridge;` — a class whose name, package
(`registration/core/http`) and every call site (`A07`, `A08`, `A0A`, `A0B`, `A0E`, `A0I`, each
unpacking a different `Map` into a different registration-step state object) say plainly what it
is: the bridge that turns an HTTP registration response into Java/Kotlin objects. `LX/DlK` is
never constructed anywhere else, and `LX/CcT;->A07` never falls back to a built-in string if a
field is missing.

**Conclusion: the block screen's title, body and button text are not local at all — they are the
server's registration response, parsed and displayed as-is.** `"Something is wrong with your
version of WhatsApp. %s"` (confirmed as a resource string in `resources.arsc`, used as a format
string somewhere upstream of `KotlinRegistrationBridge`, not found in this trace) is consistent
with the `%s` being whatever extra detail the server chose to send that day. There is no local
boolean gate here to flip with a bytecode patch: the server decides to block registration and
tells the client, in the same response, what to put on the screen. A client-side patch has nothing
to edit at this point in the flow.

**Why Flyboy is not going to build a patch that "fixes" this.** The two WhatsApp-share/PichiWA
"Login Fix" patches found on GitHub (`BOPBOP-glitch/WhatsApp-share`, `alejandrobellver/pichiwa-patches`,
both GPL-3.0, both the same code and both marked untested/non-functional by their own authors) do
not patch a local bug at all. Past the first two NPE guards (which target obfuscated class/method
names from a *different* WhatsApp build, 2.26.27.4, and so are not safely portable to 2.26.48.72
even on their own terms), the rest of that patch:

- flips every local SHA-256 signature-hash string comparison to "matched" (`const/16 vZ, 0x1` after
  the compare),
- rewrites `X-Android-Cert` request headers to a fixed hardcoded SHA-1,
- redirects `com.android.vending`/`com.google.android.gms` references to microG-RE's package names,
- disables root/emulator/custom-ROM detection.

That is precisely the kind of client-side spoofing of "this is the genuine, unmodified Play Store
build" that [WHATSAPP_DECISIONS.md](WHATSAPP_DECISIONS.md) already ruled out for this fork ("Flyboy
will not try to fake that proof"). It is also unlikely to work: the values being faked
(`X-Android-Cert`, the vending/GMS package identity) are inputs to a *server-side* check, and a
resigned APK cannot reproduce Google's or Meta's own signature over those values just by overwriting
a local string. Nothing in the public issue trackers for these patches, or for MightyMichs-Patches,
shows a confirmed working login after patching. Building our own version of this would be
reasoning our way into shipping ban-evasion code that the evidence says doesn't even work.

## Conclusion and next steps

- No patch — ours, MightyMich's, WaEnhancer's, or WhatsApp-share's — is shown to fix the
  "Something is wrong with your version" / no-OTP block. Traced and confirmed: it is a server
  response (via `KotlinRegistrationBridge`), not a local gate, so no bytecode edit to the client
  can change the server's decision — only impersonating the real app's signed identity to the
  server could, which this fork is not doing (see below).
- Flyboy is not shipping a "Login Fix" patch. The four already-ported, now-verified-anchored
  rewrites (typing, last-seen, view-once, keep-deleted-messages/read-receipts/usage-data) stay as
  they are: off or on as already decided, still needing a phone test for behaviour (not for
  whether their anchors exist — that's now checked).
- `BypassSoftwareExpired` was already dropped from this fork (see
  [WHATSAPP_DECISIONS.md](WHATSAPP_DECISIONS.md)) before this check; this check is why that stays
  the right call. Its keyword-on-method-name matching is very likely a near-total no-op on this
  build for the reason above, on top of the ban-evasion concern that got it dropped in the first
  place.
- A clone/second-slot install with only the screen-only patches (no identity spoofing at all)
  costs no number and would show whether this exact block fires on every resigned install, or
  only on some — worth doing before any further login work.

## Where this fork draws the line, and why

**Won't do**, in any form — code, docs, pseudo-code, a design, or a GitHub comment — whose purpose
is to make a modified/re-signed WhatsApp defeat WhatsApp's server-side check that it's a genuine,
unmodified, Play-signed client, so it registers or logs in as if it were. Concretely: forcing the
local signature-hash comparison to report a match it doesn't have, spoofing the `X-Android-Cert`
header, or redirecting Play Services/Vending package identity so the app's attestation path points
somewhere else. Doesn't matter whose account it's for.

**Will do**: the honest description already below (the block is server-side, the public patches
get past it by spoofing identity, it carries ban risk and isn't shown to work); the clone-install
test in [WHATSAPP_RESUME.md](WHATSAPP_RESUME.md); fixing the patches that don't lie to the server
about the client's integrity (View Once, Keep Deleted Messages, Black AMOLED, and anything else in
this set); and any future patch that stays on that side of the line.

Logan asked, after reading a first pass of this document, to be clear that *he* never ruled out
trying to get past the login block by making the app pass its own signature/integrity checks —
that framing was this fork's own earlier call, not his. Having now traced the actual mechanism
(above), this is still not something Flyboy is going to build, and the reasoning stands on its own
regardless of who decided it first:

The public "Login Fix" patches (`BOPBOP-glitch/WhatsApp-share`, `alejandrobellver/pichiwa-patches`)
work by making the resigned APK lie to WhatsApp's servers about what it is: forcing local
signature-hash comparisons to report a match they don't have, rewriting the `X-Android-Cert`
request header to a fixed value, and redirecting Play Services/Vending package references so the
app's attestation path points at microG-RE instead of Google's. That is forging the app's proof of
authenticity to a third party's server, specifically so that party's anti-tamper/anti-abuse system
cannot tell a modified client from the real one. It is the same technique mass-account and
spam-farm tooling uses against WhatsApp's own ban systems, whatever the intent behind any one
installation. This fork does not build or ship that, on the same reasoning a pentest tool needs
clear authorization before it's used against a system — there's no authorization from Meta here,
and "I accept the ban risk to my own account" doesn't change what the code does to WhatsApp's
servers. Everything else in this patch set (ads, UI, the screen-only rewrites, even the
behaviour-changing ones like read receipts and typing) stays in scope: this one technique,
specifically faking the client's identity to the server, does not.

What is still open, if someone wants to keep pulling on this: whether the server's decision is
keyed off the signing certificate specifically (as opposed to e.g. the version code, which the
server can already see honestly), and whether there's a legitimate, non-identity-faking angle
(for example, whether official, differently-signed WhatsApp builds — Business, or regional APKs —
hit the same wall). Neither was checked here.
