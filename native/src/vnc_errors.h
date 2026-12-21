/* Error ordinals and logging helpers for the JNI bridge. */
#ifndef DVNC_ERRORS_H
#define DVNC_ERRORS_H

#include <stddef.h>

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

#define DVNC_LOG_TAG "DrishtiVnc"

struct dvnc_session;

void dvnc_install_logging(void);
void dvnc_remember_error(struct dvnc_session *s, const char *text);

void dvnc_log(const char *format, ...);
void dvnc_log_error(const char *format, ...);

#endif /* DVNC_ERRORS_H */
