package com.dendra.app.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock

/**
 * Revisa cada cierto tiempo que el Escudo siga vivo y lo levanta si la marca del
 * celular (MIUI, One UI…) cerró la app en segundo plano. Usa una alarma que
 * también despierta en reposo; no necesita ser exacta.
 */
class Vigia : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!ServiceLocator.from(context).config.shieldEnabled) return
        if (EscudoService.running) ServiceLocator.from(context).ble.refresh() else EscudoService.start(context)
        schedule(context)
    }

    companion object {
        const val SOON_MS = 5_000L
        private const val EVERY_MS = 15 * 60_000L

        fun schedule(context: Context, inMs: Long = EVERY_MS) {
            val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            runCatching {
                alarms.setAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + inMs, pending(context)
                )
            }
        }

        fun cancel(context: Context) =
            (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending(context))

        private fun pending(context: Context) = PendingIntent.getBroadcast(
            context, 40, Intent(context, Vigia::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
