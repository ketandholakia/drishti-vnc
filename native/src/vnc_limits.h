/* Framebuffer resource limits. Must match
 * com.vittix.drishtivnc.core.FramebufferLimits; parity is verified by
 * SessionContractsTest / FramebufferLimitsParityTest. */
#ifndef DVNC_LIMITS_H
#define DVNC_LIMITS_H

#define DVNC_FB_MAX_DIMENSION 4096
#define DVNC_FB_MAX_PIXELS 8294400LL
#define DVNC_FB_BYTES_PER_PIXEL 4LL
#define DVNC_FB_MAX_NATIVE_BYTES (DVNC_FB_MAX_PIXELS * DVNC_FB_BYTES_PER_PIXEL)
#define DVNC_FB_MAX_BITMAP_BYTES (DVNC_FB_MAX_PIXELS * DVNC_FB_BYTES_PER_PIXEL)
#define DVNC_FB_MAX_COMBINED_BYTES (DVNC_FB_MAX_NATIVE_BYTES + DVNC_FB_MAX_BITMAP_BYTES)
#define DVNC_FB_MAX_RESIZE_PEAK_BYTES (DVNC_FB_MAX_NATIVE_BYTES * 3LL)

#endif /* DVNC_LIMITS_H */
