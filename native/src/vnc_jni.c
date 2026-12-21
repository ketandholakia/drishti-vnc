/*
 * JNI bridge between com.vittix.drishtivnc.core.NativeVnc and LibVNCClient.
 *
 * One dvnc_session == one rfbClient == one native thread.  The thread owns the
 * client for its whole life and is the only thread that ever calls into
 * LibVNCClient after creation, so no LibVNCClient state is shared.
 *
 * Commands (pointer/key) are queued by Kotlin threads under queue_lock and
 * drained by the session thread once per loop iteration.  Pointer motion is
 * coalesced: consecutive positions with the same button mask collapse to the
 * newest one, so the server sees at most one SendPointerEvent per
 * message/frame.  A button-state change is never dropped, though: a tap that
 * arrives as press+release inside one iteration is sent as two events on
 * consecutive iterations.  Sends happen under send_lock.
 *
 * The framebuffer is allocated by our MallocFrameBuffer override and freed by
 * this file on every exit path, because rfbClientCleanup() does not free
 * client->frameBuffer and rfbInitClient() frees the client when it fails.
 *
 * The password is fetched from Kotlin on demand and handed to LibVNCClient as
 * a strdup'd buffer; this wrapper never keeps a copy.
 */
#include <jni.h>

#include <android/bitmap.h>
#include <android/log.h>
#include <ctype.h>
#include <errno.h>
#include <fcntl.h>
#include <netdb.h>
#include <poll.h>
#include <pthread.h>
#include <stdarg.h>
#include <stdatomic.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>
#include <unistd.h>

#include <rfb/rfbclient.h>

#define LOG_TAG "DrishtiVnc"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

/* Must match com.vittix.drishtivnc.core.VncErrorKind. */
#define DVNC_ERR_UNKNOWN 0
#define DVNC_ERR_AUTH_FAILED 1
#define DVNC_ERR_CONNECTION_REFUSED 2
#define DVNC_ERR_UNREACHABLE 3
#define DVNC_ERR_PROTOCOL 4
#define DVNC_ERR_ENCRYPTION_REQUIRED 5
#define DVNC_ERR_TLS_FAILED 6
#define DVNC_ERR_CERTIFICATE_REJECTED 7

/* Must match com.vittix.drishtivnc.core.SecurityPolicy.nativeValue. */
#define DVNC_SECURITY_ALLOW 0
#define DVNC_SECURITY_PREFER 1
#define DVNC_SECURITY_ONLY 2

/* Must match com.vittix.drishtivnc.core.VncSecurityState ordinals. */
#define DVNC_SEC_STATE_NOT_ENCRYPTED 0
#define DVNC_SEC_STATE_ENCRYPTED_NOT_VERIFIED 1
#define DVNC_SEC_STATE_ENCRYPTED_VERIFIED 2

#define MAX_CUT_TEXT (1 << 20)

/* Default encoding order lives in VncConfig.DEFAULT_ENCODINGS; the caller
 * passes its encoding list here so diagnostics can force one encoding.
 * LibVNCClient appends the DesktopSize (NewFBSize) pseudo-encoding and,
 * because Tight is present, LastRect too. */

#define KEY_QUEUE_CAP 128
/* Button-state changes must survive until they are sent; motion coalesces. */
#define POINTER_QUEUE_CAP 8
/* WaitForMessage timeout in microseconds; also the pointer coalescing window. */
#define WAIT_TIMEOUT_US 20000
/* Keep disconnect() bounded when the host is unreachable. */
#define CONNECT_TIMEOUT_S 5
/* Bounds a stalled read; also bounds how long disconnect() can wait.
 * LibVNCClient counts EAGAIN retries (readTimeout * 10) rather than wall time,
 * so a large frame trickling in small TCP segments can exhaust a short value;
 * 30 s allows ~300 read retries while still bounding disconnect(). */
#define READ_TIMEOUT_S 30

extern const char *drishti_native_build_info(void);

