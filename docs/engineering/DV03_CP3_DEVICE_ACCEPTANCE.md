# DV-03 CP-3 — Device Acceptance Checklist

Status: **PENDING** — no Android device or emulator is attached to the host
(`adb devices -l` empty). Host-qualified builds only; the checks below require
Android runtime evidence before CP-3 security requirements are considered
fully verified.

## Prerequisites

1. Build and install: `./gradlew :app:installDebug` (or install the assembled
   `app-debug.apk`).
2. Run instrumentation: `./gradlew :app:connectedDebugAndroidTest`
   (or `bash scripts/run-emulator-tests.sh` when an emulator is available).
3. Have a VNC server and, for SSH checks, an SSH-tunnelled VNC profile.

## FLAG_SECURE / screen privacy (DV-RISK-004)

- [ ] Open a connection and confirm the remote desktop cannot be captured by
      screenshot (screenshot attempt blank/fails) and the recents snapshot is
      blank.
- [ ] While the VNC password prompt is displayed, press Home and check the
      recents card is blank; return and confirm the prompt still works.
- [ ] Repeat for the SSH password and SSH key passphrase prompts.
- [ ] Open the profile editor, focus the password/private-key fields, and
      confirm screenshots and recents are blank.
- [ ] Rotate the device during a prompt and during an active session; confirm
      protection remains on the recreated activity.
- [ ] Leave the session screen back to the connection list and confirm
      screenshots work again (flag not left behind).
- [ ] Run `ScreenPrivacyInstrumentedTest` on-device: all 6 cases pass,
      including the Compose dialog window case.

## Prompt secret state (DV-RISK-002)

- [ ] Type a synthetic password in the VNC password prompt, rotate the device
      before submitting: the field is empty afterwards and the password is not
      restored.
- [ ] Type a synthetic SSH passphrase, trigger configuration change/process
      death (Developer options > Don't keep activities): the field is empty on
      return.
- [ ] Submit a password, then let a prompt time out; trigger the next prompt
      and confirm no stale value or stale submission appears.
- [ ] Cancel a prompt with text entered; confirm the text is gone when the
      prompt reappears.

## Secret hygiene (DV-RISK-016)

- [ ] Enter a wrong SSH key passphrase three times: three prompts only, then a
      clear failure (three-attempt policy preserved).
- [ ] Cancel the passphrase prompt: connection ends with cancellation message.
- [ ] Save a VNC password, disconnect, reconnect: saved password is still
      used (encrypted credential persistence preserved).
- [ ] Disconnect after a failed authentication and reconnect: the new
      connection prompts independently (no stale broker/answer).
- [ ] Import an SSH private key in the profile editor, save, navigate away and
      back: the pending key text is not shown again; the saved key still works.

## Evidence to record

For each run, record device model, Android version, build fingerprint, APK
SHA-256, instrumentation output, and manual check outcomes in this file before
marking device acceptance complete.
