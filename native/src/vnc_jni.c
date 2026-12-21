/*
 * JNI entry points between com.vittix.drishtivnc.core.NativeVnc and the
 * native VNC bridge. One dvnc_session == one rfbClient == one native thread;
 * see vnc_session.c for the threading contract, vnc_callbacks.c for the
 * LibVNCClient callbacks and vnc_commands.c for the command pump.
 *
 * The password is fetched from Kotlin on demand and handed to LibVNCClient as
 * a strdup'd buffer; this file never keeps a copy.
 */
#include "vnc_internal.h"

#include <stdlib.h>
#include <string.h>

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *reserved) {
    (void)vm;
    (void)reserved;
    dvnc_install_logging();
    return JNI_VERSION_1_6;
}

static int find_methods(JNIEnv *env, dvnc_session *s, jobject callbacks) {
    jclass cls = (*env)->GetObjectClass(env, callbacks);
    if (!cls) return 0;
    s->on_connected = (*env)->GetMethodID(env, cls, "onConnected", "()V");
    s->on_framebuffer = (*env)->GetMethodID(env, cls, "onFramebufferUpdated", "(IIII)V");
    s->on_frame_finished = (*env)->GetMethodID(env, cls, "onFrameFinished", "()V");
    s->on_resized = (*env)->GetMethodID(env, cls, "onDesktopResized", "(II)V");
    s->on_error = (*env)->GetMethodID(env, cls, "onError", "(ILjava/lang/String;)V");
    s->on_disconnected = (*env)->GetMethodID(env, cls, "onDisconnected", "()V");
    s->on_password = (*env)->GetMethodID(env, cls, "onPasswordRequested",
                                         "()Ljava/lang/String;");
    s->on_certificate = (*env)->GetMethodID(env, cls, "onCertificateRequested",
                                            "([B[[B)Z");
    s->on_transport_consent = (*env)->GetMethodID(env, cls,
                                                  "onUnencryptedTransportRequested", "()Z");
    s->on_security = (*env)->GetMethodID(env, cls, "onSecurityChanged", "(IZ)V");
    s->on_cursor = (*env)->GetMethodID(env, cls, "onCursorShape", "(IIII[I)V");
    s->on_cut_text = (*env)->GetMethodID(env, cls, "onServerCutText", "([B)V");
    (*env)->DeleteLocalRef(env, cls);
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
        return 0;
    }
    return s->on_connected && s->on_framebuffer && s->on_frame_finished &&
           s->on_resized && s->on_error && s->on_disconnected && s->on_password &&
           s->on_certificate && s->on_transport_consent && s->on_security &&
           s->on_cursor && s->on_cut_text;
}

