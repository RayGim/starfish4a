package mobi.pocketcad.starfish4a

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import mobi.pocketcad.starfish4a.service.OctoPrintService
import mobi.pocketcad.starfish4a.utils.preferences.MainPreferences

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val preferences = MainPreferences(context)

        if (preferences.startOnBoot) {
            restartApp(context)
        }
    }

    private fun restartApp(context: Context) {
        // On Android 8+ (API 26+), starting OctoPrintService as a foreground service is reliable on boot
        // even on Android 10-16 where background activity launches are restricted.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, OctoPrintService::class.java)
                )
                return
            } catch (_: Exception) {
                // Fall back to alarm-based launch below if FGS launch is restricted
            }
        }
        try {
            val restartTime = 5_000L
            val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
            val restartIntent = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
            )
            val mgr = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                mgr.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    System.currentTimeMillis() + restartTime,
                    restartIntent
                )
            } else {
                mgr.setExact(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + restartTime, restartIntent)
            }
        } catch (_: Exception) {
        }
    }
}