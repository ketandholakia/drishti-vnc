# DV-07 CP-17 A/B — Runtime Acceptance Review

Date: 2026-12-22 (UTC)
Branch: `main`
HEAD: `cf9db58` (clean base before this review; changes below are uncommitted)
Dashboard implementation: `680eedd`
Device: `emulator-5554` — Windows AVD via
`ADB_BIN=/mnt/c/Users/ketan/AppData/Local/Android/Sdk/platform-tools/adb.exe`,
`ANDROID_SERIAL=emulator-5554`, API 37, x86_64, 1080×2400, 420 dpi

## 1. Evidence provenance

`git show -s` timestamps: `680eedd` and `cf9db58` were both committed at
2026-12-22 06:50:27 UTC. The previous DV-10 run directory
`build/device-verification/dv10-final3/` has timestamps 06:06–06:17 UTC and its
recorded screenshots are dated 06:13–06:17 UTC.

- The old 33 instrumentation results ran `ConnectionDashboardInstrumentedTest`
  (the 8 CP-17 A/B tests) and used app APK SHA-256 `e30abdb…`, i.e. the CP-17
  A/B code was already present in the working tree when DV-10 ran; the commits
  were created later.
- Because the results and screenshots predate the commits and were not
  produced against the committed baseline, none were reused. Everything below
  was rebuilt, reinstalled, re-executed and re-captured fresh from the current
  source.

## 2. Build and deployment

- Build: `scripts/qualify-emulator.sh` (Gradle via `scripts/run-gradle.sh`) on
  the final source including the two runtime visual fixes.
- Package: `com.vittix.drishtivnc`, versionName `0.1.0`, versionCode `1`.
- Debug APK: `app/build/outputs/apk/debug/app-debug.apk`,
  size 59,721,974 bytes, SHA-256
  `4172cd69535eeb5554ba0a0d6e0adda5b01150eb65d55d2d9a3d0ff42674002a`,
  signature verified, 16 KB ELF alignment OK.
- Instrumentation APK: `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk`,
  size 1,453,322 bytes, SHA-256
  `0d604993cd7560f2cdedd058b62ff3fdb718c056e742ad963d253f0de4a96f33`,
  signature verified.
- Installation: `adb install -r` for both APKs via the guarded WSL/Windows ADB
  wrapper — both returned `Success`; application data preserved.
- Launch: cold start `com.vittix.drishtivnc/.MainActivity` `Status: ok`,
  `LaunchState: COLD`, total 3,398 ms; startup logcat contains 0 fatal /
  crash lines.

## 3. Instrumentation qualification (fresh, final APK)

Run directory: `build/device-verification/cp17-ab-final-20261222T071013Z/`
(results in `instrumentation/results.tsv` and `instrumentation/summary.json`).

| Class | Discovered | Passed | Failed | Skipped | Process exit | Duration (s) |
|---|---:|---:|---:|---:|---:|---:|
| `ConnectionDashboardInstrumentedTest` | 8 | 8 | 0 | 0 | 0 | 33.41 |
| `GestureInstrumentedTest` | 1 | 1 | 0 | 0 | 0 | 9.32 |
| `InputInstrumentedTest` | 7 | 7 | 0 | 0 | 0 | 23.79 |
| `ScreenPrivacyInstrumentedTest` | 6 | 6 | 0 | 0 | 0 | 23.49 |
| `SessionAccessibilityInstrumentedTest` | 4 | 4 | 0 | 0 | 0 | 15.10 |
| `RoomMigrationInstrumentedTest` | 3 | 3 | 0 | 0 | 0 | 2.19 |
| `DrishtiDatabaseMigrationTest` | 3 | 3 | 0 | 0 | 0 | 2.54 |
| `LocalNetworkPermissionUiTest` | 1 | 1 | 0 | 0 | 0 | 9.41 |
| **Total** | **33** | **33** | **0** | **0** | — | — |

Retries: 0. Crashed or incomplete classes: 0. Blocked classes: 0 of the
eligible self-contained suite. The 8 classes / 15 tests requiring external VNC
fixture servers remain blocked by design per
`docs/engineering/device-qualification/DV10_EXTERNAL_VNC_QUALIFICATION_PLAN.md`
and are not part of the self-contained count.

## 4. Screenshot inventory

Directory: `docs/engineering/evidence/cp17-ab-screenshots/` (16 PNGs) with
`manifest.json` (SHA-256, dimensions, dp viewport, dpi, orientation, theme,
font scale) and `contact-sheet.html`.

