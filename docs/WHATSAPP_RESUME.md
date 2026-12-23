# WhatsApp multiple-photo sharing: resume here

Status: Patched app installs and reaches the welcome screen on a Pixel 7; on-device ART
verification and a separate account-free sharing-helper test pass. No registration or login
attempted. Real WhatsApp chat-selection/sharing remains untested (2026-12-22). Host-side full
D8 verification remains blocked by a stock-DEX compiler crash.

## Recovered task

The active branch is `claude/whatsapp-multi-share`, based on `8e9ec9e`.
Local screenshots show **Share** in the overflow menu with one photo selected, and no overflow
menu with two photos selected. Together with the branch name and saved APK analysis, this
indicates work on sharing multiple selected photos outside WhatsApp. Logan confirmed continuing
this patch on 2026-12-22. The first implementation handles ordinary downloaded photos; support
for other message types has not been requested.

The most recent committed Libre 3 work is a separate task. Its handoff is
[LIBRE3_RESUME.md](LIBRE3_RESUME.md).

## Local inputs (not tracked)

- `.local/whatsapp/whatsapp-2.26.49.97.apkm` and extracted `base.apk`.
- `.local/whatsapp/share-anchors.json`: string-anchor scan across the APK's dex files.
- `.local/whatsapp/*.java`: targeted jadx output; see the map below.
- `.codex-attachments/`: two supplied screenshots, one with one photo selected, one with two.

These files exist on this machine, but a fresh clone will not contain them. Do not add APKs or
decompiled app sources to git. The APK version is **2.26.49.97**, outside the existing
`WhatsAppCompatibility.WHATSAPP` target list. Adding that version to the shared list would also
advertise support for all existing WhatsApp patches, which have not been checked against it.

## Findings from saved code, checked 2026-12-22

The obfuscated identifiers below describe this APK only. They are useful for investigation,
not stable fingerprints for later releases.

| Local file | APK class | Relevant behavior |
| --- | --- | --- |
| `SingleAction.java` | `LX/7FW;` | `Cx3(Collection)` and `CxZ(Collection)` return false unless the selection has exactly one item. They then call the per-message eligibility methods. This is a shared base class for many actions. |
| `ShareActionOther.java` | `LX/5vn;` | External share action, `getId() == 6`. Inherits the single-item restriction; its per-message `A03` applies additional eligibility checks. |
| `ActionDispatch.java` | `LX/606;` | `AVH(int, Collection)`, case 6, obtains **one** message using `C5qw.A0f(collection)` and eventually calls `LX/8tE;->A0A(Activity, message, launcher)`. |
| `MediaSharing.java` | `LX/8tE;` | `A0A` handles one media message. `A03` checks that the media file exists and requests a share URI through `MediaProvider.A09`. Other methods build and launch the chooser. |
| `SelectionController.java` | `LX/73K;` | Uses the action repository's collection eligibility checks to enable menu items. |
| `ShareRunnable.java` | see its jadx header | A separate forward/external-share path already constructs `ACTION_SEND_MULTIPLE`, stream URI lists and `ClipData`, and excludes view-once media. The decompiler reports duplicated/incorrect control flow; inspect dex before reusing it. |
| `ShareAction.java` | `LX/5vZ;` | Another share action, ID 85, with additional restrictions. Do not assume it is the ordinary photo action merely because it uses the same label and icon. |

**Removing the single-selection gate alone is insufficient:** the ordinary share handler would
still consume just one selected message. Changing the shared base unconditionally would also
affect unrelated actions that expect one item.

The community catalog search `catalog.py search share --app com.whatsapp` returned only the
unrelated experimental spoof-location patch on 2026-12-22. No reusable multi-share patch was
identified in that search.

## Original implementation plan (preserved)

1. Trace the APK's existing multiple-media share builder in dex, including its caller and the
   eligibility checks it expects. Prefer reusing its URI grants and chooser behavior if feasible.
2. Scope collection eligibility to the ordinary share action and require every selected item to
   satisfy the existing per-message checks. Preserve unrelated single-item actions.
3. Route the full selection to a multiple-file handler. Preserve the original single-item path.
   Do not quietly fall back to sharing only the first item when another item is unavailable.
4. Pin compatibility to the APK actually examined without widening the existing patches' target
   list. Fail patching if the anchors or expected handler shape are absent or ambiguous.
5. Apply the patch to the supplied APK and verify the resulting dex. Then phone-test two ordinary
   photos, one photo, missing media, and an ineligible selection; establish the desired behavior
   for mixed media separately.

## Implementation on 2026-12-22

- `ShareMultiplePhotos.kt` adds **Share multiple photos**, off by default, with its own experimental
  target for 2.26.49.97. The older patches' compatibility list is unchanged.
- The existing share action implements a small interface to its original per-message predicate
  and MediaProvider URI builder. The two collection gates branch only for ordinary Share and
  selections larger than one item. Dispatch receives the full copied collection.
