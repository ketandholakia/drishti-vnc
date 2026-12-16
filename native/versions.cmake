# Every third-party input is pinned here. A hash mismatch stops the build.
set(DVNC_LIBVNC_VERSION 0.9.15)
# Debian/Ubuntu "+dfsg" upstream tarball; security fixes are in patches/libvncserver.
set(DVNC_LIBVNC_URL "https://archive.ubuntu.com/ubuntu/pool/main/libv/libvncserver/libvncserver_0.9.15+dfsg.orig.tar.xz" CACHE STRING "")
set(DVNC_LIBVNC_SHA256 522faacc783ca0924d34e2a355c3b1cc2d17115e04ffb78e7935db541af184d0 CACHE STRING "")

set(DVNC_OPENSSL_VERSION 3.5.10)
set(DVNC_OPENSSL_URL "https://github.com/openssl/openssl/releases/download/openssl-3.5.10/openssl-3.5.10.tar.gz" CACHE STRING "")
set(DVNC_OPENSSL_SHA256 809c73022dfbda5dc7c6c6908cb838d59cbbace61c02f4e6b5cbf0b3c456ca03 CACHE STRING "")

set(DVNC_JPEG_VERSION 3.2.1)
set(DVNC_JPEG_URL "https://github.com/libjpeg-turbo/libjpeg-turbo/releases/download/3.2.1/libjpeg-turbo-3.2.1.tar.gz" CACHE STRING "")
set(DVNC_JPEG_SHA256 c27ad72a68da151177929aa969ae773a2da5ac2af9ce946079314fdac8cece7f CACHE STRING "")
