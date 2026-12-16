package com.vittix.drishtivnc.session

sealed interface SessionState {
    data object Connecting : SessionState
    data object Authenticating : SessionState
    data object Running : SessionState
    data class Closed(val error: String? = null) : SessionState
}
