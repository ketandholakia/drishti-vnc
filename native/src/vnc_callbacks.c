/*
 * LibVNCClient callbacks and the Kotlin notifications they reach. Callbacks
 * run on the session thread only, where tls_session identifies the session.
 */
#include "vnc_internal.h"

#include <stdlib.h>
#include <string.h>

static dvnc_session *session_of(rfbClient *client) {
    (void)client;
    return tls_session;
}

static void call_void(dvnc_session *s, jmethodID method) {
    JNIEnv *env = NULL;
    if (!s || !method) return;
    if ((*s->vm)->GetEnv(s->vm, (void **)&env, JNI_VERSION_1_6) != JNI_OK) return;
    (*env)->CallVoidMethod(env, s->callbacks, method);
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
    }
}

void dvnc_notify_error(dvnc_session *s, int kind, const char *message) {
    JNIEnv *env = NULL;
    if (!s) return;
    if ((*s->vm)->GetEnv(s->vm, (void **)&env, JNI_VERSION_1_6) != JNI_OK) return;
    jstring text = (*env)->NewStringUTF(env, message && message[0] ? message : "VNC error");
    if (text) {
        (*env)->CallVoidMethod(env, s->callbacks, s->on_error, (jint)kind, text);
        (*env)->DeleteLocalRef(env, text);
    }
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
    }
}

void dvnc_notify_connected(dvnc_session *s) { call_void(s, s->on_connected); }
static void notify_frame_finished(dvnc_session *s) { call_void(s, s->on_frame_finished); }
void dvnc_notify_disconnected(dvnc_session *s) { call_void(s, s->on_disconnected); }

static void notify_resized(dvnc_session *s, int width, int height) {
    JNIEnv *env = NULL;
    if (!s) return;
    if ((*s->vm)->GetEnv(s->vm, (void **)&env, JNI_VERSION_1_6) != JNI_OK) return;
    (*env)->CallVoidMethod(env, s->callbacks, s->on_resized, (jint)width, (jint)height);
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
    }
}

static void notify_rect(dvnc_session *s, int x, int y, int w, int h) {
    JNIEnv *env = NULL;
    if (!s) return;
    if (!dvnc_rect_in_bounds(s->fb_width, s->fb_height, x, y, w, h)) return;
    if ((*s->vm)->GetEnv(s->vm, (void **)&env, JNI_VERSION_1_6) != JNI_OK) return;
    (*env)->CallVoidMethod(env, s->callbacks, s->on_framebuffer,
                           (jint)x, (jint)y, (jint)w, (jint)h);
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
    }
}

/* ---- LibVNCClient callbacks (session thread only) ------------------------- */

static char *cb_password(rfbClient *client) {
    dvnc_session *s = session_of(client);
    JNIEnv *env = NULL;
    if (!s || !s->vm) return NULL;
    if ((*s->vm)->GetEnv(s->vm, (void **)&env, JNI_VERSION_1_6) != JNI_OK) return NULL;

    jstring request = (*env)->CallObjectMethod(env, s->callbacks, s->on_password);
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
        return NULL;
    }
    if (!request) return NULL; /* abort the connect */

    const char *utf = (*env)->GetStringUTFChars(env, request, NULL);
    char *copy = utf ? strdup(utf) : NULL;
    if (utf) (*env)->ReleaseStringUTFChars(env, request, utf);
    (*env)->DeleteLocalRef(env, request);
    /* LibVNCClient frees this buffer after authentication. */
    return copy;
}

static rfbCredential *cb_credential(rfbClient *client, int credentialType) {
    dvnc_session *s = session_of(client);
    if (!s) return NULL;

    rfbCredential *cred = (rfbCredential *)calloc(1, sizeof(*cred));
    if (!cred) return NULL;

    if (credentialType == rfbCredentialTypeX509) {
        /* Validation is done by the Kotlin trust decision through
         * VerifyServerCertificate; no CA/client-cert files are used. */
        cred->x509Credential.x509CrlVerifyMode = rfbX509CrlVerifyNone;
        return cred;
    }
    if (credentialType == rfbCredentialTypeUser) {
        char *password = cb_password(client);
        if (!password) {
            free(cred);
            return NULL;
        }
        cred->userCredential.username = strdup(s->username ? s->username : "");
        cred->userCredential.password = password;
        if (!cred->userCredential.username) {
            free(password);
            free(cred);
            return NULL;
        }
        return cred;
    }
    free(cred);
    return NULL;
}

