#include "vnc_framebuffer.h"

#include <limits.h>
#include <stdlib.h>

dvnc_fb_result dvnc_framebuffer_check(int width, int height, int bits_per_pixel,
                                      size_t *out_bytes) {
    if (width <= 0 || height <= 0) return DVNC_FB_ERR_DIMENSIONS;
    if (bits_per_pixel != 32) return DVNC_FB_ERR_FORMAT;
    if (width > DVNC_FB_MAX_DIMENSION || height > DVNC_FB_MAX_DIMENSION) {
        return DVNC_FB_ERR_OVERSIZED;
    }
    long long pixels = (long long)width * (long long)height;
    if (pixels <= 0 || pixels > DVNC_FB_MAX_PIXELS) return DVNC_FB_ERR_OVERSIZED;
    long long bytes = pixels * DVNC_FB_BYTES_PER_PIXEL;
    if (bytes <= 0 || bytes > DVNC_FB_MAX_NATIVE_BYTES) return DVNC_FB_ERR_OVERSIZED;
    if ((unsigned long long)bytes > (unsigned long long)SIZE_MAX) return DVNC_FB_ERR_OVERSIZED;
    if (out_bytes) *out_bytes = (size_t)bytes;
    return DVNC_FB_OK;
}

uint8_t *dvnc_framebuffer_alloc_with(int width, int height, int bits_per_pixel,
                                     dvnc_alloc_fn alloc, size_t *out_size,
                                     dvnc_fb_result *out_result) {
    size_t bytes = 0;
    dvnc_fb_result result = dvnc_framebuffer_check(width, height, bits_per_pixel, &bytes);
    if (result != DVNC_FB_OK) {
        if (out_result) *out_result = result;
        return NULL;
    }
    void *buffer = alloc ? alloc(bytes) : malloc(bytes);
    if (!buffer) {
        if (out_result) *out_result = DVNC_FB_ERR_NO_MEMORY;
        return NULL;
    }
    if (out_size) *out_size = bytes;
    if (out_result) *out_result = DVNC_FB_OK;
    return (uint8_t *)buffer;
}

uint8_t *dvnc_framebuffer_alloc(int width, int height, int bits_per_pixel,
                                size_t *out_size, dvnc_fb_result *out_result) {
    return dvnc_framebuffer_alloc_with(width, height, bits_per_pixel, NULL,
                                       out_size, out_result);
}

int dvnc_rect_in_bounds(int fb_width, int fb_height, int x, int y, int w, int h) {
    if (fb_width <= 0 || fb_height <= 0) return 0;
    if (x < 0 || y < 0 || w <= 0 || h <= 0) return 0;
    long long right = (long long)x + (long long)w;
    long long bottom = (long long)y + (long long)h;
    if (right > (long long)fb_width || bottom > (long long)fb_height) return 0;
    return 1;
}

int dvnc_rect_offset(int fb_width, int fb_height, int x, int y, int w, int h,
                     size_t storage_bytes, size_t *out_offset) {
    if (!dvnc_rect_in_bounds(fb_width, fb_height, x, y, w, h)) return 0;
    long long width = (long long)fb_width;
    long long height = (long long)fb_height;
    long long pixels = width * height;
    if (pixels <= 0 || pixels > DVNC_FB_MAX_PIXELS) return 0;
    long long bytes = pixels * DVNC_FB_BYTES_PER_PIXEL;
    if (bytes <= 0 || (unsigned long long)bytes > (unsigned long long)storage_bytes) return 0;
    long long offset = ((long long)y * width + (long long)x) * DVNC_FB_BYTES_PER_PIXEL;
    long long last = ((long long)(y + h - 1) * width + (long long)(x + w - 1)) *
                         DVNC_FB_BYTES_PER_PIXEL +
                     (DVNC_FB_BYTES_PER_PIXEL - 1);
    if (offset < 0 || last < offset || last >= bytes) return 0;
    if (out_offset) *out_offset = (size_t)offset;
    return 1;
}
