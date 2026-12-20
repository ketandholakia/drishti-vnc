# DV-03 CP-3 — Screen Privacy Policy (DV-RISK-004)

## Policy

Content that reveals credentials or remote desktop pixels must not appear in
Android screenshots, screen recordings, or the recent-apps task snapshot. The
application enforces this with `WindowManager.LayoutParams.FLAG_SECURE` on the
window that displays the sensitive surface.

## Protected surfaces

| Surface | Where applied | Scope |
|---|---|---|
| Connecting sheet, certificate/credential prompts, active remote desktop | `SecureScreen()` at the top of `SessionScreen` (`app/.../ui/SessionScreen.kt`) | Whole time the session screen is composed (DV-RISK-002 prompt dialogs render inside this window) |
| VNC password, SSH password, SSH passphrase prompts | Same session window (inline in the connecting sheet) | Covered by the session `SecureScreen()` token |
| Profile credential fields and SSH private-key import | `SecureScreen()` at the top of `ProfileEditorScreen` (`app/.../ui/ProfileEditorScreen.kt`) | Whole time the editor is composed |
| Any future sensitive Compose `Dialog` | `secureDialogProperties()` (`DialogProperties(securePolicy = SecureFlagPolicy.SecureOn)`) | Dialog's own window, set by Compose before display |

Non-sensitive surfaces (connection list) are not protected, keeping screenshots
possible where no secret or remote content is shown.

## Ownership model

`SecureFlagOwners` (pure Kotlin, JVM-testable) holds the tokens for one window:

- The first token on a window that did not already have `FLAG_SECURE` adds the
  flag and records that we added it.
- Nested or concurrent protected surfaces add their own tokens; the flag stays
  set while any token remains.
- Releasing a token clears the flag only when it was the last token **and** we
  were the component that added the flag.
- A flag already present before our first acquisition (owned by another
  component) is never cleared by us.
- `acquire`/`release` are idempotent per token; repeated calls are no-ops.

`ScreenPrivacy` (object in `app/.../ui/ScreenPrivacy.kt`) maps a window to its
`SecureFlagOwners` in a `WeakHashMap<Window, WindowState>`. The stored value
holds only the ownership bookkeeping, never the `Window`, `Activity` or `View`,
so a window can be collected. Entries are removed once no owner remains.

Compose integration (`SecureScreen`): each composition instance remembers a
unique token, acquires it in a `DisposableEffect` (which runs in the first
effect pass, before the first frame is drawn) and releases it `onDispose`.
Prompt replacement, timeout, navigation, activity recreation and lifecycle
destruction all dispose and release the matching token.

Window lookup resolves Compose dialog windows via `DialogWindowProvider` and
activity windows via the context hierarchy. Flag mutation is dispatched to the
main thread (`View.post` when called off-thread); cleanup is idempotent.

## Verification status

- JVM: `SecureFlagOwnersTest` covers nested ownership, pre-existing flag
  preservation, repeated acquire/release, and concurrent access.
- Instrumented (compiled): `ScreenPrivacyInstrumentedTest` covers activity
  window flag set/release, pre-existing flag preservation, nested
  `SecureScreen`, activity recreation, repeated acquire/release and the
  `FLAG_SECURE` flag on a Compose dialog window.
- Device/runtime execution of the instrumented tests and the manual
  recent-apps snapshot check are **pending** — no Android device is attached.