JNIEXPORT jlong JNICALL
Java_com_vittix_drishtivnc_core_NativeVnc_create(JNIEnv *env, jclass clazz,
                                                 jobject callbacks,
                                                 jstring host, jint port,
                                                 jint jpeg_quality, jint compress_level,
                                                 jstring encodings, jint security_policy,
                                                 jstring username) {
    (void)clazz;
    if (!callbacks || !host || !encodings || port <= 0 || port > 65535) return 0;
    if (jpeg_quality < 0 || jpeg_quality > 9) return 0;
    if (compress_level < 0 || compress_level > 9) return 0;
    if (security_policy < DVNC_SECURITY_ALLOW || security_policy > DVNC_SECURITY_ONLY) return 0;

    const char *host_chars = (*env)->GetStringUTFChars(env, host, NULL);
    if (!host_chars) return 0;
    const char *enc_chars = (*env)->GetStringUTFChars(env, encodings, NULL);
    if (!enc_chars) {
        (*env)->ReleaseStringUTFChars(env, host, host_chars);
        return 0;
    }
    if (enc_chars[0] == '\0') {
        (*env)->ReleaseStringUTFChars(env, host, host_chars);
        (*env)->ReleaseStringUTFChars(env, encodings, enc_chars);
        return 0;
    }
    const char *user_chars = NULL;
    if (username) {
        user_chars = (*env)->GetStringUTFChars(env, username, NULL);
        if (!user_chars) {
            (*env)->ReleaseStringUTFChars(env, host, host_chars);
            (*env)->ReleaseStringUTFChars(env, encodings, enc_chars);
            return 0;
        }
    }

    dvnc_session *s = (dvnc_session *)calloc(1, sizeof(dvnc_session));
    if (!s) {
        (*env)->ReleaseStringUTFChars(env, host, host_chars);
        (*env)->ReleaseStringUTFChars(env, encodings, enc_chars);
        if (user_chars) (*env)->ReleaseStringUTFChars(env, username, user_chars);
        return 0;
    }

    s->host = strdup(host_chars);
    s->encodings = strdup(enc_chars);
    s->username = strdup(user_chars ? user_chars : "");
    (*env)->ReleaseStringUTFChars(env, host, host_chars);
    (*env)->ReleaseStringUTFChars(env, encodings, enc_chars);
    if (user_chars) (*env)->ReleaseStringUTFChars(env, username, user_chars);
    if (!s->host || !s->encodings || !s->username) {
        free(s->host);
        free(s->encodings);
        free(s->username);
        free(s);
        return 0;
    }
    s->port = port;
    s->jpeg_quality = jpeg_quality;
    s->compress_level = compress_level;
    s->security_policy = security_policy;
    if ((*env)->GetJavaVM(env, &s->vm) != JNI_OK) {
        free(s->host);
        free(s->encodings);
        free(s->username);
        free(s);
        return 0;
    }
    s->callbacks = (*env)->NewGlobalRef(env, callbacks);
    if (!s->callbacks) {
        free(s->host);
        free(s->encodings);
        free(s->username);
        free(s);
        return 0;
    }
    if (!find_methods(env, s, callbacks)) {
        (*env)->DeleteGlobalRef(env, s->callbacks);
        free(s->host);
        free(s->encodings);
        free(s->username);
        free(s);
        return 0;
    }

    dvnc_queue_init(&s->queue);
    pthread_mutex_init(&s->send_lock, NULL);
    atomic_init(&s->stop, 0);
    return (jlong)(intptr_t)s;
}

