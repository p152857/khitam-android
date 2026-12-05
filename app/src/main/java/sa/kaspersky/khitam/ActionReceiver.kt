package sa.kaspersky.khitam

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import org.json.JSONObject
import kotlin.concurrent.thread

class ActionReceiver : BroadcastReceiver() {
    companion object {
        const val STOP = "sa.kaspersky.khitam.ACT_STOP"
        const val CLOSED = "sa.kaspersky.khitam.ACT_CLOSED"
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        // أوقف الصوت في الحالتين
        try {
            ctx.startService(Intent(ctx, AlertService::class.java).setAction(AlertService.ACTION_STOP).putExtra("keep", intent.action != CLOSED))
        } catch (_: Exception) {}
        if (intent.action != CLOSED) return

        NotificationManagerCompat.from(ctx).cancel(Notifs.ALERT_ID)
        val prefs = Prefs(ctx)
        val pending = goAsync()
        thread {
            try {
                val r = Net.post("/api/close", JSONObject().put("token", prefs.token))
                prefs.closedDay = r.optString("today", intent.getStringExtra("day") ?: "")
                Notifs.info(ctx, "✅ تم تسجيل إغلاق اليوم", "لن تصلك تذكيرات أخرى اليوم، وتُستأنف تلقائيًا في يوم الدوام التالي.")
            } catch (e: Exception) {
                Notifs.info(ctx, "تعذّر تسجيل الإغلاق", "افتح ختام وسجّل الإغلاق من التطبيق.")
            } finally {
                pending.finish()
            }
        }
    }
}
