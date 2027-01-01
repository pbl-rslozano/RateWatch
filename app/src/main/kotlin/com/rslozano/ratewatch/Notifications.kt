package com.rslozano.ratewatch

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.rslozano.ratewatch.core.AlertKind
import com.rslozano.ratewatch.core.CurrencyPair
import com.rslozano.ratewatch.core.Firing
import com.rslozano.ratewatch.core.formatRate

class Notifications(private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    fun createChannels() {
        fun channel(id: String, name: Int) = NotificationChannel(id, context.getString(name), NotificationManager.IMPORTANCE_HIGH)
        manager.createNotificationChannels(listOf(channel(RISES, R.string.channel_rises), channel(FALLS, R.string.channel_falls)))
    }

    fun canShow(channel: String? = null) = manager.areNotificationsEnabled() &&
        (channel == null || manager.getNotificationChannel(channel)?.importance != NotificationManager.IMPORTANCE_NONE)

    fun show(firing: Firing): Boolean {
        val rises = when (firing.rule.kind) {
            AlertKind.RISES_TO, AlertKind.UP_PERCENT -> true
            AlertKind.FALLS_TO, AlertKind.DOWN_PERCENT -> false
            AlertKind.MOVES_PERCENT -> (firing.changePercent ?: 0.0) > 0
        }
        val pair = firing.rule.pair
        val title = context.getString(if (rises) R.string.notify_rose else R.string.notify_fell, pair.toString())
        val now = quote(pair, firing.rate)
        val text = firing.reference?.let {
            context.getString(R.string.notify_change, now, formatPercent(firing.changePercent!!), formatRate(it.rate), formatDate(it.asOf))
        } ?: context.getString(R.string.notify_target, now, formatRate(firing.rule.value))
        return post(if (rises) RISES else FALLS, firing.rule.id.hashCode(), title, text)
    }

    fun showTest() = post(RISES, 1, context.getString(R.string.test_title), context.getString(R.string.test_text))

    @SuppressLint("MissingPermission") // canShow covers it
    private fun post(channel: String, id: Int, title: String, text: String): Boolean {
        if (!canShow(channel)) return false
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(id, NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification).setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH).setContentIntent(open).setAutoCancel(true).build())
        return true
    }

    companion object {
        const val RISES = "rises"
        const val FALLS = "falls"
    }
}

/** "1 USD = 58.912 PHP", kept left to right inside Arabic text. */
fun quote(pair: CurrencyPair, rate: Double) = ltr("1 ${pair.base} = ${formatRate(rate)} ${pair.quote}")
