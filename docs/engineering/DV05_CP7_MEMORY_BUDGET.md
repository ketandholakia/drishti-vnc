# DV-05 CP-7 Memory Budget

These are theoretical budgets derived from the limit policy, not device measurements.

## Budget table

| Configuration | Pixels | Native framebuffer | Android Bitmap | Steady state | Resize peak (old + new native + Bitmap) |
|---|---|---|---|---|---|
| 1280 x 720 | 921,600 | 3,686,400 B (3.52 MiB) | 3,686,400 B | 7.37 MiB | 11.05 MiB |
| 1920 x 1080 | 2,073,600 | 8,294,400 B (7.91 MiB) | 8,294,400 B | 15.82 MiB | 23.73 MiB |
| 2560 x 1440 | 3,686,400 | 14,745,600 B (14.06 MiB) | 14,745,600 B | 28.13 MiB | 42.19 MiB |
| 3840 x 2160 | 8,294,400 | 33,177,600 B (31.65 MiB) | 33,177,600 B | 63.29 MiB | 94.92 MiB |
| Maximum policy | 8,294,400 | 33,177,600 B | 33,177,600 B | 66,355,200 B | 99,532,800 B |

The release thumbnail is created as a small scaled Bitmap (at most 160 x 100 = 64,000 B)
while the frame is live; the scaled preview is then encoded to a PNG byte array after the
socket and tunnel are closed and released immediately after compression. It does not add a
full-frame copy, and slow compression cannot delay shutdown.

## Allocation ordering

1. Dimensions and format are validated before any allocation.
2. On resize, the replacement native buffer is allocated before the old one is freed, so
   the old framebuffer remains valid until the replacement is known good.
3. Kotlin allocates the replacement Bitmap outside `frameLock`, so rendering continues on
   the old Bitmap while allocation runs. The swap and recycle of the old Bitmap happen under
   `frameLock`.
4. If either allocation fails, the failure is terminal for the session: no further frame
   updates are accepted, an error event is reported, and the ViewModel closes the session.
5. A successful swap recycles the old Bitmap under `frameLock`; the previous reference is
   never visible to a replacement session.

## Platform notes

- Budgets are not derived from device RAM; an allocation may still fail under system memory
  pressure and is handled deterministically (no crash, no half state).
- No double buffering was introduced; an extra full-size Bitmap would add up to 31.65 MiB.
- Device/emulator memory measurements are pending (no target attached).
