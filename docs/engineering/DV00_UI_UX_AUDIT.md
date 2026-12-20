# DV-00 UI/UX Audit (Task J)

Static review of Compose UI at `3b35f952`. **Not visually verified** — no emulator/device render was possible in DV-00 (BLOCKED). Contrast, font scaling and TalkBack behaviour are therefore **REQUIRES RUNTIME VERIFICATION**.

## 1. Screens and navigation

| Screen | File | Purpose |
|---|---|---|
| Connection list (home) | `ui/ConnectionListScreen.kt` (225) | Search, recent connections with thumbnails, connect/edit/delete, About link |
| Profile editor | `ui/ProfileEditorScreen.kt` (580) | Create/edit profile: name, host, port, quality preset, security policy, save-VNC-password, SSH toggle/fields (host, port, user, password/key, passphrase, save options), certificate fingerprint, delete |
| Live session | `ui/SessionScreen.kt` (1,072) | Connecting/authenticating states, error/closed sheets, toolbar (clipboard, keyboard, touchpad toggle, disconnect), extra keys row, IME text field, prompt dialogs, certificate dialog, password/secret dialogs |
| About | `ui/AboutScreen.kt` (107) | App info, native build info (`VncLibrary.buildInfo()`) |

Navigation is a `rememberSaveable` sealed `Screen` state in `MainActivity` (no Navigation library). System back is handled inside `SessionScreen` (`BackHandler` → leave/disconnect); on list/editor/about the system back exits the activity (normal-ish, but Back from the editor does not return to the list).

## 2. Session states and error presentation

- **Connecting / Authenticating:** connecting sheet shows progress; when a password or secret is requested the prompt dialog is shown.
- **Running:** remote surface with floating toolbar and optional extra keys.
- **Closed with error:** bottom/centre sheet with `errorTitle(kind)`:
  - `AUTH_FAILED` → "Wrong password"
  - `CERTIFICATE_CHANGED` / `CERTIFICATE_REJECTED` → certificate titles
  - SSH-specific kinds have their own titles/messages (distinct from VNC errors)
  - plus body message, Retry and Leave buttons (static)
- **Closed without error** (server disconnect, user leave): "Disconnected"/connection-lost text with Retry.
- **Local network permission denied (API 37+):** dedicated state with text "Local network permission denied" and `Button("Open settings")` (`testTag("openSettings")`), plus rationale flow (`SessionScreen.kt:90-150,712-725`).
- Prompts: `PasswordPrompt`, `SecretPrompt` (SSH passphrase/unlock), certificate dialog showing subject/issuer/validity/SHA-256 fingerprint with Trust/Reject. Not visually verified; dialog labels exist in code.

## 3. Toolbar, modes and edge-to-edge

- Toolbar buttons (`ToolbarButton`, `SessionScreen.kt:516+`): `Text` with `clickable`, 6–8 dp padding, 11 sp label, no iconography, no visual pressed/disabled state beyond `active` colour; overlay at top.
- Remote-surface tools: clipboard send, keyboard (IME), touchpad toggle, disconnect. Extra-keys row (`ExtraKey` list) uses the same small `clickable` styling.
- **Edge-to-edge:** `enableEdgeToEdge()` in `MainActivity`; Compose uses insets for content; not rendered/verified.
- **Fullscreen / immersive:** absent — no `WindowInsetsController` hide of system bars; status/nav bars remain (`DV-RISK-018`).
- Landscape: not locked; layouts use fill/fit; no dedicated landscape layout. Tablet/foldable: no adaptive layouts (`WindowSizeClass` not used). **Not verified on device.**
- Remote view fits the desktop into the viewport initially (aspect-preserving Matrix), double-tap toggles fit/100 %.

## 4. Accessibility (WCAG 2.2 AA / Android guidance)

| Check | Finding | Evidence |
|---|---|---|
| Touch target size | Session toolbar and extra keys are `clickable` `Text` with 6–8 dp padding and 11 sp text → roughly 24–30 dp high/wide, far below the 48 dp minimum | `SessionScreen.kt:516-560, 866-930` |
| Role / semantics | No `Role.Button`, no `contentDescription`, no `semantics` merge for toolbar/extra keys; TalkBack labels are the text itself (symbols like "←" read poorly) | same |
| Contrast | `Text` colours use Material theme colours (some `Color(0xCC3E2723)` ARD badge); ratios not computed/rendered | REQUIRES RUNTIME VERIFICATION |
| Text size / scaling | 11 sp fixed labels; no `maxLines`/autosize handling checked; large font-scale layout unverified | REQUIRES RUNTIME VERIFICATION |
| Hard-coded strings | 67 `Text("…")` literals in Compose; `strings.xml` contains only `app_name` | no localisation path |
| Focus / keyboard navigation | No explicit focus order/`focusable`; Switch Access/TalkBack traversal unverified | REQUIRES RUNTIME VERIFICATION |
| RTL | No RTL-specific handling found | unverified |
| Error announcements | Error shown visually; no `liveRegion` semantics found | unverified (gap) |

→ **DV-RISK-009 (P1)**.

## 5. UX observations

1. **Password/secret dialogs** keep state in `rememberSaveable` (security risk DV-RISK-002) and default save-checkbox state comes from the profile.
2. **Clipboard** auto-push on resume/first frame (privacy risk DV-RISK-003) and the send button in the toolbar sends the current phone clipboard on demand.
3. **No retry/reconnect button in running state**; after background >30 s the user must leave and reconnect (DV-RISK-015).
4. **Profile editor** silently clears certificate fingerprint when host/port changes and clears SSH host-key pin when SSH host/port changes — safe defaults, but no user notice.
5. **Error states** are explicit and specific (good); `enrichError` appends actionable hints for refused/unreachable/auth.
6. **Connecting sheet** has no cancel control visible in the code snippet inspected (user can press Back, which leaves/disconnects). Verify visual affordance.
7. **Search** in connection list filters by name/host (static); empty state handling not visually verified.

## 6. Content and terminology

- Consistent labels: "Connections", "New connection", "Edit connection", "About", "Open settings", "Wrong password".
- Password dialogs, security badges ("Not encrypted", "Encrypted, server not verified", "Encrypted and verified") are understandable plain language.
- README status text contradicts shipped UI features (DV-RISK-012) — documentation, not UI.

## 7. Verification status

- **Verified static:** screens, states, dialog purposes, hard-coded strings count, small targets, edge-to-edge call, absence of immersive mode.
- **REQUIRES RUNTIME VERIFICATION / NOT VISUALLY VERIFIED:** contrast, clipping/overlap, landscape/portrait rendering, tablet/foldable layout, font scaling, TalkBack output, animation.
- **Recommended manual checks:** phone width 390 and desktop/tablet widths; TalkBack walkthrough of session toolbar, extra keys, prompt dialogs; 200 % font scale.
