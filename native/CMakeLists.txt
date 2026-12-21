# Builds OpenSSL, libjpeg-turbo and LibVNCClient as static libraries, then links
# them into one shared library, libvncclient.so. zlib comes from the NDK.
# Configures for Android (NDK toolchain file) or for the Linux host (smoke test).
cmake_minimum_required(VERSION 3.22)
project(drishti_native C)

include(ExternalProject)
include(ProcessorCount)
include(versions.cmake)
ProcessorCount(NPROC)
if(DEFINED ENV{CMAKE_BUILD_PARALLEL_LEVEL} AND NOT "$ENV{CMAKE_BUILD_PARALLEL_LEVEL}" STREQUAL "")
  set(BUILD_JOBS "$ENV{CMAKE_BUILD_PARALLEL_LEVEL}")
else()
  set(BUILD_JOBS ${NPROC})
endif()

if(CMAKE_HOST_WIN32)
  message(FATAL_ERROR "OpenSSL needs a Unix-like host. Build on Linux, macOS or WSL2.")
endif()

set(DEPS "${CMAKE_BINARY_DIR}/deps")
set(COMMON_ARGS
  -DCMAKE_BUILD_TYPE=Release
  -DCMAKE_POSITION_INDEPENDENT_CODE=ON
  -DCMAKE_INSTALL_LIBDIR=lib)
if(CMAKE_MAKE_PROGRAM)
  # AGP passes the Ninja path explicitly (ninja may not be on PATH).  The
  # ExternalProject sub-builds inherit the generator and need the same path.
  list(APPEND COMMON_ARGS -DCMAKE_MAKE_PROGRAM=${CMAKE_MAKE_PROGRAM})
endif()

if(ANDROID)
  list(APPEND COMMON_ARGS
    -DCMAKE_TOOLCHAIN_FILE=${CMAKE_TOOLCHAIN_FILE}
    -DANDROID_ABI=${ANDROID_ABI}
    -DANDROID_PLATFORM=${ANDROID_PLATFORM})
  if(ANDROID_ABI STREQUAL "arm64-v8a")
    set(OPENSSL_TARGET android-arm64)
  elseif(ANDROID_ABI STREQUAL "armeabi-v7a")
    set(OPENSSL_TARGET android-arm)
  elseif(ANDROID_ABI STREQUAL "x86_64")
    set(OPENSSL_TARGET android-x86_64)
  else()
    message(FATAL_ERROR "Unsupported ABI: ${ANDROID_ABI}")
  endif()
  get_filename_component(TOOLCHAIN_BIN "${CMAKE_C_COMPILER}" DIRECTORY)
  set(OPENSSL_ENV ${CMAKE_COMMAND} -E env
    "ANDROID_NDK_ROOT=${ANDROID_NDK}" "PATH=${TOOLCHAIN_BIN}:$ENV{PATH}")
  set(OPENSSL_EXTRA -D__ANDROID_API__=${ANDROID_PLATFORM_LEVEL})
else()
  set(OPENSSL_TARGET linux-x86_64)
  set(OPENSSL_ENV ${CMAKE_COMMAND} -E env)
  set(OPENSSL_EXTRA "")
endif()

# ---- OpenSSL ----------------------------------------------------------------
# no-module builds the "legacy" provider into libcrypto. VNC password auth uses
# DES from that provider, and there is no legacy.so to load inside an APK.
ExternalProject_Add(openssl_ext
  URL "${DVNC_OPENSSL_URL}"
  URL_HASH SHA256=${DVNC_OPENSSL_SHA256}
  BUILD_IN_SOURCE TRUE
  CONFIGURE_COMMAND ${OPENSSL_ENV} perl ./Configure ${OPENSSL_TARGET} ${OPENSSL_EXTRA}
    no-shared no-module no-tests no-apps no-docs no-engine -fPIC
    --prefix=${DEPS} --libdir=lib --openssldir=${DEPS}/ssl
  BUILD_COMMAND ${OPENSSL_ENV} make -j${BUILD_JOBS} build_libs
  INSTALL_COMMAND ${OPENSSL_ENV} make install_dev
  BUILD_BYPRODUCTS ${DEPS}/lib/libssl.a ${DEPS}/lib/libcrypto.a)

# ---- libjpeg-turbo ----------------------------------------------------------
# LibVNCClient uses the plain libjpeg API, so the TurboJPEG library is not built.
ExternalProject_Add(jpeg_ext
  URL "${DVNC_JPEG_URL}"
  URL_HASH SHA256=${DVNC_JPEG_SHA256}
  CMAKE_ARGS ${COMMON_ARGS}
    -DCMAKE_INSTALL_PREFIX=${DEPS}
    -DENABLE_SHARED=OFF -DENABLE_STATIC=ON -DWITH_TURBOJPEG=OFF -DREQUIRE_SIMD=ON
  BUILD_BYPRODUCTS ${DEPS}/lib/libjpeg.a)

