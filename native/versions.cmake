# Every third-party input is pinned here. A hash mismatch stops the build.
set(DVNC_LIBVNC_VERSION 0.9.15)
# Debian/Ubuntu "+dfsg" upstream tarball; security fixes are in patches/libvncserver.
set(DVNC_LIBVNC_URL "https://archive.ubuntu.com/ubuntu/pool/main/libv/libvncserver/libvncserver_0.9.15+dfsg.orig.tar.xz" CACHE STRING "")
set(DVNC_LIBVNC_SHA256 522faacc783ca0924d34e2a355c3b1cc2d17115e04ffb78e7935db541af184d0 CACHE STRING "")

# These are the versions the Linux host smoke test and the native superbuild
# were last exercised with.  Do not bump one side without re-running the other.
#
# OpenSSL hash comes from https://www.openssl.org/source/openssl-3.5.5.tar.gz.sha256
# (opened 2026-12-16), not from a GitHub issue.
set(DVNC_OPENSSL_VERSION 3.5.5)
set(DVNC_OPENSSL_URL "https://www.openssl.org/source/openssl-3.5.5.tar.gz" CACHE STRING "")
set(DVNC_OPENSSL_SHA256 b28c91532a8b65a1f983b4c28b7488174e4a01008e29ce8e69bd789f28bc2a89 CACHE STRING "")

# libjpeg-turbo publishes the tarball digest in the release metadata and on
# https://libjpeg-turbo.org/Downloads/DigitalSignatures.
set(DVNC_JPEG_VERSION 3.1.3)
set(DVNC_JPEG_URL "https://github.com/libjpeg-turbo/libjpeg-turbo/releases/download/3.1.3/libjpeg-turbo-3.1.3.tar.gz" CACHE STRING "")
set(DVNC_JPEG_SHA256 075920b826834ac4ddf97661cc73491047855859affd671d52079c6867c1c6c0 CACHE STRING "")
