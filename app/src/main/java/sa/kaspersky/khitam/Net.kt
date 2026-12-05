package sa.kaspersky.khitam

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Net {
    /** POST JSON إلى خادم ختام، يعيد الرد أو يرمي استثناءً */
    fun post(path: String, body: JSONObject): JSONObject {
        val c = URL(Config.API + path).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 15000
            c.readTimeout = 15000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val ok = c.responseCode in 200..299
            val txt = (if (ok) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: "{}"
            val j = try { JSONObject(txt) } catch (e: Exception) { JSONObject() }
            if (!ok) throw Exception(j.optString("error", "HTTP ${c.responseCode}"))
            return j
        } finally {
            c.disconnect()
        }
    }
}
