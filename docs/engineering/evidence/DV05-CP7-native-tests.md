# DV-05 CP-7 — Native C Test Results

Date: 2026-12-21 · Final tree verified by `bash scripts/verify-host.sh --fresh` (exit 0).

| Suite | Source | Test functions | Result |
|---|---|---|---|
| `vnc_unit_tests` | `native/tests/vnc_unit_tests.c` | 8 | PASS |
| `vnc_framebuffer_tests` | `native/tests/vnc_framebuffer_tests.c` | 8 | PASS |

## Coverage

`vnc_framebuffer_tests` covers:

1. `test_limits_macros` — `DVNC_FB_MAX_DIMENSION` 4096 and `DVNC_FB_MAX_PIXELS` 8,294,400
   match the documented policy.
2. `test_valid_dimensions` — 320x240 through 3840x2160 accepted; byte size is `w*h*4`.
3. `test_invalid_dimensions` — zero/negative dimensions and unsupported bpp rejected.
4. `test_oversized_dimensions` — 4096x2160 (DCI-4K), 4096x2026, 5120x1440 and 8192x8192 rejected.
5. `test_format` — only 32 bpp is accepted.
6. `test_allocation_and_failure` — checked allocation returns success, overflow rejected, failed
   allocation preserves the existing framebuffer pointer and size.
7. `test_rect_bounds` — dirty rectangles inside bounds accepted, edges rejected.
8. `test_rect_offset` — checked destination offset rejects overflow and out-of-range stride/rect.

`vnc_unit_tests` (CP-6, unchanged) covers pointer/key/cut-text queue behaviour and error
classify helpers (8 tests). Both binaries are rebuilt by `verify-host.sh --fresh` before
execution; native failures propagate to the script's overall exit status.

Device-side native execution remains pending (no Android target attached).
