# WhatsApp test build: evidence and account risk

Last updated: 2026-12-22. Target APK: WhatsApp `com.whatsapp` 2.26.49.97.

## Agreed scope and order

Logan confirmed on 2026-12-22: continue the multiple-photo Share patch, use a separate test number,
keep the real app version, and validate **installation → login → sharing** before enabling
**Keep deleted messages**. The existing deleted-message patch has not been validated on this APK.
Do not add this APK to every existing WhatsApp patch's compatibility list just to expose that patch.

## What can be concluded before login

**No local check can establish that WhatsApp will accept the modified build or that the number
will not be banned immediately or later.** There is no evidence here for a numerical ban
probability, a grace period, or an allowed number of versions behind the newest release.

| Claim | Evidence | Limit |
| --- | --- | --- |
| An unofficial client can lead to a temporary ban, and continuing can lead to a permanent ban. | DOCUMENTED: WhatsApp's [temporary-ban guidance](https://faq.whatsapp.com/1848531392146538/). | It does not promise a temporary warning before every permanent ban. |
| A modified version is an unofficial app in WhatsApp's published description. | DOCUMENTED: [WhatsApp's unofficial-app warning](https://faq.whatsapp.com/451658463723880/). | A small patch is not given an exemption. |
| A banned number can be denied access to chats and backups; review may be available. | DOCUMENTED: [account-ban guidance](https://faq.whatsapp.com/465883178708358/). | Review is not a promise of reinstatement; some bans are final. |
| Staying near the newest version prevents modification-related bans. | UNKNOWN: no supporting official evidence found. | App freshness and acceptance of modified apps are separate questions. |
| The installer-source patch makes the app equivalent to a Play-installed official binary. | UNSUPPORTED. Its source replaces selected API results with constants. | It does not restore the original APK or its signing identity and establishes nothing about server acceptance. |
| This new feature adds server-side message operations. | No such operations are present in the new helper or hooks: they select photos, obtain app-provider URIs and open Android's share sheet. | This is a code-scope finding, not proof that the surrounding app cannot notice a modification. |
| A spare number protects the main number from every possible consequence. | UNKNOWN. It avoids deliberately registering the main number in this experiment. | No demonstrated account/device isolation guarantee; do not describe it as one. |

The installer-source implementation examined is
[`ChangePackageInstallerPatch.kt` at v2.5.0-dev.2](https://github.com/MorpheApp/morphe-patches-library/blob/v2.5.0-dev.2/patch-library/src/main/kotlin/app/morphe/patches/all/misc/fix/changepackageinstaller/ChangePackageInstallerPatch.kt).
It replaces results of `getInstallerPackageName`, `getInstallingPackageName`,
`getInitiatingPackageName` and `getPackageSource` at matching bytecode call sites. It can report
success without changing anything when no such calls exist. This test build does not automatically
select it. Treat it as a separate variable, not an anti-ban guarantee.

Earlier research notes described a current registration proof using historical yowsup reports.
That was stronger than the evidence established here. The contemporary protocol and enforcement
decisions have not been verified. This project does not investigate ways to forge authenticity
proofs or bypass integrity protections.

## Gates and what a pass actually means

1. **Local build and DEX verification.** Build the extension and bundle; apply only the photo
   patch to the supplied APK. Check selection hooks, the full collection path, register encodings,
   and Android SDK verification. A pass means the patch applies and the checked DEX is structurally
   valid; it says nothing about login or bans.
2. **Installation and launch.** Use the test setup, record exact APK/bundle versions and selected
   patches, and verify it opens. A pass establishes installation/startup only. Avoid importing
   primary-account chats and backups into the test installation.
3. **Login with the separate number.** This is the first account-exposing gate and may fail or
   trigger enforcement. Record the exact notice and time if it does. Do not treat a login failure
   as proof of a blacklist: verification-code delivery, registration errors and explicit account
   bans are different outcomes. Stop on an official-app/integrity rejection or ban rather than
   trying alternate identities, spoofing or repeated registrations to get around it.
4. **Sharing.** Verify one downloaded photo still uses the ordinary flow; two and several photos
   reach an external receiving app with every file readable. Check a missing file produces an
   error rather than a partial share. Mixed photo/text, videos and view-once items should not gain
   this multi-photo Share action. Check Forward, Delete and other single-item actions separately.
   A pass establishes those observed behaviors at that time, not enduring account safety.
5. **Keep deleted messages.** Only after the first four gates pass: validate its anchors against
   this APK and test separately. Incoming deletes should retain the local message, your own
   deletes should work, and the app should continue processing the revoke normally. Its
   acknowledgement behavior remains unverified. Do not stack it into the initial login test.

Do not label a build "safe", "undetectable", or "ban-proof" based on one successful login or a
short observation period. Record actual dates, selected patches and outcomes in the resume note.

## Local verification outcome, 2026-12-22

The bundle build, five unit tests and APK hook assertions pass. Full D8 verification is blocked
by a compiler crash reproduced on **untouched** stock `classes.dex` only (SDK build-tools 34–37;
15 of 16 stock DEX files pass D8 36). Root cause verified 2026-12-22: `com.android.tools.r8.dex.U`
NPEs on a `DexDebugEvent.Default` (`O0$b`) line event because 14,586 methods in `classes.dex` have
debug PCs past `insns_size`; zeroing `debug_info_off` on a temp copy makes D8 36 pass (`rc=0`).
This does not fulfill the strict full-D8 gate on the unmodified APK. An explicitly named diagnostic mode separately
passes D8 on the two new DEX files, dexdump on all 18 output DEX files, a check for lost/duplicate
classes, and byte-for-byte retention of non-DEX APK data except signing/profile metadata.
This was the host-only result. The reproducible commands are in
[WHATSAPP_RESUME.md](WHATSAPP_RESUME.md).

## Pixel 7 outcome, 2026-12-22

Installation and pre-login startup pass on the supplied Pixel 7 (Android 17), with both stock
and patched 2.26.49.97 reaching the welcome screen. Android's on-device ART `verify` compilation
returns Success for both. The patched app stays installed at the welcome screen.
Logcat audit (2026-12-22): both stock and patched invoke Play Integrity
(`StandardIntegrity : warmUpIntegrityToken(293955441834)`) on launch. The patched install
immediately gets Firebase Installations HTTP `403 PERMISSION_DENIED` and
`FirebaseMessaging: FIS_AUTH_ERROR` (won't retry) from the re-signed certificate mismatch, so push
notifications are expected to fail on a re-signed install.

The actual Java sharing helper also passes an independent two-app test on that phone: two
generated images are readable by a different UID with the expected URI grants; reading without
a grant is denied. This does not test the WhatsApp selection UI, app-specific bridge/provider
path or actual chat media. Temporary test apps were removed.

**Logan explicitly prohibited connecting a phone number.** No Agree/Continue, number entry,
verification request, account linking or login was performed. Those steps remain unauthorized
until Logan explicitly changes that instruction. Account acceptance and ban risk remain unknown.
