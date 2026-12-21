/*
 * Command pump: drains the thread-safe queue (vnc_queue.c) and sends the
 * batch through LibVNCClient under send_lock. The trace order is one
 * coalesced pointer event, every queued key event, then pending cut text.
 */
#include "vnc_internal.h"

#include <stdlib.h>
#include <string.h>

int dvnc_enqueue_pointer(dvnc_session *s, int x, int y, int mask) {
    int ok = dvnc_queue_pointer(&s->queue, x, y, mask);
    if (!ok) LOGE("pointer queue overflow, dropping button state %d", mask);
    return ok;
}

int dvnc_enqueue_key(dvnc_session *s, int keysym, int down) {
    int ok = dvnc_queue_key(&s->queue, keysym, down);
    if (!ok) LOGE("key queue overflow, dropping keysym %d", keysym);
    return ok;
}

int dvnc_enqueue_cut_text(dvnc_session *s, const char *data, int len) {
    return dvnc_queue_cut_text(&s->queue, data, len);
}

/* Sends at most one coalesced pointer event and every queued key event.
 * Returns FALSE if the socket died. */
int dvnc_pump_commands(dvnc_session *s, rfbClient *client) {
    dvnc_command_batch batch;
    dvnc_queue_drain(&s->queue, &batch);

    if (!batch.have_pointer && batch.key_count == 0 && batch.clipboard_len < 0) {
        dvnc_batch_free(&batch);
        return TRUE;
    }

    int ok = TRUE;
    pthread_mutex_lock(&s->send_lock);
    if (batch.have_pointer &&
        !SendPointerEvent(client, batch.pointer_x, batch.pointer_y, batch.pointer_mask)) {
        ok = FALSE;
    }
    for (int i = 0; ok && i < batch.key_count; i++) {
        if (!SendKeyEvent(client, (uint32_t)batch.keys[i].keysym,
                          batch.keys[i].down ? TRUE : FALSE)) {
            ok = FALSE;
        }
    }
    if (ok && batch.clipboard_len >= 0) {
        char empty = '\0';
        if (!SendClientCutText(client, batch.clipboard_data ? batch.clipboard_data : &empty,
                               batch.clipboard_len)) {
            ok = FALSE;
        }
    }
    pthread_mutex_unlock(&s->send_lock);
    dvnc_batch_free(&batch);
    return ok;
}