- The Java extension builds one `ACTION_SEND_MULTIPLE` image intent with every URI in
  `EXTRA_STREAM` and `ClipData`, with temporary read grants. File preparation runs in a worker;
  the chooser launches on the main thread. Any unavailable/ineligible item aborts the operation.
- Only three pre-existing app classes are modified: `LX/5vn;`, `LX/7FW;`, `LX/606;`. The helper
  and its generated classes are merged separately. No version/login/transport patch is selected.
- **Follow-up hardening (2026-12-22):**
  - Replaced all hardcoded obfuscated `LX/...` identifiers in `ShareMultiplePhotos.kt` with unique
    structural lookups anchored on `UserActionsSharing/userActionShare/app/share/message-is-not-media-message`,
    `Lcom/whatsapp/media/contentprovider/MediaProvider;`, and
    `CancelTransferSelectionAction/execute mediaDataV2 is null media_wa_type:` (verified it resolves
    to the exact same 3 classes and hooks on 2.26.49.97).
  - Hardened `SharePhotos.java` (null guards before copying `selection`; reset `busy` if
    `main.post(...)` returns false) and added `prepareRejectsIneligibleSelection` (5 unit tests).
  - Upgraded `SharePhotosApkBuild.kt` (`changed` mode) to run D8 across **all 18 DEX files**:
    17 unmodified + 1 temp `debug_info_off`-cleared copy of `classes.dex` (37,256 refs cleared;
    APK untouched). That full 18-DEX D8 pass succeeded on 2026-12-22.
  - Audited all 10 existing WhatsApp patches against 2.26.49.97 (compatibility list unchanged):
    - **`KeepDeletedMessages` would fail on 2.26.49.97**: `LX/1B1;->A01` now has 5 params
      `(LX/1B1;LX/17N;IZZ)LX/Fzy;` (expects 4), and its first `sget-object` (`LX/OMf;->A00`) is
      `None`, not `Ack` (`LX/OMd;->A00`). Removed the dead `highlight` option.
    - **`ViewOnceUnlock`**: narrowed from all `(I)V` methods to the exact 2-method interface setter
      name (`Cv8` on 2.26.49.97).
    - **`DisableReadReceipts`**: `LX/0zu;->A0C` and all 4 `SendReadReceiptJob` `enqueue` calls match;
      removed silent exception catch.
    - **`DisableTelemetry`**: `WAFalcoLoggerImpl` methods match (note `logFalcoEventPayload` is not
      hooked); removed silent catches and fail loudly when the class is missing.
    - **`HideTyping`**, **`FreezeLastSeen`**, **`RemoveMetaAI`** (`LX/07P;->A0F`, flag IDs
      `7413/8025/6251` present) match structurally.
    - **`ChangeAppIcon`**: removed leftover `assets/mightymich_icon.txt`.
    - **`EnableAmoledTheme`**: check file existence instead of swallowing XML parse errors.
  - Refreshed `build/whatsapp-share-test/flyboy-whatsapp-multi-share-2.26.49.97-test.mpp`
    (`78ca7a83...`). Note the APK currently installed on the Pixel 7 and its staged copy in
    `Download/flyboy-whatsapp-test/` are from the earlier checkpoint build.
- Five extension unit tests pass. The complete patch bundle builds, including the API-level
  check. Applying the patch to the supplied APK and asserting the hooks also passes.
- Strict full-DEX verification is **blocked**: D8 crashes on untouched stock `classes.dex` with
  SDK build-tools 34, 35, 36 and 37 (R8 `8.2.2-dev` through `9.2.4-dev`). Changing the classpath or
  disabling desugaring did not fix it. Root cause verified on 2026-12-22: **15 of 16 stock DEX
  files pass D8 36 cleanly**; only `classes.dex` crashes in `com.android.tools.r8.dex.U` on a
  `DexDebugEvent.Default` (`O0$b`) line event (`offsetToInstruction.get(pc)` returns `null`, then
  `Np.u()` NPEs) because **14,586 methods** in `classes.dex` have debug PCs exceeding `insns_size`
  (zero branch/switch/try-catch or `DBG_ADVANCE_PC` anomalies). Zeroing `debug_info_off` on a temp
  copy of `classes.dex` (37,256 refs, bytecode unchanged) made D8 36 return `rc=0`. The shipped APK
  keeps stock `classes.dex` untouched (`ShareMultiplePhotos.kt` only edits `classes5.dex`).
- The explicit diagnostic mode `whatsappVerification=changed` checks the new DEX files with
  D8, every assembled DEX with dexdump, the class inventory, and retention of non-DEX APK data.
  This diagnostic run **passed** on 2026-12-22: both new DEX files passed D8, all 18 DEX files
  passed dexdump, every original class remained, and no duplicate classes were introduced.
  The original manifest, resources, native libraries and other non-DEX payload were retained
  byte-for-byte, except signing/profile metadata. Strict mode remains the default.
- At the end of the initial host-only work, phone installation, login, share-sheet behavior and
  account acceptance were untested. The subsequent Pixel 7 checkpoint below supersedes the
  installation/startup status; login and actual WhatsApp sharing still have not been tested.
