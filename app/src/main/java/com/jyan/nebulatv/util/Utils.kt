package com.jyan.nebulatv.util

import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val PIN_SALT = "iptv-ultra-profile-pin-v1"

fun hashPin(pin: String): String {
    if (pin.isBlank()) return ""
    val bytes = MessageDigest.getInstance("SHA-256").digest((PIN_SALT + pin).toByteArray())
    return bytes.joinToString("") { "%02x".format(it) }
}

fun formatClock(timeMs: Long): String =
    SimpleDateFormat("HH:mm", Locale.ROOT).format(Date(timeMs))

fun formatDate(timeMs: Long): String =
    SimpleDateFormat("dd/MM HH:mm", Locale.ROOT).format(Date(timeMs))

fun formatDuration(ms: Long): String {
    if (ms < 0) return "--:--"
    if (ms == 0L) return "00:00"
    val total = ms / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

fun cleanUrl(value: String): String = value.trim().trimEnd('/')

fun isAdult(name: String): Boolean {
    val lower = name.lowercase(Locale.getDefault())
    return listOf("xxx", "adult", "adultos", "18+", "porn").any { lower.contains(it) }
}

fun errText(e: Throwable): String = e.message?.take(180) ?: e.javaClass.simpleName
