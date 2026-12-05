package sa.kaspersky.khitam

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import java.util.Locale

/**
 * يشغّل نغمة/صفارة على مسار المنبّه (تعمل حتى في الوضع الصامت) ثم يقرأ التذكير بصوت عربي.
 * التكرار: حرج 3 مرات، عاجل مرتان، غير ذلك مرة.
 */
class AlertService : Service(), TextToSpeech.OnInitListener {

    companion object {
        const val ACTION_PLAY = "sa.kaspersky.khitam.PLAY"
        const val ACTION_STOP = "sa.kaspersky.khitam.STOP"
    }

    private val h = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pendingSpeak: (() -> Unit)? = null
    private var wake: PowerManager.WakeLock? = null
    private var run = 0
    private var cur: Bundle? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        pendingSpeak?.let { pendingSpeak = null; it() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { finish(intent.getBooleanExtra("keep", true)); return START_NOT_STICKY }
        val ex = intent?.extras ?: Bundle()
        cur = ex
        val title = ex.getString("title") ?: "ختام"
        val body = ex.getString("body") ?: ""
        val level = ex.getString("level") ?: "info"
        val rid = ex.getString("rid") ?: ""
        val day = ex.getString("day") ?: ""

        val n = Notifs.build(this, Config.CH_ALERT, title, body, rid, day, level, true).setOngoing(true).build()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(this, Notifs.ALERT_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else startForeground(Notifs.ALERT_ID, n)
        } catch (e: Exception) {
            Notifs.post(this, Config.CH_FALLBACK, title, body, rid, day, level)
            stopSelf(); return START_NOT_STICKY
        }

        wake?.let { if (it.isHeld) it.release() }
        wake = (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "khitam:alert").apply { acquire(90_000) }

        stopSound()
        val id = ++run
        val reps = when (level) { "critical" -> 3; "urgent" -> 2; else -> 1 }
        val mode = Prefs(this).mode
        playCycle(id, 0, reps, level, "$title. $body", mode)
        return START_NOT_STICKY
    }

    private fun soundFor(level: String) = when (level) {
        "critical" -> R.raw.siren
        "urgent" -> R.raw.urgent
        "warn" -> R.raw.alert
        else -> R.raw.chime
    }

    private fun playCycle(id: Int, i: Int, reps: Int, level: String, text: String, mode: String) {
        if (id != run) return
        if (i >= reps) { done(id); return }
        val next = { h.postDelayed({ playCycle(id, i + 1, reps, level, text, mode) }, 1200) }
        playSound(level) {
            if (id != run) return@playSound
            if (mode == "full") speak(text) { if (id == run) next() } else next()
        }
    }

    private fun playSound(level: String, after: () -> Unit) {
        try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            )
            val afd = resources.openRawResourceFd(soundFor(level))
            mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            mp.setOnCompletionListener { it.release(); if (player === it) player = null; after() }
            mp.setOnErrorListener { m, _, _ -> m.release(); if (player === m) player = null; after(); true }
            mp.prepare()
            player = mp
            mp.start()
        } catch (e: Exception) {
            after()
        }
    }

    private fun pickVoice(t: TextToSpeech) {
        val male = Prefs(this).voice == "male"
        try {
            val ar = t.voices?.filter { it.locale.language == "ar" && !it.isNetworkConnectionRequired } ?: emptyList()
            val all = if (ar.isNotEmpty()) ar else (t.voices?.filter { it.locale.language == "ar" } ?: emptyList())
            if (all.isEmpty()) { t.language = Locale("ar", "SA"); return }
            // أسماء أصوات Google العربية (بالتجربة على الجهاز): arc/are رجالي، ard/arz أنثوي
            val maleHint = Regex("(arc|are|#male|(^|[^e])male)", RegexOption.IGNORE_CASE)
            val femaleHint = Regex("(ard|arz|female)", RegexOption.IGNORE_CASE)
            val v = all.firstOrNull { (if (male) maleHint else femaleHint).containsMatchIn(it.name) }
                ?: all.firstOrNull { it.locale.country.equals("SA", true) } ?: all.first()
            t.voice = v
            t.setPitch(if (male && !maleHint.containsMatchIn(v.name)) 0.8f else 1.0f)
        } catch (_: Exception) {
            t.language = Locale("ar", "SA")
        }
    }

    private fun speak(text: String, after: () -> Unit) {
        val go: () -> Unit = {
            val t = tts
            if (t == null || !ttsReady) after() else {
                pickVoice(t)
                t.setSpeechRate(0.95f)
                var fired = false
                val once = { if (!fired) { fired = true; h.post { after() } } }
                t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) { once() }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { once() }
                })
                val params = Bundle().apply { putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_ALARM) }
                val say = text.replace(Regex("(\\d{1,2}:\\d{2})\\s*م(?=$|[\\s.,،])"), "$1 مساءً")
                    .replace(Regex("(\\d{1,2}:\\d{2})\\s*ص(?=$|[\\s.,،])"), "$1 صباحًا")
                if (t.speak(say, TextToSpeech.QUEUE_FLUSH, params, "khitam") != TextToSpeech.SUCCESS) once()
                h.postDelayed({ once() }, 25_000)
                Unit
            }
        }
        if (tts != null && !ttsReady) { pendingSpeak = go; h.postDelayed({ pendingSpeak?.let { pendingSpeak = null; after() } }, 4000) } else go()
    }

    private fun done(id: Int) {
        if (id != run) return
        val ex = cur ?: Bundle()
        // أبقِ الإشعار ظاهرًا دون صوت بعد انتهاء التنبيه
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH)
        Notifs.post(this, Config.CH_QUIET, ex.getString("title") ?: "ختام", ex.getString("body") ?: "",
            ex.getString("rid") ?: "", ex.getString("day") ?: "", ex.getString("level") ?: "info")
        release()
        stopSelf()
    }

    private fun stopSound() {
        try { player?.stop() } catch (_: Exception) {}
        try { player?.release() } catch (_: Exception) {}
        player = null
        try { tts?.stop() } catch (_: Exception) {}
    }

    private fun finish(keep: Boolean) {
        run++
        stopSound()
        val ex = cur
        ServiceCompat.stopForeground(this, if (keep) ServiceCompat.STOP_FOREGROUND_DETACH else ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (keep && ex != null) Notifs.post(this, Config.CH_QUIET, ex.getString("title") ?: "ختام", ex.getString("body") ?: "",
            ex.getString("rid") ?: "", ex.getString("day") ?: "", ex.getString("level") ?: "info")
        release()
        stopSelf()
    }

    private fun release() {
        wake?.let { if (it.isHeld) it.release() }
        wake = null
    }

    override fun onDestroy() {
        run++
        stopSound()
        release()
        try { tts?.shutdown() } catch (_: Exception) {}
        tts = null
        super.onDestroy()
    }
}
