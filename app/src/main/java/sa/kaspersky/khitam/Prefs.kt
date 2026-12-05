package sa.kaspersky.khitam

import android.content.Context

class Prefs(ctx: Context) {
    private val p = ctx.getSharedPreferences("khitam", Context.MODE_PRIVATE)

    var mode: String
        get() = p.getString("mode", "full") ?: "full"      // full | tone | off
        set(v) = p.edit().putString("mode", v).apply()
    var voice: String
        get() = p.getString("voice", "female") ?: "female" // female | male
        set(v) = p.edit().putString("voice", v).apply()
    var token: String
        get() = p.getString("token", "") ?: ""
        set(v) = p.edit().putString("token", v).apply()
    var region: String
        get() = p.getString("region", "") ?: ""
        set(v) = p.edit().putString("region", v).apply()
    var stage: String
        get() = p.getString("stage", "") ?: ""
        set(v) = p.edit().putString("stage", v).apply()
    var closedDay: String
        get() = p.getString("closedDay", "") ?: ""
        set(v) = p.edit().putString("closedDay", v).apply()
}