- Logan wants **Keep deleted messages only after installation, login and sharing pass**.
  See [WHATSAPP_TEST_PLAN.md](WHATSAPP_TEST_PLAN.md) for evidence, risk limits and test gates.

## Local commands

Use JDK 21 as Gradle's launcher: this machine's default JDK 27 runtime lacks `javac`.
The project resolves its Java 17 compilation toolchain separately.

```sh
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk
export ANDROID_HOME=/home/logan/Android/Sdk
./gradlew :extensions:whatsapp:testDebugUnitTest
./gradlew :patches:validateWhatsAppShare \
  -PwhatsappApk="$PWD/.local/whatsapp/base.apk" \
  -PwhatsappVerification=changed -x :patches:processResources
./gradlew :patches:buildAndroid '-PpatchesName=Flyboy Patches - WhatsApp photo share test'
```

Omit `whatsappVerification=changed` for strict verification, which currently reproduces the
stock-DEX compiler crash. The diagnostic run does not establish installation or runtime behavior.
The optional `-PwhatsappOutput=/absolute/path/unsigned.apk` writes a local inspection APK; it
is not a signed installable test build.

Run `buildAndroid` last when producing a bundle for the phone. Diagnostic tasks can rerun the
underlying jar task, so check the final `.mpp` contains `classes.dex` and the expected bundle name.

Local delivery: `build/whatsapp-share-test/flyboy-whatsapp-multi-share-2.26.49.97-test.mpp`.
Import this test bundle into Morphe Manager and select **Share multiple photos** alone for the
initial test. Keep the installer-source patch and all other WhatsApp patches off to start with,
so a failure has fewer competing explanations. The released source and bundle version have not
been changed. No APK or signing key has been added to git.

The app package remains `com.whatsapp`. A re-signed APK cannot normally update an existing
officially signed installation. A second number does not resolve that install conflict; do not
uninstall a primary-account installation just to get this test past the installation gate.

## Pixel 7 checkpoint (2026-12-22)

Logan supplied a connected Pixel 7 over ADB and explicitly instructed: **do not connect a phone
number**. This boundary remains in force. Do not press **Agree and continue**, enter a number,
request an SMS/call, link an account, or attempt login without a later explicit instruction.

- Device: Pixel 7, Android 17, arm64; Morphe Manager 2.12.0 was already installed.
- WhatsApp was absent before this test. The stock base plus arm64 and xxhdpi splits installed
  and reached `com.whatsapp.registration.app.EULA` / **Welcome to WhatsApp**.
- `adb shell cmd package compile -m verify -f com.whatsapp` returned **Success** for stock.
- Only that fresh, unregistered stock test install was removed. The patched base and matching
  splits were signed with a local test key, installed successfully and reached the same welcome
  screen. No startup fatal exception or verification-error markers appeared in the captured app log.
- The same on-device ART verification command returned **Success** for the patched install.
  This is additional device evidence; it does not turn the host D8 crash into a passing D8 test
  or establish that every later code path works.
- Logcat comparison (2026-12-22 audit) shows **platform checks running on launch before registration**:
  both stock and patched run `PlayCore: StandardIntegrity : warmUpIntegrityToken(293955441834)`.
  Patched additionally hits Firebase Installations HTTP `403 PERMISSION_DENIED` (`ACCESS_DENIED`)
  and `FirebaseMessaging: FIS_AUTH_ERROR` (hard failure, won't retry) due to the re-signed APK
  certificate mismatch against WhatsApp's restricted Google API key — so FCM push notifications
  will likely fail on any re-signed build even if login succeeds.
- An independent Android probe compiled the actual `SharePhotos.java` helper and used generated
  red/green images. It delivered both readable files, the MIME type, both ClipData entries and a
  read grant to a receiver with a different Android UID. After removing the grant, a read was
  denied as expected. This tests the helper/Android URI handoff, **not WhatsApp's selection UI,
  its eligibility bridge, MediaProvider path, real photos, login or server acceptance**.
- Both temporary probe apps were uninstalled. No account registration was attempted, and
  **Agree and continue was never pressed**.
- The patched WhatsApp is left installed at the welcome screen. The `.mpp` is also on the phone
  in `Download/flyboy-whatsapp-test/`. It was staged for Morphe; source import/patching inside
  Manager has not been tested. Existing Manager sources were not replaced.

Local evidence is in `.local/whatsapp/pixel7/`: `results.json`, stock/patched launch and ART logs,
screenshots, and `share-probe/{positive,negative}-report.json`. The helper probe source and build
script are retained there as local test tooling, not shipped in the patch bundle.

The installed APK uses `.local/whatsapp/pixel7/install-test.keystore`, not Manager's signing key.
Keep that key for compatible local updates. It and all APKs are ignored by git. **Recheck device
state before any future uninstall/data reset**: although there was no registered account at this
checkpoint, Logan may register the spare number later.

Next owner-dependent gate: login with the separate number, only when Logan authorizes it.
Then test the actual WhatsApp selection/Share flow. Keep deleted messages remains parked until
those steps pass. Successful pre-login startup and helper tests do not establish ban safety.
