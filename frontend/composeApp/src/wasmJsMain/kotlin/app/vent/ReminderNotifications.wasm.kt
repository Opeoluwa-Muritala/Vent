@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package app.vent

import androidx.compose.runtime.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@kotlin.js.JsFun(
    "() => { if ('Notification' in window && Notification.permission === 'default') Notification.requestPermission().catch(() => {}); }",
)
private external fun askBrowserReminderPermission()

@kotlin.js.JsFun("(payload) => window.eventsReminders.schedule(payload)")
private external fun scheduleBrowserReminders(payload: String)

@kotlin.js.JsFun("() => window.eventsReminders.clear()")
private external fun clearBrowserReminders()

@Composable
internal actual fun rememberReminderPermissionRequest(): () -> Unit = { askBrowserReminderPermission() }

@Composable
internal actual fun BindPlatformReminders(
    reminders: Map<String, Long>,
    titles: Map<String, String>,
    enabled: Boolean,
) {
    DisposableEffect(reminders, titles, enabled) {
        if (enabled) {
            val entries =
                reminders.map { (key, timestamp) ->
                    mapOf("key" to key, "timestamp" to timestamp.toString(), "title" to titles[key].orEmpty())
                }
            scheduleBrowserReminders(Json.encodeToString(entries))
        }
        onDispose { clearBrowserReminders() }
    }
}
