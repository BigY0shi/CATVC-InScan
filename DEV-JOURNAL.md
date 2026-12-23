# DEV-JOURNAL

Project decisions and verification evidence, newest entry first. Nothing counts as locked unless the owner said "lock it", and each locked item below says so.

---

## 2026-12-23: main (sales agreement) deployed to the shop server

- **Owner:** "Can you please use /anthropic-skills:homelab-credentials and /anthropic-skills:proxmox-homelab to redeploy the server" (2026-12-22, his time). Read as: the InScan shop server, to the latest main.
- **Installed:** the `inscan-server` artifact from CI run 50934279447 (main at `5de5822`), `inscan-server.zip` 34,419,599 bytes, sha256 `2c00daf9fe0680f871e3512169845e321b229bbd889e521f1b5083d8bab20478`, checked on the Proxmox host and in the container. CT 103 on node `home`, as before. It replaces the 2026-11-27 install (`4e11174`). No schema change: `Database.kt` is the same in both.
- **Backup:** `sqlite3 .backup` with the server running, `/var/lib/inscan/before-update-2026-12-23-022519.db`; `integrity_check` ok, row counts matched the live file. A copy with the same sha256 is on the Desktop PC in `Country ATV/inscan-server-backups/`, outside the repo. No container snapshot this time.
- **Checked after (02:25 UTC):** down about 1.2 seconds; health ok on the server and from a machine outside the tailnet through the public address; `/units/{id}/sales-agreement` answers 401 without a sign-in, where the old version answered 404; schema 9, `integrity_check` ok, row counts unchanged (2 people, 5 phones, 5 units, 36 audit rows); Funnel still on.
- **Not checked:** a signed-in phone after the restart, and a sales agreement PDF opened from a real unit.
- **How it was reached:** root SSH from the Desktop PC to the node. The secrets repo was not used: YoshI9's age key can't decrypt `agents/proxmox`, `agents/pve-cluster` or `agents/homelab-vms`.
- **Rollback:** `systemctl stop inscan`, move `/opt/inscan-server` to `/opt/.exile/<date>/`, copy `/opt/.exile/2026-12-23-022519/inscan-server` back to `/opt/inscan-server`, `systemctl start inscan`. The database needs nothing.

---

## 2026-12-21: "Print the sales agreement" on the unit screen

- **Asked:** Yoshi: "Yes add it" (2026-12-21), to adding the sales agreement button now that PR 41 (server fill) and PR 40 (shared screens) are merged.
- **Built:** in `shared/`, so Android and iOS both get it. `ShopClient.salesAgreement` downloads `GET /units/{id}/sales-agreement` into `ExportFiles.dir` (same 24-hour / sign-out wipe as report exports); `UnitScreen` has a "Sales agreement" section with the button, hidden for retired units; tapping opens the platform share sheet with the PDF. Failures show a dialog; a unit the server doesn't have yet says to send changes first.
- **Checked:** new Robolectric tests in `StockScreenshotTest` (button calls back, busy state disabled, no button without the hook). Compiled and run in CI only: the cloud sandbox can't reach Google Maven.

---

## 2026-12-16: the shop server fills the sales agreement from a unit

- **Asked:** Yoshi sent the shop's Powersports Vehicle Sales Agreement (fillable PDF, 101 fields) and asked for it to auto-fill with the bike's information. He chose the shop server as the place for it (over the Android app or the shared module), so both phone apps can use it without touching the iOS port.
- **Built:** `GET /units/{id}/sales-agreement` returns the form with date, salesperson, year, make, model + sub-model, color, VIN, price and the vehicle-type box filled. Apache PDFBox 3.0.8 fills it; fields stay editable. Each opening is audited as `unit.sales_agreement`. Field map: `docs/sales-agreement.md`.
- **Checked:** `:server:test` passes in full (new `SalesAgreementTest`: field values read back from the PDF, blank details, type mapping, the endpoint, the audit row, sign-in and not-found refusals). Page 1 of a filled sample was rendered and read. Run in a copy of the repo without `:app`, since the cloud sandbox can't reach Google Maven.
- **Not done:** no button in the app yet; New/Used, fuel, engine #, odometer and hours aren't recorded by InScan, so they stay blank.
## 2026-12-16: InScan runs on iPhone and iPad (shared Kotlin app, PR 40)

- **Owner decision:** "Shared Kotlin app (Compose MP)" for iOS, picked on the decision card (2026-12-16). Not "locked".
- **What changed:** screens, local database (Room KMP, same schema, DB name and migrations), shop client and sync (Ktor + kotlinx.serialization, outbox JSON stays readable) moved into `shared/`; `core` is multiplatform; `iosApp/` is a SwiftUI shell made by XcodeGen. Android keeps its prefs keys, DB and behaviour; `InventoryViewModel` hands the shop side to `ShopModel`.
- **Checked (CI run 49911574213, commit 3ba00ab):** Android: core and server tests, 183 app unit tests, 0 failures; debug APK builds. iOS: core tests on the Simulator pass; framework and app build with Xcode 26; the app was installed and opened on an iPhone and an iPad Simulator and was still running 25 s later; both screenshots show the "Connect this phone to the shop system" screen in the InScan fonts. Logs and screenshots on branch `ci-output/ios`.
- **Not checked yet:** camera reading, share sheet to the printer app, and sign-in against a real shop server on iOS (the Simulator has no camera and CI has no shop server). Not installed on a real iPhone: that needs an Apple Developer account (owner has none yet; organization enrollment recommended).
- **Traps met:** Compose Multiplatform 1.11 links against the iOS 26 SDK (Xcode 16.4 fails with `UIViewLayoutRegion` undefined); the shared framework is arm64-Simulator only, so the app excludes x86_64; OkHttp is held at 5.3.2 because 5.5 needs compileSdk 37; GitHub's macOS arm64 runners were often unavailable (jobs cancelled after 15 min, re-run).

---

## 2026-12-07: owner saw the fix on his phone; the hand-off documents moved to build 104

