# DV-00 verification commands

Every verification command run during the audit, in order, with its outcome. Commands were executed from the repository root (`D:/github/drishti-vnc`). `EPOCH` below stands for a session-scoped temp directory used as `GRADLE_USER_HOME` (outside the repository).

| # | Command | Outcome |
|---|---|---|
| 1 | `git -c safe.directory=D:/github/drishti-vnc rev-parse --show-toplevel` / `branch --show-current` / `log -1` / `status --short` / `remote -v` | PASS — root, branch `main`, HEAD `3b35f952...`, clean tree, origin GitHub URL |
| 2 | `git -c safe.directory=D:/github/drishti-vnc submodule status` (no `.gitmodules`) | PASS — no submodules |
| 3 | `cmd //c ver`, `java -version`, `python3 --version`, `which cmake ninja adb wsl` | Observed — Java/Python/CMake/Ninja/adb not on PATH; WSL not installed |
| 4 | `"C:/Program Files/Android/Android Studio/jbr/bin/java.exe" -version` | PASS — OpenJDK 25.0.4.1 |
| 5 | `ls C:/Users/ketan/AppData/Local/Android/Sdk{,/platforms,/build-tools,/ndk,/cmake,/cmdline-tools}` | Observed — android-37.0 + build-tools 36.0.0 only; no ndk/cmake/cmdline-tools |
| 6 | `wsl.exe -l -v` | Observed — WSL not installed |
| 7 | `JAVA_HOME=... bash ./gradlew --version` | FAIL (environment) — wrapper's `JAVA_HOME` directory check rejects Windows-style path in this shell |
| 8 | `GRADLE_USER_HOME=$EPOCH java ... GradleWrapperMain --version` (default home first) | First run FAIL (sandbox cannot write `C:\Users\ketan\.gradle`); with `$EPOCH` PASS — Gradle 9.6.0 |
| 9 | `GRADLE_USER_HOME=$EPOCH ANDROID_HOME=... java ... GradleWrapperMain :vnc-core:testDebugUnitTest :session:testDebugUnitTest :data:testDebugUnitTest :app:testDebugUnitTest --console=plain` | **BLOCKED** — SDK `platforms;android-37.1` missing, `dl.google.com` IOException |
| 10 | `... GradleWrapperMain :session:testDebugUnitTest --configure-on-demand --console=plain` | **BLOCKED** — `Failed to find Platform SDK with path: platforms;android-37.1` |
| 11 | `... GradleWrapperMain :app:testDebugUnitTest --configure-on-demand --console=plain` | **BLOCKED** — same error text (captured verbatim in `build-results.md`) |
| 12 | `grep` inventory sweeps: `@Test` counts, test function names, per-module LOC, module file lists | PASS — data recorded in `inventory/*.csv` (75 JVM + 16 instrumented `@Test`; 75 was recounted by file: 15+13+6+15+4+2+5+6+9) |
| 13 | `grep` static hygiene probes (TODO/FIXME, `Log.`, `rememberSaveable`, `Text("`, `!!`, `runBlocking`, `GlobalScope`, `printStackTrace`, `FLAG_SECURE`, mouse/keyboard handlers, `signingConfig`, `isMinifyEnabled`) | PASS — counts recorded in `lint-results.md` |
| 14 | `cat native/versions.cmake`, `native/patches/libvncserver/series`, `cat gradle/libs.versions.toml`, `cat .github/workflows/native.yml` | PASS — pinning and CI facts recorded |
| 15 | Node inline script over `inventory/*.csv`: parse quoted CSV and compare each row width with the header | PASS — compatibility 7 cols/9 rows, dependencies 8/31, features 7/27, modules 11/5, risks 14/25, tests 8/20; 0 malformed rows |
| 16 | Node inline script: `DV-RISK-NNN` IDs cited in Markdown vs `inventory/risks.csv`; register entries vs CSV; Confidence/Required tests fields; roadmap risk-to-phase map vs `candidate_phase` | PASS — 25 CSV IDs = 25 register entries, all cited, 25/25 mapped, 0 mismatches, 0 entries missing the two fields |
| 17 | Node inline script: every relative Markdown link in `docs/engineering/**/*.md` resolves to an existing file | PASS — 21 relative links, 0 broken |
| 18 | Node inline script: DV-00…DV-11 phase sections, the 17 required fields per phase, CP-0…CP-16 index | PASS — 12 phases, 0 missing fields, 17/17 checkpoints |
| 19 | `git -c safe.directory=D:/github/drishti-vnc status --porcelain` and `diff --stat` | PASS — only `?? docs/`, empty diff |

## Not executed (with reason)

| Command | Reason |
|---|---|
| `./gradlew :app:assembleDebug` | Blocked at configuration (same as #9); would also require NDK/CMake/WSL |
| `./gradlew :app:lintDebug` | Blocked at configuration |
| `./gradlew :app:assembleRelease` | Blocked; also no signing config |
| `bash scripts/build-native.sh` | Requires Linux/macOS/WSL2 (OpenSSL CMake fatal error on Windows) |
| `bash scripts/smoke-test.sh` | Requires Linux host packages (TigerVNC, x11vnc, Xvfb, ImageMagick, feh) |
| `bash scripts/run-emulator-tests.sh` | Requires Linux KVM emulator |
| `python3 scripts/perf-summary.py` | No Python on PATH; no perf log produced |

## Notes on safe git usage

Ownership protection was never disabled globally. Every git command used a command-scoped `-c safe.directory=D:/github/drishti-vnc` exception.
