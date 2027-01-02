package com.tavro.ui.util

import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

actual fun Throwable.toUserError(): UserError {
    return when (this) {
        is UnknownHostException, is ConnectException -> UserError.Offline
        is SocketTimeoutException -> UserError.Timeout
        is IOException -> {
            val msg = message?.lowercase().orEmpty()
            if (msg.contains("network") || msg.contains("connection") || msg.contains("offline") || msg.contains("unreachable")) {
                UserError.Offline
            } else if (msg.contains("timeout") || msg.contains("timed out")) {
                UserError.Timeout
            } else {
                UserError.SourceUnavailable
            }
        }
        else -> {
            val msg = message?.lowercase().orEmpty()
            if (msg.contains("no source") || msg.contains("no plugin") || msg.contains("no playable")) {
                UserError.NoSources
            } else if (msg.contains("timeout") || msg.contains("timed out")) {
                UserError.Timeout
            } else if (msg.contains("offline") || msg.contains("unreachable") || msg.contains("connection")) {
                UserError.Offline
            } else {
                UserError.Unknown
            }
        }
    }
}
