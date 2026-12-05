package sa.kaspersky.khitam

import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import org.json.JSONObject
import kotlin.concurrent.thread

class KhitamFcmService : FirebaseMessagingService() {

    override fun onMessageReceived(msg: RemoteMessage) {
        val d = msg.data
        val title = d["title"] ?: msg.notification?.title ?: "ختام"
        val body = d["body"] ?: msg.notification?.body ?: ""
        val level = d["level"] ?: "info"
        val rid = d["rid"] ?: ""
        val day = d["day"] ?: ""
        val prefs = Prefs(this)

        if (prefs.mode == "off") {
            Notifs.post(this, Config.CH_QUIET, title, body, rid, day, level)
            return
        }
        val i = Intent(this, AlertService::class.java).apply {
            action = AlertService.ACTION_PLAY
            putExtra("title", title); putExtra("body", body)
            putExtra("level", level); putExtra("rid", rid); putExtra("day", day)
        }
        try {
            ContextCompat.startForegroundService(this, i)
        } catch (e: Exception) {
            // تعذّر تشغيل الخدمة (قيود النظام): إشعار بصوت الإنذار
            // تذكير الغياب الهادئ لا يستحق صوت الإنذار الاحتياطي
            val ch = if (rid.startsWith("absence") && level == "info") Config.CH_QUIET else Config.CH_FALLBACK
            Notifs.post(this, ch, title, body, rid, day, level)
        }
    }

    override fun onNewToken(token: String) {
        val p = Prefs(this)
        p.token = token
        if (p.region.isEmpty() || p.stage.isEmpty()) return
        thread {
            try {
                Net.post("/api/subscribe", JSONObject().put("token", token).put("region", p.region)
                    .put("stage", p.stage).put("platform", "android-app"))
            } catch (_: Exception) {}
        }
    }
}

object Notifs {
    const val ALERT_ID = 4100

    fun contentIntent(ctx: android.content.Context): PendingIntent =
        PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    fun actionIntent(ctx: android.content.Context, action: String, day: String, req: Int): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, req, Intent(ctx, ActionReceiver::class.java).setAction(action).putExtra("day", day),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    fun build(ctx: android.content.Context, channel: String, title: String, body: String, rid: String, day: String, level: String, playing: Boolean): NotificationCompat.Builder {
        val icon = when (level) { "critical" -> "🔴"; "urgent" -> "🚨"; "warn" -> "⏰"; else -> "🔔" }
        val b = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("$icon $title")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setColor(0xFFD4AF37.toInt())
            .setContentIntent(contentIntent(ctx))
            .setAutoCancel(true)
        if (rid.startsWith("absence")) {
            b.addAction(0, "✅ تم الإدخال والتثبيت", actionIntent(ctx, ActionReceiver.ABS_DONE, day, 3))
        } else if (rid.isNotEmpty() && rid != "manual" && rid != "open") {
            b.addAction(0, "✅ أغلقتُ اليوم", actionIntent(ctx, ActionReceiver.CLOSED, day, 1))
        }
        if (playing) b.addAction(0, "🔇 إيقاف الصوت", actionIntent(ctx, ActionReceiver.STOP, day, 2))
        return b
    }

    fun post(ctx: android.content.Context, channel: String, title: String, body: String, rid: String, day: String, level: String) {
        try {
            NotificationManagerCompat.from(ctx).notify(ALERT_ID, build(ctx, channel, title, body, rid, day, level, false).build())
        } catch (_: SecurityException) {}
    }

    fun info(ctx: android.content.Context, title: String, body: String) {
        try {
            NotificationManagerCompat.from(ctx).notify(ALERT_ID, NotificationCompat.Builder(ctx, Config.CH_INFO)
                .setSmallIcon(R.drawable.ic_stat).setContentTitle(title).setContentText(body)
                .setContentIntent(contentIntent(ctx)).setAutoCancel(true).build())
        } catch (_: SecurityException) {}
    }
}
