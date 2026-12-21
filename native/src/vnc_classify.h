/*
 * Pure error-text classification and sanitisation for the JNI bridge.
 * No Android, JNI or LibVNCClient dependencies: host-testable.
 */
#ifndef DVNC_CLASSIFY_H
#define DVNC_CLASSIFY_H

#include <stddef.h>

/* Copies text into dst, replacing CR/LF with spaces and always NUL-terminating. */
void dvnc_copy_sanitized(char *dst, size_t cap, const char *text);

/*
 * Classifies LibVNCClient log/error text without any network probe.
 * Returns a DVNC_ERR_* ordinal when the text is conclusive, or -1 when the
 * caller must probe the host to tell refused from unreachable.
 * Writes the sanitised message (first non-empty of last_error, last_log, or
 * "Could not connect") into message.
 */
int dvnc_classify_error_text(const char *last_error, const char *last_log,
                             char *message, size_t cap);

#endif /* DVNC_CLASSIFY_H */
