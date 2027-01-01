package com.zuno.app.data

import java.io.FileNotFoundException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** Turns a raw exception into a sentence a person can act on. */
fun describeError(e: Throwable): String {
    val msg = e.message.orEmpty()
    return when {
        e is ExtractException -> msg
        e is UnknownHostException -> "No internet connection. Check your Wi-Fi or mobile data and try again."
        e is SocketTimeoutException || e is InterruptedIOException ->
            "The connection timed out. Check your internet and try again."
        e is ConnectException -> "Couldn't reach the site. Check your internet and try again."
        e is SSLException -> "A secure connection couldn't be made. Check the date and time on your phone, then try again."
        msg.contains("ENOSPC", true) || msg.contains("No space left", true) ->
            "Your phone is out of storage. Free up some space and try again."
        msg.contains("Permission denied", true) || e is SecurityException ->
            "ZUNO isn't allowed to save files. Allow storage access in Android settings and try again."
        e is FileNotFoundException -> "The file couldn't be found or saved. Try again."
        msg.contains("unexpected end of stream", true) || msg.contains("reset", true) || msg.contains("connection abort", true) || msg.contains("closed", true) ->
            "The download was interrupted. Try again."
        e is IOException && msg.startsWith("HTTP ") -> msg
        e is IOException && msg.isNotBlank() && !msg.contains("/") && msg.length < 140 -> msg
        else -> "Something went wrong. Try again in a moment."
    }
}
