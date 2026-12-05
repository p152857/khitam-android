package sa.kaspersky.khitam

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessaging
import org.json.JSONArray

class MainActivity : Activity() {

    private lateinit var web: WebView
    private var permCb: String? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        setContentView(web)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            userAgentString = "$userAgentString KhitamApp/1"
        }
        web.setBackgroundColor(0xFF0B1830.toInt())
        web.addJavascriptInterface(Bridge(), "KhitamNative")
        web.webChromeClient = WebChromeClient()
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                val u = req.url
                if (u.host == Uri.parse(Config.APP_URL).host) return false
                try { startActivity(Intent(Intent.ACTION_VIEW, u)) } catch (_: Exception) {}
                return true
            }
        }
        if (savedInstanceState != null) web.restoreState(savedInstanceState)
        else web.loadUrl(Config.APP_URL + "?app=android")
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        web.saveState(outState)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    private fun callback(cb: String?, value: Any?) {
        if (cb.isNullOrBlank() || !cb.matches(Regex("^[A-Za-z0-9_]+$"))) return
        val js = "window.$cb && window.$cb(" + JSONArray().put(value).toString() + "[0])"
        runOnUiThread { web.evaluateJavascript(js, null) }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 7) {
            callback(permCb, grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED)
            permCb = null
            askBatteryExemption()
        }
    }

    @SuppressLint("BatteryLife")
    private fun askBatteryExemption() {
        try {
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !pm.isIgnoringBatteryOptimizations(packageName)) {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
            }
        } catch (_: Exception) {}
    }

    inner class Bridge {
        @JavascriptInterface
        fun version(): String = "1"

        @JavascriptInterface
        fun requestPermission(cb: String) {
            if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                permCb = cb
                runOnUiThread { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 7) }
            } else {
                callback(cb, true)
                runOnUiThread { askBatteryExemption() }
            }
        }

        @JavascriptInterface
        fun getToken(cb: String) {
            FirebaseMessaging.getInstance().token.addOnCompleteListener { t ->
                if (t.isSuccessful && t.result != null) {
                    Prefs(this@MainActivity).token = t.result
                    callback(cb, t.result)
                } else callback(cb, null)
            }
        }

        @JavascriptInterface
        fun setProfile(region: String, stage: String, token: String) {
            val p = Prefs(this@MainActivity)
            p.region = region; p.stage = stage
            if (token.isNotBlank()) p.token = token
        }

        @JavascriptInterface
        fun setSound(mode: String, voice: String) {
            val p = Prefs(this@MainActivity)
            if (mode in listOf("full", "tone", "off")) p.mode = mode
            if (voice in listOf("female", "male")) p.voice = voice
        }

        @JavascriptInterface
        fun test(level: String) {
            val i = Intent(this@MainActivity, AlertService::class.java).apply {
                action = AlertService.ACTION_PLAY
                putExtra("title", "تجربة صوت ختام")
                putExtra("body", "هكذا ستسمع تذكيرات إغلاق اليوم الدراسي، حتى والتطبيق مغلق.")
                putExtra("level", if (level in listOf("info", "warn", "urgent", "critical")) level else "warn")
                putExtra("rid", "manual")
            }
            try { ContextCompat.startForegroundService(this@MainActivity, i) } catch (_: Exception) {}
        }

        @JavascriptInterface
        fun stopAlert() {
            try { startService(Intent(this@MainActivity, AlertService::class.java).setAction(AlertService.ACTION_STOP)) } catch (_: Exception) {}
        }

        @JavascriptInterface
        fun notifSettings() {
            runOnUiThread {
                try {
                    startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
                } catch (_: Exception) {}
            }
        }
    }
}