| File | Viewport | Theme | Orientation | Font scale |
|---|---|---:|---|---:|
| 01-empty-dashboard-light-portrait.png | 411.4×914.3 dp (1080×2400 @ 420 dpi) | light | portrait | 1.0 |
| 02-empty-dashboard-dark-portrait.png | 411.4×914.3 dp | dark | portrait | 1.0 |
| 03-single-profile-light.png | 411.4×914.3 dp | light | portrait | 1.0 |
| 04-multiple-profiles-light.png | 411.4×914.3 dp | light | portrait | 1.0 |
| 05-multiple-profiles-dark.png | 411.4×914.3 dp | dark | portrait | 1.0 |
| 06-long-profile-names.png | 411.4×914.3 dp | light | portrait | 1.0 |
| 07-ipv6-profile.png | 411.4×914.3 dp | dark | portrait | 1.0 |
| 08-search-results.png | 411.4×914.3 dp | light | portrait | 1.0 |
| 09-search-empty.png | 411.4×914.3 dp | light | portrait | 1.0 |
| 10-profile-action-menu.png | 411.4×914.3 dp | light | portrait | 1.0 |
| 11-dashboard-landscape.png | 914.3×411.4 dp (2400×1080) | light | landscape | 1.0 |
| 12-font-scale-130.png | 411.4×914.3 dp | light | portrait | 1.3 |
| 13-font-scale-150.png | 411.4×914.3 dp | light | portrait | 1.5 |
| 14-font-scale-200.png | 411.4×914.3 dp | light | portrait | 2.0 |
| 15-compact-width-320.png | 320.0×711.2 dp (840×1867) | light | portrait | 1.0 |
| 16-expanded-width-840.png | 840.0×640.0 dp (2205×1680) | light | landscape | 1.0 |

Synthetic profiles used (all prefixed `CP17-AB`): “Lab Mac mini”
(192.168.40.12), “Office workstation” (10.20.30.41:5901), “IPv6 test rig”
(2001:db8:4a2f::17), “Quarterly compliance archive workstation, Lisbon
datacenter” (archive-lisbon-01.internal.example.com), “Build runner over SSH”
(10.20.30.55, SSH tunnel + unencrypted allowed). All five were created through
the app UI and later deleted through the app UI (overflow → Delete connection).

## 5. Visual defects found and corrected

1. **Search field vertical alignment (visual inconsistency, fixed).**
   Typed search text rendered at the top edge of the 48 dp field because
   `BasicTextField` carried `heightIn(min = 48.dp)` directly. Fixed in
   `app/src/main/java/com/vittix/drishtivnc/ui/DrishtiComponents.kt`
   (`DrishtiSearchField`): the 48 dp minimum height now lives in a
   `decorationBox` with `Alignment.CenterStart`. Verified in 08 and 09.
2. **Stacked card chevron row (visual inconsistency, fixed).**
   At ≤ 300 dp card width the connect chevron occupied its own trailing row.
   Fixed in `app/src/main/java/com/vittix/drishtivnc/ui/ConnectionListScreen.kt`
   (`ConnectionCard`, STACKED branch): metadata and chevron share a row with
   the chevron vertically centred. Verified in 15.

Regression tests added to the existing
`app/src/test/java/com/vittix/drishtivnc/ui/DashboardUiContractTest.kt`:
`cp17ABR1_searchFieldCentersTypedTextInside48DpTarget`,
`cp17ABR1_stackedCardKeepsConnectTargetBesideMetadata`.

No critical, functional or accessibility defects were found. Remaining
deferred cosmetic differences are listed in
`docs/engineering/DV07_CP17_AB_VISUAL_REVIEW.md` (IPv6/long-host wrap position,
200% font pill word-break, section label styling, prototype-only favourites /
grid switch / two-pane detail).

## 6. Data preservation confirmation

- DV-RISK-026 respected: no `pm clear`, no `adb uninstall`, no wipe-data, no
  database deletion, no credential deletion. Only `adb install -r` via the
  guarded wrapper, which preserved existing application data.
- Only the five uniquely identified synthetic `CP17-AB` profiles created for
  this qualification were removed, using the app’s own Delete connection
  action. Post-cleanup dashboard shows the empty state.
- Emulator settings restored: `wm size reset`, `wm density` 420 (unchanged),
  `font_scale` 1.0, `accelerometer_rotation` 1, `user_rotation` 0, night mode
  off. Emulator was not stopped or restarted. `FLAG_SECURE` was not disabled
  and no protected screen was bypassed.

## 7. Host verification (final source)

`bash scripts/verify-host.sh --fresh` run on the final tree: exit 0,
`VERIFY-HOST: PASS`.

- JVM tests: 378 total, 0 failures, 0 errors, 0 skipped — vnc-core 98,
  session 148, data 22, app 110 (up from 108 baseline by the two new contract
  tests).
- Native host tests: `vnc_unit_tests: PASS`, `vnc_framebuffer_tests: PASS`.
- Android lint: 0 errors, 9 warnings, 2 hints.
- Both APKs built, signatures verified, 16 KB ELF alignment OK (hashes in §2).

## 8. Visual review package

`reports/Drishti-CP17-AB-Visual-Review.zip` contains the 16 fresh screenshots,
`contact-sheet.html`, `manifest.json` (SHA-256 hashes), the visual review, this
runtime review, and the instrumentation summary (`instrumentation-summary.json`,
`instrumentation-results.tsv`).

## 9. Recommended acceptance decision

**ACCEPT CP-17 A/B runtime and visual qualification with minor deferred
cosmetic notes.** Scope remained inside CP-17 A/B: no CP-17C, no external VNC
servers, no HTML baseline changes, no commits or pushes.
