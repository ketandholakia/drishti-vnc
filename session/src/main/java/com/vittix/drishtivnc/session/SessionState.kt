package com.vittix.drishtivnc.session

import com.vittix.drishtivnc.core.VncErrorKind

sealed interface SessionState {
    data object Connecting : SessionState
    data object Authenticating : SessionState
    data object Running : SessionState
    data class Closed(
        val error: String? = null,
        val errorKind: VncErrorKind? = null,
    ) : SessionState
}
