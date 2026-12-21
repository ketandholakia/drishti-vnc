#include "vnc_queue.h"

#include <stdlib.h>
#include <string.h>

void dvnc_queue_init(dvnc_command_queue *q) {
    memset(q, 0, sizeof(*q));
    pthread_mutex_init(&q->lock, NULL);
}

void dvnc_queue_destroy(dvnc_command_queue *q) {
    free(q->clipboard_data);
    q->clipboard_data = NULL;
    q->clipboard_len = 0;
    q->clipboard_pending = 0;
    pthread_mutex_destroy(&q->lock);
}

int dvnc_queue_pointer(dvnc_command_queue *q, int x, int y, int mask) {
    pthread_mutex_lock(&q->lock);
    if (q->pointer_count > 0) {
        dvnc_pointer_event *last =
            &q->pointers[(q->pointer_head + q->pointer_count - 1) % POINTER_QUEUE_CAP];
        if (last->mask == mask) {
            /* Same button state: pure motion, so the newest point wins. */
            last->x = x;
            last->y = y;
            pthread_mutex_unlock(&q->lock);
            return 1;
        }
    }
    int ok = 1;
    if (q->pointer_count < POINTER_QUEUE_CAP) {
        dvnc_pointer_event *slot =
            &q->pointers[(q->pointer_head + q->pointer_count) % POINTER_QUEUE_CAP];
        slot->x = x;
        slot->y = y;
        slot->mask = mask;
        q->pointer_count++;
    } else {
        q->pointer_drops++;
        ok = 0;
    }
    pthread_mutex_unlock(&q->lock);
    return ok;
}

int dvnc_queue_key(dvnc_command_queue *q, int keysym, int down) {
    pthread_mutex_lock(&q->lock);
    int ok = 1;
    if (q->key_count < KEY_QUEUE_CAP) {
        int tail = (q->key_head + q->key_count) % KEY_QUEUE_CAP;
        q->keys[tail].keysym = keysym;
        q->keys[tail].down = down;
        q->key_count++;
    } else {
        q->key_drops++;
        ok = 0;
    }
    pthread_mutex_unlock(&q->lock);
    return ok;
}

int dvnc_queue_cut_text(dvnc_command_queue *q, const char *data, int len) {
    if (len < 0 || len > MAX_CUT_TEXT) return 0;
    if (len > 0 && !data) return 0;
    char *copy = NULL;
    if (len > 0) {
        copy = (char *)malloc((size_t)len);
        if (!copy) return 0;
        memcpy(copy, data, (size_t)len);
    }
    pthread_mutex_lock(&q->lock);
    free(q->clipboard_data);
    q->clipboard_data = copy;
    q->clipboard_len = len;
    q->clipboard_pending = 1;
    pthread_mutex_unlock(&q->lock);
    return 1;
}

void dvnc_queue_drain(dvnc_command_queue *q, dvnc_command_batch *out) {
    memset(out, 0, sizeof(*out));
    out->clipboard_len = -1;

    pthread_mutex_lock(&q->lock);
    if (q->pointer_count > 0) {
        dvnc_pointer_event *head = &q->pointers[q->pointer_head];
        out->have_pointer = 1;
        out->pointer_x = head->x;
        out->pointer_y = head->y;
        out->pointer_mask = head->mask;
        q->pointer_head = (q->pointer_head + 1) % POINTER_QUEUE_CAP;
        q->pointer_count--;
    }
    while (q->key_count > 0 && out->key_count < KEY_QUEUE_CAP) {
        out->keys[out->key_count++] = q->keys[q->key_head];
        q->key_head = (q->key_head + 1) % KEY_QUEUE_CAP;
        q->key_count--;
    }
    if (q->clipboard_pending) {
        out->clipboard_data = q->clipboard_data;
        out->clipboard_len = q->clipboard_len;
        q->clipboard_data = NULL;
        q->clipboard_pending = 0;
    }
    pthread_mutex_unlock(&q->lock);
}

void dvnc_batch_free(dvnc_command_batch *batch) {
    free(batch->clipboard_data);
    batch->clipboard_data = NULL;
}
