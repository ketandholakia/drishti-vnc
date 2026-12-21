/* Pure framebuffer limit validation, checked allocation and dirty-rect
 * bounds helpers. Host-testable; no JNI or LibVNCClient dependency. */
#ifndef DVNC_FRAMEBUFFER_H
#define DVNC_FRAMEBUFFER_H

#include <stddef.h>
#include <stdint.h>

#include "vnc_limits.h"

typedef enum {
    DVNC_FB_OK = 0,
    DVNC_FB_ERR_DIMENSIONS,
    DVNC_FB_ERR_FORMAT,
    DVNC_FB_ERR_OVERSIZED,
    DVNC_FB_ERR_NO_MEMORY
} dvnc_fb_result;

typedef void *(*dvnc_alloc_fn)(size_t size);

/* Validates dimensions and pixel format with overflow-checked arithmetic and
 * writes the required byte count to *out_bytes on success. */
dvnc_fb_result dvnc_framebuffer_check(int width, int height, int bits_per_pixel,
                                      size_t *out_bytes);

/* Allocates a framebuffer after dvnc_framebuffer_check succeeds. Uses [alloc]
 * (or malloc when NULL) so callers and tests can inject allocation failure. */
uint8_t *dvnc_framebuffer_alloc_with(int width, int height, int bits_per_pixel,
                                     dvnc_alloc_fn alloc, size_t *out_size,
                                     dvnc_fb_result *out_result);

uint8_t *dvnc_framebuffer_alloc(int width, int height, int bits_per_pixel,
                                size_t *out_size, dvnc_fb_result *out_result);

/* Returns 1 when the rectangle lies fully inside a width x height frame. */
int dvnc_rect_in_bounds(int fb_width, int fb_height, int x, int y, int w, int h);

/* Computes the byte offset of (x, y) in a 4-bpp framebuffer and verifies the
 * whole rectangle fits in storage of storage_bytes. Returns 1 on success. */
int dvnc_rect_offset(int fb_width, int fb_height, int x, int y, int w, int h,
                     size_t storage_bytes, size_t *out_offset);

#endif /* DVNC_FRAMEBUFFER_H */