# ---- LibVNCClient (client target only) --------------------------------------
ExternalProject_Add(libvnc_ext
  DEPENDS openssl_ext jpeg_ext
  URL "${DVNC_LIBVNC_URL}"
  URL_HASH SHA256=${DVNC_LIBVNC_SHA256}
  PATCH_COMMAND ${CMAKE_COMMAND} -DPATCH_DIR=${CMAKE_CURRENT_SOURCE_DIR}/patches/libvncserver
    -P ${CMAKE_CURRENT_SOURCE_DIR}/cmake/apply_patches.cmake
  CMAKE_ARGS ${COMMON_ARGS}
    -DBUILD_SHARED_LIBS=OFF
    -DWITH_OPENSSL=ON -DWITH_ZLIB=ON -DWITH_JPEG=ON -DWITH_THREADS=ON
    -DOPENSSL_INCLUDE_DIR=${DEPS}/include
    -DOPENSSL_SSL_LIBRARY=${DEPS}/lib/libssl.a
    -DOPENSSL_CRYPTO_LIBRARY=${DEPS}/lib/libcrypto.a
    -DJPEG_INCLUDE_DIR=${DEPS}/include
    -DJPEG_LIBRARY=${DEPS}/lib/libjpeg.a
    -DWITH_GCRYPT=OFF -DWITH_GNUTLS=OFF -DWITH_LZO=OFF -DWITH_PNG=OFF
    -DWITH_SASL=OFF -DWITH_SDL=OFF -DWITH_GTK=OFF -DWITH_QT=OFF
    -DWITH_LIBSSHTUNNEL=OFF -DWITH_SYSTEMD=OFF -DWITH_FFMPEG=OFF -DWITH_XCB=OFF
    -DWITH_WEBSOCKETS=OFF -DWITH_TIGHTVNC_FILETRANSFER=OFF
    -DWITH_EXAMPLES=OFF -DWITH_TESTS=OFF
  BUILD_COMMAND ${CMAKE_COMMAND} --build <BINARY_DIR> --target vncclient --parallel ${BUILD_JOBS}
  INSTALL_COMMAND ${CMAKE_COMMAND} -E copy_directory <SOURCE_DIR>/include/rfb ${DEPS}/include/rfb
    COMMAND ${CMAKE_COMMAND} -E copy <BINARY_DIR>/include/rfb/rfbconfig.h ${DEPS}/include/rfb/rfbconfig.h
    COMMAND ${CMAKE_COMMAND} -E copy <BINARY_DIR>/libvncclient.a ${DEPS}/lib/libvncclient.a
  BUILD_BYPRODUCTS ${DEPS}/lib/libvncclient.a)

# ---- libvncclient.so --------------------------------------------------------
find_library(Z_LIB z REQUIRED)
add_library(vncclient SHARED src/build_info.c)
if(ANDROID)
  target_sources(vncclient PRIVATE
    src/vnc_jni.c
    src/vnc_callbacks.c
    src/vnc_session.c
    src/vnc_commands.c
    src/vnc_errors.c
    src/vnc_classify.c
    src/vnc_framebuffer.c
    src/vnc_queue.c)
endif()
add_dependencies(vncclient libvnc_ext)
target_include_directories(vncclient PRIVATE ${DEPS}/include)
target_link_libraries(vncclient PRIVATE
  -Wl,--whole-archive ${DEPS}/lib/libvncclient.a -Wl,--no-whole-archive
  ${DEPS}/lib/libjpeg.a ${DEPS}/lib/libssl.a ${DEPS}/lib/libcrypto.a ${Z_LIB})
if(ANDROID)
  # libm and libatomic are not implicit for NDK shared libraries; libjpeg-turbo
  # and OpenSSL pull a few math and 64-bit-atomic symbols in on 32-bit ABIs.
  # jnigraphics provides AndroidBitmap_lockPixels for the C framebuffer copy.
  target_link_libraries(vncclient PRIVATE log atomic m jnigraphics)
else()
  find_package(Threads REQUIRED)
  target_link_libraries(vncclient PRIVATE Threads::Threads ${CMAKE_DL_LIBS})
endif()
# 16 KB pages on every ABI (the NDK does not do this by default for 32-bit).
target_link_options(vncclient PRIVATE
  -Wl,-z,max-page-size=16384
  -Wl,--no-undefined
  -Wl,--exclude-libs,libssl.a:libcrypto.a:libjpeg.a)

# ---- Host-only smoke test ----------------------------------------------------
if(NOT ANDROID)
  add_executable(vnc_smoke smoke/vnc_smoke.c)
  add_dependencies(vnc_smoke libvnc_ext)
  target_include_directories(vnc_smoke PRIVATE ${DEPS}/include)
  target_link_libraries(vnc_smoke PRIVATE
    ${DEPS}/lib/libvncclient.a ${DEPS}/lib/libjpeg.a ${DEPS}/lib/libssl.a
    ${DEPS}/lib/libcrypto.a ${Z_LIB} Threads::Threads ${CMAKE_DL_LIBS})
  target_link_options(vnc_smoke PRIVATE -Wl,--wrap=jpeg_read_header)

  # ---- Host unit tests for the pure C modules --------------------------------
  add_executable(vnc_unit_tests
    tests/vnc_unit_tests.c
    src/vnc_queue.c
    src/vnc_classify.c)
  target_include_directories(vnc_unit_tests PRIVATE src)
  find_package(Threads REQUIRED)
  target_link_libraries(vnc_unit_tests PRIVATE Threads::Threads)
endif()
