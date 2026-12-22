# DV-10 — Visual Review

Date: 2026-12-22 (UTC)
Device: emulator-5554, 1080 × 2400, 420 dpi, API 37
Directory: `docs/engineering/evidence/dv10-screenshots/`

| File | State | Dimensions | SHA-256 |
| --- | --- | --- | --- |
| `01-launch-light-portrait.png` | Empty dashboard, light, portrait | 1080 × 2400 | `1e1d89099bf8afade24e4efd0a11d02f606b18f839a45c337e2b1e1eba17dbb2` |
| `02-dashboard-one-profile-light-portrait.png` | 1 synthetic profile, light, portrait | 1080 × 2400 | `021d954dee494e58e31d22b953d153cc46c2179c0258e7572bdff8bb867fca32` |
| `03-dashboard-three-profiles-light-portrait.png` | 3 synthetic profiles, light, portrait | 1080 × 2400 | `f41a882a5af10dee82ddffda6540b6918d31c0a951c66d8e7bcddf205bafcc5b` |
| `04-dashboard-three-profiles-dark-portrait.png` | 3 synthetic profiles, dark, portrait | 1080 × 2400 | `31ea1943c0fe8676905e17c59a36e04f9790d9a6cf18059782579a83d7a94c4b` |
| `05-dashboard-three-profiles-dark-landscape.png` | 3 synthetic profiles, dark, landscape | 2400 × 1080 | `6e6f0aea62ae4fde2f0046a10bc3597131bffc821841c3d1488f865f93bd4c2d` |
| `06-dashboard-three-profiles-light-landscape.png` | 3 synthetic profiles, light, landscape | 2400 × 1080 | `c91c23e2de599a1a11ad46fd3f486e99d55ee03cf0fb7cc2a2eb6ac98b7734ca` |
| `07-dashboard-font-scale-130-light-portrait.png` | 3 synthetic profiles, font scale 1.30, light, portrait | 1080 × 2400 | `e9a1cc73c8df383a35b4d9210e28f5b6d7322faffb2af5717fa19ea5db16f5a8` |

Synthetic profiles created on the emulator: `Office Desktop` (192.168.1.20),
`Lab Server` (10.20.30.40), `IPv6 Workstation` (2001:db8::10). No real user
data was used. All temporary settings (night mode, orientation, font scale)
were restored afterwards.

## Findings

- No horizontal overflow, clipped text, overlapping controls or system-bar
  overlap observed in the captured dashboard states.
- Search field, filter icon button (48 dp target), overflow menu, trailing
  chevron and FAB remain clear of each other in portrait and landscape.
- Light and dark palettes are consistent: indigo primary, teal-to-indigo
  thumbnail gradient, green TLS badge, neutral surfaces.
- Landscape shows the capped single-column container centered with full-width
  cards; card actions remain inside card bounds.
- IPv6 host renders bracketed (`[2001:db8::10]:5900`) without ellipsis.
- At font scale 1.30, `host:port` values wrap onto two lines (for example
  `10.20.30.40:59` / `00`) rather than truncate. No clipping or overlap; noted
  as a cosmetic wrapping observation, not a blocking defect.
- Protected session screens were not captured (`FLAG_SECURE` respected); manual
  visual review of live session, prompts and toolbar remains pending.

## Not visually verified

- Live session screen, floating toolbar, prompts, keyboard and accessibility
  dialogs (manual/physical device review pending).
- Reduced-motion and high-contrast/screen-reader behavior (unchanged from the
  manual accessibility checklist).