JNIEXPORT jboolean JNICALL
Java_com_vittix_drishtivnc_core_NativeVnc_start(JNIEnv *env, jclass clazz, jlong handle) {
    (void)env;
    (void)clazz;
    dvnc_session *s = (dvnc_session *)(intptr_t)handle;
    if (!s || s->thread_started) return JNI_FALSE;
    atomic_store(&s->stop, 0);
    int err = pthread_create(&s->thread, NULL, dvnc_session_thread, s);
    if (err != 0) {
        LOGE("could not create the VNC thread: %s", strerror(err));
        return JNI_FALSE;
    }
    s->thread_started = 1;
    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_com_vittix_drishtivnc_core_NativeVnc_sendPointer(JNIEnv *env, jclass clazz,
                                                      jlong handle, jint x, jint y,
                                                      jint button_mask) {
    (void)env;
    (void)clazz;
    dvnc_session *s = (dvnc_session *)(intptr_t)handle;
    if (!s) return;
    dvnc_enqueue_pointer(s, x, y, button_mask);
}

JNIEXPORT void JNICALL
Java_com_vittix_drishtivnc_core_NativeVnc_sendKey(JNIEnv *env, jclass clazz,
                                                  jlong handle, jint keysym,
                                                  jboolean down) {
    (void)env;
    (void)clazz;
    dvnc_session *s = (dvnc_session *)(intptr_t)handle;
    if (!s) return;
    dvnc_enqueue_key(s, keysym, down ? 1 : 0);
}

JNIEXPORT void JNICALL
Java_com_vittix_drishtivnc_core_NativeVnc_sendCutText(JNIEnv *env, jclass clazz,
                                                      jlong handle, jbyteArray data) {
    (void)clazz;
    dvnc_session *s = (dvnc_session *)(intptr_t)handle;
    if (!s || !data) return;
    jsize len = (*env)->GetArrayLength(env, data);
    if (len < 0 || len > MAX_CUT_TEXT) return;
    if (len == 0) {
        dvnc_enqueue_cut_text(s, NULL, 0);
        return;
    }
    jbyte *bytes = (*env)->GetByteArrayElements(env, data, NULL);
    if (!bytes) return;
    dvnc_enqueue_cut_text(s, (const char *)bytes, (int)len);
    (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
}

JNIEXPORT void JNICALL
Java_com_vittix_drishtivnc_core_NativeVnc_disconnect(JNIEnv *env, jclass clazz,
                                                     jlong handle) {
    (void)clazz;
    dvnc_session *s = (dvnc_session *)(intptr_t)handle;
    if (!s) return;

    /* The caller (Kotlin) guarantees no other thread is inside sendPointer/
     * sendKey/copyRect for this handle, so the join below also guarantees the
     * session thread is finished with the client and the Java callbacks. */
    atomic_store(&s->stop, 1);
    if (s->thread_started) {
        pthread_join(s->thread, NULL);
        s->thread_started = 0;
    }

    free(s->framebuffer);
    s->framebuffer = NULL;
    dvnc_queue_destroy(&s->queue);
    pthread_mutex_destroy(&s->send_lock);
    if (s->callbacks) (*env)->DeleteGlobalRef(env, s->callbacks);
    free(s->host);
    free(s->encodings);
    free(s->username);
    free(s);
}

JNIEXPORT jint JNICALL
Java_com_vittix_drishtivnc_core_NativeVnc_renderRect(JNIEnv *env, jclass clazz,
                                                     jlong handle, jobject bitmap,
                                                     jint x, jint y, jint w, jint h) {
    (void)clazz;
    dvnc_session *s = (dvnc_session *)(intptr_t)handle;
    if (!s || !s->framebuffer || !bitmap || w <= 0 || h <= 0) return 0;
    if (s->fb_width <= 0 || s->fb_height <= 0) return 0;
    size_t src_offset = 0;
    if (!dvnc_rect_offset(s->fb_width, s->fb_height, x, y, w, h,
                          s->framebuffer_size, &src_offset)) {
        return 0;
    }

    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) return 0;
    if (info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) return 0;
    /* The Bitmap must belong to the same framebuffer generation as the native
     * buffer; stale sizes would write past the Bitmap's allocation. */
    if (info.width != (uint32_t)s->fb_width || info.height != (uint32_t)s->fb_height) return 0;
    const size_t row_bytes = (size_t)s->fb_width * 4u;
    if (info.stride < row_bytes) return 0;
    size_t dst_offset = (size_t)y * (size_t)info.stride + (size_t)x * 4u;
    size_t dst_last = ((size_t)(y + h - 1)) * (size_t)info.stride +
                      ((size_t)(x + w) * 4u);
    if (dst_last < dst_offset || dst_last > (size_t)info.height * (size_t)info.stride) return 0;

    void *pixels = NULL;
    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) {
        return 0;
    }
    const uint8_t *src = s->framebuffer + src_offset;
    const size_t src_stride = row_bytes;
    uint8_t *dst = (uint8_t *)pixels + dst_offset;
    const size_t dst_stride = (size_t)info.stride;
    for (int row = 0; row < h; row++) {
        const uint8_t *p = src;
        uint32_t *d = (uint32_t *)dst;
        for (int col = 0; col < w; col++, p += 4) {
            /* Server bytes R,G,B,X -> ARGB_8888 memory order R,G,B,A. */
            d[col] = (uint32_t)p[0] | ((uint32_t)p[1] << 8) |
                     ((uint32_t)p[2] << 16) | 0xFF000000u;
        }
        src += src_stride;
        dst += dst_stride;
    }
    AndroidBitmap_unlockPixels(env, bitmap);
    return (jint)((int64_t)w * (int64_t)h);
}

JNIEXPORT jstring JNICALL
Java_com_vittix_drishtivnc_core_NativeVnc_buildInfo(JNIEnv *env, jclass clazz) {
    (void)clazz;
    return (*env)->NewStringUTF(env, drishti_native_build_info());
}