typedef struct {
    int keysym;
    int down;
} key_event;

typedef struct {
    int x;
    int y;
    int mask;
} pointer_event;

typedef struct dvnc_session {
    JavaVM *vm;
    jobject callbacks; /* global ref, deleted in disconnect() */
    jmethodID on_connected;
    jmethodID on_framebuffer;
    jmethodID on_frame_finished;
    jmethodID on_resized;
    jmethodID on_error;
    jmethodID on_disconnected;
    jmethodID on_password;
    jmethodID on_certificate;
    jmethodID on_transport_consent;
    jmethodID on_security;
    jmethodID on_cursor;
    jmethodID on_cut_text;

    char *host;
    char *encodings;
    char *username;
    int port;
    int jpeg_quality;
    int compress_level;
    int security_policy;

    pthread_t thread;
    int thread_started;
    atomic_int stop;

    pthread_mutex_t queue_lock;
    pthread_mutex_t send_lock;
    pointer_event pointers[POINTER_QUEUE_CAP];
    int pointer_head;
    int pointer_count;
    key_event keys[KEY_QUEUE_CAP];
    int key_head;
    int key_count;
    char *clipboard_data;
    int clipboard_len;
    int clipboard_pending;

    /* Owned by the session thread once it starts. */
    rfbClient *client;
    uint8_t *framebuffer;
    size_t framebuffer_size;
    int fb_width;
    int fb_height;

    char last_error[512];
    char last_log[512];
} dvnc_session;

/* Set while LibVNCClient callbacks run on the session thread. */
static __thread dvnc_session *tls_session;

static void copy_sanitized(char *dst, size_t cap, const char *text) {
    if (!dst || cap == 0 || !text) return;
    size_t i = 0;
    for (; text[i] && i + 1 < cap; i++) {
        char c = text[i];
        dst[i] = (c == '\n' || c == '\r') ? ' ' : c;
    }
    dst[i] = '\0';
}

static void remember_error(dvnc_session *s, const char *text) {
    if (!s || !text || !text[0]) return;
    copy_sanitized(s->last_error, sizeof(s->last_error), text);
}

static void log_vprintf(int prio, const char *format, va_list ap) {
    va_list copy;
    va_copy(copy, ap);
    __android_log_vprint(prio, LOG_TAG, format, ap);
    char buf[512];
    vsnprintf(buf, sizeof(buf), format, copy);
    if (tls_session) {
        copy_sanitized(tls_session->last_log, sizeof(tls_session->last_log), buf);
        if (prio == ANDROID_LOG_ERROR) remember_error(tls_session, buf);
    }
    va_end(copy);
}

/* Installed over LibVNCClient's global log hooks in JNI_OnLoad. */
static void dvnc_log(const char *format, ...) {
    va_list ap;
    va_start(ap, format);
    log_vprintf(ANDROID_LOG_INFO, format, ap);
    va_end(ap);
}

static void dvnc_log_error(const char *format, ...) {
    va_list ap;
    va_start(ap, format);
    log_vprintf(ANDROID_LOG_ERROR, format, ap);
    va_end(ap);
}

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *reserved) {
    (void)vm;
    (void)reserved;
    rfbClientLog = dvnc_log;
    rfbClientErr = dvnc_log_error;
    return JNI_VERSION_1_6;
}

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

