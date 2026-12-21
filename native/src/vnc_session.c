/*
 * Session thread: owns one rfbClient from connect to cleanup, drains the
 * command queue each iteration and reports errors back to Kotlin.
 */
#include "vnc_internal.h"

#include <stdio.h>
#include <stdlib.h>
#include <string.h>

void *dvnc_session_thread(void *arg) {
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
        dvnc_remember_error(s, "Could not allocate the RFB client");
        dvnc_notify_error(s, DVNC_ERR_UNKNOWN, s->last_error);
        goto done;
    }
    s->client = client;

    dvnc_install_callbacks(client);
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
        dvnc_remember_error(s, "Could not copy the server host name");
        dvnc_notify_error(s, DVNC_ERR_UNKNOWN, s->last_error);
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
        int kind = dvnc_classify_connect_failure(s, message, sizeof(message));
        if (strncmp(message, "Could not connect", 18) == 0) {
            snprintf(s->last_error, sizeof(s->last_error),
                     "Could not connect to %s:%d (%s)", s->host, s->port, message);
        } else {
            snprintf(s->last_error, sizeof(s->last_error), "%s: %s", s->host, message);
        }
        dvnc_notify_error(s, kind, message);
        goto done;
    }
    initialised = 1;
    dvnc_notify_security(s, client);
    dvnc_notify_connected(s);

    while (!atomic_load(&s->stop)) {
        if (!dvnc_pump_commands(s, client)) {
            if (!atomic_load(&s->stop)) {
                dvnc_remember_error(s, "The VNC connection was lost while sending an event");
                dvnc_notify_error(s, DVNC_ERR_UNKNOWN, s->last_error);
            }
            break;
        }

        int ready = WaitForMessage(client, WAIT_TIMEOUT_US);
        if (ready < 0) {
            if (!atomic_load(&s->stop)) {
                dvnc_remember_error(s, "The VNC connection failed");
                dvnc_notify_error(s, DVNC_ERR_UNKNOWN, s->last_error);
            }
            break;
        }
        if (ready > 0 && !HandleRFBServerMessage(client)) {
            if (!atomic_load(&s->stop)) {
                dvnc_remember_error(s, "The VNC server closed the connection");
                dvnc_notify_error(s, DVNC_ERR_UNKNOWN, s->last_error);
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
    if (env) dvnc_notify_disconnected(s);

    tls_session = NULL;
    if (attached) (*s->vm)->DetachCurrentThread(s->vm);
    return NULL;
}
