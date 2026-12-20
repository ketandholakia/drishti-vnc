# DV-01-R2 Debug APK Verification

**Date:** 2026-12-20
**Artifact:** `app/build/outputs/apk/debug/app-debug.apk` (built 13:09 UTC, after the last source edit at 12:59 UTC)
**Windows path:** `\\wsl.localhost\DevWSL\home\ketan\src\drishti-vnc\app\build\outputs\apk\debug\app-debug.apk`
**Size:** 49,050,317 bytes
**SHA-256:** `ac24939527e86d523b97477c1f30dcda192aa7d90caa2154a309a131f16f0507`

## 1. Package Metadata (`aapt dump badging`)

| Field | Value |
|---|---|
| Package | `com.vittix.drishtivnc` |
| Version | `versionCode=1`, `versionName=0.1.0` |
| Min SDK | 26 |
| Target SDK | 37 (compiled against `compileSdkVersion=37`, minor 1) |
| Application label | Drishti VNC |
| Declared `native-code` ABIs | `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64` |

## 2. Permissions (`aapt dump permissions`)

| Permission | Type |
|---|---|
| `android.permission.INTERNET` | uses-permission |
| `android.permission.ACCESS_LOCAL_NETWORK` | uses-permission |
| `android.permission.USE_BIOMETRIC` | uses-permission |
| `android.permission.USE_FINGERPRINT` | uses-permission |
| `com.vittix.drishtivnc.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | permission (app-defined) + uses-permission (AndroidX) |

## 3. Native Libraries Packaged (`unzip -l`)

| ABI | `libvncclient.so` | Other `.so` |
|---|---|---|
| `arm64-v8a` | present, 10,431,368 bytes | `libandroidx.graphics.path.so`, `libdatastore_shared_counter.so` |
| `armeabi-v7a` | present, 7,895,572 bytes | `libandroidx.graphics.path.so`, `libdatastore_shared_counter.so` |
| `x86_64` | present, 10,529,632 bytes | `libandroidx.graphics.path.so`, `libdatastore_shared_counter.so` |
| `x86` | **absent** | `libandroidx.graphics.path.so`, `libdatastore_shared_counter.so` |

The project configures three ABIs (`arm64-v8a`, `armeabi-v7a`, `x86_64`); `libvncclient.so` is packaged for all three. The `x86` directory contains only transitive AndroidX/datastore libraries and is not a configured target ABI.

## 4. 16 KB Page Alignment (`scripts/check-16kb.sh`)

```text
OK 0x4000,0x4000,0x4000 1/lib/x86_64/libdatastore_shared_counter.so
OK 0x4000,0x4000,0x4000 1/lib/x86_64/libvncclient.so
OK 0x4000,0x4000,0x4000 1/lib/x86_64/libandroidx.graphics.path.so
OK 0x4000,0x4000,0x4000,0x4000 1/lib/arm64-v8a/libdatastore_shared_counter.so
OK 0x4000,0x4000,0x4000,0x4000 1/lib/arm64-v8a/libvncclient.so
OK 0x4000,0x4000,0x4000,0x4000 1/lib/arm64-v8a/libandroidx.graphics.path.so
OK 0x4000,0x4000,0x4000 1/lib/x86/libdatastore_shared_counter.so
OK 0x4000,0x4000,0x4000 1/lib/x86/libandroidx.graphics.path.so
OK 0x4000,0x4000,0x4000 1/lib/armeabi-v7a/libdatastore_shared_counter.so
OK 0x4000,0x4000,0x4000 1/lib/armeabi-v7a/libvncclient.so
OK 0x4000,0x4000,0x4000 1/lib/armeabi-v7a/libandroidx.graphics.path.so
checked 11 file(s)
```

## 5. Signature (`apksigner verify --verbose --print-certs`)

| Check | Value |
|---|---|
| Verification | `Verifies` |
| Signature scheme | APK Signature Scheme v2 (`true`); v1/v3/v3.1/v4 `false` |
| Signers | 1 |
| Signer #1 DN | `C=US, O=Android, CN=Android Debug` |
| Signer #1 SHA-256 | `bc604de3f634b0f276b7aed632c025da5d0bdca93ccb5014cd3ba6714edb45fe` |

This is a debug-signed development APK. It is not a release artifact and cannot be distributed.

## 6. Observations carried forward

- The packaged `libvncclient.so` files are stripped by AGP relative to the standalone `scripts/build-native.sh` output (`DV01-R2-native-build.md`); this is expected.
- A release build (`assembleRelease`) with a real signing configuration was not run in DV-01-R2; release engineering belongs to DV-11.
