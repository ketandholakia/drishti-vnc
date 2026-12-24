package com.vittix.drishtivnc

import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.vittix.drishtivnc.data.ConnectionProfile
import com.vittix.drishtivnc.data.DrishtiDatabase
import com.vittix.drishtivnc.session.SessionViewModel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Connects with a throwaway password and greps logcat recorded during that connect for it. */
@RunWith(AndroidJUnit4::class)
class SecretLeakInstrumentedTest {

    @get:Rule
    val localNetworkAccess: GrantPermissionRule = localNetworkPermissionRule()

    @Test
    fun passwordNeverAppearsInLogcatDuringConnect() {
        val args = InstrumentationRegistry.getArguments()
        val host = args.getString("vncHost")
        val password = args.getString("vncPassword").orEmpty()
        assumeTrue("Pass -e vncHost <host> -e vncPort <port> -e vncPassword <pw>", host != null && password.isNotEmpty())
        val port = args.getString("vncPort")?.toIntOrNull() ?: 5971
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        shell(instrumentation, "logcat -c")
        SystemClock.sleep(300)
        val context = instrumentation.targetContext
        val viewModel = SessionViewModel(DrishtiDatabase.repository(context))
        try {
            val outcome = driveSession(
                viewModel,
                ConnectionProfile(name = "Secret logcat test", host = host!!, port = port),
                password,
                saveVnc = false,
                onUnencryptedTransport = { true },
            )
            assertTrue("connect failed: ${outcome.error}", outcome.running)
            SystemClock.sleep(300)
            val log = shell(instrumentation, "logcat -d")
            assertFalse(
                "VNC password appeared in logcat during connect",
                log.contains(password),
            )
        } finally {
            try {
                viewModel.disconnect()
                waitUntil(5_000) { viewModel.activeSession.value == null }
            } catch (_: Throwable) {
            }
        }
    }

    private fun shell(instrumentation: android.app.Instrumentation, command: String): String {
        val pfd: ParcelFileDescriptor = instrumentation.uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().use { it.readText() }
    }
}
