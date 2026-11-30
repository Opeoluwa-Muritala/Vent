@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlin.concurrent.atomics.ExperimentalAtomicApi::class)

package app.vent

import androidx.compose.runtime.*
import platform.UserNotifications.*

@Composable
internal actual fun rememberReminderPermissionRequest(): () -> Unit =
    {
        UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(
            UNAuthorizationOptionAlert or UNAuthorizationOptionSound,
        ) { _, _ -> }
    }

@Composable
internal actual fun BindPlatformReminders(
    reminders: Map<String, Long>,
    titles: Map<String, String>,
    enabled: Boolean,
) {
    DisposableEffect(reminders, titles, enabled) {
        val center = UNUserNotificationCenter.currentNotificationCenter()
        val active = kotlin.concurrent.atomics.AtomicBoolean(true)
        val identifiers = reminders.keys.map { "events.reminder.$it" }
        if (enabled && reminders.isNotEmpty()) {
            center.requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { granted, _ ->
                val now =
                    kotlin.time.Clock.System
                        .now()
                        .toEpochMilliseconds()
                if (granted && active.load()) {
                    reminders.entries.sortedBy { it.value }.take(64).forEach { (key, timestamp) ->
                        val seconds = (timestamp - now) / 1000.0
                        if (seconds > 0 && active.load()) {
                            val content = UNMutableNotificationContent()
                            content.setTitle("Events reminder")
                            content.setBody(titles[key].orEmpty().take(160))
                            val trigger = UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(seconds.coerceAtLeast(1.0), false)
                            val identifier = "events.reminder.$key"
                            center.addNotificationRequest(UNNotificationRequest.requestWithIdentifier(identifier, content, trigger)) {
                                if (!active.load()) center.removePendingNotificationRequestsWithIdentifiers(listOf(identifier))
                            }
                        }
                    }
                }
            }
        }
        onDispose {
            active.store(false)
            center.removePendingNotificationRequestsWithIdentifiers(identifiers)
        }
    }
}
