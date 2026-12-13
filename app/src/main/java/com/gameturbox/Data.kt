package com.gameturbox

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import org.json.JSONObject

data class GameApp(val pkg: String, val name: String, val icon: ImageBitmap?)

/** fps=0 / quality="" / res=0 تعني تلقائي */
data class GameSettings(
    val fps: Int = 0, val quality: String = "", val res: Int = 0,
    val clean: Boolean = true, val overlay: Boolean = true, val heat: Boolean = true
) {
    fun toJson(): String = JSONObject().put("fps", fps).put("q", quality).put("r", res)
        .put("c", clean).put("o", overlay).put("h", heat).toString()

    companion object {
        fun from(s: String?): GameSettings = try {
            val j = JSONObject(s!!)
            GameSettings(j.optInt("fps"), j.optString("q"), j.optInt("r"),
                j.optBoolean("c", true), j.optBoolean("o", true), j.optBoolean("h", true))
        } catch (e: Exception) { GameSettings() }
    }
}

class Store(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("gtx", Context.MODE_PRIVATE)
    var mode: String
        get() = sp.getString("mode", "AUTO") ?: "AUTO"
        set(v) { sp.edit().putString("mode", v).apply() }
    var ovX: Int
        get() = sp.getInt("ovx", 16)
        set(v) { sp.edit().putInt("ovx", v).apply() }
    var ovY: Int
        get() = sp.getInt("ovy", 240)
        set(v) { sp.edit().putInt("ovy", v).apply() }
    fun added(): Set<String> = HashSet(sp.getStringSet("added", emptySet()) ?: emptySet())
    fun hidden(): Set<String> = HashSet(sp.getStringSet("hidden", emptySet()) ?: emptySet())
    fun add(pkg: String) {
        sp.edit().putStringSet("added", added() + pkg).putStringSet("hidden", hidden() - pkg).apply()
    }
    fun remove(pkg: String) {
        sp.edit().putStringSet("added", added() - pkg).putStringSet("hidden", hidden() + pkg).apply()
    }
    fun settings(pkg: String) = GameSettings.from(sp.getString("gs_$pkg", null))
    fun save(pkg: String, gs: GameSettings) { sp.edit().putString("gs_$pkg", gs.toJson()).apply() }
}

object Games {
    /** يعيد (الألعاب، بقية التطبيقات القابلة للإضافة) */
    fun load(ctx: Context, store: Store): Pair<List<GameApp>, List<GameApp>> {
        val pm = ctx.packageManager
        val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(q, 0).map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }.filter { it.packageName != ctx.packageName }
        val hidden = store.hidden(); val added = store.added()
        fun mk(a: ApplicationInfo) = GameApp(
            a.packageName, pm.getApplicationLabel(a).toString(),
            try { pm.getApplicationIcon(a.packageName).toBitmap(96, 96).asImageBitmap() } catch (e: Exception) { null })
        val isGame = { a: ApplicationInfo -> a.category == ApplicationInfo.CATEGORY_GAME }
        val games = apps.filter { (isGame(it) && it.packageName !in hidden) || it.packageName in added }
        val gamePkgs = games.map { it.packageName }.toSet()
        val others = apps.filter { it.packageName !in gamePkgs }
        return games.map(::mk).sortedBy { it.name.lowercase() } to others.map(::mk).sortedBy { it.name.lowercase() }
    }
}
