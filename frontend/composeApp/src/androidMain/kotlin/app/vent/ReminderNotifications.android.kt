package app.vent

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

private const val REMINDER_CHANNEL = "events_session_reminders"
private var notificationPermissionRevision by mutableStateOf(0)

class SessionReminderReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val title = intent.getStringExtra("title")?.take(160) ?: return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(REMINDER_CHANNEL, "Session reminders", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val notification =
            Notification
                .Builder(context, REMINDER_CHANNEL)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("Events reminder")
                .setContentText(title)
                .setAutoCancel(true)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
        if (launch != null) {
            notification.setContentIntent(
                PendingIntent.getActivity(
                    context,
                    0,
                    launch,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
        }
        manager.notify(intent.action.orEmpty().hashCode(), notification.build())
    }
}

@Composable
internal actual fun rememberReminderPermissionRequest(): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notificationPermissionRevision++ }
    return {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
internal actual fun BindPlatformReminders(
    reminders: Map<String, Long>,
    titles: Map<String, String>,
    enabled: Boolean,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
        )
    }
    DisposableEffect(owner, context) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    granted =
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                        PackageManager.PERMISSION_GRANTED
                }
            }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    DisposableEffect(context, reminders, titles, enabled, granted, notificationPermissionRevision) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val pending = mutableListOf<PendingIntent>()
        if (enabled &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        ) {
            reminders.forEach { (key, timestamp) ->
                if (timestamp > System.currentTimeMillis()) {
                    val intent =
                        Intent(context, SessionReminderReceiver::class.java)
                            .setAction("${context.packageName}.REMINDER.$key")
                            .putExtra("title", titles[key].orEmpty().take(160))
                    val operation =
                        PendingIntent.getBroadcast(
                            context,
                            0,
                            intent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        )
                    alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, timestamp, operation)
                    pending += operation
                }
            }
        }
        onDispose {
            pending.forEach {
                alarms.cancel(it)
                it.cancel()
            }
        }
    }
}
