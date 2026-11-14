package io.github.assshess.opnlogin

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

object Notifier {
    private const val CH_OK = "opn_ok"
    private const val CH_PROBLEM = "opn_problem"

    fun ok(ctx: Context, text: String) =
        show(ctx, CH_OK, "Estado del login", NotificationManager.IMPORTANCE_LOW, 1, "OPN: sesión iniciada", text)

    fun problem(ctx: Context, text: String) =
        show(ctx, CH_PROBLEM, "Problemas del login", NotificationManager.IMPORTANCE_DEFAULT, 2, "OPN: requiere atención", text)

    /** Notificación fija del servicio: importancia mínima (sin sonido ni icono en la barra de estado en la mayoría de teléfonos). */
    fun serviceNotification(ctx: Context): Notification {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("opn_service", "Vigilando el WiFi", NotificationManager.IMPORTANCE_MIN))
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(ctx, "opn_service")
            .setSmallIcon(R.drawable.ic_wifi)
            .setContentTitle("OPN Login activo")
            .setContentText("Inicia sesión solo al conectarte al WiFi de la universidad")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    private fun show(ctx: Context, channel: String, channelName: String, importance: Int, id: Int, title: String, text: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(channel, channelName, importance))
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        nm.notify(
            id,
            Notification.Builder(ctx, channel)
                .setSmallIcon(R.drawable.ic_wifi)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
        )
    }
}
