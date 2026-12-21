/* Host tests for the framebuffer limit policy, checked allocation and
 * dirty-rectangle bounds helpers (DV-05 CP-7). */
#include <limits.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include "vnc_framebuffer.h"
#include "vnc_limits.h"

static int failures = 0;

#define CHECK(cond)                                                              \
    do {                                                                         \
        if (!(cond)) {                                                           \
            printf("FAIL %s:%d: %s\n", __FILE__, __LINE__, #cond);               \
            failures++;                                                          \
        }                                                                        \
    } while (0)

static int alloc_calls = 0;
static int alloc_fail_at = -1;

static void *counting_alloc(size_t size) {
    alloc_calls++;
    if (alloc_fail_at >= 0 && alloc_calls == alloc_fail_at) return NULL;
    return malloc(size);
}

static void *always_fail(size_t size) {
    (void)size;
    return NULL;
}

static void test_limits_macros(void) {
    CHECK(DVNC_FB_MAX_DIMENSION == 4096);
    CHECK(DVNC_FB_MAX_PIXELS == 8294400LL);
    CHECK(DVNC_FB_BYTES_PER_PIXEL == 4LL);
    CHECK(DVNC_FB_MAX_NATIVE_BYTES == 33177600LL);
    CHECK(DVNC_FB_MAX_BITMAP_BYTES == 33177600LL);
    CHECK(DVNC_FB_MAX_COMBINED_BYTES == 66355200LL);
    CHECK(DVNC_FB_MAX_RESIZE_PEAK_BYTES == 99532800LL);
}

static void test_valid_dimensions(void) {
    size_t bytes = 0;
    CHECK(dvnc_framebuffer_check(320, 240, 32, &bytes) == DVNC_FB_OK);
    CHECK(bytes == 320u * 240u * 4u);

    CHECK(dvnc_framebuffer_check(1280, 720, 32, &bytes) == DVNC_FB_OK);
    CHECK(bytes == 1280u * 720u * 4u);

    CHECK(dvnc_framebuffer_check(1920, 1080, 32, &bytes) == DVNC_FB_OK);
    CHECK(bytes == 1920u * 1080u * 4u);

    CHECK(dvnc_framebuffer_check(2560, 1440, 32, &bytes) == DVNC_FB_OK);
    CHECK(bytes == 2560u * 1440u * 4u);

    CHECK(dvnc_framebuffer_check(3840, 2160, 32, &bytes) == DVNC_FB_OK);
    CHECK(bytes == 8294400u * 4u);

    /* Maximum supported width at a height inside the pixel budget. */
    CHECK(dvnc_framebuffer_check(DVNC_FB_MAX_DIMENSION, 2025, 32, &bytes) == DVNC_FB_OK);
    CHECK(dvnc_framebuffer_check(2025, DVNC_FB_MAX_DIMENSION, 32, &bytes) == DVNC_FB_OK);
}

static void test_invalid_dimensions(void) {
    size_t bytes = 777;
    CHECK(dvnc_framebuffer_check(0, 100, 32, &bytes) == DVNC_FB_ERR_DIMENSIONS);
    CHECK(dvnc_framebuffer_check(100, 0, 32, &bytes) == DVNC_FB_ERR_DIMENSIONS);
    CHECK(dvnc_framebuffer_check(-1, 100, 32, &bytes) == DVNC_FB_ERR_DIMENSIONS);
    CHECK(dvnc_framebuffer_check(100, -1, 32, &bytes) == DVNC_FB_ERR_DIMENSIONS);
    CHECK(bytes == 777);
}

static void test_oversized_dimensions(void) {
    size_t bytes = 0;
    CHECK(dvnc_framebuffer_check(DVNC_FB_MAX_DIMENSION + 1, 1080, 32, &bytes) ==
          DVNC_FB_ERR_OVERSIZED);
    CHECK(dvnc_framebuffer_check(1920, DVNC_FB_MAX_DIMENSION + 1, 32, &bytes) ==
          DVNC_FB_ERR_OVERSIZED);
    CHECK(dvnc_framebuffer_check(3000, 3000, 32, &bytes) == DVNC_FB_ERR_OVERSIZED);
    CHECK(dvnc_framebuffer_check(4096, 2160, 32, &bytes) == DVNC_FB_ERR_OVERSIZED);
    CHECK(dvnc_framebuffer_check(INT_MAX, INT_MAX, 32, &bytes) == DVNC_FB_ERR_OVERSIZED);
    CHECK(dvnc_framebuffer_check(65536, 65536, 32, &bytes) == DVNC_FB_ERR_OVERSIZED);
}

static void test_format(void) {
    size_t bytes = 0;
    CHECK(dvnc_framebuffer_check(640, 480, 16, &bytes) == DVNC_FB_ERR_FORMAT);
    CHECK(dvnc_framebuffer_check(640, 480, 24, &bytes) == DVNC_FB_ERR_FORMAT);
    CHECK(dvnc_framebuffer_check(640, 480, 8, &bytes) == DVNC_FB_ERR_FORMAT);
}

static void test_allocation_and_failure(void) {
    size_t size = 0;
    dvnc_fb_result result = DVNC_FB_OK;
    uint8_t *buf = dvnc_framebuffer_alloc_with(640, 480, 32, counting_alloc,
                                               &size, &result);
    CHECK(buf != NULL);
    CHECK(result == DVNC_FB_OK);
    CHECK(size == 640u * 480u * 4u);
    if (buf) {
        memset(buf, 0xAB, size);
        CHECK(buf[size - 1] == 0xAB);
    }
    free(buf);

    alloc_calls = 0;
    alloc_fail_at = 1;
    size = 0;
    result = DVNC_FB_OK;
    buf = dvnc_framebuffer_alloc_with(640, 480, 32, counting_alloc, &size, &result);
    CHECK(buf == NULL);
    CHECK(result == DVNC_FB_ERR_NO_MEMORY);
    CHECK(size == 0);

    /* Validation failures must never invoke the allocator. */
    alloc_calls = 0;
    alloc_fail_at = -1;
    buf = dvnc_framebuffer_alloc_with(0, 480, 32, counting_alloc, &size, &result);
    CHECK(buf == NULL);
    CHECK(result == DVNC_FB_ERR_DIMENSIONS);
    CHECK(alloc_calls == 0);

    buf = dvnc_framebuffer_alloc_with(5000, 100, 32, counting_alloc, &size, &result);
    CHECK(buf == NULL);
    CHECK(result == DVNC_FB_ERR_OVERSIZED);
    CHECK(alloc_calls == 0);

    buf = dvnc_framebuffer_alloc_with(640, 480, 16, counting_alloc, &size, &result);
    CHECK(buf == NULL);
    CHECK(result == DVNC_FB_ERR_FORMAT);
    CHECK(alloc_calls == 0);

    buf = dvnc_framebuffer_alloc_with(640, 480, 32, always_fail, &size, &result);
    CHECK(buf == NULL);
    CHECK(result == DVNC_FB_ERR_NO_MEMORY);
}

static void test_rect_bounds(void) {
    CHECK(dvnc_rect_in_bounds(100, 50, 0, 0, 100, 50));
    CHECK(dvnc_rect_in_bounds(100, 50, 0, 0, 1, 1));
    /* Rectangle at the final valid pixel. */
    CHECK(dvnc_rect_in_bounds(100, 50, 99, 49, 1, 1));
    /* One past the final pixel on either axis is rejected. */
    CHECK(!dvnc_rect_in_bounds(100, 50, 100, 49, 1, 1));
    CHECK(!dvnc_rect_in_bounds(100, 50, 99, 50, 1, 1));
    CHECK(!dvnc_rect_in_bounds(100, 50, -1, 0, 1, 1));
    CHECK(!dvnc_rect_in_bounds(100, 50, 0, -1, 1, 1));
    CHECK(!dvnc_rect_in_bounds(100, 50, 0, 0, 0, 1));
    CHECK(!dvnc_rect_in_bounds(100, 50, 0, 0, 1, 0));
    CHECK(!dvnc_rect_in_bounds(100, 50, 0, 0, -5, 1));
    /* Overflowing sums must not wrap into bounds. */
    CHECK(!dvnc_rect_in_bounds(100, 50, INT_MAX, 0, 1, 1));
    CHECK(!dvnc_rect_in_bounds(100, 50, 10, 0, INT_MAX, 1));
    CHECK(!dvnc_rect_in_bounds(100, 50, 10, 10, INT_MAX, INT_MAX));
}

static void test_rect_offset(void) {
    size_t offset = 999;
    const int w = 100, h = 50;
    size_t storage = (size_t)w * h * 4u;
    CHECK(dvnc_rect_offset(w, h, 0, 0, w, h, storage, &offset));
    CHECK(offset == 0);
    CHECK(dvnc_rect_offset(w, h, 99, 49, 1, 1, storage, &offset));
    CHECK(offset == ((size_t)49 * w + 99) * 4u);
    CHECK(dvnc_rect_offset(w, h, 10, 20, 5, 6, storage, &offset));
    CHECK(offset == ((size_t)20 * w + 10) * 4u);
    CHECK(!dvnc_rect_offset(w, h, 100, 0, 1, 1, storage, &offset));
    CHECK(!dvnc_rect_offset(w, h, 0, 0, w, h, storage - 1u, &offset));
    CHECK(!dvnc_rect_offset(0, 0, 0, 0, 1, 1, storage, &offset));
}

int main(void) {
    test_limits_macros();
    test_valid_dimensions();
    test_invalid_dimensions();
    test_oversized_dimensions();
    test_format();
    test_allocation_and_failure();
    test_rect_bounds();
    test_rect_offset();
    if (failures != 0) {
        printf("vnc_framebuffer_tests: %d FAILURE(S)\n", failures);
        return 1;
    }
    printf("vnc_framebuffer_tests: PASS\n");
    return 0;
}
