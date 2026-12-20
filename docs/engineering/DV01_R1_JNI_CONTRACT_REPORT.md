# DV-01-R1 JNI Contract Report

**Authoritative sources inspected:**
- `native/src/vnc_jni.c`
- `vnc-core/src/main/java/com/vittix/drishtivnc/core/VncSession.kt`
- `vnc-core/src/main/java/com/vittix/drishtivnc/core/Security.kt`
- `vnc-core/src/main/java/com/vittix/drishtivnc/core/NativeCallbacks.java`
- `vnc-core/src/main/java/com/vittix/drishtivnc/core/NativeVnc.java`
- `vnc-core/src/test/java/com/vittix/drishtivnc/core/SessionContractsTest.kt`

## 1. Error-Kind Mapping Table (`DVNC_ERR_*` ↔ `VncErrorKind`)

| Native constant (`vnc_jni.c:49-56`) | Integer | Kotlin enum (`VncSession.kt:40-54`) | Ordinal | Status |
|---|---:|---|---:|---|
| `DVNC_ERR_UNKNOWN` | 0 | `UNKNOWN` | 0 | MATCH |
| `DVNC_ERR_AUTH_FAILED` | 1 | `AUTH_FAILED` | 1 | MATCH |
| `DVNC_ERR_CONNECTION_REFUSED` | 2 | `CONNECTION_REFUSED` | 2 | MATCH |
| `DVNC_ERR_UNREACHABLE` | 3 | `UNREACHABLE` | 3 | MATCH |
| `DVNC_ERR_PROTOCOL` | 4 | `PROTOCOL` | 4 | MATCH |
| `DVNC_ERR_ENCRYPTION_REQUIRED` | 5 | `ENCRYPTION_REQUIRED` | 5 | MATCH |
| `DVNC_ERR_TLS_FAILED` | 6 | `TLS_FAILED` | 6 | MATCH |
| `DVNC_ERR_CERTIFICATE_REJECTED` | 7 | `CERTIFICATE_REJECTED` | 7 | MATCH |
| *(Kotlin-only)* | — | `CERTIFICATE_CHANGED` | 8 | MATCH (Kotlin-only) |
| *(Kotlin-only)* | — | `SSH_AUTH_FAILED` | 9 | MATCH (Kotlin-only) |
| *(Kotlin-only)* | — | `SSH_HOST_KEY_CHANGED` | 10 | MATCH (Kotlin-only) |
| *(Kotlin-only)* | — | `SSH_FORWARD_REFUSED` | 11 | MATCH (Kotlin-only) |
| *(Kotlin-only)* | — | `SSH_CONNECTION_FAILED` | 12 | MATCH (Kotlin-only) |
| *(Kotlin-only)* | — | `SSH_KEY_FAILED` | 13 | MATCH (Kotlin-only) |

- **Unknown-code fallback:** `VncErrorKind.fromOrdinal(ordinal)` returns `entries.getOrElse(ordinal) { UNKNOWN }`. Tested for all valid ordinals (`0..13`) and invalid inputs (`-1`, `-100`, `Int.MIN_VALUE`, `14`, `99`, `Int.MAX_VALUE`).
- **Duplicate check:** all 8 C constant names and integer values are unique; every `DVNC_ERR_*` identifier referenced anywhere in `vnc_jni.c` has a matching `#define`.

## 2. Security Constants Mapping Table (`vnc_jni.c:59-66` ↔ `Security.kt`)

| Native constant | Integer | Kotlin value | Value | Status |
|---|---:|---|---:|---|
| `DVNC_SECURITY_ALLOW` | 0 | `SecurityPolicy.ALLOW_UNENCRYPTED.nativeValue` | 0 | MATCH |
| `DVNC_SECURITY_PREFER` | 1 | `SecurityPolicy.PREFER_ENCRYPTED.nativeValue` | 1 | MATCH |
| `DVNC_SECURITY_ONLY` | 2 | `SecurityPolicy.ENCRYPTED_ONLY.nativeValue` | 2 | MATCH |
| `DVNC_SEC_STATE_NOT_ENCRYPTED` | 0 | `VncSecurityState.NOT_ENCRYPTED.ordinal` | 0 | MATCH |
| `DVNC_SEC_STATE_ENCRYPTED_NOT_VERIFIED` | 1 | `VncSecurityState.ENCRYPTED_NOT_VERIFIED.ordinal` | 1 | MATCH |
| `DVNC_SEC_STATE_ENCRYPTED_VERIFIED` | 2 | `VncSecurityState.ENCRYPTED_VERIFIED.ordinal` | 2 | MATCH |

