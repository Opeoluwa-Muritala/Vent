@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package app.vent

@kotlin.js.JsFun("() => { const now = new Date(); return now.getHours() * 60 + now.getMinutes(); }")
private external fun browserMinuteOfDay(): Int

internal actual fun localMinuteOfDay(): Int = browserMinuteOfDay()

@kotlin.js.JsFun("(timestamp) => new Date(timestamp).toLocaleString(undefined, {dateStyle:'short', timeStyle:'short'})")
private external fun browserReminderTime(timestamp: Double): String

internal actual fun reminderTimeLabel(timestamp: Long): String = browserReminderTime(timestamp.toDouble())
