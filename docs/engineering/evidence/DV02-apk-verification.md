# DV-02 CP-2 — APK Verification

Built by `bash scripts/run-gradle.sh --no-daemon :app:assembleDebug :app:assembleDebugAndroidTest`, exit 0.

| Artefact | Size (bytes) | SHA-256 | Signature |
|---|---|---|---|
| `app/build/outputs/apk/debug/app-debug.apk` | 49,255,376 | `9ee6e5262e1305e574d263ff86e1733cc00302fb22db37a7a549b38276583761` | v2 verified (1 signer) |
| `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk` | 1,336,947 | `a5afd59ec6da92c400c39ecd5aabbc234b578a5e1e5968826a3d00241067a4a4` | v2 verified (1 signer) |

- Instrumentation APK compiles (assembled; hash unchanged from DV-01-R3 because no androidTest source changed).
- Debug APK size differs from DV-01-R3 (49,050,317 → 49,255,376 bytes) because CP-2 added Kotlin code/tests-independent app wiring.
- `zipalign -c -P 16 -v 4` on the debug APK: exit 0 (16 KB page aligned).
- `scripts/check-16kb.sh app/build/outputs/apk/debug/app-debug.apk`: exit 0 — checked 11 `.so` files, all `OK 0x4000`:
  - `libvncclient.so` present for `arm64-v8a`, `armeabi-v7a`, `x86_64`
  - `libdatastore_shared_counter.so`, `libandroidx.graphics.path.so` for four ABIs.
- No device attached (`adb devices -l` empty): installation/on-device verification **BLOCKED**.
