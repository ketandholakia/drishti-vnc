# DV-05 CP-7 Framebuffer Limits (DV-RISK-005)

## Selected policy

The limits are defined once in `vnc-core/src/main/java/com/vittix/drishtivnc/core/FramebufferLimits.kt`
and mirrored in `native/src/vnc_limits.h`. `FramebufferLimitsTest.cp7F14_nativeAndKotlinPolicyParity`
parses the C header and asserts every value matches, so the two definitions cannot drift silently.

| Limit | Value | Basis |
|---|---|---|
| Maximum width | 4096 px | Covers every desktop width through 4K UHD and DCI-4K width |
| Maximum height | 4096 px | Covers 4K UHD height and portrait desktops within the pixel budget |
| Maximum pixels | 8,294,400 | Exactly 3840 x 2160 (4K UHD) |
| Bytes per pixel | 4 | LibVNCClient 32-bpp format / Android `ARGB_8888` |
| Maximum native framebuffer | 33,177,600 bytes (31.65 MiB) | pixels x 4 |
| Maximum Android Bitmap | 33,177,600 bytes (31.65 MiB) | pixels x 4 |
| Maximum combined steady state | 66,355,200 bytes (63.29 MiB) | native + Bitmap |
| Maximum resize peak | 99,532,800 bytes (94.92 MiB) | old native + replacement native + Bitmap |

Accepted resolutions include 320x240, 800x600, 1280x720, 1920x1080, 2560x1440 and 3840x2160.
4096x2160 (DCI 4K) is rejected because its 8,847,360 pixels exceed the 4K UHD budget; the
error message names the pixel limit. Supported desktops at the maximum width are 4096 x 2025.

### DCI-4K and ultrawide limitations

The limits are a deliberate conservative policy (4K UHD, 3840 x 2160, as the largest
supported desktop). Desktops outside that envelope are rejected with a clear policy error
and the session terminates; they are not clamped or silently scaled.

| Resolution | Pixels | Outcome |
|---|---|---|
| 3840 x 2160 (4K UHD) | 8,294,400 | Accepted (policy maximum) |
| 4096 x 2160 (DCI-4K) | 8,847,360 | Rejected: pixel budget exceeded |
| 4096 x 2025 | 8,294,400 | Accepted (widest accepted at max width) |
| 3440 x 1440 (ultrawide) | 4,953,600 | Accepted |
| 3840 x 1600 (ultrawide) | 6,144,000 | Accepted |
| 3840 x 2400 | 9,216,000 | Rejected: pixel budget exceeded |
| 5120 x 1440 (super-ultrawide) | 7,372,800 | Rejected: width exceeds 4096 |
| 5120 x 2160 | 11,059,200 | Rejected: width and pixel budget exceeded |
| 7680 x 4320 (8K) | 33,177,600 | Rejected: width, height and pixel budget exceeded |

Raising the limits later requires changing both `FramebufferLimits.kt` and `vnc_limits.h`
together (the parity test enforces this) and revisiting `DV05_CP7_MEMORY_BUDGET.md`.

## Validation and arithmetic

- Kotlin `FramebufferLimits.validate` rejects non-positive dimensions, dimensions above
  `MAX_DIMENSION`, and `width * height` / `pixels * 4` in `Long` arithmetic before any allocation.
- C `dvnc_framebuffer_check` uses `long long` and `SIZE_MAX` checks with identical rules and
  returns `DVNC_FB_ERR_DIMENSIONS`, `DVNC_FB_ERR_FORMAT` or `DVNC_FB_ERR_OVERSIZED`.
- Pixel format must be 32 bits per pixel (4 bytes per pixel); any other format is rejected
  before allocation.
- Dirty rectangles go through `FramebufferLimits.validateRect` (Kotlin) and
  `dvnc_rect_in_bounds` / `dvnc_rect_offset` (C), both using widened arithmetic so
  `x + w` / `y + h` cannot wrap.

## Compatibility assumptions

- 32 bpp ARGB8888 is the only pixel format the Android renderer accepts; 4K UHD is the
  largest documented supported desktop.
- The resize peak allows a replacement allocation to exist briefly beside the old frames.
  A device that cannot satisfy the peak allocation fails the resize cleanly and terminates
  the session (see `DV05_CP7_MEMORY_BUDGET.md`).
