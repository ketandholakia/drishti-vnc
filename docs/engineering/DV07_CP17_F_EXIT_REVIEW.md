# DV-07 CP-17F: password and certificate prompts

Date: 2026-12-24. Presentation only: certificate decision policy, transport
consent, prompt identity, secret storage and buffer zeroing are unchanged.

## Certificate prompt

- The full SHA-256 value is shown as four monospace lines of eight bytes. It
  wraps at large font sizes and is never shortened; a value that is not 32
  bytes is shown whole.
- Changed certificate: the new fingerprint is emphasized, the previously
  trusted one is a neutral labelled block, Cancel is the filled button and
  "Trust new certificate" is outlined in the error colour.
- Only the details scroll. The answer buttons stay on screen.
- Screen readers get the label and all 32 bytes, spoken separately.
- The server address is shown with the certificate details.

## Password, SSH password and passphrase prompts

- Shared header, error banner, field, save row and buttons.
- Each prompt says which server asks. The field has a show/hide button, hidden
  by default and reset for every prompt; Done on the keyboard connects.
- Values are still not saveable, and the buffer is zeroed after submit.

The sheet now stays clear of the status bar, navigation bar and cutout.

## Differences from the V2.1-R2 mockup

- No "Copy" buttons for fingerprints.
- An empty password is not rejected, because some servers accept one.
- The password prompt does not claim how the password is protected in transit.
- Issuer and start of validity are kept, which the mockup leaves out.

## Verification

- `scripts/verify-host.sh`: PASS (424 tests), lint 0 errors, 9 warnings, 2 hints.
- `emulator-5554`: SessionPrompt 3/3 (320 dp, 1.0x and 2.0x font),
  CertificateFlow 1/1 against self-signed TigerVNC X509Vnc (fingerprint equals
  the server's, reject, retry, trust, password, session), ConnectionFlow 1/1
  including the disconnect question, SessionAccessibility 4/4, ScreenPrivacy
  6/6, Gesture 1/1.
- Light, dark and 2.0x pictures inspected.
- Redmi Note 9S (Android 12), debug APK SHA-256 `ad97455f...72c154a`: installed as
  an update and started without a crash; the operator reported "Looks good".
  Informal check, no record of which prompts were opened.

## Not verified

- A changed certificate was tested as a component, not with a live server.
- SSH prompts share the tested component but were not opened over a live tunnel.
- TalkBack was not tried; the 14-test live run was not repeated.
