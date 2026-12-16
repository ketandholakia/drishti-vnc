#include <openssl/crypto.h>
#include <rfb/rfbclient.h>

/* Proves the headers and libraries agree; the JNI layer can log it. */
const char *drishti_native_build_info(void) {
    return "LibVNCClient " LIBVNCSERVER_VERSION " / " OPENSSL_VERSION_TEXT;
}
