package com.legendclub.barberia.data

import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val businessLocale = Locale("es", "BO")

fun parseBusinessInstant(value: String): Instant? = runCatching { Instant.parse(value) }
    .recoverCatching { OffsetDateTime.parse(value).toInstant() }
    .getOrNull()

fun formatBusinessTime(value: String, timezone: String): String {
    val instant = parseBusinessInstant(value)
    if (instant == null) {
        return Regex("(?:T|\\s)(\\d{2}:\\d{2})").find(value)?.groupValues?.getOrNull(1) ?: "--:--"
    }
    return DateTimeFormatter.ofPattern("HH:mm", businessLocale)
        .withZone(businessZone(timezone))
        .format(instant)
}

fun formatBusinessDateTime(value: String, timezone: String): String {
    val instant = parseBusinessInstant(value) ?: return "Fecha no disponible"
    return DateTimeFormatter.ofPattern("EEE d MMM · HH:mm", businessLocale)
        .withZone(businessZone(timezone))
        .format(instant)
}

private fun businessZone(timezone: String): ZoneId =
    runCatching { ZoneId.of(timezone) }.getOrDefault(ZoneId.of("America/La_Paz"))
