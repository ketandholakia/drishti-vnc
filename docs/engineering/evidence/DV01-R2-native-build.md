# DV-01-R2 Native Build Evidence

**Date:** 2026-12-20
**Command:** `CMAKE_BUILD_PARALLEL_LEVEL=2 bash scripts/build-native.sh`
**Exit code:** 0
**Log:** `/tmp/dv01-r2-native.log` (summarised below)

## 1. Configuration

- NDK: `29.0.14206865` (`$ANDROID_HOME/ndk/29.0.14206865`)
- Toolchain file: `build/cmake/android.toolchain.cmake` (LLVM `linux-x86_64`)
- Generator: Ninja 1.11.1 (system) with Android CMake 3.22.1 for AGP builds
- Build type: Release, platform `android-26`
- ABIs: `arm64-v8a`, `armeabi-v7a`, `x86_64`
- Pinned inputs (`native/versions.cmake`):
  - OpenSSL 3.5.5 (SHA-256 `b28c9153…bc2a89`)
  - libjpeg-turbo 3.1.3 (SHA-256 `075920b8…c1c6c0`)
  - LibVNCClient 0.9.15 Ubuntu `+dfsg` tarball (SHA-256 `522faacc…af184d0`)
    with `patches/libvncserver` 0001/0002 applied by `apply_patches.cmake`
  - zlib from the NDK sysroot
- Parallelism: `CMAKE_BUILD_PARALLEL_LEVEL=2`. `native/CMakeLists.txt` was
  corrected so the OpenSSL and libvncserver external projects use `BUILD_JOBS`
  (from that variable) instead of hard-coded `NPROC=6`.

No download or integrity check failed; no dependency was disabled or downgraded.

## 2. Per-ABI Build Results

Each ABI ran the full ExternalProject chain in `build/native/<abi>`:
`jpeg_ext` configure → build → install → complete, `openssl_ext` configure →
build → install → complete, `libvnc_ext` configure → build → install →
complete, then `Linking C shared library libvncclient.so`. Output was copied to
`build/jniLibs/<abi>/libvncclient.so`.

| ABI | ELF machine | JNI exports | NEEDED libraries | 16 KB LOAD alignment | SHA-256 of `libvncclient.so` |
|---|---|---|---|---|---|
| `arm64-v8a` | AArch64 | 8 `Java_com_vittix_*` + `JNI_OnLoad` | `libz, liblog, libm, libjnigraphics, libdl, libc` | `0x4000,0x4000,0x4000` OK | `4274a281f380b12e200d6435ce5c43dff31fa6eb4a37fe95bbd70ea59d26e7b9` |
| `armeabi-v7a` | ARM (EABI5) | 8 `Java_com_vittix_*` + `JNI_OnLoad` | `libz, liblog, libm, libjnigraphics, libdl, libc` | `0x4000,0x4000,0x4000` OK | `2bf53703637cbd8cbdfede8923594c047664d989298bc406f051610b89727e3e` |
| `x86_64` | x86-64 | 8 `Java_com_vittix_*` + `JNI_OnLoad` | `libz, liblog, libm, libjnigraphics, libdl, libc` | `0x4000,0x4000,0x4000` OK | `876eaa16db4c042b52c3c4b7eb0979e88f411bd29af2bd0a2c247a03000ea612` |

Only Android platform libraries are linked; no host Linux library appears in
`NEEDED`. No artifact was copied from a Windows build tree.

Measured with `sha256sum build/jniLibs/*/libvncclient.so`:

```text
4274a281f380b12e200d6435ce5c43dff31fa6eb4a37fe95bbd70ea59d26e7b9  build/jniLibs/arm64-v8a/libvncclient.so
2bf53703637cbd8cbdfede8923594c047664d989298bc406f051610b89727e3e  build/jniLibs/armeabi-v7a/libvncclient.so
876eaa16db4c042b52c3c4b7eb0979e88f411bd29af2bd0a2c247a03000ea612  build/jniLibs/x86_64/libvncclient.so
```

Sizes: arm64-v8a 10,427,224 bytes; armeabi-v7a 7,889,428 bytes; x86_64
10,526,952 bytes (unstripped debug info from the standalone script build; the
Gradle/AGP build strips when packaging into the APK).

## 3. Alignment Check

```text
$ bash scripts/check-16kb.sh build/jniLibs
OK 0x4000,0x4000,0x4000 /home/ketan/src/drishti-vnc/build/jniLibs/arm64-v8a/libvncclient.so
OK 0x4000,0x4000,0x4000 /home/ketan/src/drishti-vnc/build/jniLibs/armeabi-v7a/libvncclient.so
OK 0x4000,0x4000,0x4000 /home/ketan/src/drishti-vnc/build/jniLibs/x86_64/libvncclient.so
checked 3 file(s)
```

## 4. Gradle ExternalNativeBuild

`:app:assembleDebug` builds the same `native/CMakeLists.txt` through the Android
Gradle Plugin under `native/.cxx/Debug/.../<abi>` for each ABI; the resulting
`libvncclient.so` is packaged into the debug APK (verified in
`DV01-R2-apk-verification.md`).
