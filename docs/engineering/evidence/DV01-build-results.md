# DV-01 CP-0 and CP-1 verification

Base c479caa, Windows, Android Studio JBR, Gradle 9.6.0. DV-RISK-024
remains blocked and DV-RISK-011 remains open. The online baseline invocation
of the tasks below was interrupted while Gradle reported
`Preparing "Install NDK (Side by side) 29.0.14206865 v.29.0.14206865".`
The post-change gradlew.bat invocation with --offline --no-daemon
--console=plain failed in 11 seconds before any tests ran.

```text
A problem occurred configuring project ':native'.
> [CXX1101] NDK at C:\Users\ketan\AppData\Local\Android\Sdk\ndk\29.0.14206865 did not have a source.properties file
```

Preflight exited 1 and listed platforms;android-37.1, ndk;29.0.14206865
and cmake;3.22.1. No Gradle test counts, APK or lint report were produced.
Release assembly and a synthetic lint violation were not tested.
Dependency verification metadata is deferred until dependencies can be fully resolved and reviewed.

## Independent checks

- Compiled vnc-core Java and Kotlin and SessionContractsTest with bundled
  javac, Kotlin 2.3.21, coroutines 1.10.2, Android 37.0 API stubs and Studio
  JUnit 4. Invoked all three methods directly from Java in vnc-core with an
  empty android.graphics.Rect substitute at runtime. Output was `3 passed`
  (0 failures). This checks routing under 512 frame offers, eight shared
  ordinals, six Kotlin-only names and eleven JNI signatures. No rendering or
  native execution was tested. Controls are unbounded if the consumer stalls.
- SnakeYAML 2.0 parsed native.yml. Five action tags resolved via git ls-remote
  (peeled emulator tag). GitHub Actions execution remains unverified.
- git diff --check passed.

## Reproduce on Linux or WSL2

Use JDK 17, Android command-line tools, ANDROID_HOME and the native build
tools in .github/workflows/native.yml. Run from the repository root.

```bash
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "platforms;android-37.1" "ndk;29.0.14206865" "cmake;3.22.1" "build-tools;36.0.0"
bash scripts/android-preflight.sh
chmod +x gradlew
./gradlew :vnc-core:testDebugUnitTest :session:testDebugUnitTest :data:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

Check each module's build/test-results/testDebugUnitTest XML,
app/build/outputs/apk/debug/app-debug.apk and app/build/reports/lint-results-debug.html.
