/*
 * Error capture, LibVNCClient log redirection and connect-failure
 * classification. The text-only decision lives in vnc_classify.c so it is
 * host-testable; this file adds the socket probe when the text is inconclusive.
 */
#include "vnc_internal.h"

#include <errno.h>
#include <fcntl.h>
#include <netdb.h>
#include <poll.h>
#include <stdarg.h>
#include <stdio.h>
#include <string.h>
#include <sys/socket.h>
#include <unistd.h>

#include "vnc_classify.h"

__thread dvnc_session *tls_session = NULL;

void dvnc_remember_error(dvnc_session *s, const char *text) {
    if (!s || !text || !text[0]) return;
    dvnc_copy_sanitized(s->last_error, sizeof(s->last_error), text);
}

static void log_vprintf(int prio, const char *format, va_list ap) {
    va_list copy;
    va_copy(copy, ap);
    __android_log_vprint(prio, DVNC_LOG_TAG, format, ap);
    char buf[512];
    vsnprintf(buf, sizeof(buf), format, copy);
    if (tls_session) {
        dvnc_copy_sanitized(tls_session->last_log, sizeof(tls_session->last_log), buf);
        if (prio == ANDROID_LOG_ERROR) dvnc_remember_error(tls_session, buf);
    }
    va_end(copy);
}

void dvnc_log(const char *format, ...) {
    va_list ap;
    va_start(ap, format);
    log_vprintf(ANDROID_LOG_INFO, format, ap);
    va_end(ap);
}

void dvnc_log_error(const char *format, ...) {
    va_list ap;
    va_start(ap, format);
    log_vprintf(ANDROID_LOG_ERROR, format, ap);
    va_end(ap);
}

void dvnc_install_logging(void) {
    rfbClientLog = dvnc_log;
    rfbClientErr = dvnc_log_error;
}

/*
 * Reads the error text LibVNCClient logged, and probes the host only when the
 * message does not already say it was authentication.  The probe tells
 * "connection refused" apart from "host/port unreachable".
 */
int dvnc_classify_connect_failure(dvnc_session *s, char *message, size_t cap) {
    int kind = dvnc_classify_error_text(s->last_error, s->last_log, message, cap);
    if (kind >= 0) return kind;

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
