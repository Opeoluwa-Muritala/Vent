package app.vent

import androidx.compose.runtime.Composable

@Composable
internal expect fun BindPlatformReminders(
    reminders: Map<String, Long>,
    titles: Map<String, String>,
    enabled: Boolean,
)

@Composable
internal expect fun rememberReminderPermissionRequest(): () -> Unit
