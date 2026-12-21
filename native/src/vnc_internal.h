/*
 * Shared definitions for the native VNC bridge. One dvnc_session == one
 * rfbClient == one native thread; see vnc_jni.c for the threading contract.
 */
#ifndef DVNC_INTERNAL_H
#define DVNC_INTERNAL_H

#include <jni.h>

#include <android/bitmap.h>
#include <android/log.h>
#include <pthread.h>
#include <stdatomic.h>
#include <stddef.h>
#include <stdint.h>

#include <rfb/rfbclient.h>

#include "vnc_errors.h"
#include "vnc_framebuffer.h"
#include "vnc_limits.h"
#include "vnc_queue.h"

#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, DVNC_LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, DVNC_LOG_TAG, __VA_ARGS__)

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

/* Set while LibVNCClient callbacks run on the session thread. */
extern __thread struct dvnc_session *tls_session;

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

    dvnc_command_queue queue;
    pthread_mutex_t send_lock;

    /* Owned by the session thread once it starts. */
    rfbClient *client;
    uint8_t *framebuffer;
    size_t framebuffer_size;
    int fb_width;
    int fb_height;

    char last_error[512];
    char last_log[512];
} dvnc_session;

/* vnc_errors.c */
int dvnc_classify_connect_failure(dvnc_session *s, char *message, size_t cap);

/* vnc_commands.c */
int dvnc_enqueue_pointer(dvnc_session *s, int x, int y, int mask);
int dvnc_enqueue_key(dvnc_session *s, int keysym, int down);
int dvnc_enqueue_cut_text(dvnc_session *s, const char *data, int len);
int dvnc_pump_commands(dvnc_session *s, rfbClient *client);

/* vnc_callbacks.c */
void dvnc_install_callbacks(rfbClient *client);
void dvnc_notify_security(dvnc_session *s, rfbClient *client);
void dvnc_notify_connected(dvnc_session *s);
void dvnc_notify_error(dvnc_session *s, int kind, const char *message);
void dvnc_notify_disconnected(dvnc_session *s);

/* vnc_session.c */
void *dvnc_session_thread(void *arg);

#endif /* DVNC_INTERNAL_H */
