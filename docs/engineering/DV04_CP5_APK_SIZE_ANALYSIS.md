# DV-04 CP-5 — APK Size Increase Analysis (CP-3 → CP-4)

Date: 2026-12-21 · Baseline commit: `7a383e46e6fa63cebb7db7cc82964df0c2310959`

## Summary

The reported +10,337,542-byte debug APK increase between CP-3 and CP-4 is
**not** functional growth. Measured ZIP content grew by only **51,794 bytes**
(compressed): 33,756 bytes of native code in the three `libvncclient.so`
builds and 18,038 bytes of DEX. The remaining **~10.46 MB is stale ZIP
alignment padding** left inside the APK by incremental native-lib
repackaging. A clean `:app:clean` + assemble restores the APK to ~49.1 MB.

Note on the premise: 49,255,376 bytes was recorded in the **DV-02** evidence
(`evidence/DV02-apk-verification.md`). CP-3 recorded 49,262,178 bytes
(`git show 6e5b455:docs/engineering/evidence/DV03-apk-verification.md`).
The large jump therefore happened when CP-4 rebuilt the native libraries.

## Method

- Current artefact: `app/build/outputs/apk/debug/app-debug.apk` at HEAD
  (`7a383e4`, CP-4 build produced during the CP-4 checkpoint).
- Historical artefact: CP-3 commit `6e5b455` rebuilt in an **isolated
  temporary git worktree** (`/tmp/dv03-snap`, removed afterwards) with the
  same SDK/NDK/Gradle settings (`CMAKE_BUILD_PARALLEL_LEVEL=2`,
  `--max-workers=2`), without touching the active working tree.
- Both APKs analysed entry-by-entry with `zipfile` (identical 547 entries,
  same file set), measuring compressed sizes and inter-entry gaps.

## Size comparison (verified)

| Measure | CP-3 (rebuilt at `6e5b455`) | CP-4 (`7a383e4`) | Delta |
|---|---:|---:|---:|
| APK file size | 49,073,085 B | 59,592,918 B | +10,519,833 B |
| ZIP entry content (compressed) | 48,865,567 B | 48,917,361 B | **+51,794 B** |
| ZIP alignment padding / holes | 106,472 B | 10,563,382 B | **+10,456,910 B** |
| Entries | 547 | 547 | 0 |

Recorded historical CP-3 size: 49,262,178 B (rebuilt CP-3 differs by
189,093 B, within build non-determinism of the toolchain; the conclusion is
unchanged).

## Content attribution (CP-4 − CP-3, compressed bytes)

| Group | Delta | Explanation |
|---|---:|---|
| `lib/arm64-v8a/libvncclient.so` | +12,624 | Native consent hook (`2002_unencrypted_transport_consent.patch`, `vnc_jni.c`) — legitimate |
| `lib/x86_64/libvncclient.so` | +11,784 | Same, x86_64 ABI — legitimate |
| `lib/armeabi-v7a/libvncclient.so` | +9,348 | Same, armeabi-v7a ABI — legitimate |
| DEX (`classes*.dex`) | +18,038 | `ClipboardSessionPolicy`, clipboard policy/DB migration, consent plumbing, security tests stripped from production dex — legitimate |
| Resources, assets, META-INF | 0 | No resource or asset change |
| **Total content** | **+51,794** | Legitimate CP-4 security functionality |

No dependency, ABI filter, packaging or compression configuration changed
between `6e5b455` and `7a383e4` (`git diff --stat 6e5b455..7a383e4` touches
no Gradle/CMake file). No duplicate libraries, no test resources, no
unexpected assets were added.

## Padding attribution (the ~10.46 MB)

Two holes dominate the CP-4 APK:

| Gap after entry | Bytes |
|---|---:|
| `lib/armeabi-v7a/libdatastore_shared_counter.so` | 7,915,176 |
| `lib/armeabi-v7a/libvncclient.so` | 2,320,185 |
| all other gaps | 328,021 |

CP-3's largest gap is 16,004 B. The holes are AGP incremental ZIP packaging
artefacts: during the CP-4 native rebuild the stored `.so` entries were
replaced at a different size and AGP's incremental packager (zipalign/JNI
alignment) preserved padding from the previous, larger layout. The entry
contents themselves are normal. `stripDebugDebugSymbols` reports
`libvncclient.so` cannot be stripped (packaged unstripped) in **both**
builds, so stripping is not the cause of the delta.

## Remediation / verdict

- No security functionality removed.
- `bash scripts/verify-host.sh` does not clean `app/build`; this is why the
  padded APK persisted across CP-4 verification runs. A clean assemble
  (`./gradlew :app:clean` then verify-host) produces the compact APK;
  see `evidence/DV04-CP5-apk-verification.md` for the final artefact.
- Recommended future housekeeping: run `:app:clean` before producing release
  artefacts or use a CI clean checkout. Not a production-packaging defect.