- **Unknown-code fallback:** `VncSecurityState.fromOrdinal(ordinal)` returns `NOT_ENCRYPTED` for out-of-range inputs (`-1`, `99` tested).

## 3. Callback Descriptors (`NativeCallbacks.java` ↔ `vnc_jni.c:850-862`)

All 11 `GetMethodID(env, cls, name, descriptor)` calls in `find_methods()` match `NativeCallbacks.class.declaredMethods` via `MethodType.toMethodDescriptorString()`, and total `GetMethodID(` occurrences equal 11:

1. `onConnected()V`
2. `onFramebufferUpdated(IIII)V`
3. `onFrameFinished()V`
4. `onDesktopResized(II)V`
5. `onError(ILjava/lang/String;)V`
6. `onDisconnected()V`
7. `onPasswordRequested()Ljava/lang/String;`
8. `onCertificateRequested([B[[B)Z`
9. `onSecurityChanged(IZ)V`
10. `onCursorShape(IIII[I)V`
11. `onServerCutText([B)V`

## 4. Native Method Exports (`NativeVnc.java` ↔ `vnc_jni.c:875-1086`)

All 8 `static native` methods on `NativeVnc` match `Java_com_vittix_drishtivnc_core_NativeVnc_<name>` exports in `vnc_jni.c`:
`create`, `start`, `sendPointer`, `sendKey`, `sendCutText`, `disconnect`, `renderRect`, `buildInfo`.

The test loads `NativeVnc` with `Class.forName(..., false, classLoader)` so `<clinit>` (`System.loadLibrary("vncclient")`) does not execute on the JVM.

## 5. Mutation Sensitivity Analysis

| Drift scenario | Caught by `SessionContractsTest`? |
|---|---|
| Kotlin enum value inserted before index 8 | Yes (`nativeErrorsMatchKotlinOrdinals`) |
| Kotlin enum value reordered | Yes (`nativeErrorsMatchKotlinOrdinals`) |
| C `#define DVNC_ERR_*` value changed | Yes (`nativeErrorsMatchKotlinOrdinals`) |
| Native `DVNC_ERR_*` added or referenced without `#define`/Kotlin mapping | Yes (`allErrRefs` + `defines` parity) |
| Kotlin-only enum value added without updating contract test | Yes (`kotlinOnly` list check) |
| `GetMethodID` descriptor or name changed in C | Yes (`nativeCallbacksMatchJvmDescriptors`) |
| `NativeCallbacks` method removed, renamed, or parameter/return changed | Yes (`nativeCallbacksMatchJvmDescriptors`) |
| `NativeVnc` native method added/removed without matching C export | Yes (`nativeVncMethodsHaveMatchingJniExports`) |
| Unexpected/negative native error value received | Yes (`unknownNativeErrorFallsBackToUnknown`) |
| `SecurityPolicy` / `VncSecurityState` drift from C constants | Yes (`nativeSecurityConstantsMatchKotlin`) |

## 6. Design Decision on Code Generation

A build-time C-header / Kotlin code generator is **not** warranted within DV-01 scope: the contract surface is small (8 error codes, 6 security constants, 11 callbacks, 8 exports), and `SessionContractsTest` parses the authoritative `native/src/vnc_jni.c` directly rather than duplicating a separate copy of the mapping. Note that `nativeVncMethodsHaveMatchingJniExports` checks export *names* (not C parameter signatures, which would require parsing multi-line C prototypes or `javah`/JNI runtime linking). Full JNI compilation and linking remain blocked pending NDK/WSL2 (`DV-RISK-024`).
