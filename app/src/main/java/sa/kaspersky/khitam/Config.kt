package sa.kaspersky.khitam

object Config {
    const val APP_URL = "https://khitam.2030kaspersky1.workers.dev/"
    const val API = "https://khitam.2030kaspersky1.workers.dev"

    // Firebase: مشروع khitam، تطبيق أندرويد sa.kaspersky.khitam
    const val FB_APP_ID = "1:275850414771:android:c57d34b3b265648c46fec6"
    const val FB_API_KEY = "AIzaSyDl9QHvm3Oc2DLFbCygXFOeELOJ7Dowkmo"
    const val FB_PROJECT_ID = "khitam-327a6"
    const val FB_SENDER_ID = "275850414771"

    const val CH_ALERT = "khitam_alert"       // إشعار التنبيه أثناء تشغيل الصفارة (صوته من خدمة التنبيه)
    const val CH_QUIET = "khitam_quiet"       // وضع «صامت» في الإعدادات
    const val CH_FALLBACK = "khitam_fallback" // احتياطي بصوت الإنذار إن تعذّر تشغيل خدمة التنبيه
    const val CH_INFO = "khitam_info"         // تأكيدات بسيطة
}
