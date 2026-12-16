# Drishti VNC

A VNC client for Android (Kotlin, Jetpack Compose, LibVNCClient). Licence: GPLv3.

**Status:** phase 1, native build only. The Gradle project and app do not exist yet.

## Pinned versions

| Component | Version |
|---|---|
| LibVNCClient | 0.9.15 plus Ubuntu security and CMake 4 patches (`native/patches`) |
| OpenSSL | 3.5.5 |
| libjpeg-turbo | 3.1.3 |
| zlib | from the NDK |
| NDK | r29 (29.0.14206865) |

Hashes and URLs are in `native/versions.cmake`. The OpenSSL hash is the one
published in `openssl-3.5.5.tar.gz.sha256` on openssl.org; the libjpeg-turbo
hash is the official 3.1.3 release tarball digest. These are the versions the
20-cycle TigerVNC/x11vnc host test was run with.

## Build (Linux, macOS or WSL2; not plain Windows)

Install cmake 3.22+, ninja, perl, make, patch, nasm and the NDK, then:

    export ANDROID_HOME=/path/to/sdk
    scripts/build-native.sh            # all three ABIs, then the 16 KB check

Output: `build/jniLibs/<abi>/libvncclient.so`. Set `ABIS=arm64-v8a` for one ABI.

## Host smoke test (Linux x86_64)

    cmake -S native -B build/host -G Ninja && cmake --build build/host
    scripts/smoke-test.sh build/host/vnc_smoke

Packages: `tigervnc-standalone-server tigervnc-tools x11vnc xvfb x11-utils imagemagick feh zlib1g-dev`.
