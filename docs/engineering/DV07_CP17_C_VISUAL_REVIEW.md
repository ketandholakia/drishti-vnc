# DV-07 CP-17C — Visual Review and Manual Inspection Checklist

Date: 2026-12-23 (UTC)
Design baseline: `docs/design/dv07-cp10/mockups-v2.1.html` (V2.1-R2, 225/225
browser validation, unchanged by CP-17C) and `ANDROID_DESIGN_SYSTEM.md`.

## 1. Evidence and limitations

- The profile editor is covered by `SecureScreen()` (FLAG_SECURE). Per CP-17C
  rules, FLAG_SECURE was not disabled, bypassed or weakened, and no Android
  screenshot of the editor was captured.
- Runtime evidence comes from Jetpack Compose instrumentation on the Windows
  AVD (`emulator-5554`, API 37, 1080x2400, 420 dpi), final run:
  `ProfileEditorInstrumentedTest` passed 9/9 as part of the 49/49 full suite.
  Covered evidence includes:
  - semantic presence of section headings, field tags, inline errors and
    actions;
  - measured action-button and back-button bounds (`assertHeightIsAtLeast(48.dp)`);
  - layout under 320 dp width, 2.0 font scale and dark theme;
  - adaptive Host/Port and SSH Host/Port row behavior via presentation tests.
- No separate HTML preview or mockup was added; the approved V2.1 baseline
  remains the visual reference.

## 2. Implemented visual structure

| Area | Implementation |
|---|---|
| Title row | 48 dp close icon button (`profileBack`) + `headlineSmall` heading (`New connection` / `Edit connection`) |
| Sections | Six `ProfileSectionCard` cards with leading icon, `titleMedium` heading, supporting text |
| Connection details | Adaptive Host/Port row: side by side only when content width and font scale allow, otherwise stacked |
| Authentication | Credential state summary, switches and password-saving row inside section card |
| Security | Radio group (`selectableGroup`, `Role.RadioButton`) with descriptions |
| SSH tunnel | `sshEnabled` switch, host/port adaptive row, auth mode radios, key import/replace/remove, status line, supporting copy |
| Display | View-quality radio group with supporting copy |
| Clipboard & advanced | Clipboard policy radios plus expandable advanced summary with expanded/collapsed state description |
| Errors | Inline supporting text on the offending field; `liveRegion` summary (`profileError`) |
| Actions | Sticky bottom bar with Save (`saveProfile`, primary button) and Cancel (`profileCancel`, secondary button); 48 dp minimum height; Delete only when editing an existing profile |
| Adaptive width | Content constrained by `PROFILE_EDITOR_MAX_WIDTH_DP` and centred |

## 3. Manual visual inspection checklist (protected editor)

Perform on a physical device or AVD where the tester can view the live screen
directly (no screenshots):

1. Light and dark theme: verify indigo primary, teal accent and surface
   contrast for headings, body and helper text.
2. Section cards: consistent spacing, radius and elevation; icons aligned with
   headings; no clipped section titles.
3. Connection details and SSH Host/Port at 1.0 / 1.3 / 1.5 / 2.0 font scale:
   side by side on wide/1.0, stacked on compact or large font; no label
   truncation.
4. Widths 360 dp, 411 dp, 600 dp and 840 dp (and landscape/split-screen):
   content max width respected, no horizontal scrolling or overlap.
5. Sticky actions: Save/Cancel fully visible above the keyboard and navigation
   bar; 48 dp touch targets; Delete only in edit mode.
6. Inline errors: visible under the field, first invalid field scrolled into
   view and focused; TalkBack announces the error summary.
7. SSH section expansion: fields revealed without layout jump; key status text
   readable; Replace/Remove states correct.
8. Advanced section: expand/collapse chevron state and summary text.
9. RTL: leading icons move to the right; text alignment mirror-image; no
   clipping.
10. TalkBack traversal: title heading, close button, sections, switches and
    radio roles announced in logical order; state descriptions present.
11. Rotation during editing: non-secret fields retained, credentials and key
    text not restored, no crash, save state not stuck.

## 4. Findings

- CP-17C visual structure follows the CP-17C layout/theme tokens and the V2.1
  section grouping; no known clipping or overlap found by runtime bounds
  checks.
- Open: human visual inspection via the checklist above on hardware remains
  pending because protected-screen screenshots are intentionally unavailable.
