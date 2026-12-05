package sa.kaspersky.khitam

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentResolver
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        if (FirebaseApp.getApps(this).isEmpty()) {
            FirebaseApp.initializeApp(
                this,
                FirebaseOptions.Builder()
                    .setApplicationId(Config.FB_APP_ID)
                    .setApiKey(Config.FB_API_KEY)
                    .setProjectId(Config.FB_PROJECT_ID)
                    .setGcmSenderId(Config.FB_SENDER_ID)
                    .build()
            )
        }
        createChannels()
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = getSystemService(NotificationManager::class.java)

        val alert = NotificationChannel(Config.CH_ALERT, "تذكيرات الإغلاق", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "تذكيرات إغلاق اليوم الدراسي (الصفارة والقراءة الصوتية يشغّلها التطبيق)"
            setSound(null, null)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 400, 150, 400)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
        }
        val quiet = NotificationChannel(Config.CH_QUIET, "تذكيرات صامتة", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "عند اختيار «صامت» في إعدادات الصوت"
            setSound(null, null)
            enableVibration(false)
        }
        val sirenUri = Uri.parse("${ContentResolver.SCHEME_ANDROID_RESOURCE}://$packageName/${R.raw.siren}")
        val fallback = NotificationChannel(Config.CH_FALLBACK, "تذكيرات (احتياطي)", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "يُستخدم إن تعذّر تشغيل خدمة التنبيه"
            setSound(
                sirenUri,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            enableVibration(true)
            setBypassDnd(true)
        }
        val info = NotificationChannel(Config.CH_INFO, "تأكيدات", NotificationManager.IMPORTANCE_LOW)
        nm.createNotificationChannels(listOf(alert, quiet, fallback, info))
    }
}
