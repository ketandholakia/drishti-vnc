/*
 * Thread-safe command queue shared between Kotlin threads (enqueue) and the
 * LibVNCClient session thread (drain). Pure C: no Android, JNI or LibVNCClient
 * dependencies, so it is exercised directly by the host test binary.
 *
 * Pointer motion coalesces while the button mask is unchanged; a button-state
 * change is always preserved as its own event. Key events are FIFO. The cut
 * text slot holds only the newest pending text.
 */
#ifndef DVNC_QUEUE_H
#define DVNC_QUEUE_H

#include <pthread.h>
#include <stddef.h>
#include <stdint.h>

#define MAX_CUT_TEXT (1 << 20)
#define KEY_QUEUE_CAP 128
#define POINTER_QUEUE_CAP 8

typedef struct {
    int keysym;
    int down;
} dvnc_key_event;

typedef struct {
    int x;
    int y;
    int mask;
} dvnc_pointer_event;

typedef struct {
    pthread_mutex_t lock;
    dvnc_pointer_event pointers[POINTER_QUEUE_CAP];
    int pointer_head;
    int pointer_count;
    dvnc_key_event keys[KEY_QUEUE_CAP];
    int key_head;
    int key_count;
    char *clipboard_data;
    int clipboard_len;
    int clipboard_pending;
    unsigned long pointer_drops;
    unsigned long key_drops;
} dvnc_command_queue;

/* Snapshot drained by the session thread for one send iteration. */
typedef struct {
    int have_pointer;
    int pointer_x;
    int pointer_y;
    int pointer_mask;
    int key_count;
    dvnc_key_event keys[KEY_QUEUE_CAP];
    char *clipboard_data; /* owned by the batch until dvnc_batch_free() */
    int clipboard_len;    /* -1 when no cut text is pending */
} dvnc_command_batch;

void dvnc_queue_init(dvnc_command_queue *q);
void dvnc_queue_destroy(dvnc_command_queue *q);

/* Returns 1 when accepted/coalesced, 0 when the queue overflowed. */
int dvnc_queue_pointer(dvnc_command_queue *q, int x, int y, int mask);
int dvnc_queue_key(dvnc_command_queue *q, int keysym, int down);
int dvnc_queue_cut_text(dvnc_command_queue *q, const char *data, int len);

void dvnc_queue_drain(dvnc_command_queue *q, dvnc_command_batch *out);
void dvnc_batch_free(dvnc_command_batch *batch);

#endif /* DVNC_QUEUE_H */