static rfbBool cb_verify_certificate(rfbClient *client,
                                     const unsigned char *const *ders,
                                     const int *lens, int count) {
    dvnc_session *s = session_of(client);
    JNIEnv *env = NULL;
    if (!s || !s->vm || !ders || !lens || count <= 0) return FALSE;
    if ((*s->vm)->GetEnv(s->vm, (void **)&env, JNI_VERSION_1_6) != JNI_OK) return FALSE;

    jclass byte_array_class = (*env)->FindClass(env, "[B");
    if (!byte_array_class) return FALSE;
    jobjectArray chain = (*env)->NewObjectArray(env, count, byte_array_class, NULL);
    (*env)->DeleteLocalRef(env, byte_array_class);
    if (!chain) return FALSE;

    jbyteArray leaf = NULL;
    for (int i = 0; i < count; i++) {
        if (lens[i] <= 0) {
            (*env)->DeleteLocalRef(env, chain);
            if (leaf) (*env)->DeleteLocalRef(env, leaf);
            return FALSE;
        }
        jbyteArray item = (*env)->NewByteArray(env, lens[i]);
        if (!item) {
            (*env)->DeleteLocalRef(env, chain);
            if (leaf) (*env)->DeleteLocalRef(env, leaf);
            return FALSE;
        }
        (*env)->SetByteArrayRegion(env, item, 0, lens[i], (const jbyte *)ders[i]);
        (*env)->SetObjectArrayElement(env, chain, i, item);
        if (i == 0) leaf = item;
        else (*env)->DeleteLocalRef(env, item);
        if ((*env)->ExceptionCheck(env)) {
            (*env)->ExceptionClear(env);
            (*env)->DeleteLocalRef(env, chain);
            if (leaf) (*env)->DeleteLocalRef(env, leaf);
            return FALSE;
        }
    }

    jboolean accepted = (*env)->CallBooleanMethod(env, s->callbacks, s->on_certificate, leaf, chain);
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
        accepted = JNI_FALSE;
    }
    if (leaf) (*env)->DeleteLocalRef(env, leaf);
    (*env)->DeleteLocalRef(env, chain);
    return accepted == JNI_TRUE ? TRUE : FALSE;
}

static rfbBool cb_confirm_unencrypted_transport(rfbClient *client) {
    dvnc_session *s = session_of(client);
    JNIEnv *env = NULL;
    if (!s || !s->vm) return FALSE;
    if ((*s->vm)->GetEnv(s->vm, (void **)&env, JNI_VERSION_1_6) != JNI_OK) return FALSE;
    jboolean accepted = (*env)->CallBooleanMethod(env, s->callbacks, s->on_transport_consent);
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
        accepted = JNI_FALSE;
    }
    return accepted == JNI_TRUE ? TRUE : FALSE;
}

static void cb_cursor_shape(rfbClient *client, int xhot, int yhot,
                            int width, int height, int bytes_per_pixel) {
    dvnc_session *s = session_of(client);
    JNIEnv *env = NULL;
    if (!s || !s->vm || width <= 0 || height <= 0 ||
        width > 1024 || height > 1024 || bytes_per_pixel != 4) return;
    if (!client->rcSource || !client->rcMask) return;
    if ((*s->vm)->GetEnv(s->vm, (void **)&env, JNI_VERSION_1_6) != JNI_OK) return;

    size_t pixels = (size_t)width * (size_t)height;
    jint *argb = (jint *)malloc(pixels * sizeof(jint));
    if (!argb) return;
    for (size_t i = 0; i < pixels; i++) {
        if (!client->rcMask[i]) {
            argb[i] = 0;
        } else {
            const uint8_t *p = client->rcSource + i * 4u;
            /* Our pixel format is R,G,B,X little-endian. */
            argb[i] = (jint)(0xFF000000u | ((uint32_t)p[0] << 16) |
                             ((uint32_t)p[1] << 8) | (uint32_t)p[2]);
        }
    }
    jintArray array = (*env)->NewIntArray(env, (jsize)pixels);
    if (array) {
        (*env)->SetIntArrayRegion(env, array, 0, (jsize)pixels, argb);
        (*env)->CallVoidMethod(env, s->callbacks, s->on_cursor,
                               (jint)xhot, (jint)yhot, (jint)width, (jint)height, array);
        if ((*env)->ExceptionCheck(env)) {
            (*env)->ExceptionDescribe(env);
            (*env)->ExceptionClear(env);
        }
        (*env)->DeleteLocalRef(env, array);
    }
    free(argb);
}

static void cb_cut_text(rfbClient *client, const char *text, int text_len) {
    dvnc_session *s = session_of(client);
    JNIEnv *env = NULL;
    if (!s || !s->vm || !text || text_len < 0 || text_len > MAX_CUT_TEXT) return;
    if ((*s->vm)->GetEnv(s->vm, (void **)&env, JNI_VERSION_1_6) != JNI_OK) return;

    jbyteArray array = (*env)->NewByteArray(env, text_len);
    if (!array) return;
    (*env)->SetByteArrayRegion(env, array, 0, text_len, (const jbyte *)text);
    (*env)->CallVoidMethod(env, s->callbacks, s->on_cut_text, array);
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
    }
    (*env)->DeleteLocalRef(env, array);
}

