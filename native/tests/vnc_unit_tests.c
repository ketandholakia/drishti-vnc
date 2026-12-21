/* Host tests for the pure C command queue and error classification. */
#include <stdio.h>
#include <string.h>

#include "vnc_classify.h"
#include "vnc_errors.h"
#include "vnc_queue.h"

static int failures = 0;

#define CHECK(cond)                                                          \
    do {                                                                     \
        if (!(cond)) {                                                       \
            printf("FAIL %s:%d: %s\n", __FILE__, __LINE__, #cond);           \
            failures++;                                                      \
        }                                                                    \
    } while (0)

static void test_queue_empty(void) {
    dvnc_command_queue q;
    dvnc_queue_init(&q);
    dvnc_command_batch b;
    dvnc_queue_drain(&q, &b);
    CHECK(!b.have_pointer);
    CHECK(b.key_count == 0);
    CHECK(b.clipboard_len == -1);
    dvnc_batch_free(&b);
    dvnc_queue_destroy(&q);
}

static void test_queue_pointer_coalesces_same_mask(void) {
    dvnc_command_queue q;
    dvnc_queue_init(&q);
    CHECK(dvnc_queue_pointer(&q, 1, 1, 0));
    CHECK(dvnc_queue_pointer(&q, 2, 2, 0));
    CHECK(dvnc_queue_pointer(&q, 3, 3, 0));
    dvnc_command_batch b;
    dvnc_queue_drain(&q, &b);
    CHECK(b.have_pointer);
    CHECK(b.pointer_x == 3 && b.pointer_y == 3 && b.pointer_mask == 0);
    dvnc_batch_free(&b);
    dvnc_queue_drain(&q, &b);
    CHECK(!b.have_pointer);
    dvnc_batch_free(&b);
    dvnc_queue_destroy(&q);
}

static void test_queue_pointer_keeps_button_changes(void) {
    dvnc_command_queue q;
    dvnc_queue_init(&q);
    CHECK(dvnc_queue_pointer(&q, 10, 10, 1));
    CHECK(dvnc_queue_pointer(&q, 10, 10, 0));
    dvnc_command_batch b;
    /* Press and release are sent on consecutive iterations, never collapsed. */
    dvnc_queue_drain(&q, &b);
    CHECK(b.have_pointer && b.pointer_mask == 1);
    dvnc_batch_free(&b);
    dvnc_queue_drain(&q, &b);
    CHECK(b.have_pointer && b.pointer_mask == 0);
    dvnc_batch_free(&b);
    dvnc_queue_destroy(&q);
}

static void test_queue_pointer_overflow(void) {
    dvnc_command_queue q;
    dvnc_queue_init(&q);
    for (int i = 0; i < POINTER_QUEUE_CAP; i++) {
        CHECK(dvnc_queue_pointer(&q, i, i, (i % 2) ? 1 : 0));
    }
    CHECK(!dvnc_queue_pointer(&q, 99, 99, 3));
    CHECK(q.pointer_drops == 1);
    dvnc_queue_destroy(&q);
}

static void test_queue_keys_fifo(void) {
    dvnc_command_queue q;
    dvnc_queue_init(&q);
    CHECK(dvnc_queue_key(&q, 0x61, 1));
    CHECK(dvnc_queue_key(&q, 0x61, 0));
    CHECK(dvnc_queue_key(&q, 0x62, 1));
    dvnc_command_batch b;
    dvnc_queue_drain(&q, &b);
    CHECK(b.key_count == 3);
    CHECK(b.keys[0].keysym == 0x61 && b.keys[0].down == 1);
    CHECK(b.keys[1].keysym == 0x61 && b.keys[1].down == 0);
    CHECK(b.keys[2].keysym == 0x62 && b.keys[2].down == 1);
    dvnc_batch_free(&b);
    dvnc_queue_destroy(&q);
}

static void test_queue_key_overflow(void) {
    dvnc_command_queue q;
    dvnc_queue_init(&q);
    for (int i = 0; i < KEY_QUEUE_CAP; i++) {
        CHECK(dvnc_queue_key(&q, i, 1));
    }
    CHECK(!dvnc_queue_key(&q, 1, 0));
    CHECK(q.key_drops == 1);
    dvnc_queue_destroy(&q);
}

static void test_queue_cut_text_newest_wins(void) {
    dvnc_command_queue q;
    dvnc_queue_init(&q);
    CHECK(dvnc_queue_cut_text(&q, "old", 3));
    CHECK(dvnc_queue_cut_text(&q, "new!", 4));
    dvnc_command_batch b;
    dvnc_queue_drain(&q, &b);
    CHECK(b.clipboard_len == 4);
    CHECK(b.clipboard_data && memcmp(b.clipboard_data, "new!", 4) == 0);
    dvnc_batch_free(&b);
    dvnc_queue_drain(&q, &b);
    CHECK(b.clipboard_len == -1);
    dvnc_batch_free(&b);
    CHECK(!dvnc_queue_cut_text(&q, "x", -1));
    CHECK(!dvnc_queue_cut_text(&q, "x", MAX_CUT_TEXT + 1));
    dvnc_queue_destroy(&q);
}

static void test_classify_text(void) {
    char msg[128];
    CHECK(dvnc_classify_error_text("Authentication failed", "", msg, sizeof(msg)) ==
          DVNC_ERR_AUTH_FAILED);
    CHECK(dvnc_classify_error_text("Encryption is required", "", msg, sizeof(msg)) ==
          DVNC_ERR_ENCRYPTION_REQUIRED);
    CHECK(dvnc_classify_error_text("", "TLS handshake failed", msg, sizeof(msg)) ==
          DVNC_ERR_TLS_FAILED);
    CHECK(dvnc_classify_error_text("", "unknown authentication scheme", msg,
                                   sizeof(msg)) == DVNC_ERR_PROTOCOL);
    CHECK(dvnc_classify_error_text("", "", msg, sizeof(msg)) == -1);
    CHECK(strcmp(msg, "Could not connect") == 0);
    CHECK(dvnc_classify_error_text("line1\nline2", "", msg, sizeof(msg)) == -1);
    CHECK(strcmp(msg, "line1 line2") == 0);
}

int main(void) {
    test_queue_empty();
    test_queue_pointer_coalesces_same_mask();
    test_queue_pointer_keeps_button_changes();
    test_queue_pointer_overflow();
    test_queue_keys_fifo();
    test_queue_key_overflow();
    test_queue_cut_text_newest_wins();
    test_classify_text();
    if (failures) {
        printf("vnc_unit_tests: %d failure(s)\n", failures);
        return 1;
    }
    printf("vnc_unit_tests: PASS\n");
    return 0;
}
