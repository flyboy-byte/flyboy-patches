# WhatsApp patches: resume here

State on 2026-12-21. Read this, then [WHATSAPP_RESEARCH.md](WHATSAPP_RESEARCH.md) (full forensic
detail) and [WHATSAPP_DECISIONS.md](WHATSAPP_DECISIONS.md) (decision log, including why).

## Line this fork does not cross

Won't do, in any form (code, docs, pseudo-code, a design, a GitHub comment): make a modified or
re-signed WhatsApp defeat WhatsApp's server-side check that it's a genuine, unmodified, Play-signed
client — forcing the local signature-hash comparison to pass, spoofing `X-Android-Cert`, or
redirecting Play Services/Vending package identity. Doesn't matter whose account it's for. See
"Where this fork draws the line, and why" in [WHATSAPP_RESEARCH.md](WHATSAPP_RESEARCH.md) for the
reasoning. Everything else — the honest writeup, the clone-install test below, fixing patches that
don't lie to the server (View Once, Keep Deleted Messages, Black AMOLED, ...) — is in scope.

## Goal

A WhatsApp patch set for `com.whatsapp` that Logan can actually use: ads/UI/privacy patches that
work, verified against a real APK rather than trusted from another repo, plus (if it turns out to
be possible at all) a way for a freshly patched, re-signed build to complete registration/login.

## Where it stands

- 10 patches exist in `patches/.../whatsapp/`, all off by default, none phone-tested.
- The anchors for all of them (the log/fingerprint strings `WaAnchors.kt` and
  `WhatsAppCompatibility`'s kept patches rely on) were checked against a real
  `com.whatsapp 2.26.48.72` APK and are confirmed present. That's a build-time guarantee they'll
  hook something, not proof they behave correctly — still needs a phone.
- **No login-fix patch was built, and the investigation found a firm reason why one can't be:**
  traced the exact code path for the "Something is wrong with your version of WhatsApp" /
  no-OTP block and confirmed its title, body and button text come from the server's own HTTP
  registration response (`Lcom/whatsapp/registration/core/http/KotlinRegistrationBridge;` → a
  `Map` → `LX/DlK` → `LX/CcT;->A07` → the block screen). There is no local boolean gate at this
  point to flip with a bytecode patch.
- The only way the public "Login Fix" patches (WhatsApp-share, PichiWA) try to get past that is by
  forging the app's proof of authenticity to WhatsApp's servers: forcing local signature-hash
  checks to report a match, spoofing the `X-Android-Cert` header, redirecting Play
  Services/Vending package identity to microG-RE. **This fork does not build that.** See
  "Where this fork draws the line" in WHATSAPP_RESEARCH.md for the reasoning — it's not a
  one-session call, it should hold for whoever picks this up next, but it's open to being argued
  with on its merits, not just cited.
- Neither of the two public Login Fix patches has a confirmed working login reported anywhere in
  their issue trackers, and both are marked untested/non-functional by their own authors.

## Real APKs available (not in this repo)

- `com.whatsapp 2.26.48.72`, Logan's own Google Drive (search Drive for "whatsapp" or "apkm";
  owned by Logan, not in the project's shared folder). Used for all the forensic work above.
- `com.whatsapp 2.26.49.1` (Aptoide, signature-verified as WhatsApp's own) was found by a sibling
  thread at `/mnt/project-files/apks/whatsapp-2.26.49.1-aptoide.apk`, with an audit on branch
  `claude/project-thread-alsptc` (`docs/AUDIT.md`): 8 of the 10 existing patches apply; View Once
  and Keep Deleted Messages fail. Worth reading before re-doing that audit; the version drift
  (2.26.48.72 vs. 2.26.49.1) is itself worth checking before trusting both equally.
- Neither APK is committed here (both are real signed copies of someone else's app).

## Tooling

`/mnt/project-files/tooling/morphe-setup.sh` sets up the build/patch CLI in a cloud thread (see
`docs/PROCESS.md` and `/channel_private/dev-env.md` in project memory for a cloud session). It
failed with a Kotlin compiler `ClassNotFoundException` on 2026-12-21 after ~7 minutes; a sibling
thread reports a newer version of the script (for Morphe v2.6.0, with a Maven 429 fix) worked.
Nothing here was actually run through the patcher against a real APK yet — all verification so far
is static (`androguard` reading the dex directly), not a real patch run.

## Next steps

1. Install a build with only the already-kept, screen-only/behavior patches (no identity
   spoofing anywhere) on a clone/second WhatsApp slot and see whether registration is blocked at
   all. Costs no phone number; would show whether the block above fires on every resigned install
   or is conditional on something else.
2. If pulling further on login: check whether the block is keyed to the signing certificate
   specifically (vs. something the server could already see honestly, like version code), and
   whether a legitimately-signed alternative build (WhatsApp Business, a regional APK) hits the
   same wall. Both open, neither checked.
3. Phone-test the four WaEnhancer rewrites and the three kept MightyMich patches for behaviour,
   now that their anchors are confirmed to exist.
4. Reconcile with the sibling thread's `docs/AUDIT.md` (branch `claude/project-thread-alsptc`)
   before trusting both APKs' audits as equivalent.
