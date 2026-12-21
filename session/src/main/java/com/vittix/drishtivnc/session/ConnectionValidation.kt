package com.vittix.drishtivnc.session

internal const val INVALID_ENDPOINT_MESSAGE = "Enter a host and a port between 1 and 65535"

internal fun isValidEndpoint(host: String, port: Int): Boolean =
    host.isNotBlank() && port in 1..65535
