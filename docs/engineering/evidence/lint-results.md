# DV-00 lint / static analysis results

## Automated lint

- **Android Lint (`./gradlew :app:lintDebug`)**: **BLOCKED** — Gradle configuration stops at `Failed to find Platform SDK with path: platforms;android-37.1` (see `build-results.md`).
- **CI lint step**: **ABSENT** — `.github/workflows/native.yml` has no `lint`, `detekt` or `ktlint` invocation for any module.
- **Baseline result for automated lint**: unknown / not applicable in this environment (DV-RISK-010).

## Manual static sweep (executed during DV-00)

All counts are from `grep` over first-party sources at HEAD `3b35f952`.

| Probe | Command | Result | Assessment |
|---|---|---|---|
| TODO / FIXME / HACK markers | `grep -rn -E 'TODO\|FIXME\|XXX\|HACK' app/src data/src session/src vnc-core/src native/src` | **0** | Clean |
| `GlobalScope` usage | grep over `app/src session/src data/src vnc-core/src` | **0** | Clean |
| `printStackTrace` | grep over `app/src session/src data/src vnc-core/src native/src` | **0** | Clean |
| `android.util.Log` in main source | grep over `*/src/main` | **2 call sites** (`RemoteSurfaceView.kt:365,371`, tag `DrishtiPerf`) | Frame/perf timing logs only; no secret strings observed in that snippet |
| Non-null `!!` in main source | grep over `*/src/main` | **3** (`ProfileEditorScreen.kt:458,514`, `SessionViewModel.kt:505`) | Guarded by nearby checks; see review notes |
| `rememberSaveable` in main source | grep over `app/src/main/java` | **40 occurrences** | Includes secret prompt fields (DV-RISK-002) |
| `Text("` literals in Compose UI | grep over `app/src/main/java` | **67** | Hardcoded UI strings; `strings.xml` holds only `app_name` → no localisation path (DV-RISK-009) |
| `FLAG_SECURE` | grep over `app/src/main` | **0** | DV-RISK-004 |
| `onGenericMotionEvent` / `onKeyDown` / `onKeyPreIme` / `KeyEvent` | grep over `app/src/main` | **0** | No external mouse/keyboard handling (DV-RISK-018) |
| `runBlocking` in main source | grep over `app/src session/src data/src vnc-core/src` | **36 occurrences** | Mostly native-thread credential providers / brokers; every call site should stay off Main and is listed in the session review |
| `isMinifyEnabled` | `app/build.gradle.kts:25` | `false` for release | Release is unminified/unshrunk (DV-RISK-013) |
| `signingConfig` / release workflow | grep over build files and `.github` | none | DV-RISK-013 |
| Actions pinned by SHA | `.github/workflows/native.yml` | No — `actions/checkout@v7.0.1`, `actions/setup-java@v6.3.0`, `reactivecircus/android-emulator-runner@v2.38.0` are tag refs | DV-RISK-010 |
| Gradle dependency verification | `gradle/verification-metadata.xml` | absent | DV-RISK-010 |
| Manifest hardening | `app/src/main/AndroidManifest.xml` | `allowBackup="false"`, data-extraction/backup rules present, only `MainActivity` exported (launcher); `ACCESS_LOCAL_NETWORK` declared | Good posture; verified static |