static rfbBool cb_malloc_framebuffer(rfbClient *client) {
    dvnc_session *s = session_of(client);
    if (!s) return FALSE;

    /* Validate dimensions and pixel format before allocating (DV-RISK-005).
     * The previous framebuffer stays owned and untouched until the replacement
     * allocation succeeds, so a failed resize cannot leave a dangling pointer. */
    size_t bytes = 0;
    dvnc_fb_result result = dvnc_framebuffer_check(
        client->width, client->height, client->format.bitsPerPixel, &bytes);
    if (result != DVNC_FB_OK) {
        if (result == DVNC_FB_ERR_FORMAT) {
            dvnc_remember_error(s, "The server announced an unsupported framebuffer format");
            dvnc_notify_error(s, DVNC_ERR_PROTOCOL, s->last_error);
        } else if (result == DVNC_FB_ERR_DIMENSIONS) {
            dvnc_remember_error(s, "The server announced invalid framebuffer dimensions");
            dvnc_notify_error(s, DVNC_ERR_PROTOCOL, s->last_error);
        } else {
            dvnc_remember_error(s, "The server announced an oversized framebuffer");
            dvnc_notify_error(s, DVNC_ERR_PROTOCOL, s->last_error);
        }
        return FALSE;
    }

    size_t allocated_size = 0;
    dvnc_fb_result alloc_result = DVNC_FB_OK;
    uint8_t *buffer = dvnc_framebuffer_alloc_with(
        client->width, client->height, client->format.bitsPerPixel,
        NULL, &allocated_size, &alloc_result);
    if (!buffer) {
        dvnc_remember_error(s, "Not enough memory for the remote framebuffer");
        dvnc_notify_error(s, DVNC_ERR_UNKNOWN, s->last_error);
        return FALSE;
    }

    uint8_t *old = s->framebuffer;
    s->framebuffer = buffer;
    s->framebuffer_size = allocated_size;
    s->fb_width = client->width;
    s->fb_height = client->height;
    client->frameBuffer = buffer;
    free(old);

    /* LibVNCClient calls this on connect and on every desktop resize, before
     * any real rect of the new size is decoded.  Kotlin allocates its Bitmap
     * here so the following rects have somewhere to go. */
    notify_resized(s, client->width, client->height);
    return TRUE;
}

static void cb_framebuffer_update(rfbClient *client, int x, int y, int w, int h) {
    dvnc_session *s = session_of(client);
    if (s) notify_rect(s, x, y, w, h);
}

static void cb_finished_update(rfbClient *client) {
    dvnc_session *s = session_of(client);
    if (s) notify_frame_finished(s);
}

void dvnc_install_callbacks(rfbClient *client) {
    client->GetPassword = cb_password;
    client->GetCredential = cb_credential;
    client->VerifyServerCertificate = cb_verify_certificate;
    client->ConfirmUnencryptedAuth = cb_confirm_unencrypted_transport;
    client->MallocFrameBuffer = cb_malloc_framebuffer;
    client->GotFrameBufferUpdate = cb_framebuffer_update;
    client->FinishedFrameBufferUpdate = cb_finished_update;
    client->GotCursorShape = cb_cursor_shape;
    client->GotXCutText = cb_cut_text;
}

void dvnc_notify_security(dvnc_session *s, rfbClient *client) {
    int state = DVNC_SEC_STATE_NOT_ENCRYPTED;
    jboolean ard = JNI_FALSE;
    if (client->authScheme == rfbARD) {
        ard = JNI_TRUE;
    } else if (client->authScheme == rfbTLS) {
        state = DVNC_SEC_STATE_ENCRYPTED_NOT_VERIFIED;
    } else if (client->authScheme == rfbVeNCrypt) {
        switch (client->subAuthScheme) {
            case rfbVeNCryptX509None:
            case rfbVeNCryptX509VNC:
            case rfbVeNCryptX509Plain:
            case rfbVeNCryptX509SASL:
                state = DVNC_SEC_STATE_ENCRYPTED_VERIFIED;
                break;
            case rfbVeNCryptTLSNone:
            case rfbVeNCryptTLSVNC:
            case rfbVeNCryptTLSPlain:
            case rfbVeNCryptTLSSASL:
                state = DVNC_SEC_STATE_ENCRYPTED_NOT_VERIFIED;
                break;
            default:
                state = DVNC_SEC_STATE_NOT_ENCRYPTED;
                break;
        }
    }
    JNIEnv *env = NULL;
    if (!s || !s->vm) return;
    if ((*s->vm)->GetEnv(s->vm, (void **)&env, JNI_VERSION_1_6) != JNI_OK) return;
    (*env)->CallVoidMethod(env, s->callbacks, s->on_security, (jint)state, ard);
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
    }
}