- **Owner:** "It opens the scanner?" (2026-12-07), in answer to "On build 104, what does 'Scan the tag' open on your phone: the new Scan screen, or something else?". Read as: the new Scan screen opens, which is the fix working on a real phone. The question mark is his; he was told that this is the expected result.
- **Not confirmed in his words:** that Android's app settings show `1.0-test.104`, that Wi-Fi was off, that the camera then read the printed tag, and that More no longer lists "Classic screens". These are now the tick boxes of step 3 in his steps.
- **Client quick start, build 104:** the copy with the real address is `.preview/test-build-104/InScan-Quick-Start.pdf` (untracked, 3 pages), made from the build 96 one. Changes, made the same way in the public copy `docs/quick-start/quick-start.html`: build 96 to 104 and the file name; a PIN is "4 digits" (was "4 to 8", which the phone's keypad cannot take); a setup code "works once and runs out after a while" (was "within 24 hours", no longer always true); and, in the older-app tip, what to do when the phone says "App not installed" (remove the old one first), which is what happened on the owner's phone.
- **Owner's steps, build 104:** `.preview/owner-steps/InScan-Your-Steps-Build-104.pdf` and `your-steps.html` (untracked; they name the home network). Link and guide path point at build 104; step 5 makes week-long codes (`setup-code 168`); step 3 lists what is still to tick; the message to paste says codes last a week. The build 96 PDF is left in place; the earlier `your-steps.html` is kept in `.exile/2026-12-07_113025/`.
- **Checked:** every page of both documents measured in headless Edge after the edits: content ends above the footer on all six pages (the first pass ran over on three pages, because pages clip silently, and was cut back). Both PDFs are 3 pages. A full-length screenshot of each was read. The public copy has no address in it.
- **Trap met:** these guides use fixed-height pages with `overflow: hidden`, so text added to a full page disappears without any error. Measure each page (bottom of the last block against the top of the footer) after every edit; the page count alone does not show it.
- **Not done:** the branch `fix/checkin-scan-handoff` is still not merged and has no pull request; the notes of release `test-104` still say the file "is being checked on a phone now"; releases `test-96` (has the bug, by code reading) and `test-103` are still listed.
- **Rollback:** the documents are untracked files; the earlier steps file is in `.exile/2026-12-07_113025/`. `git checkout -- docs/quick-start/quick-start.html` restores the public guide.

---

## 2026-11-26: setup codes can be made to last longer than 24 hours (server console only)

- **Owner:** "Is it always and only a 24hr timer? Or can we make it longer?" then "Yes add the option for a longer lasting code" (2026-11-26). Before this the 24 hours was fixed in `Auth.kt`, with no setting.
- **Change (server only):** `inscan-server setup-code [HOURS]`. No number keeps 24 hours; a whole number from 1 to 720 (30 days) sets the life of that one code. Anything else (0, 721, "week", "7 days") is refused with a plain message and no code is made. The printed line says the life: "for 24 hours", "for 168 hours (7 days)". Files: `Auth.kt` (`newSetupCode(createdBy, validHours)`), `Main.kt`, new `SetupCodeLifeTest.kt`, `README.md`, `docs/DEPLOY-PROXMOX.md`.
- **Left alone on purpose:** a code is still single use; the five-wrong-codes lockout is unchanged; codes made from a phone (`POST /admin/setup-codes`) stay at 24 hours. The 30-day ceiling is the agent's choice, not the owner's.
- **Checked:** server tests pass (`./gradlew :server:test`, Java 21), the 6 new ones included: 24 hours by default, a week when asked and no longer, still single use, out-of-range refused with nothing saved. Real run of the built command against a throwaway local database: `setup-code` stored an expiry 24 hours ahead, `setup-code 168` 7 days ahead, `setup-code 1` 1 hour ahead; `721`, `week` and `7 days` each exit 1 with the message and store nothing.
- **Not checked:** connecting a phone with a longer code after more than 24 hours of real time (the tests move a test clock instead); the shop server, which still runs the earlier version.
- **Trap for whoever deploys:** the earlier server ignores anything typed after `setup-code` and makes a 24-hour code, so `setup-code 168` on the shop server means nothing until the new version is installed there.
- **The client quick start** (`docs/quick-start/quick-start.html`) still says "within 24 hours". True for a default code, and on the safe side for a longer one; not changed.
- **Also asked the same day, not started:** reading the box a bike comes in. Today the scanner reads barcodes only (QR, Data Matrix, Code 128, Code 39; `CameraPreviewScanner.kt:113-122`), and the app has no text reading at all. Whether text reading is needed depends on what the shop's boxes carry; asked the owner.
- **A setup code was made for the owner's phone** on the shop server for his test of build 104 (the code is not recorded here; it works once and expires in 24 hours).
- **Installed on the shop server the same evening.** Owner: "Yes, install it" (2026-11-26), in answer to "Commit the longer-code option and install it on the shop server now?". Commit `4e11174` on `fix/checkin-scan-handoff` (not merged into `main`), CI run 45930368147 (number 105, started by hand, success), `inscan-server.zip` 28,042,281 bytes, sha256 `fa6ad78904ddcf9f0d6d2d4a93b2e17a05a81ec16d787a4ced0982672e3343a9`, checked inside the container before installing. No other commit touches `server` or `core` since `42704a1`, the version that was running, so this update brings this one change and no schema change.
- **Steps taken there (2026-11-27 02:54 UTC):** backup with the server running, `/var/lib/inscan/before-update-2026-11-27-025402.db` (180,224 bytes; 2 people, 5 phones, 6 setup codes, 36 audit rows); the old version copied to `/opt/.exile/2026-11-27_025402/inscan-server`; stop, unzip over `/opt`, start. Down for about 2 seconds.
- **Checked after:** health ok on the server and through the test address (from the Desktop PC, which is on the tailnet, so that is not proof from outside); service active, no error lines in its log; the unknown-command line now reads `setup-code [HOURS]`; `setup-code 721` is refused with the message; `setup-code 1` printed "for 1 hour" and stored an expiry one hour ahead (that code was hidden from the session and left to expire). Counts after: 2 people, 5 phones, 36 audit rows, as before.
- **Not checked:** a phone that was connected before the restart still syncing after it (the phones table is unchanged, which is not the same as seeing it); `setup-code 168` on the shop server, to avoid leaving a week-long unused code there (the same command ran on the local database above).
- **Seen in the same read:** the setup code made for the owner's phone was used 4 minutes after it was made, so a phone did connect with it. Which build that phone runs is not known from the server.
- **Rollback on the shop server:** `systemctl stop inscan`, move `/opt/inscan-server` to `/opt/.exile/<date>/`, copy `/opt/.exile/2026-11-27_025402/inscan-server` back to `/opt/inscan-server`, `systemctl start inscan`. The database needs nothing: the schema did not change.
- **Rollback of the code:** revert the commit that carries this entry; it touches `Auth.kt`, `Main.kt`, `SetupCodeLifeTest.kt`, `README.md` and `docs/DEPLOY-PROXMOX.md` and nothing in the app.

---

## 2026-11-26: owner tested build 96 on his own phone; "Scan the tag" opened the old screens

- **Owner:** "ok i finished that. Made a tag, scanned it in." (2026-11-26), in answer to the step "test build 96 on your own phone, on mobile data". This is the owner's report; the agent did not watch the phone or read the server's log for it.
- **What it covers:** on a real phone, build 96 was installed, connected to the public address with a setup code, signed in with a PIN, a tag was made, and the scanner read it. That was the main item on the "not checked" list of 2026-11-23.
- **Not confirmed in the owner's words:** that Wi-Fi was off (the step asked for mobile data), and whether the file came from the release link of 2026-11-24.
- **Still not checked:** a connected phone staying connected after a newer version is installed over this one; the public address coming back by itself after the container restarts.
- **Bug the owner found in that test:** "Somehow I got routed to the old orange screens after I scanned the label ... It was right after printing. And I was scanning it for the first time to confirm it ... It said 'Classic Screens' at the top with an X." Build 96 does this every time: "Scan the tag" on the printed screen opens Classic screens.
- **Cause:** `InScanApp.kt` wired check-in's "Scan the tag" to `Overlay.Classic` (comment: "Scan isn't rebuilt yet"), and Scan's "Check in this unit" to `Overlay.Classic` too (comment: "Check-in isn't rebuilt on this branch yet"). Check-in (`789c83d`) and Scan (`7aaabb8`) were built on separate branches, each pointing at the earlier screens for the other's job, and the two were not joined when both merged. The pieces made for each other were already there and unused: `ScanRoute(expectId)` and `openCheckIn(prefillVin)`.
- **Fix (branch `fix/checkin-scan-handoff`, one file):** "Scan the tag" opens the Scan screen expecting the tag just printed, and Cancel there lands on the unit, as check-in's Done does. Scan's "Check in this unit" opens Check in with the VIN it read. The second one was not reported by the owner; it is the same mistake in the other direction and was fixed with it.
- **Checked:** the app compiles. Unit tests on Java 21: 183 run, 182 pass. The one failure, `LabelSheetUiTest` ("No share sheet was opened"), fails the same way with the fix set aside, so it is an existing failure on the Desktop PC (CI on `main` is green) and not caused by this change.
- **Not checked:** the fixed flow in a real run. No test covers the shell's wiring, and nothing was run on a phone or the emulator.
- **Build 103 (the fix, for the owner's phone):** owner: "Yes, build it" (2026-11-26). Fix committed as `bd9dced`, branch pushed, CI run 45872460657 started by hand on the branch (a pull-request run does not sign). Result: success. `inscan-test-103.apk`, version `1.0-test.103`, 40,553,785 bytes, sha256 `c6d8b534643f18e3846fca98582795cf88bce768455dd52d9a604ffaeca4e593`; signer `CN=Country ATV InScan`, certificate `f559e058...fb35c`, the same key as build 96, so it installs over it. All 596 entries inside were searched for the server address and home network details: none. Not merged, no pull request: `main` and the release `test-96` are unchanged. Kept untracked in `.preview/test-build-103/`.
- **Build 103 published as a pre-release:** the file was too big (38.7 MiB, limit 30) to send to the owner's phone from the session; owner: "Yes, publish it" (2026-11-26). Pre-release `test-103`, "InScan test build 103", tag at `bd9dced`. Its notes say the fix is unconfirmed until seen on a phone, and carry no address, code or PIN. Checked after: the public link, fetched without signing in, returns the same file (40,553,785 bytes, same sha256). Not checked: installing it on a phone. Rollback: `gh release delete test-103 --repo BigY0shi/CATVC-InScan --cleanup-tag`.
- **Correction, same day: the owner's phone was never on build 96 or 103.** After installing build 103 he reported "Still classic screens". Asked for the version in Android's app settings, he answered "It just says Version 1.0" and "That's the only app on my phone." Signed CI builds read `1.0-test.N` (build 103's file and build 96 on the emulator both checked); plain `1.0` is the default in `app/build.gradle.kts` for a build made on the PC. So the phone holds an early copy signed with another key, and Android would not install 96 or 103 over it. His test above was of that early copy, not of build 96. That build 96 opens Classic screens from "Scan the tag" rests on reading its code, not on a run of it. Not confirmed: which early copy it is, and what the installer showed him.
- **Owner's decision on Classic screens:** "Why are they there at all? Just remove them from the app completely" (2026-11-26). Removed from the shell: the "Classic screens" button in More, the overlay, and the unused "Open Classic screens" placeholder. Nothing in the app opens the earlier layout now. What goes with it until rebuilt: the earlier Scanner, Listing File, Catalog DB and Doc Mapper tabs (sales paperwork, bill of sale, finance and DMV documents, dealer profile). The earlier screens' source (`ui/MainScreen.kt` and what only it uses) is still in the tree, unused; deleting it is a separate cleanup.
- **Real run (emulator, debug build of this change, local test server, test-only employee):** connect with a setup code, sign in, More shows no Classic screens, check in a unit (6 steps), "Save and print tag", "Send to printer app", "Yes, it printed", "Tag printed", "Scan the tag" opens the Scan screen. Typing the printed tag's ID finds the unit ("Found, still Incoming"). Cancel lands on that unit's page. Scan from the bottom bar opens and Cancel returns to where it was. Screenshots in `.preview/walk-103/` (untracked). Unit tests: 183 run, 182 pass, the same `LabelSheetUiTest` failure as before. Not checked on the emulator: reading a tag with the camera, and a wrong tag ("That's a different tag").
- **Found on the way, not fixed: the sign-in keypad takes exactly 4 digits** (`SignInGate.kt:111-115`, it submits at the fourth), while the server accepts PINs of 4 to 8 digits. A person given a longer PIN cannot sign in on the phone. Until one side changes, every PIN must be exactly 4 digits. The owner's steps said "4 to 8 digits" and need correcting.
- **Build 104 (Classic screens removed):** commit `2f8bc66` on `fix/checkin-scan-handoff`, CI run 45897063133 started by hand, result success. `inscan-test-104.apk`, version `1.0-test.104`, 40,553,785 bytes, sha256 `a493846ec84710776c253195faee54fe4f4ebeddf897ea8997d97fda6789c69f`, signer `CN=Country ATV InScan`, certificate `f559e058...fb35c` (the same key). All 596 entries searched for the server address and home network details: none. The text "Classic screens" is in build 103's file (1 hit) and not in build 104's (0). Not merged, not yet on a phone; kept untracked in `.preview/test-build-104/`. Published as pre-release `test-104` on the owner's word ("Yes, publish 104", 2026-11-26), tag at `2f8bc66`; notes carry no address, code or PIN; the public link, fetched without signing in, returns the same file (same size and sha256). Rollback: `gh release delete test-104 --repo BigY0shi/CATVC-InScan --cleanup-tag`. The emulator walk above was of the debug build of the same commit's code, not of this signed file: a release build only talks HTTPS, so it cannot reach the local test server.
- **Trap met:** a report from a phone is about whichever build is on that phone. Ask for the version in Android's app settings before reading code; `1.0-test.N` is a CI build, plain `1.0` is a PC build with a different key that blocks installing a CI build over it.
- **Trap met:** build 103 went to the owner without a real run, which cost him a test cycle. A build goes to him only after the flow has been walked on the emulator.
- **Trap met:** the unit tests need Java 21 (`JAVA_HOME` on the Desktop PC is Java 17; Gradle's own copy under `.gradle\jdks` works) and `ANDROID_HOME` set in the shell.
- **Next, the owner's:** see the fix on his phone in a new build before it goes to the shop; then add the shop's people, make one setup code per shop phone, send the link and the guide, back up the signing key.
- **Rollback:** the fix is one file, `app/src/main/java/com/example/ui/shell/InScanApp.kt`; reverting its commit restores build 96's behaviour. Nothing changed on the server.

## 2026-11-24: build 96 published as a release

- **Owner:** "let's put the APK into the repo as a 'release' so it's easy to download" (2026-11-24).
- **Done:** GitHub pre-release `test-96`, "InScan test build 96", with `inscan-test-96.apk` attached. The tag points at `3b84806`, the commit CI run 45196158584 built it from. The repository had no releases or tags before this. Creating a tag does not start CI (`ci.yml` runs on pull requests, pushes to `main` and manual runs).
- **Checked before publishing:** all 596 entries inside the APK were searched for the tailnet name, `ts.net`, `192.168.`, `tailscale` and the owner's user name, as plain and as two-byte text: 0 hits. The release notes carry no address, code or PIN.
- **Checked after:** the public link, fetched without signing in, answered HTTP 200 with 40,553,785 bytes and sha256 `d8c13c38...7ea4817c`, the same file as the one checked on 2026-11-23.
- **What this means:** the app file is now public. Anyone can download it; without a setup code it cannot connect to a server. The address, setup codes and PINs still go to the shop separately.
- **Not checked:** downloading and installing from this link on a real phone.
- **Rollback:** `gh release delete test-96 --repo BigY0shi/CATVC-InScan --cleanup-tag` removes the release, the file and the tag.

## 2026-11-23: build 96 checked; quick start guide for the shop

- **Owner:** "everything is merged, no open PR's"; asked for the exact steps left and a visual quick start to send with the test app (2026-11-23). `main` is at `3b84806` (#33 and #36 merged); no pull request is open.
- **Build to send: 96.** CI run 45196158584 on `3b84806`, green. `inscan-test-96.apk`, 40,553,785 bytes, file sha256 `d8c13c38...7ea4817c`, version code 96, version name `1.0-test.96`. Signer `CN=Country ATV InScan`, SHA-256 `f559e058e9d0f8c2dd5337b0cdd78dab329bacf93d249a5ddec94e15778fb35c`, the same as build 89.
- **First update from one signed build to the next** (emulator `Medium_Phone_API_37.0`): build 89 installed fresh, build 96 installed over it with `adb install -r`, version read back as `1.0-test.96`, cold start with no `AndroidRuntime` errors. Build 89 was not connected to a server at the time, so this does not show that a connected phone stays connected across an update.
- **Signed build against the public server:** on build 96, the public address with a deliberately wrong setup code answered "That setup code didn't work...", so the release build reaches the server over https and reads its answers. This ran from the Desktop PC, which is on the owner's Tailscale network, so the traffic may have taken the private route. It left one refused-code row in the field-test audit log.
- **Public address still up:** `/health` answered HTTP 200 from outside the tailnet (the Proxmox node), `tailscale funnel status` shows "(Funnel on)".
- **Quick start guide** (3 pages, PDF) written for the shop: install, connect, sign in, home screen, what to do when something goes wrong. Its screenshots are real screens of the CI debug build of `c6b93f7` (same app code as build 96) run against a throwaway server on the Desktop PC with three sample people; nothing in them comes from the field-test server. The PIN screen blocks screenshots, so the guide describes it in words. The guide and the APK sit in the untracked `.preview/test-build-96/` folder and are **not committed**: the guide prints the server's public address, and this repo is public.
- **README brought up to date** (owner: "let's update the README", 2026-11-23). It still said the shop server was not built, linked a plan file that has since been renamed, and gave the server command under its old name with a lowercase role. It now describes what the app does today (connect and PIN sign-in, check-in and tag, stock, reports, offline changes, the earlier screens under More), the server commands as `Main.kt` documents them, and the test build. Each line was checked against the code; the folder `installDist` writes to (`server/build/install/inscan-server`) is read from the name of the CI zip, not from a local run. It names no server address.
- **Guide added to the repository, scrubbed** (owner: "Add the PDF to the readme", "scrub any sensitive info like my tailscale address", "make sure there's still a copy with all the info the client needs", 2026-11-23). `docs/InScan-Quick-Start.pdf` and its source in `docs/quick-start/` are a second copy of the guide: the address is gone from the text (it now says the address is sent separately) and painted over in the Connect screenshot with `https://inscan.example.com`; the caption says the address and code shown are examples. Checked: no address in the HTML, the screenshot looked at after the change, the PDF is 3 pages and carries no file path or user name. The copy for the shop, with the real address, is unchanged in `.preview/test-build-96/` and stays out of the repository. Rollback: remove the three `docs` items and the README line.
- **Address found in an older journal entry and replaced.** A search of every tracked file for the tailnet name and for private addresses found one place: the 2026-11-05 entry named the server's real address. It now reads `https://inscan.<your-tailnet>.ts.net`, the same placeholder the deploy guide uses. **Not undone:** the real address is still in this public repository's history (the commit that added that entry, and every commit since). Taking it out of history means rewriting `main` and force-pushing, which is the owner's call.
- **Two traps met:** `inscan-server.bat` uses `JAVA_HOME`, which on the Desktop PC points at Java 17, and the server needs 21 or newer (set `JAVA_HOME` to a newer JDK for that one command). On the emulator the keyboard's "Try out your stylus" sheet swallows `adb shell input text`; dismiss it first.
- **Not checked:** a real phone on mobile data (connect, PIN sign-in, scanning, check-in); the install prompts a real phone shows for this file; that Funnel comes back after a container restart. The shop's people are not on the server yet; it still holds the owner's own test people and phones.
- **Still open for the owner:** the Connect screen reads "run: inscan-server setup-code" (the guide tells the shop to skip that line; changing it needs a new build); whether the key file and its password are backed up outside the repo.
- **Rollback:** nothing on the server or in the repository's settings changed today. To take the guide back, stop sending the PDF.

## 2026-11-22: field-test server made public (Tailscale Funnel), with the setup-code limit

- **Owner:** the shop has no Tailscale network; the test app must reach a public address hosted in the homelab. "We need to send this to the customer like yesterday. So let's get this done" (2026-11-22).
- **Decision taken by the agent, owner can veto:** the fastest homelab route was used, Tailscale Funnel on the existing field-test container, so the public address is the one the server already had. The owner's own domain (the name in the VPS guide) was not set up. No VPS was rented.
- **Server updated first.** The running version (from `2dbf12f`) had no limit on setup-code guesses. Installed `inscan-server.zip` from CI run 44840988388, the pull request run of #35 at `42704a1` (sha256 `91820aca...99473d2`, checked inside the container). **#35 was not merged when this was deployed**: the merge was refused to the agent at first. The owner then said "Yes, merge 35" and it was merged the same evening (merge commit `c6b93f7`), so `main` now holds the code the server runs.
- **Earlier choice this replaces:** the 2026-11-18 entry below records the owner choosing "VPS on launchworks.dev" on 2026-11-17. The owner's words on 2026-11-22 (homelab) are newer and were followed. `docs/DEPLOY-VPS.md` stays as the guide for a VPS if the owner goes back to that.
- **Update evidence:** backup `before-update-2026-11-23-033315.db` taken with the server running (11 audit rows); service stopped, old version copied to `/opt/.exile/2026-11-23-033315/`, new one unzipped over `/opt`, started; `/health` ok after 2 s; 11 audit rows after.
- **Funnel on:** `tailscale funnel --bg 8080`; `tailscale funnel status` shows "(Funnel on)". The earlier serve config is saved in the container as `/root/serve-before-funnel-2026-11-23.json`.
- **Checked from outside the tailnet** (the Proxmox node, which has no Tailscale): the name resolves to public addresses and `/health` answers HTTP 200 `{"status":"ok"}`. A lookup from the Desktop PC, which is on the tailnet, still gets the private address and proves nothing.
- **Limit checked through the public address:** seven wrong setup codes in a row: tries 1 to 5 answered 401 `SETUP_CODE_INVALID`, tries 6 and 7 answered 429 `SETUP_CODE_LOCKED`. The server log named the caller's real public address, so Funnel does pass it the way the limit expects (this was "not measured" in #35). The check left 6 rows in the field-test audit log (five refusals, one `enroll.lockout`). The service was then restarted to clear the lock, and a wrong code answered 401 again.
- **Docs:** `docs/TEST-BUILD.md` no longer says a phone needs Tailscale; `docs/DEPLOY-PROXMOX.md` gained "4b. Public address".
- **Not checked:** a real phone on mobile data connecting, signing in and scanning; that Funnel comes back after a container restart; how the server holds up to unwanted traffic beyond setup-code guessing.
- **Rollback:** to close the public address, in the container: `tailscale funnel --https=443 off`, then `tailscale serve --bg 8080`. To go back to the old server version: stop the service, move `/opt/inscan-server` aside, copy `/opt/.exile/2026-11-23-033315/inscan-server` back, start it (no schema change came with this update).

## 2026-11-22: first signed test build (build 89)

- **Owner made the shop's signing key** with `scripts/make-test-key.ps1` on the Desktop PC (2026-11-22). This was the script's first real run with a typed password and a real upload; it worked. `gh secret list` now shows `KEYSTORE_BASE64`, `STORE_PASSWORD` and `KEY_PASSWORD`.
- **CI run 45104436614** (started by the script, main at `ef83297`): every step passed, including "Build signed test APK", which had been skipped until now.
- **The APK:** `inscan-test-89.apk`, 40,553,789 bytes, package `com.countryatv.inscan`, version code 89, version name `1.0-test.89`. `apksigner verify --print-certs`: signer `CN=Country ATV InScan`, SHA-256 `f559e058e9d0f8c2dd5337b0cdd78dab329bacf93d249a5ddec94e15778fb35c`. Every later test build must show this same SHA-256.
- **Run check on the emulator** (`Medium_Phone_API_37.0`): installing over the 11-20 throwaway-key build was refused (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`), which is the expected result for a different key. After removing that build it installed, cold start `Status: ok`, no `AndroidRuntime` errors, the Connect screen shows.
- **Not checked:** anything past Connect (connecting, PIN sign-in, scanning, check-in, reports) on this signed build, and a real phone. An update from one signed build to the next has not happened yet (needs a second build).
- **Owner correction (2026-11-22):** the shop has no Tailscale network. The test app is meant to reach a public address hosted in the owner's homelab. So this build is **not ready for the shop yet**: no public server exists. The only running server is the owner's field-test server, reachable over the owner's own Tailscale network only. PR #35 (setup-code limit and a public-server deploy guide) is open and not deployed, and the address it names does not resolve in DNS. PR #35 describes a rented VPS, the owner says homelab: that choice is the owner's and is not settled here. The app needs no change for this, since the address is typed on the Connect screen. `docs/TEST-BUILD.md` "Putting it on a phone" still says the phone needs Tailscale; it is left as is until the public address exists.
- **Still open for the owner:** the Connect screen reads "run: inscan-server setup-code"; and whether the key file and password are backed up outside the repo.
- **Rollback:** delete the three repository secrets (`gh secret delete <name> --repo BigY0shi/CATVC-InScan`); CI then goes back to skipping the signed build. Do not do this once a shop phone has a signed build, unless the key file is kept.

## 2026-11-20: test build readiness check (Desktop PC)

- **Owner:** "Ok we need to get the test app ready to send to the client" (2026-11-20).
- **Not ready yet. Two blockers:**
  1. **No signing key.** The repository has no secrets (`gh secret list` is empty) and no `inscan-release.jks` exists on the Desktop PC, so CI run 44230754316 (main at `ef83297`) skipped "Build signed test APK". The owner picks the password, so only the owner can make the key.
  2. **The field server is unreachable.** `tailscale status` on the Desktop PC showed the server's node "offline, last seen 1d ago" (two other homelab nodes went offline at the same time); `/health` timed out and port 443 did not answer. Cause, per the owner: a power outage. **Back up 2026-11-21:** after the owner restarted the host, `tailscale status` shows the node online again and `/health` answers HTTP 200 `{"status":"ok"}`, with no manual step inside the container. So the server does come back by itself after a cold start (first time this was seen). Not checked: sign-in and data from a phone.
- **Found and fixed:** `docs/TEST-BUILD.md` named a `keytool` path that does not exist on the Desktop PC. New `scripts/make-test-key.ps1` does the whole one-time setup with one password prompt and refuses to replace an existing key; the doc now leads with it.
- **Script checks:** refuses a mismatch, a password under 12 characters, a space, and an existing key file; with `-NoUpload` it made a 4,096-bit PKCS12 key and opened it with the password (a wrong password is refused). `gh secret set --no-store` took a piped value. **Not run:** the typed prompt (no keyboard in the agent shell) and the real upload.
- **Release variant, first build anywhere:** `:app:assembleRelease` on the Desktop PC with a throwaway key made by the same `keytool` command: BUILD SUCCESSFUL, `lintVitalRelease` passed. `apksigner verify` shows the throwaway key's SHA-256; `aapt2` shows `com.countryatv.inscan`, label "Country ATV InScan", min 24, target 36.
- **Run check:** installed on the emulator (`Medium_Phone_API_37.0`, `--user 0`): cold start `Status: ok`, no `AndroidRuntime` errors, the Connect screen shows. **Not checked on the release build:** anything past Connect (release is HTTPS-only and the server was down), and a real phone.
- **For the owner to decide:** the Connect screen still reads "run: inscan-server setup-code", which is not shop language.
- **Server code:** `server/` and `core/` are unchanged between `2dbf12f` (deployed 2026-11-05) and `ef83297`, so no server update is needed for this build.
- **Housekeeping:** local `main` was 86 commits behind and was fast-forwarded. An uncommitted 2026-10-30 journal draft (Home variants, since superseded by the Home lock) is kept in `git stash` and in `.exile/2026-11-20_025618/`. PR #33 (the 2026-11-05 deploy entry) is still open and will need this entry placed above it when it merges.
- **Rollback:** move `scripts/make-test-key.ps1` to `.exile/` and restore `docs/TEST-BUILD.md` from `ef83297`. The local build left only ignored folders (`.gradle/`, `build/`). Nothing was pushed and no secret was saved.

## 2026-11-18: a limit on setup-code guesses, and a deploy guide for a public test server

- **Owner:** wants the shop to test without joining the owner's Tailscale network, and chose "VPS on launchworks.dev" (2026-11-17).
- **Why the limit:** connecting a phone is the one request that needs no token. On a server the internet can reach, anyone could try setup codes as fast as they liked, and every wrong try wrote a row to the shop's records.
- **What changed:**
  - Five wrong setup codes from one network address inside 15 minutes lock that address out until the oldest is 15 minutes old. The answer is 429 `SETUP_CODE_LOCKED`: "Too many wrong setup codes. Wait 15 minutes, then try again."
  - A locked-out try is refused before the code is looked at, so the right code is refused too and isn't spent.
  - A lockout is recorded once (`enroll.lockout`, with when it ends). Tries while locked out add no rows. The address goes to the server log only.
  - The address is the last entry in `X-Forwarded-For` when the request arrives from this machine (Caddy or Tailscale in front), otherwise the address that connected.
  - Counts are in memory, so a restart clears them. Phones behind one router share a count.
  - `docs/DEPLOY-VPS.md`: Debian VPS, Caddy for HTTPS, DNS record, and the check that port 8080 isn't reachable from outside.
- **Released phones:** they show a refusal's message as the server sends it, so they need no update to show the new one.
- **Verification:**
  - **Tests:** 109 core and server tests pass locally, 7 of them new (`EnrollLimitTest`).
  - **Sabotage checks** turned tests red each time: never refusing a locked-out address (5 of 7 red), and trusting the first `X-Forwarded-For` entry instead of the last (1 of 7 red).
- **Checked 2026-11-17:** `launchworks.dev` and `launchworks.io` are both on Namecheap and point at its shared hosting, which can't run the server. `launchworks.dev` uses the hosting nameservers, so its records are edited in cPanel.
- **Not done or not verified:**
  - No VPS exists yet and nothing is deployed. The steps in `DEPLOY-VPS.md` haven't been run.
  - That Caddy and `tailscale serve` put the caller's address last in `X-Forwarded-For` is from their documented behaviour, not measured here. Check it on the VPS: five wrong codes from a phone should lock that phone's address, not everyone.
  - App unit tests weren't re-run locally for this change. CI runs them.
- **Also since the last entry:** #34 merged (app ID `com.countryatv.inscan`, signed test build in CI, `docs/TEST-BUILD.md`). The signing key isn't saved yet, so CI still skips the signed build.

---

## 2026-11-05: Reports and My history server deployed to the field-test server

- **Owner:** "Merged. So please backup the server and deploy main" (2026-11-05).
- **Merged before the deploy:** #24 to #30 and #32 are all on main. #28 merged into `app-foundation`, then reached main through #32. #31 (preview build) was closed.
- **Where it runs:** CT 103 `inscan` on node `home`, served at `https://inscan.<your-tailnet>.ts.net` (tailnet only).
- **What was running:** main at `d1b7de9` (the 2026-11-03 deploy), schema 1 to 8. No units yet: 2 people, 3 phones, 11 audit rows.
- **Backup (Updating step 1):** `sqlite3 .backup` while running, to `/var/lib/inscan/before-update-2026-11-06-051357.db` (container clock, UTC). `integrity_check` ok; every table's row count matched the live file. A copy is on the owner's PC at `Country ATV/inscan-server-backups/`, outside the repo.
- **Container snapshot:** `pct snapshot 103 pre_deploy_20261106`, taken after the backup and before the swap. LVM warned that the thin pool `pve/data` is over-committed (896 GiB of thin volumes, 16 GiB free in the volume group), so don't keep this snapshot long.
- **Installed:** the `inscan-server` artifact from CI run 42157228611 (main at `2dbf12f`). The old install was moved to `/opt/inscan-server.prev-20261106051609`; the systemd unit was not changed.
- **Verified after the start:**
  - `/health` ok; `/units` without a token answers 401.
  - The new routes `/me/history` and `/reports/summary` answer 401 without a token, where the old build answered 404. An unknown path still answers 404.
  - `schema_version` holds 1 to 9; `integrity_check` ok; row counts unchanged.
  - Tailscale serve still proxies the tailnet name to `127.0.0.1:8080`.
- **Not verified yet:** My history and Reports on a phone. The Fold wasn't connected over adb.
- **Rolling back:** stop the service, move `inscan.db`, `inscan.db-wal` and `inscan.db-shm` into `.exile/<date>/`, copy `before-update-2026-11-06-051357.db` in as `inscan.db` (owner `inscan`), move `/opt/inscan-server` aside and `/opt/inscan-server.prev-20261106051609` back to `/opt/inscan-server`, start. Or roll back the whole container with `pct rollback 103 pre_deploy_20261106`.

---

## 2026-11-03: server groundwork deployed to the field-test server

- **Owner:** "can you use /homelab-credentials and /proxmox-homelab to backup and update the inscan server" (2026-11-03).
- **What was running:** commit `ca69184` (M2 QR labels, a branch build that never landed on main as-is), schema 2. No units yet: 2 people, 2 phones, 6 audit rows.
- **Before updating:** main's migrations 1 and 2 were compared with the running build's: identical, so 3 to 8 apply on top. Main serves every route the running build served.
- **Backup (Updating step 1):** `sqlite3 .backup` while running, to `/var/lib/inscan/before-update-2026-11-03-193206.db`. `integrity_check` ok; every table's row count matched the live file. A copy is on the owner's PC, outside the repo.
- **Installed:** the `inscan-server` artifact from CI run 41640790316 (main at `d1b7de9`). It was not built in the container: `gradle.properties` asks for a 4 GB heap and the container has 1 GB. The old install was moved to `/opt/inscan-server.prev-20261103193326`; the existing systemd unit was kept.
- **Verified after the start:**
  - `/health` ok; `/units` without a token answers 401.
  - `schema_version` holds 1 to 8; `integrity_check` ok; row counts unchanged.
  - Roles seeded (Employee, Management, Admin). Both existing people were `admin` and now point at Admin.
  - Tailscale still serves it to the tailnet only.
- **Phone check (Updating step 4), passed 2026-11-03:** the owner's phone, already signed in on the Oct 27 build, reached the updated server and cleared its offline banner (owner: "Yes it connects fine"). Its first failure was Tailscale switched off on the phone, not the server. Shop phones should set Tailscale as Always-on VPN.
- **The phone's build:** its app code matches main's except one shared file with new role and people messages, for routes that don't exist yet. The CI APK can't update it in place: a different signing key.
- **Note for the unit:** stopping the service logs exit 143 (the JVM's normal SIGTERM exit) as a failure. `SuccessExitStatus=143` in the unit would quiet it; not changed.
- **Rolling back:** stop the service, move `inscan.db`, `inscan.db-wal` and `inscan.db-shm` into `.exile/<date>/`, copy the backup in as `inscan.db`, move `/opt/inscan-server.prev-20261103193326` back to `/opt/inscan-server`, start.

---

## 2026-11-03: app icon and splash LOCKED

- **Owner:** "Yeah that's what I was thinking, lock it. I would like it to slow dwn a tiny bit at the end of it's spin, but it's good for now" (2026-11-03).
- **What's locked:** the mark, colours, motion and timing in `splash-ui-spec.md` and `prototypes/splash.html`, including D-SP1 to D-SP6.
- **Changed at the lock, as the owner asked:**
  - The spin eases into its stop: easing `cubic-bezier(.5,0,.2,1)`, where it was `(.55,0,.15,1)`.
  - The spin runs about 290 ms, where it was about 250 ms. The hold is about 300 ms, where it was about 340 ms.
  - The burst is still 760 ms.
- **Lock card:** `landing-nav-ui-prompt.md` §0 has a new SPLASH entry.
- **Merged since the last entry:** #20.
- **Re-shot:** `splash-states.png` and `splash-slow-start.mp4`.

---

## 2026-11-03: splash decisions, yes to all; D-SP3 becomes a burst spinner

- **Owner:** "Yes to all. For SP3, make it a spinner? Have the scanner pop in and then spin the bracket, BUYt not continuously, have it do a kind of wind up - spin - stop - wind up - spin - stop".
- **Decided, not locked:** D-SP1 to D-SP6. D-SP6 was already decided.
- **D-SP3 as built in the mockup:**
  - The brackets lock on (0–300 ms).
  - The scanner pops in (150–450 ms), with a 1.06 overshoot because the owner asked for a pop.
  - From 500 ms, 760 ms bursts repeat: wind up −14° (about 170 ms), spin to +90° (about 250 ms, hard stop), hold (about 340 ms).
  - A quarter turn maps the four brackets onto themselves, so the loop has no seam.
- **Checks:**
  - Rotated bracket corners reach about 32 of the 36 units the splash circle shows, so the spin never clips.
  - With the 1 s cap (D-SP4), most starts show one burst.
  - The spec reads Google's "no spinners" as meaning a separate spinner view, not the icon's own looping animation. That reading is labelled an inference.
- **To check at build time:** keyframed `objectAnimator` support inside an AVD on our minSdk, and whether looping plays on API 31–32.
- **Mockup:** `splash.html` now has 10 states, "Play a cold start" (ready at 0.9 s) and "Play a slow start" (3 s, to show the loop). `splash-states.png` was re-shot.
- **Verified:** all states render with no console errors.

---

## 2026-11-02: splash mark, the scanner inside the first draft's brackets

- **Owner:** "bring back the brackets, but use the ones from your original logo".
- **D-SP1 changed:** the scanner, enlarged to fit, inside the square-ended brackets from the first (tag) draft. The beam and scan line are removed.
- **Animation:** the brackets slide in (0–380 ms) and the scanner swings in (140–540 ms). 600 ms in total.
- **Regenerated:** the five SVG masters, `splash.html` and `splash-states.png`.
- **Verified:** all 8 states render with no console errors. The mark reads at 32 px and as a themed icon.

---

## 2026-11-02: splash mark, the scanner as the main image

- **Owner:** "Keep it emerald. You didn't have to copy it wholesale, but I thought the scanner was a better main image."
- **D-SP6 decided:** emerald.
- **D-SP1 changed:** the scanner alone, larger, firing an emerald beam at a scan line. The reference's brackets and arcs are gone.
- **Variants rendered at 32–160 px:**
  - Scanner in our square brackets: the scanner stays small.
  - Scanner with beam and scan line: chosen. It's the strongest silhouette.
  - Scanner reading a tag: the tag is lost at launcher size.
- **Animation:** the scanner swings in (0–400 ms), the beam fades on (380–520 ms) and the scan line draws (420–650 ms). 700 ms in total.
- **Regenerated:** the five SVG masters, `splash.html` and `splash-states.png`.
- **Verified:** all 8 states render with no console errors.

---

## 2026-11-02: splash mark follows the owner's reference logo

- **Owner:** sent a reference logo (a handheld scanner inside blue rounded scan brackets with signal arcs; wordmark "InScan", tagline "BARCODE READER"), then: "Use something more like that logo".
- **Changed:**
  - D-SP1 is now a handheld scanner in rounded brackets with two arcs, hand-drawn for icon sizes.
  - Auto-tracing the logo gave a messy outline, so the silhouette was redrawn by hand.
  - The splash animation adds the arcs, for 700 ms in total.
  - The five SVG masters, `splash.html` and `splash-states.png` were regenerated.
- **Added D-SP6:** keep emerald rather than the logo's blue, because palette v4 is locked. The "BARCODE READER" tagline isn't used.
- **The tag mark** is kept in the spec as the fallback. Its SVGs are in git history (commit 2d949cd).
- **Verified:** all 8 mockup states render with no console errors. The mark reads at 32 px in the circle and squircle masks, and as a themed icon.

---

## 2026-11-02: app icon and splash screen, first draft

- **Owner:** "We also never did a splash screen" (2026-11-02).
- **Found:**
  - No splash anywhere in the UI rebuild specs.
  - The launcher icon is still the Android Studio template: the green robot in `ic_launcher_foreground.xml` on `#3DDC84`, plus template `.webp` mipmaps.
  - The theme is the template's `Theme.MyApplication`.
- **Made:**
  - `docs/ui-rebuild/splash-ui-spec.md`
  - `prototypes/splash.html`: 8 states plus a playable cold start
  - `prototypes/splash-states.png`
  - Five SVG masters in `docs/ui-rebuild/assets/`
  - Decisions D-SP1 to D-SP5 are all open.
- **Mark explored, kept and dropped:**
  - Kept: a tag inside scan brackets (D-SP1). It reads at 32 px and as a themed icon.
  - Dropped: a bracketed "i", which read as the system info icon.
  - Dropped: a tag with QR modules, which turned to mush at small sizes.
  - Dropped: charcoal icon plates, which vanish on dark wallpapers.
- **Conflict flagged, not overridden:** the lock card says "emerald for actions only". The icon and splash use emerald as brand colour. D-SP2 asks the owner to allow that exception for the icon and splash only.
- **Evidence (checked 2026-11-02):**
  - **Android splash rules** (developer.android.com/guide/topics/ui/splash-screen):
    - Icon without a background: 288 dp canvas inside a 192 dp circle. With a background: 240 dp canvas inside 160 dp.
    - Branding image: 200×80 dp, which the design guidelines recommend against.
    - Animated icon: an AVD of 1,000 ms or less, on a 432 dp canvas.
    - `setKeepOnScreenCondition` is for small local loads only.
    - `androidx.core:core-splashscreen:1.2.0` covers API 23 and up.
  - **iOS 27 SDK** requires a launch screen. Keys: `UILaunchStoryboardName`, `UILaunchStoryboards`, `UILaunchScreen` or `UILaunchScreens`. Source: Apple's release notes as quoted at blakecrosley.com/blog/ios-27-launch-screen-requirement.
  - **Apple's HIG "Launching" page** did not load, so its wording on logos is unverified.
  - **Contrast:** emerald #10B981 on charcoal #1E1F21 is 6.5:1; cream #F2F3F4 on charcoal is 14.85:1; ink #06140E on emerald is 7.43:1.
- **Verified:** all 8 mockup states render with no console errors (Playwright, 402×874 at 2x). The exit state embeds the live `pin.html?shot&state=who`.
- **Not done:** no app code. The template icon and theme are still in `app/`.

---

## 2026-11-02: D-C10, reading the label from a photo (open model, no Gemini)

- **Owner:** "Yes add D-C10, the gemini key was only leaked internally, but we can't use my gemini key for a production build. We should be using a yolo-style open model" (2026-11-02).
- **This replaces `_program-x/RUN-001-PLAN.md` row 14**, which said to move the Gemini key to the server. The rules it carried still hold: read text only and never invent; every filled value stays unconfirmed until a person confirms it; a VIN must pass the check digit.
- **What changed:**
  - `checkin-ui-spec.md` has a new section 3b-2 and decisions D-C10 (decided) and D-C11 (open). It also covers the platform notes, data needs, "do not render" items, tests and reporting events.
  - **D-C10 flow:** a "Photo of the label" button on step 1 takes one still, which is read on the phone. Values only fill empty fields, never the price, type or notes. Each carries "From the label. Not checked yet." One tick on Review confirms them; Save is refused without it. The photo is deleted on Save and never uploaded.
  - `prototypes/checkin.html` gained the states `vin-photo` and `review-photo` (20 states in all). `checkin-states.png` was re-shot.
  - The README's "photo autofill" line no longer says it waits for the server to hold a key.
- **Owner clarified (2026-11-02):** "I was just meaning an open source detection model rather than a paid frontier API". So the requirement is open source and no paid API, not YOLO itself.
- **Owner, later the same day: "Yes paddle OCR is fine".** D-C11 is decided: PaddleOCR. The benchmark only picks the model size (PP-OCRv6 small or tiny, or PP-OCRv5 mobile Latin), with ML Kit as the baseline.
- **D-C11 reasoning:** a YOLO detector boxes objects but doesn't read characters, so the reader needs a text model.
  - The recommendation is PaddleOCR (Apache 2.0), which detects text lines and then reads them, run on the phone with ONNX Runtime.
  - Ultralytics YOLO is AGPL-3.0. This repo has no licence file, so shipping it would mean putting the whole app under AGPL or buying their Enterprise licence.
  - A YOLO-family detector stays parked. If it comes back, the Apache 2.0 option is YOLOX.
  - Benchmark PP-OCRv6 small, PP-OCRv5 mobile and ML Kit Text Recognition v2 on 30 or more real shop labels before choosing.
- **Evidence (checked 2026-11-02):**
  - Ultralytics licence page: "All Ultralytics YOLO trained models fall under the AGPL-3.0 License by default"; an Enterprise licence is required "to use Ultralytics YOLO without open-sourcing your entire project" (ultralytics.com/license).
  - PaddleOCR README: Apache 2.0. 3.7.0 was released on 2026-06-11. PP-OCRv6 comes in tiny 1.5M, small 7.7M and medium 34.5M sizes, with ONNX export (github.com/PaddlePaddle/PaddleOCR).
  - The PP-OCRv5 mobile ONNX build is Apache 2.0 and has a Latin recogniser with 838 classes (huggingface.co/nakamura196/ppocrv5-mobile-web-onnx).
  - YOLOX is Apache 2.0, with ONNX and ncnn deployment (github.com/Megvii-BaseDetection/YOLOX).
  - ML Kit Text Recognition v2 has a bundled artifact, `com.google.mlkit:text-recognition:16.0.1`, adding about 4 MB per script and architecture (developers.google.com/ml-kit/vision/text-recognition/v2/android).
  - ONNX Runtime on iOS: `onnxruntime-objc` on CocoaPods (onnxruntime.ai/docs/get-started/with-obj-c.html). **The Android artifact name is not checked yet.**
  - `ls LICENSE*` in the repo: none.
- **Verified:** all 20 mockup states render with no console errors (Playwright, 402 × 874 at 2x). The new warn marker, `amber-ink` #F4BC50, measures 9.55:1 on `bg` and 8.42:1 on `surface`.
- **Not done:** no app or server code. M1c becomes "label reader on the phone" instead of "Gemini on the server". `analyzeImageWithGemini` and the "Gemini-3.1-Pro Engine" text are still in the app until the check-in flow is built.

---

## 2026-11-02: Stock list LOCKED

- **Owner:** "Lock it." (2026-11-02).
- **What's locked:** the layout, states and copy in `stock-list-ui-spec.md` and `prototypes/stock.html`, including D-S1 to D-S3 and D-H4 on cards.
- **What isn't locked:** the server and app needs in §8.
- **Lock card:** `landing-nav-ui-prompt.md` §0 now has a STOCK entry.
- **Merged since the last entry:** #16 and #17. CI passed on main after #17. The field-test server isn't updated yet.

---

## 2026-11-01: server groundwork built (steps 0 to 11)

The owner approved the plan ("it's a go on server work"). It's built on branch `server-groundwork`, one commit per step. **Not deployed:** deploying is the owner's job.

- **What changed:**
  - **Clock:** one injected clock.
  - **Migrations and times:** Kotlin migration steps; fixed-width UTC times.
  - **`occurredAt`:** clamped and flagged.
  - **Settings:** Shop settings and `ShopCalendar`.
  - **Status changes:** `unit_status_changes` and `in_stock_since`, backfilled.
  - **Refusals:** recorded so they survive the rollback; every sign-in try is recorded.
  - **Roles and permissions:** with the seven guardrails.
  - **Lists:** no ids in unit lists without See Reports.
  - **Imports:** their own action.
  - **Indexes:** for reports, history and Stock.
- **Differences from the plan:** listed in `docs/server-groundwork-plan.md`, "As built". The main ones:
  - `/units` keeps `createdBy` and `updatedBy` as empty strings, because released phones' Moshi parsing requires them.
  - Roles and people have no HTTP routes until their screens are designed.
- **Verification:**
  - **Tests:** 63 server tests pass locally, up from 15. Core tests pass too.
  - **Sabotage checks** turned tests red each time:
    - variable-width stamps (4 tests)
    - a UTC-only calendar (4)
    - a dropped setup-code permission check (1)
    - a dropped index (1)
  - **End to end:**
    - The released server (`main` at `0c3fae5`) built a database through its API: 3 units, a tag printed and confirmed, Sold, and a refused retire.
    - The new server migrated a backup of that database to schema 8. All time values became fixed-width, people kept equal roles, and the backfill wrote 3 status rows.
    - Driven like phones over HTTP, it behaved as planned:
      - An old phone token still signed in.
      - The Employee's list held no ids.
      - Management could make a setup code and the Employee couldn't.
      - An offline check-in kept its phone time.
      - Only Admin could change a Sold unit.
  - **Not verified here:**
    - The app's tests. CI runs them; there is no Android SDK in this container.
    - A real phone.
- **Deploy finding:** a plain copy of `inscan.db` taken after the server stopped held 2 of 13 audit rows; the rest were in `inscan.db-wal`. `DEPLOY-PROXMOX.md` "Updating" now says to back up with `sqlite3 .backup` first and how to roll back.
- **Local builds:** Maven Central rate-limits this container (HTTP 429). A local-only Gradle init script, not in the repo, tries Google's Maven Central mirror first.

---

## 2026-11-01: D-S1 to D-S3 yes; D-H4 on cards: employees see no name

These are owner decisions, not locks. Stock is still not locked.

- **D-S1 to D-S3: yes.** Stock opens on In stock. A search stays in the chosen status, and the chips show matches in other statuses. The phone keeps every unsold unit plus the newest 200 sold.
- **D-H4 on record cards: "employees see no name."** People without See Reports see "checked in Tue" on every card, their own units included. There is no "by you". Managers and admins still see names, online only.
  - This amends the locked Home copy. The lock card in `landing-nav-ui-prompt.md` §0 now says so, and the rule covers Scan's result card and every list card. The locked mockups stay as drawn; the spec text governs.
  - Stock's "Only units checked in by you" filter stays. It filters; it puts no name on a card.
- **Updated:**
  - `stock-list-ui-spec.md`: status line, §5 names, §10, §11.
  - `prototypes/stock.html` card copy and `stock-states.png`, re-shot. Verified: 8 states render, no console errors.
  - `my-history-ui-spec.md` §8.
- **Server groundwork:** the owner said "go" on `docs/server-groundwork-plan.md`. That work is on its own branch.

---

## 2026-10-31: Stock list designed (Phases 0 to 4)

**Owner asked for:** "Stock list".

**What was made:**
- `docs/ui-rebuild/stock-list-ui-spec.md`
- `prototypes/stock.html` (8 states) and `stock-states.png`
- `council-review-stock.md`

**Review gate:**
- Five council seats ran. Craftsman timed queries against sqlite-jdbc 3.53.4.0: about 3 ms per keystroke at 5,000 units. FTS5 is present in the server's SQLite but missing from the phone's.
- Re-measured: 503 of 503 text pairs pass AA, 168 of 168 targets are at least 48, nothing is unnamed and there are no console errors.

**What matters most:**
- **The phone's stored copy is wrong today.** It holds the 500 newest units, is never pruned, and can carry names or a "mine" flag from whoever last synced. It becomes every unsold unit plus the newest sold ones, with no person fields. "Mine" moves to its own table, cleared by the wipe.
- **One count source** now feeds both Home and Stock.
- **One search matcher** in `core`. "ID 3HZW8RTB" failed outright before.
- **Incoming opens oldest first,** as the scan queue.

**Open for the owner:**
- D-S1 to D-S3
- the D-H4 question on Home's record cards

**Local build note:** Maven Central rate-limited this container (HTTP 429) while resolving Gradle plugins. CI runs the same tests.

---

## 2026-10-31: My history LOCKED; D-RS1 to D-RS3 and D-H1 to D-H4 yes

**Owner:** "all yes. lock it, Stock list, and then server groundwork"

**LOCKED:** **My history**, in `my-history-ui-spec.md` and `prototypes/my-history.html`. The server and app needs in §7 are not part of the lock. The lock card gains a MY HIST entry.

**Decided:**
- **Reports:**
  - D-RS1: Export offers each line or the table.
  - D-RS2: "Export report data" is its own permission.
  - D-RS3: online only, with no saved copies.
- **My history:**
  - D-H1: the footnote says who else can see the list.
  - D-H2: no sign-ins in the list.
  - D-H3: Work by person opens "Dale's work". The locked Reports §10 line is amended to match, with a note.
  - D-H4: names are dropped from bulk lists and the phone's copy for people without See Reports.

**Waiting on the owner:** D-H4 reaches the locked Home. Its record cards say "checked in by Dale". Under D-H4, Employees would see "by you" or no name. That changes the copy of a locked screen, so it needs an explicit OK. Home stays as locked until then.

**Next:** design the Stock list. Then the server groundwork plan.

---

## 2026-10-31: Reports LOCKED; My history designed and reviewed

**LOCKED by the owner:** the **Reports screens**, in his words: "Yes that looks great! Lock it in."
- The lock covers the layout, states and copy in `reports-ui-spec.md` and `prototypes/reports.html`.
- The server prerequisites (§14), the first-release slice (§17) and D-RS1 to D-RS3 are requirements and decisions, not part of the lock.
- The lock card in `landing-nav-ui-prompt.md` §0 gains a REPORTS entry.

**New owner requirement:** "Only the manager/admin role can run reports anyway. Regular shop members should just be able to see their own history."
- That became **More → My history**, open to every role. It shows only the person's own work.
- Managers reach the same screen for one person from Work by person. That is D-H3, which amends the locked Reports §10 line; until the owner answers, the locked text stands.

**What was made:**
- Spec: `docs/ui-rebuild/my-history-ui-spec.md`.
- Mockup: `prototypes/my-history.html`, 6 states, with the contact sheet `my-history-states.png`.

**Review gate:**
- Three council seats: Skeptic, Advocate and Artisan. The dispositions are in `council-review-my-history.md`.
- Re-measured: 257 of 257 text pairs pass AA (the lowest is 5.70:1), 68 of 68 targets are at least 48, no unnamed controls, no console errors.
- Re-shooting found a real layout bug: a `min-height` child squeezed by the scroll column. It is fixed.

**What the review found that matters most:**
- **Credit for work.** The server credits whoever *sends* a queued change, not whoever made it. A legacy upload would put its units under the uploader. Both are now prerequisites (Scan spec §5, plus a separate import action).
- **Counting.** One tag confirm writes three audit rows. History and Work by person now share one classifier.
- **Privacy.** Raw before/after JSON holds other people's IDs, so the server returns typed changes instead.

**Changed elsewhere:**
- `roles-permissions-spec.md`:
  - added "See my own history" (all roles)
  - added guardrail 7: nobody is watched without seeing their own record
- `reports-ui-spec.md` §14: `TagPrinted` added to the `occurredAt` list. That section is not part of the lock.

**Open for the owner:**
- D-H1 to D-H4 (my-history spec §8)
- D-RS1 to D-RS3 (Reports spec §15)

---

## 2026-10-30: Reports screens designed (Phases 0 to 4)

**Owner asked:** "go on reports". Designed from `reporting-spec.md` §5 and `roles-permissions-spec.md`. Nothing is locked.

- **Phase 0:** opened 11 Mobbin references; they are listed in the spec's §1. Key references:
  - Jobber: grouped figures, each with its period
  - Starling: date presets that show their real dates and the week start
  - YNAB: thin proportion bars
  - Buddy: the row count before export
- **Spec:** `docs/ui-rebuild/reports-ui-spec.md`. It covers:
  - the list (business view) and Shop system one level down
  - one report template, date range sheet, charts built to the dataviz method, drill-down and CSV export
  - states and the shared-phone wipe
  - definitions, permissions and settings, reporting, and server prerequisites
  - D-RS1 to D-RS3, the test contract and the first-release slice
- **Mockup:** `prototypes/reports.html`, 14 states, with contact sheet `reports-states.png`.
- **Phase 4:** five council seats (Skeptic, Advocate, Artisan, Pathfinder, Craftsman), the measured audit, anti-slop and the palette validator. Dispositions are in `council-review-reports.md`.
  - Re-measured: 650 of 650 text pairs pass AA (lowest 5.70:1), 227 of 227 targets are at least 48, none unnamed, no console errors.

**What the review found that matters most:**
- **The server can't produce honest by-day numbers yet.** It has no `occurredAt`, a global clock, variable-width timestamps, and no time zones in SQLite, and the sample week includes the end of DST. These are now prerequisites in spec §14, with an order in §17.
- **Drill-down counts must match their report by construction.** That needs a server-built `UnitFilter` and a paged `/units/query`; today `/units` caps at 500 with no total.
- **Shared phones:**
  - Offline copies are dropped from the first release (D-RS3).
  - Export files and the More stack are wiped whenever the signed-in person changes, by any path. The sign-in response needs `employeeId`.
  - Person filters need "See Reports".
- **Android export would crash today:** `file_paths.xml` has no cache path. On iPad the share sheet needs an anchor. iOS has no native range picker, so it uses the Material 3 `DateRangePicker` from shared code.

**Changed elsewhere:**
- `roles-permissions-spec.md`: "Export report data" split out as its own permission; role changes now show under Shop system.
- `reporting-spec.md` §5: marked as superseded in detail by the Reports spec.

**Merges seen this session:** the owner merged #11 into main, then opened #13 from `ui-reports` at 4c8f1c3 and merged it into main. #12 merged into `ui-scan-pin` (its base), and its content is identical and already in main through #13. The Reports work is on `ui-reports` after that point.

---

## 2026-10-30: Scan screen LOCKED; shop owner holds Admin

**LOCKED by the owner:** the **Scan screen**, `scan-pin-ui-spec.md` section 2 and `prototypes/scan.html`. It is locked as it stands on `ui-checkin`, including the three result-card rows that check-in added: "Found, still Incoming" with its facts row, "Tag out of date", and "That's a different tag". The lock card in `landing-nav-ui-prompt.md` §0 gains a SCAN entry. The reader and permission rules (2e, 2f) are build requirements, not part of the lock.

**D-P1, answered:** *"Shop owner will get admin, they need complete control. As well as my Nephew, and me."*
- The Admins at launch are the shop owner, Yoshi and Yoshi's nephew.
- Locked unit-types decision 4 holds as written.

**Owner's review:** "Everything looks good." The roles model, guardrails, default permissions and D-R2 are **decided, not locked**.

---

## 2026-10-30: roles and permissions; reporting D-R3 to D-R5

**Owner direction**, in his words: *"Everything in the whole app should be configurable by admin/owners really....but at launch there needs to be 3 roles. Management, Employees, Admin/Tech Support (me)."* He said **yes to D-R3, D-R4 and D-R5**: events kept 13 months, CSV export, and More → Reports. All are decided, **not locked**.

- **New draft:** `docs/ui-rebuild/roles-permissions-spec.md`.
  - The server and app check **permissions**, not role names.
  - Roles are data, and three are seeded at launch.
  - Guardrails: Admin is fixed, there is always an Admin, only Admin edits roles, and every change is audited.
  - It includes a default permission table and the server changes needed.
- **The current code has two roles,** fixed by a database check: `role IN ('employee','admin')` in `Database.kt`. Two admin gates use `isAdmin`: setup codes in `App.kt`, and retire / change-from-Sold in `Units.kt`.
- **D-R1 and D-R2 now map onto permissions** (spec §4).
- **Open: D-P1, which role the shop owner holds.** The recommendation is Admin, alongside tech support. If the owner sits in Management, **locked unit-types decision 4** ("only the owner changes the list") can't hold as written. The conflict is surfaced in spec §5, not overridden.
- **Phase 4 gate:** every spec now also needs a "Permissions and settings" section. I fixed two council/UITest rows that had been stranded outside the gate table.

---

## 2026-10-30: check-in decisions; reporting becomes a rule for every flow

**Check-in:** the owner said **yes to D-C1 to D-C9** in `docs/ui-rebuild/checkin-ui-spec.md` §7. These are decided, **not locked**.

**New owner requirement**, in his words: *"Design every flow with analytics/reporting in mind. The owner/managers should have a 'reports' type area that gives them breakdowns of everything that we keep track of in the app."*

Recorded in `docs/ui-rebuild/reporting-spec.md`:
- **Rules for every flow:**
  - Every spec has a Reporting section.
  - Every change carries who made it and when it happened.
  - Writes go to the audit log; other events go to `app_events`.
  - Refusals are recorded.
  - Every list filters the same way reports break down.
  - There is one shop clock.
  - Events stay on the shop system, with no third-party analytics.
- **What's already recorded (checked):** `audit_log` covers unit create, update and status changes, tag print and confirm, sign-in, failed PINs, and phone enrolment, each with who, phone and before/after.
- **Gaps:**
  - The server stores only the time it received a change, not when it happened.
  - Scans, lookups, print failures and abandoned check-ins aren't recorded.
  - Refusals aren't recorded.
- **The Reports area:** More → Reports, for the owner and managers.
  - Not designed yet.
  - An outline exists with the first set of reports: inventory, intake, tags, sales, scanning, people and phones, data quality.
  - Five owner decisions (D-R1 to D-R5).

**Hooked into the other docs:**
- Reporting sections added to `scan-pin-ui-spec.md` §9 and `checkin-ui-spec.md` §10.
- More → Reports added to the router in `landing-nav-ui-prompt.md` §4d.
- `design-skill-pipeline.md` now fails a spec at the Phase 4 gate if it has no Reporting section.

No app or server code changed.

---

## 2026-10-30: Check in and print tag, Phases 0–4

**Branch:** `ui-checkin`, stacked on `ui-scan-pin`. **Nothing here is locked.**

**Owner input:** the printer can't be confirmed until much later. The Brother PT-P910BT is the recommendation to offer the shop. The design works with any printer that meets the `LabelPrinter` contract, and falls back to sending the tag to a printer app.

**Phases:**
- **Phase 0:** Mobbin references (Turo, My BMW, Skyscanner, Grailed, Vestiaire, Whatnot, iOS print options), plus a map of today's check-in, VIN, save and tag code.
- **Phases 1–3:**
  - `docs/ui-rebuild/checkin-ui-spec.md`: the flow is VIN → Type → Make & model → Year & colour → Price → Review, then Print.
  - `prototypes/checkin.html`: 18 states, with a real tag QR code.
- **Phase 4:** Skeptic, Advocate, Pathfinder and Artisan seats, measured checks and anti-slop. Dispositions are in `docs/ui-rebuild/council-review-checkin.md`: about 50 findings fixed, 2 rejected with reasons, 3 deferred. Nine decisions are for the owner (D-C1 to D-C9).

**Corrections found by the review:**
- **The VIN lookup sample was wrong.** NHTSA vPIC returned Polaris, no model and 2024 for the made-up VIN; the mockup claimed "2026 RZR XP 1000". vPIC also reports ATVs and side-by-sides as MOTORCYCLE. The mockup now shows an honest partial lookup, and the type is never guessed.
- **The printer needs groundwork if chosen:**
  - **Tag size:** the PT-P910BT prints at 360 dpi with a 32 mm height on 36 mm tape; the app's preset says 180 dpi.
  - **Android minimum:** Brother SDK v4 needs Android 8; the app's minimum is Android 7.
  - **iOS:** it needs a Brother-issued MFi PPID.
- **Serials by length were unsafe.** "Serial" was decided by length, which turned mistyped VINs into serials. There is now an explicit VIN / Serial number switch.

**Also changed:** three Scan result-card changes (Scan isn't locked yet):
- the incoming card shows colour and VIN ending, with "Check it matches the box"
- a new "Tag out of date" row
- Scan opened from Print knows which tag to expect

**Verified** in Chromium at 402 × 874, all 18 check-in states:
- 353 of 353 text pairs pass AA.
- 137 of 137 tap targets are at least 48.
- No control is missing a name.
- Focus order matches the screen; sheets make the screen behind them inert.
- No console errors.

**Not verified:**
- font scale 1.3 and 2.0, 360 × 640, landscape (Roborazzi tests in the spec)
- on-device printing
- real type images

**Server and app needs:** `checkin-ui-spec.md` §5.
- Editable unit types must ship first.
- Serial field.
- Nullable price and VIN.
- Tag-staleness check on confirm.
- Incoming → In stock only via a tag confirm, shipped together with the mark-sold and legacy fixes.

No app or server code changed.

---

## 2026-10-30: Sign-in screens LOCKED

The owner said "lock in these screens… or at least pin". **Locked:** the sign-in gate as drawn in `docs/ui-rebuild/prototypes/pin.html` and specified in `scan-pin-ui-spec.md` section 3:
- **Who's using this phone?:** raised initials discs over the shop photo, under an 80% scrim.
- **PIN:** flat neutral avatar, name, then "Not Dale? Switch user". Then 4 boxes and an in-app keypad with 44/48 digits that fills to the bottom. The 4th digit signs in.
- **States:** wrong PIN, locked, and the idle lock.
- **Can't reach the shop system:** Try again, and "Log back in", which opens that person's PIN screen.

The lock card in `landing-nav-ui-prompt.md` section 0 now has a SIGN-IN entry.

**Not locked:**
- **The Scan screen** (spec section 2): waiting on the owner's review.
- **Engineering requirements:** offline unlock (D2, §3e), server lockout (D3) and queue survival (§5b). These are decided, not locked.

No app or server code changed.

---

## 2026-10-30: owner answers on Scan and sign-in (D1–D6)

The owner said **yes to D1–D6** in `docs/ui-rebuild/scan-pin-ui-spec.md` §6. These are decided, **not locked**:

1. **D1:** a read shows the result card.
2. **D2:** the same person can unlock offline, checked with a Keystore HMAC.
3. **D3:** server lockout changes (tries left, lock end time, longer repeat locks).
4. **D4:** shop photo behind the who screen, under an 80% scrim.
5. **D5:** 44/48 keypad digit.
6. **D6:** unreachable-screen buttons in the bottom band.

**D7** ("log a unit from its tag"): **not now** (owner, 2026-10-30). The owner's requirement instead: queued check-ins must survive resets. The checked state and the gaps to close are in `scan-pin-ui-spec.md` §5b.

The queue already survives restarts, crashes, reboots and app updates:
- It is a Room table.
- An entry is removed only when the server accepts it, or on an explicit discard.
- The database has no destructive migration.
- Sign out keeps the queue.

Gaps to close:
- A refused check-in can be discarded after its tag is printed.
- The phone can be connected to a different shop system while changes are waiting.

The owner also renamed "Back to Dale" to **"Log back in"**. The meta line above it now says whose session it is: "Dale is still signed in on this phone."

Applied to `landing-nav-ui-prompt.md`, unlocked sections only:
- §4d: scan route and idle lock
- §5: unreachable screen
- §6: Keypad digit row in the type scale
- §8: good scan

No app or server code changed.

---

## 2026-10-30: Scan and sign-in screens, Phases 0–4

**Branch:** `ui-scan-pin`. **Nothing here is locked.**

- **Phase 0:** opened the Mobbin references this time (Cal AI scanner and result sheet, ZARA, HBO Max PIN and wrong code, Disney+ who and PIN, Qantas offline) and mapped what a scan and a sign-in actually do in `InventoryViewModel.onBarcodeScanned`, `Tags.confirm`, `Auth.login` and `ShopSync.matchOnPhone`.
- **Phase 1:** `docs/ui-rebuild/scan-pin-ui-spec.md`.
- **Phases 2–3:** mockups `prototypes/scan.html` (11 states) and `prototypes/pin.html` (8 states) on the locked Home tokens, now shared in `prototypes/inscan-base.css`. The camera content is generated from real data: QR codes in the `LabelPayload` format, the tag text laid out like `Label.lines()`, and a Code 39 VIN with a valid check digit.
- **Phase 4:** Skeptic, Advocate, Pathfinder and Artisan seats, measured checks and anti-slop. Dispositions are in `docs/ui-rebuild/council-review-scan-pin.md`: about 50 findings fixed and 5 rejected with reasons. Seven decisions are left for the owner (D1–D7 in the spec).

**Corrections to my own first draft, found by the review:**
- "Back to Dale" opened a session with no PIN. It now opens Dale's PIN screen.
- D2 said a stored PIN check "adds no new exposure". That was wrong: a plain hash of a 4-digit PIN cracks in seconds from a copied file. Offline unlock now needs a Keystore HMAC.
- The spec said typing does everything a scan does. Moving a unit to In stock needs the label read (handoff §2).

**Verified** in Chromium at 402 × 874, every state:
- Contrast passes on all 252 text pairs, with no failures. Text over the camera is measured against a white scene, and text on the gate against a white photo under the scrim. The lowest is 5.19:1 (`text-2` over a white background).
- 111 of 111 tap targets are at least 48.
- No control is missing a name.
- Focus order runs top to bottom in every state.
- No console errors.
- Anti-slop: clean.

**Measured fix:** the gate scrim went from 75% to 80%, because `text-2` measured 4.36:1 over a white photo.

**Not verified:**
- font scale 1.3 and 2.0
- 360 × 640
- landscape (these are Roborazzi tests in the spec)
- on-device camera behaviour
- real shop photo and unit images

**Server and app needs:** spec §5. In brief:
- 4-digit PIN
- `attemptsLeft`, `lockedUntil` and `expiresAt` from the server
- `employeeId` on queued changes
- `changed:false` on a repeat tag confirm
- ids and initials from `/auth/employees`

No app or server code changed.

---

## 2026-10-30: Home design LOCKED

The owner said "lock it in". **Locked:**
- **Layout A2B1C2:** Stock at a glance first, then Incoming to confirm; two equal quick-job tiles; the ID shown as a tag plate.
- **Find:** a button in the top bar (icon plus the word "Find") that opens a search sheet.
- **Count cards:** three in the first release, kept at their current size. The owner accepts that on iPhone 17 only the top of the first Incoming card shows. "Sold this week" is TBA.

**Reference:**
- `docs/ui-rebuild/prototypes/home-a2b1c2.html`
- `docs/ui-rebuild/landing-nav-ui-prompt.md`, section 0

**Decided but not locked:**
- the idle lock (30 minutes by default, configurable, "Name only" option)
- cross-platform with Android first

**Recommendation only:** Compose Multiplatform as the route to iOS.

---

## 2026-10-30: owner answers on Home, devices and sign-in

These are owner decisions, not locked.

- **Section order stays Stock first.** Search moves to a "Find" button in the top bar that opens a search sheet. Home no longer has a Find field.
- **Devices:** no Pixel Fold. The shop uses current iPhones and iPads, so the app must be cross-platform. Android first.
  - Design frames are iPhone 17 / 17 Pro 402 × 874 pt, Pro Max 440 × 956, and iPad 820 × 1180 (sizes checked against a published list).
  - The recommended route to iOS is Compose Multiplatform (iOS support stable since 1.8.0). This is not decided.
  - The Brother Mobile SDK lists the PT-P910BT for iPhone/iPad.
- **Idle lock:** the phone goes back to the PIN screen after 30 minutes idle by default. Admins can change the time or choose "Name only" sign-in. The shop system must enforce both settings.
  - Conflict with a locked handoff rule (§2): the assistant may start a sale without a tap only for PIN-signed-in employees. Under "Name only", that step needs an explicit confirm.
- **Verified** (mockup at 402 × 874):
  - Contrast passes on all 59 text pairs.
  - All 16 tap targets are at least 48 dp.
  - No control is missing a name.
  - Find opens the sheet with focus in the field, and Cancel returns focus to Find.
  - No console errors.

No app code changed.

---

## 2026-10-30: Home mockup, Phases 2–4

- **Phase 2:** the owner ran `/prototype` and picked **A2B1C2**: Stock first, two equal tiles, ID tag plate. **Approved, not locked.**
- **Phase 3:** single-design mockup at `docs/ui-rebuild/prototypes/home-a2b1c2.html`, polished with `emil-design-eng`. Role tokens (`accent-*`, `good-*`, `info-*`, `warn-*`, `danger-*`, `neutral-*`) mean an accent swap is one block of values. `accent-swap.png` shows blue, with contrast checked.
- **Phase 4:** the review gate ran. Results and dispositions are in `docs/ui-rebuild/council-review-home.md`:
  - 5 adversarial council seats, `ux-ui-audit` probes, and anti-slop on the code.
  - About 26 findings fixed in the mockup and spec, 3 rejected with reasons, 3 waiting on the owner.

**Verified after the fixes**, re-measured in Chromium at 412 dp wide:
- Contrast passes on all 57 text pairs. The Scan glyph is 5.7–9.4:1.
- 16 of 16 tap targets are at least 48 dp.
- No control is missing a name.
- Focus order matches screen order.
- No console errors.

**Waiting on the owner:**
- D1: section order. A1 (Incoming first) is recommended.
- D2: which Pixel Fold model.
- D3: idle lock and "Checking in as Dale" on shared phones.

**Not verified:**
- font scale 1.3 and 2.0 in Compose
- real unit images
- on-device rendering of the depth

No app code changed.

---

## 2026-10-30: unit-types decisions locked

The owner locked the four decisions in `docs/ui-rebuild/unit-types-spec.md`:

1. Removing a type is blocked while units of **any status** use it, including sold and retired.
2. **"Other"** is an undeletable fallback type.
3. **One level of types.** MX, street and electric go through the model and sub-model fields.
4. **Only admins** can add, rename or remove types.

Implementation has not started: no code changed.

---

## 2026-10-29: UI rebuild, design direction (Phases 0–1)

**Branch:** `ui-reset`
**Files:** `docs/ui-rebuild/`

### Locked by the owner

| Decision | Detail | Evidence |
|---|---|---|
| **Palette v4 "true charcoal"** | bg `#1E1F21`, surface `#28292C`, raised `#323337`, emerald `#10B981` for actions only. Ocean blue is used for status only. | `docs/ui-rebuild/palette-v4-true-charcoal.png` |
| **Bottom nav** | Five slots: Home · Stock · [Scan] · Tickets (TBA) · More. Scan is a raised center action. Tickets opens an honest "not built yet" screen until work tickets ship. | — |
| **Depth option B** | Only things you can press get depth (Scan, tiles, count cards, the selected nav pill, the Find field as an inset well). Information surfaces stay flat. | `docs/ui-rebuild/depth-options.png` |
| **PINs are exactly 4 digits** | **Needs a server change:** `server/.../Auth.kt` line 32 currently allows 4–8 digits. Existing employees with longer PINs must be reset. | — |

### Owner requirements (stated, design in progress)

- **Unit types are owner-editable** (add, rename, remove).
- **Removing a type fails loudly** while any unit uses it. The spec is `docs/ui-rebuild/unit-types-spec.md`. Its four defaults were locked on 2026-10-30; see the entry above.
- **Unit types confirmed by the owner:** off-road and electric motorcycles, ATVs, go-karts.
- **Not yet confirmed:** street motorcycles, side-by-sides, snowmobiles, jet skis, dune buggies.

### Recommended, not locked

- **Offline stays non-blocking (amber banner).** A full-screen "Can't reach the shop system" state is used only where the server is required: connecting the phone, signing in, and later finishing a sale. This follows the locked offline-first rule in `docs/ENGINEERING-HANDOFF-2026-10-27.md` §2.
- **Nav labels stay as words** and stop growing at 18 sp. No icon-only nav.
- **Status is shown as icon plus word**, with no pill around it. Pills are used only for tappable chips.
- **Typefaces:** Barlow Semi Condensed (headings), Atkinson Hyperlegible Next (body), Atkinson Hyperlegible Mono (IDs, VINs, ticket numbers only).

### Verification done

- **Contrast:** every palette pairing was computed with the WCAG 2.x relative-luminance formula in a script, not estimated. Main text is 11.4–14.9:1, secondary text 7.6–9.9:1, status ink on cards 6.4–10.7:1, and the Scan glyph 5.7–9.4:1.
- **References:** the 19 Mobbin references in `design-brief.md` were cross-checked against the search tool's output: IDs and app names match.
- **Anti-slop pre-check:** `vectorlab-ux-skills:anti-slop` was run against the written spec (`design-brief.md` §3b). It fixed two problems: the Scan gradient spanned too much lightness, and status pills had depth even though they can't be tapped.

### Not done or not verified

- **No app or server code was changed in this entry.** Nothing was built, installed or tested on the Pixel.
- **No mockups exist yet.** Phase 2 (`prototype` variants) is next.
- **The Phase 4 review gate has not run:** council, anti-slop on the mockups, `ux-ui-audit`, and the Adversarial UITest/UXTest skills.
- **Not run:** SkillDB router (unavailable in that session) and `/slopmonster` (owner says it is a Claude Code skill on the Desktop PC).
- **Size estimates:** nav-label and count-tile widths at large font scales are arithmetic estimates and need a check on the Pixel Fold.
