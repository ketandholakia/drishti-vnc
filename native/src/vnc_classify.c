#include "vnc_classify.h"

#include <ctype.h>
#include <string.h>

#include "vnc_errors.h"

void dvnc_copy_sanitized(char *dst, size_t cap, const char *text) {
    if (!dst || cap == 0 || !text) return;
    size_t i = 0;
    for (; text[i] && i + 1 < cap; i++) {
        char c = text[i];
        dst[i] = (c == '\n' || c == '\r') ? ' ' : c;
    }
    dst[i] = '\0';
}

int dvnc_classify_error_text(const char *last_error, const char *last_log,
                             char *message, size_t cap) {
    char lower[1024];
    size_t n = 0;
    const char *parts[2] = { last_error ? last_error : "", last_log ? last_log : "" };
    lower[0] = '\0';
    for (int k = 0; k < 2; k++) {
        for (size_t i = 0; parts[k][i] && n + 1 < sizeof(lower); i++) {
            lower[n++] = (char)tolower((unsigned char)parts[k][i]);
        }
        if (n + 1 < sizeof(lower)) lower[n++] = ' ';
    }
    lower[n] = '\0';

    const char *text = (last_error && last_error[0]) ? last_error :
                       (last_log && last_log[0]) ? last_log : "Could not connect";
    dvnc_copy_sanitized(message, cap, text);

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
    return -1;
}
