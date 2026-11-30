package app.vent

internal actual fun localMinuteOfDay(): Int {
    val time = java.time.LocalTime.now()
    return time.hour * 60 + time.minute
}

internal actual fun reminderTimeLabel(timestamp: Long): String =
    java.time.Instant
        .ofEpochMilli(timestamp)
        .atZone(java.time.ZoneId.systemDefault())
        .format(
            java.time.format.DateTimeFormatter
                .ofLocalizedDateTime(java.time.format.FormatStyle.SHORT),
        )
