package com.vittix.drishtivnc.core

import android.graphics.Rect
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.invoke.MethodType
import java.lang.reflect.Modifier

class SessionContractsTest {
    @Test
    fun frameBurstsCannotEvictControls() = runBlocking {
        val route = SessionEvents()
        val controls = listOf(
            VncEvent.SecurityChanged(VncSecurityState.fromOrdinal(0), false),
            VncEvent.ServerCutText("hello"),
            VncEvent.Error(VncErrorKind.PROTOCOL, "failed"),
            VncEvent.Disconnected,
        )
        fun burst() = repeat(256) {
            route.offer(VncEvent.FramebufferUpdated(Rect(), it.toLong()))
        }
        burst()
        controls.forEach(route::offer)
        burst()
        route.close()
        val received = route.events.toList()
        assertEquals(1, received.count { it is VncEvent.FramebufferUpdated })
        assertEquals(controls, received.filterNot { it is VncEvent.FramebufferUpdated })
    }

    private fun nativeSource(): String {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val candidate = File(dir, "native/src")
            if (candidate.isDirectory) {
                // CP-6 split the JNI bridge into several files; the contract
                // covers every C source and header in native/src.
                return candidate.listFiles { f -> f.isFile && (f.name.endsWith(".c") || f.name.endsWith(".h")) }
                    ?.sortedBy { it.name }
                    ?.joinToString("\n") { it.readText() }
                    ?: error("native/src is unreadable")
            }
            dir = dir.parentFile
        }
        error("native/src not found from ${File("").absolutePath}")
    }

    // DV01-J01, DV01-J02, DV01-J06, DV01-J07
    @Test
    fun nativeErrorsMatchKotlinOrdinals() {
        val source = nativeSource()
        val defines = Regex("""#define\s+DVNC_ERR_(\w+)\s+(\d+)""")
            .findAll(source).map { it.groupValues[1] to it.groupValues[2].toInt() }.toList()
        val allErrRefs = Regex("""\bDVNC_ERR_(\w+)\b""").findAll(source).map { it.groupValues[1] }.toSet()
        assertEquals("Every referenced DVNC_ERR_* must have a #define", allErrRefs, defines.map { it.first }.toSet())
        assertEquals("Duplicate DVNC_ERR_* names", defines.size, defines.map { it.first }.toSet().size)
        assertEquals("Duplicate DVNC_ERR_* values", defines.size, defines.map { it.second }.toSet().size)

        val kotlinOnly = listOf(
            "CERTIFICATE_CHANGED", "SSH_AUTH_FAILED", "SSH_HOST_KEY_CHANGED",
            "SSH_FORWARD_REFUSED", "SSH_CONNECTION_FAILED", "SSH_KEY_FAILED",
            "TRANSPORT_CONSENT_DENIED",
        )
        val kinds = VncErrorKind.entries
        assertEquals("Kotlin-only error kinds drifted", kotlinOnly, kinds.drop(defines.size).map { it.name })
        assertEquals(
            "Native DVNC_ERR_* ordinals drifted from VncErrorKind",
            kinds.take(defines.size).map { it.name to it.ordinal },
            defines.sortedBy { it.second },
        )
    }

    // DV01-J03
    @Test
    fun unknownNativeErrorFallsBackToUnknown() {
        for (entry in VncErrorKind.entries) {
            assertEquals(entry, VncErrorKind.fromOrdinal(entry.ordinal))
        }
        val invalid = listOf(-1, -100, Int.MIN_VALUE, VncErrorKind.entries.size, 99, Int.MAX_VALUE)
        for (code in invalid) {
            assertEquals("Code $code should fall back to UNKNOWN", VncErrorKind.UNKNOWN, VncErrorKind.fromOrdinal(code))
        }
    }

    // DV01-J01, DV01-J02, DV01-J06, DV01-J07 (SecurityPolicy & VncSecurityState)
    @Test
    fun nativeSecurityConstantsMatchKotlin() {
        val source = nativeSource()
        val policyDefines = Regex("""#define\s+DVNC_SECURITY_(\w+)\s+(\d+)""")
            .findAll(source).associate { it.groupValues[1] to it.groupValues[2].toInt() }
        assertEquals(3, policyDefines.size)
        assertEquals(policyDefines.size, policyDefines.values.toSet().size)
        assertEquals(policyDefines["ALLOW"], SecurityPolicy.ALLOW_UNENCRYPTED.nativeValue)
        assertEquals(policyDefines["PREFER"], SecurityPolicy.PREFER_ENCRYPTED.nativeValue)
        assertEquals(policyDefines["ONLY"], SecurityPolicy.ENCRYPTED_ONLY.nativeValue)

        val stateDefines = Regex("""#define\s+DVNC_SEC_STATE_(\w+)\s+(\d+)""")
            .findAll(source).map { it.groupValues[1] to it.groupValues[2].toInt() }.toList()
        assertEquals(3, stateDefines.size)
        assertEquals(stateDefines.size, stateDefines.map { it.second }.toSet().size)
        assertEquals(
            VncSecurityState.entries.map { it.name to it.ordinal },
            stateDefines.sortedBy { it.second },
        )
        assertEquals(VncSecurityState.NOT_ENCRYPTED, VncSecurityState.fromOrdinal(-1))
        assertEquals(VncSecurityState.NOT_ENCRYPTED, VncSecurityState.fromOrdinal(99))
    }

    // DV01-J04, DV01-J05
    @Test
    fun nativeCallbacksMatchJvmDescriptors() {
        val source = nativeSource()
        val lookup = Regex("""GetMethodID\(env,\s*cls,\s*"([^"]+)",\s*"([^"]+)"\)""")
        val actual = lookup.findAll(source).map { it.groupValues[1] + it.groupValues[2] }.toList()
        assertEquals(Regex("""GetMethodID\s*\(""").findAll(source).count(), actual.size)
        val expected = NativeCallbacks::class.java.declaredMethods.map {
            it.name + MethodType.methodType(it.returnType, it.parameterTypes.toList()).toMethodDescriptorString()
        }
        assertEquals(expected.sorted(), actual.sorted())
    }

    // DV01-J04, DV01-J05 (NativeVnc JNI export parity without invoking static initializer)
    @Test
    fun nativeVncMethodsHaveMatchingJniExports() {
        val source = nativeSource()
        val exports = Regex("""Java_com_vittix_drishtivnc_core_NativeVnc_(\w+)\s*\(""")
            .findAll(source).map { it.groupValues[1] }.toSet()
        val nativeVncClass = Class.forName(
            "com.vittix.drishtivnc.core.NativeVnc",
            false,
            SessionContractsTest::class.java.classLoader,
        )
        val declared = nativeVncClass.declaredMethods
            .filter { Modifier.isNative(it.modifiers) }
            .map { it.name }
            .toSet()
        assertTrue("Expected native methods on NativeVnc", declared.isNotEmpty())
        assertEquals("Mismatch between NativeVnc native methods and C JNI exports", declared, exports)
    }
}