static void notify_error(dvnc_session *s, int kind, const char *message) {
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

/* Reads the error text LibVNCClient logged, and probes the host only when the
 * message does not already say it was authentication.  The probe tells
 * "connection refused" apart from "host/port unreachable". */
static int classify_connect_failure(dvnc_session *s, char *message, size_t cap) {
    char lower[1024];
    size_t n = 0;
    const char *parts[2] = { s->last_error, s->last_log };
    lower[0] = '\0';
    for (int k = 0; k < 2; k++) {
        for (size_t i = 0; parts[k][i] && n + 1 < sizeof(lower); i++) {
            lower[n++] = (char)tolower((unsigned char)parts[k][i]);
        }
        if (n + 1 < sizeof(lower)) lower[n++] = ' ';
    }
    lower[n] = '\0';

    const char *text = s->last_error[0] ? s->last_error :
                       s->last_log[0] ? s->last_log : "Could not connect";
    copy_sanitized(message, cap, text);

    if (strstr(lower, "encryption is required")) {
        return DVNC_ERR_ENCRYPTION_REQUIRED;
    }
    if (strstr(lower, "authentication failed") || strstr(lower, "auth failed") ||
        strstr(lower, "password") || strstr(lower, "too many")) {
        return DVNC_ERR_AUTH_FAILED;
    }
    if (strstr(lower, "certificate") || strstr(lower, "ssl") ||
        strstr(lower, "tls") || strstr(lower, "could not verify")) {
        return DVNC_ERR_TLS_FAILED;
    }
    if (strstr(lower, "unknown authentication scheme") ||
        strstr(lower, "unknown vencrypt authentication") ||
        strstr(lower, "security types is zero") ||
        strstr(lower, "server refused")) {
        return DVNC_ERR_PROTOCOL;
    }

    struct addrinfo hints;
    struct addrinfo *res = NULL;
    char port_s[16];
    snprintf(port_s, sizeof(port_s), "%d", s->port);
    memset(&hints, 0, sizeof(hints));
    hints.ai_family = AF_UNSPEC;
    hints.ai_socktype = SOCK_STREAM;
    int result = DVNC_ERR_UNREACHABLE;
    if (getaddrinfo(s->host, port_s, &hints, &res) != 0) {
        return DVNC_ERR_UNREACHABLE;
    }
    for (struct addrinfo *ai = res; ai; ai = ai->ai_next) {
        int fd = socket(ai->ai_family, ai->ai_socktype | SOCK_CLOEXEC, ai->ai_protocol);
        if (fd < 0) continue;
        int flags = fcntl(fd, F_GETFL, 0);
        fcntl(fd, F_SETFL, flags | O_NONBLOCK);
        int rc = connect(fd, ai->ai_addr, ai->ai_addrlen);
        if (rc != 0 && errno == EINPROGRESS) {
            struct pollfd pfd = { .fd = fd, .events = POLLOUT };
            if (poll(&pfd, 1, 3000) > 0) {
                int soerr = 0;
                socklen_t len = sizeof(soerr);
                if (getsockopt(fd, SOL_SOCKET, SO_ERROR, &soerr, &len) == 0 && soerr == 0) {
                    rc = 0;
                } else {
                    errno = soerr;
                    rc = -1;
                }
            } else {
                errno = ETIMEDOUT;
                rc = -1;
            }
        }
        int err = (rc == 0) ? 0 : errno;
        close(fd);
        if (err == 0) {
            /* Connected now, so the server answered TCP but the RFB handshake
             * failed: authentication was rejected or the server is not VNC. */
            result = DVNC_ERR_PROTOCOL;
            break;
        }
        if (err == ECONNREFUSED) {
            result = DVNC_ERR_CONNECTION_REFUSED;
            break;
        }
    }
    freeaddrinfo(res);
    return result;
}

static void notify_connected(dvnc_session *s) { call_void(s, s->on_connected); }
static void notify_frame_finished(dvnc_session *s) { call_void(s, s->on_frame_finished); }
static void notify_disconnected(dvnc_session *s) { call_void(s, s->on_disconnected); }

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
    if (client->format.bitsPerPixel != 32 || client->width <= 0 || client->height <= 0) {
        remember_error(s, "The server announced an unsupported framebuffer format");
        return FALSE;
    }

    size_t width = (size_t)client->width;
    size_t height = (size_t)client->height;
    if (width > SIZE_MAX / 4 || height > SIZE_MAX / (width * 4)) {
        remember_error(s, "The server announced an oversized framebuffer");
        return FALSE;
    }

    uint8_t *buffer = malloc(width * height * 4);
    if (!buffer) {
        remember_error(s, "Not enough memory for the remote framebuffer");
        return FALSE;
    }

    free(s->framebuffer);
    s->framebuffer = buffer;
    s->framebuffer_size = width * height * 4;
    s->fb_width = client->width;
    s->fb_height = client->height;
    client->frameBuffer = buffer;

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

/* ---- Command pump --------------------------------------------------------- */

static void enqueue_pointer(dvnc_session *s, int x, int y, int mask) {
    pthread_mutex_lock(&s->queue_lock);
    if (s->pointer_count > 0) {
        pointer_event *last =
            &s->pointers[(s->pointer_head + s->pointer_count - 1) % POINTER_QUEUE_CAP];
        if (last->mask == mask) {
            /* Same button state: pure motion, so the newest point wins. */
            last->x = x;
            last->y = y;
            pthread_mutex_unlock(&s->queue_lock);
            return;
        }
    }
    if (s->pointer_count < POINTER_QUEUE_CAP) {
        pointer_event *slot =
            &s->pointers[(s->pointer_head + s->pointer_count) % POINTER_QUEUE_CAP];
        slot->x = x;
        slot->y = y;
        slot->mask = mask;
        s->pointer_count++;
    } else {
        LOGE("pointer queue overflow, dropping button state %d", mask);
    }
    pthread_mutex_unlock(&s->queue_lock);
}

static void enqueue_key(dvnc_session *s, int keysym, int down) {
    pthread_mutex_lock(&s->queue_lock);
    if (s->key_count < KEY_QUEUE_CAP) {
        int tail = (s->key_head + s->key_count) % KEY_QUEUE_CAP;
        s->keys[tail].keysym = keysym;
        s->keys[tail].down = down;
        s->key_count++;
    } else {
        LOGE("key queue overflow, dropping keysym %d", keysym);
    }
    pthread_mutex_unlock(&s->queue_lock);
}

static void enqueue_cut_text(dvnc_session *s, const uint8_t *data, int len) {
    if (len < 0 || len > MAX_CUT_TEXT) return;
    char *copy = NULL;
    if (len > 0) {
        copy = (char *)malloc((size_t)len);
        if (!copy) return;
        memcpy(copy, data, (size_t)len);
    }
    pthread_mutex_lock(&s->queue_lock);
    free(s->clipboard_data);
    s->clipboard_data = copy;
    s->clipboard_len = len;
    s->clipboard_pending = 1;
    pthread_mutex_unlock(&s->queue_lock);
}

/* Sends at most one coalesced pointer event and every queued key event.
 * Returns FALSE if the socket died. */
static int pump_commands(dvnc_session *s, rfbClient *client) {
    int have_pointer = 0, px = 0, py = 0, mask = 0, key_count = 0;
    key_event keys[KEY_QUEUE_CAP];
    char *clip_data = NULL;
    int clip_len = -1;

    pthread_mutex_lock(&s->queue_lock);
    if (s->pointer_count > 0) {
        pointer_event *head = &s->pointers[s->pointer_head];
        have_pointer = 1;
        px = head->x;
        py = head->y;
        mask = head->mask;
        s->pointer_head = (s->pointer_head + 1) % POINTER_QUEUE_CAP;
        s->pointer_count--;
    }
    while (s->key_count > 0 && key_count < KEY_QUEUE_CAP) {
        keys[key_count++] = s->keys[s->key_head];
        s->key_head = (s->key_head + 1) % KEY_QUEUE_CAP;
        s->key_count--;
    }
    if (s->clipboard_pending) {
        clip_data = s->clipboard_data;
        clip_len = s->clipboard_len;
        s->clipboard_data = NULL;
        s->clipboard_pending = 0;
    }
    pthread_mutex_unlock(&s->queue_lock);

    if (!have_pointer && key_count == 0 && clip_len < 0) return TRUE;

    int ok = TRUE;
    pthread_mutex_lock(&s->send_lock);
    if (have_pointer && !SendPointerEvent(client, px, py, mask)) {
        ok = FALSE;
    }
    for (int i = 0; ok && i < key_count; i++) {
        if (!SendKeyEvent(client, (uint32_t)keys[i].keysym,
                          keys[i].down ? TRUE : FALSE)) {
            ok = FALSE;
        }
    }
    if (ok && clip_len >= 0) {
        char empty = '\0';
        if (!SendClientCutText(client, clip_data ? clip_data : &empty, clip_len)) {
            ok = FALSE;
        }
    }
    pthread_mutex_unlock(&s->send_lock);
    free(clip_data);
    return ok;
}

static void notify_security(dvnc_session *s, rfbClient *client) {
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

/* ---- Session thread ------------------------------------------------------- */

static void *session_thread(void *arg) {
    dvnc_session *s = (dvnc_session *)arg;
    JNIEnv *env = NULL;
    int attached = 0;
    rfbClient *client = NULL;
    int initialised = 0;

    pthread_setname_np(pthread_self(), "dvnc-rfb");
    tls_session = s;

    if ((*s->vm)->GetEnv(s->vm, (void **)&env, JNI_VERSION_1_6) == JNI_EDETACHED) {
        if ((*s->vm)->AttachCurrentThread(s->vm, &env, NULL) != JNI_OK) {
            LOGE("could not attach the VNC thread");
            goto done;
        }
        attached = 1;
    } else if (!env) {
        goto done;
    }

    client = rfbGetClient(8, 3, 4); /* 32 bpp, depth 24 */
    if (!client) {
        remember_error(s, "Could not allocate the RFB client");
        notify_error(s, DVNC_ERR_UNKNOWN, s->last_error);
        goto done;
    }
    s->client = client;

    client->GetPassword = cb_password;
    client->GetCredential = cb_credential;
    client->VerifyServerCertificate = cb_verify_certificate;
    client->ConfirmUnencryptedAuth = cb_confirm_unencrypted_transport;
    client->MallocFrameBuffer = cb_malloc_framebuffer;
    client->GotFrameBufferUpdate = cb_framebuffer_update;
    client->FinishedFrameBufferUpdate = cb_finished_update;
    client->GotCursorShape = cb_cursor_shape;
    client->GotXCutText = cb_cut_text;
    /* One colour layout everywhere: bytes R,G,B,X, wire-order little endian. */
    client->format.bigEndian = FALSE;
    client->connectTimeout = CONNECT_TIMEOUT_S;
    /* Bounds the join in disconnect() when a server stalls mid-message. */
    client->readTimeout = READ_TIMEOUT_S;
    client->appData.encodingsString = s->encodings;
    client->appData.enableJPEG = TRUE;
    client->appData.qualityLevel = s->jpeg_quality;
    client->appData.compressLevel = s->compress_level;
    client->appData.useRemoteCursor = TRUE;
    if (s->security_policy == DVNC_SECURITY_ONLY) {
        static const uint32_t encrypted_only[] = { rfbVeNCrypt, rfbTLS, 0 };
        SetClientAuthSchemes(client, encrypted_only, -1);
        client->requireEncryptedAuth = TRUE;
    } else if (s->security_policy == DVNC_SECURITY_PREFER) {
        client->preferEncryptedAuth = TRUE;
    }

    free(client->serverHost);
    client->serverHost = strdup(s->host);
    if (!client->serverHost) {
        remember_error(s, "Could not copy the server host name");
        notify_error(s, DVNC_ERR_UNKNOWN, s->last_error);
        rfbClientCleanup(client);
        client = NULL;
        s->client = NULL;
        goto done;
    }
    client->serverPort = s->port;

    if (atomic_load(&s->stop)) {
        rfbClientCleanup(client);
        client = NULL;
        s->client = NULL;
        goto done;
    }

    s->last_error[0] = '\0';
    s->last_log[0] = '\0';
    if (!rfbInitClient(client, NULL, NULL)) {
        /* rfbInitClient() calls rfbClientCleanup() and frees the client. */
        client = NULL;
        s->client = NULL;
        if (atomic_load(&s->stop)) goto done;
        char message[512];
        int kind = classify_connect_failure(s, message, sizeof(message));
        if (strncmp(message, "Could not connect", 18) == 0) {
            snprintf(s->last_error, sizeof(s->last_error),
                     "Could not connect to %s:%d (%s)", s->host, s->port, message);
        } else {
            snprintf(s->last_error, sizeof(s->last_error), "%s: %s", s->host, message);
        }
        notify_error(s, kind, message);
        goto done;
    }
    initialised = 1;
    notify_security(s, client);
    notify_connected(s);

    while (!atomic_load(&s->stop)) {
        if (!pump_commands(s, client)) {
            if (!atomic_load(&s->stop)) {
                remember_error(s, "The VNC connection was lost while sending an event");
                notify_error(s, DVNC_ERR_UNKNOWN, s->last_error);
            }
            break;
        }

        int ready = WaitForMessage(client, WAIT_TIMEOUT_US);
        if (ready < 0) {
            if (!atomic_load(&s->stop)) {
                remember_error(s, "The VNC connection failed");
                notify_error(s, DVNC_ERR_UNKNOWN, s->last_error);
            }
            break;
        }
        if (ready > 0 && !HandleRFBServerMessage(client)) {
            if (!atomic_load(&s->stop)) {
                remember_error(s, "The VNC server closed the connection");
                notify_error(s, DVNC_ERR_UNKNOWN, s->last_error);
            }
            break;
        }
    }

done:
    /* The framebuffer is ours; rfbClientCleanup() would leak it. */
    free(s->framebuffer);
    s->framebuffer = NULL;
    s->framebuffer_size = 0;
    s->fb_width = 0;
    s->fb_height = 0;
    if (client && initialised) {
        client->frameBuffer = NULL;
        rfbClientCleanup(client);
    }
    s->client = NULL;
    if (env) notify_disconnected(s);

    tls_session = NULL;
    if (attached) (*s->vm)->DetachCurrentThread(s->vm);
    return NULL;
}

/* ---- JNI entry points ----------------------------------------------------- */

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

    pthread_mutex_init(&s->queue_lock, NULL);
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
    int err = pthread_create(&s->thread, NULL, session_thread, s);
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
    enqueue_pointer(s, x, y, button_mask);
}

JNIEXPORT void JNICALL
Java_com_vittix_drishtivnc_core_NativeVnc_sendKey(JNIEnv *env, jclass clazz,
                                                  jlong handle, jint keysym,
                                                  jboolean down) {
    (void)env;
    (void)clazz;
    dvnc_session *s = (dvnc_session *)(intptr_t)handle;
    if (!s) return;
    enqueue_key(s, keysym, down ? 1 : 0);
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
        enqueue_cut_text(s, NULL, 0);
        return;
    }
    jbyte *bytes = (*env)->GetByteArrayElements(env, data, NULL);
    if (!bytes) return;
    enqueue_cut_text(s, (const uint8_t *)bytes, (int)len);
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
    pthread_mutex_destroy(&s->queue_lock);
    pthread_mutex_destroy(&s->send_lock);
    if (s->callbacks) (*env)->DeleteGlobalRef(env, s->callbacks);
    free(s->clipboard_data);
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
    if (x < 0 || y < 0 || x + w > s->fb_width || y + h > s->fb_height) return 0;

    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) return 0;
    if (info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) return 0;
    if (x + w > (jint)info.width || y + h > (jint)info.height) return 0;

    void *pixels = NULL;
    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) {
        return 0;
    }
    const uint8_t *src = s->framebuffer + ((size_t)y * s->fb_width + (size_t)x) * 4u;
    const size_t src_stride = (size_t)s->fb_width * 4u;
    uint8_t *dst = (uint8_t *)pixels + (size_t)y * info.stride + (size_t)x * 4u;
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
