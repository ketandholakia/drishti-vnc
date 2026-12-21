package com.vittix.drishtivnc.session

import com.vittix.drishtivnc.core.CertificateAnswer
import com.vittix.drishtivnc.core.ServerCertificate
import com.vittix.drishtivnc.core.VncConfig
import com.vittix.drishtivnc.core.VncSession

/**
 * Test seam for [SessionViewModel]: produces the session object the view
 * model drives. Production uses [DefaultVncSessionFactory], which creates a
 * real [VncSession]; JVM tests substitute a fake subclass.
 */
internal fun interface VncSessionFactory {
    fun create(
        config: VncConfig,
        passwordProvider: () -> CharArray?,
        onAuthenticationRequired: () -> Unit,
        onCancel: () -> Unit,
        unencryptedTransportConsent: (VncSession.UnencryptedTransportRequest) -> Boolean,
        certificateVerifier: (ServerCertificate) -> CertificateAnswer,
    ): VncSession
}

internal val DefaultVncSessionFactory = VncSessionFactory { config, passwordProvider, onAuthenticationRequired, onCancel, unencryptedTransportConsent, certificateVerifier ->
    VncSession(
        config = config,
        passwordProvider = passwordProvider,
        onAuthenticationRequired = onAuthenticationRequired,
        onCancel = onCancel,
        unencryptedTransportConsent = unencryptedTransportConsent,
        certificateVerifier = certificateVerifier,
    )
}
