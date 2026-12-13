package com.gameturbox

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

class RingView(ctx: Context) : View(ctx) {
    private var frac = 0f; private var big = ""; private var small = ""
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFF2A2A30.toInt() }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFFE5112B.toInt(); strokeCap = Paint.Cap.ROUND }
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    fun set(f: Float, b: String, s: String) { frac = f; big = b; small = s; invalidate() }
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val sw = w * 0.09f
        track.strokeWidth = sw; arc.strokeWidth = sw
        val r = RectF(sw, sw, w - sw, height - sw)
        c.drawArc(r, 135f, 270f, false, track)
        c.drawArc(r, 135f, 270f * frac.coerceIn(0f, 1f), false, arc)
        tp.color = Color.WHITE; tp.textSize = w * 0.22f
        c.drawText(big, w / 2, height / 2f + tp.textSize / 3, tp)
        tp.color = 0xFF9A9AA5.toInt(); tp.textSize = w * 0.11f
        c.drawText(small, w / 2, height * 0.86f, tp)
    }
}

class OverlayService : Service() {
    companion object { @Volatile var running = false }

    private val h = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var wm: WindowManager
    private lateinit var store: Store
    private lateinit var rewards: RewardManager
    private var bar: View? = null
    private lateinit var barLp: WindowManager.LayoutParams
    private var panel: View? = null
    private var hud: TextView? = null
    private var cross: View? = null
    private var block: View? = null
    private var ramRing: RingView? = null
    private var tempRing: RingView? = null
    private var status: TextView? = null
    private val tiles = mutableListOf<Pair<View, () -> Boolean>>()
    private val modeBtns = mutableListOf<Pair<TextView, BoostMode>>()
    private var started = false
    private var hotNotified = false

    private val tick = object : Runnable {
        override fun run() { val hot = update(); h.postDelayed(this, if (hot) 6000L else 3000L) }
    }

    override fun onBind(i: Intent?): IBinder? = null
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        store = Store(this); rewards = RewardManager(this)
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("gtx", "GAME TURBO X", NotificationManager.IMPORTANCE_LOW))
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, 1, notif("الشريط العائم يعمل"), type)
    }

    private fun notif(text: String): Notification {
        val pi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, "gtx").setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("GAME TURBO X").setContentText(text).setContentIntent(pi).setOngoing(true).build()
    }

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        if (i?.action == "STOP") { stopSelf(); return START_NOT_STICKY }
        if (!started) { started = true; running = true; buildBar(); h.post(tick) }
        return START_NOT_STICKY
    }

    private fun bg(color: Int, r: Int = 12) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }

    private fun overlayLp(w: Int, h: Int, flags: Int) = WindowManager.LayoutParams(
        w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or flags,
        PixelFormat.TRANSLUCENT)

    private fun add(v: View, lp: WindowManager.LayoutParams): Boolean =
        try { wm.addView(v, lp); true } catch (e: Exception) { false }
    private fun remove(v: View?) { if (v != null) try { wm.removeView(v) } catch (e: Exception) { } }

    private fun btn(label: String, color: Int, weight: Float = 0f, onClick: () -> Unit) = TextView(this).apply {
        text = label; setTextColor(Color.WHITE); textSize = 13f; gravity = Gravity.CENTER
        setPadding(dp(14), dp(8), dp(14), dp(8)); background = bg(color, 10)
        layoutParams = if (weight > 0f) LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight).apply { setMargins(dp(3), 0, dp(3), 0) }
        else LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        setOnClickListener { onClick() }
    }

    // ---------- الشريط الجانبي القابل للسحب ----------
    private fun glyph(t: String, onClick: () -> Unit) = TextView(this).apply {
        text = t; textSize = 20f; setTextColor(Color.BLACK); gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)); setOnClickListener { onClick() }
    }

    private fun buildBar() {
        if (!Settings.canDrawOverlays(this)) return
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(0xE6FFFFFF.toInt()) }
        col.addView(glyph("⛶") { openPanel() })
        col.addView(glyph("⚙") { startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) })
        col.addView(glyph("✕") { stopSelf() })
        val drag = glyph("⇅") {}
        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f
        drag.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = barLp.x; sy = barLp.y; tx = e.rawX; ty = e.rawY; true }
                MotionEvent.ACTION_MOVE -> {
                    barLp.x = maxOf(0, sx - (e.rawX - tx).toInt()); barLp.y = maxOf(0, sy + (e.rawY - ty).toInt())
                    wm.updateViewLayout(bar, barLp); true
                }
                MotionEvent.ACTION_UP -> { store.ovX = barLp.x; store.ovY = barLp.y; true }
                else -> false
            }
        }
        col.addView(drag)
        bar = col
        barLp = overlayLp(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, 0)
            .apply { gravity = Gravity.TOP or Gravity.RIGHT; x = store.ovX.coerceAtMost(dp(400)); y = store.ovY }
        if (!add(col, barLp)) bar = null
    }

    // ---------- لوحة التحكم ----------
    private fun tile(glyph: String, label: String, active: () -> Boolean, onClick: () -> Unit): View {
        val t = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, dp(78), 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) }
            addView(TextView(context).apply { text = glyph; textSize = 24f; gravity = Gravity.CENTER })
            addView(TextView(context).apply { text = label; textSize = 11f; setTextColor(Color.WHITE); gravity = Gravity.CENTER })
        }
        t.setOnClickListener { onClick(); refreshTiles() }
        tiles.add(t to active)
        return t
    }

    private fun refreshTiles() {
        tiles.forEach { (v, a) -> v.background = bg(if (a()) 0xFFE5112B.toInt() else 0xFF22242B.toInt()) }
        modeBtns.forEach { (v, m) -> v.background = bg(if (BoostMode.valueOf(store.mode) == m) 0xFFE5112B.toInt() else 0xFF22242B.toInt(), 10) }
    }

    private fun needPerm(intent: Intent) {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); closePanel()
        Handler(Looper.getMainLooper()).post { }
    }

    private fun pkgUri() = Uri.parse("package:$packageName")

    private fun toggleDnd() {
        val nm = getSystemService(NotificationManager::class.java)
        if (!nm.isNotificationPolicyAccessGranted) { needPerm(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)); return }
        nm.setInterruptionFilter(if (nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL)
            NotificationManager.INTERRUPTION_FILTER_ALARMS else NotificationManager.INTERRUPTION_FILTER_ALL)
    }
    private fun dndOn() = getSystemService(NotificationManager::class.java).let {
        it.isNotificationPolicyAccessGranted && it.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL }

    private fun toggleSys(key: String) {
        if (!Settings.System.canWrite(this)) { needPerm(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkgUri())); return }
        try { Settings.System.putInt(contentResolver, key, if (sysOn(key)) 0 else 1) } catch (e: Exception) { }
    }
    private fun sysOn(key: String) = try { Settings.System.getInt(contentResolver, key, 0) == 1 } catch (e: Exception) { false }

    private fun openWifi() {
        val i = if (Build.VERSION.SDK_INT >= 29) Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY) else Intent(Settings.ACTION_WIFI_SETTINGS)
        needPerm(i)
    }

    private fun cleanNow() {
        scope.launch {
            val s = DeviceMonitor.read(this@OverlayService)
            if (Engine.isHot(s)) { status?.text = Ar.HOT; return@launch }
            status?.text = "جارٍ التنظيف…"
            val (b, a) = Booster.clean(this@OverlayService, emptySet())
            status?.text = "الذاكرة المتاحة: $b MB ← $a MB"
        }
    }

    private fun toggleCross() {
        if (cross != null) { remove(cross); cross = null; return }
        val v = View(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setStroke(dp(2), 0xFFE5112B.toInt()); setColor(0x33E5112B) }
        }
        val lp = overlayLp(dp(22), dp(22), WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE).apply { gravity = Gravity.CENTER }
        if (add(v, lp)) cross = v
    }

    private fun toggleHud() {
        if (hud != null) { remove(hud); hud = null; return }
        val v = TextView(this).apply {
            setTextColor(Color.WHITE); textSize = 11f; setPadding(dp(10), dp(4), dp(10), dp(4)); background = bg(0xCC000000.toInt(), 14)
        }
        val lp = overlayLp(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
            .apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(4) }
        if (add(v, lp)) { hud = v; update() }
    }

    private fun toggleBlock() {
        if (block != null) { remove(block); block = null; return }
        val fl = FrameLayout(this).apply { setBackgroundColor(0x01000000) }
        fl.addView(TextView(this).apply {
            text = "🔓 اضغط مطوّلاً لفتح اللمس"; setTextColor(Color.WHITE); textSize = 12f
            setPadding(dp(12), dp(8), dp(12), dp(8)); background = bg(0xCC000000.toInt(), 12)
            setOnLongClickListener { remove(block); block = null; true }
        }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.LEFT).apply { setMargins(dp(8), dp(8), 0, 0) })
        val lp = overlayLp(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
        if (add(fl, lp)) { block = fl; closePanel() }
    }

    private fun openPanel() {
        if (panel != null) return
        tiles.clear(); modeBtns.clear()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_LTR
            setBackgroundColor(0xF00A0A0C.toInt()); setPadding(dp(20), dp(10), dp(20), dp(10))
        }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        head.addView(btn("✕  إغلاق", 0xFF3A3A44.toInt()) { closePanel() })
        head.addView(TextView(this).apply {
            text = "لوحة التحكم"; setTextColor(Color.WHITE); textSize = 18f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        head.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(90), 1) })
        root.addView(head)

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val gauges = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        }
        ramRing = RingView(this).apply { layoutParams = LinearLayout.LayoutParams(dp(130), dp(130)).apply { setMargins(dp(8), 0, dp(8), 0) } }
        tempRing = RingView(this).apply { layoutParams = LinearLayout.LayoutParams(dp(130), dp(130)).apply { setMargins(dp(8), 0, dp(8), 0) } }
        gauges.addView(ramRing); gauges.addView(tempRing)

        val grid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f)
        }
        val r1 = LinearLayout(this); val r2 = LinearLayout(this)
        r1.addView(tile("🧹", "مسح الذاكرة", { false }) { cleanNow() })
        r1.addView(tile("🔕", "عدم الإزعاج", { dndOn() }) { toggleDnd() })
        r1.addView(tile("🔄", "تدوير تلقائي", { sysOn(Settings.System.ACCELEROMETER_ROTATION) }) { toggleSys(Settings.System.ACCELEROMETER_ROTATION) })
        r1.addView(tile("☀", "سطوع تلقائي", { sysOn(Settings.System.SCREEN_BRIGHTNESS_MODE) }) { toggleSys(Settings.System.SCREEN_BRIGHTNESS_MODE) })
        r2.addView(tile("📶", "الإنترنت", { false }) { openWifi() })
        r2.addView(tile("✋", "منع اللمس", { block != null }) { toggleBlock() })
        r2.addView(tile("⌖", "التقاطع", { cross != null }) { toggleCross() })
        r2.addView(tile("📊", "شاشة البيانات", { hud != null }) { toggleHud() })
        grid.addView(r1); grid.addView(r2)
        body.addView(gauges); body.addView(grid)
        root.addView(body)

        val modes = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        listOf(BoostMode.BATTERY to "وضع توفير الطاقة", BoostMode.BALANCED to "الوضع المتوازن", BoostMode.ULTRA to "وضع التسريع").forEach { (m, label) ->
            val b = btn(label, 0xFF22242B.toInt(), 1f) {
                store.mode = m.name; status?.text = ""; refreshTiles(); update()
            }
            modeBtns.add(b to m); modes.addView(b)
        }
        root.addView(modes)
        status = TextView(this).apply { setTextColor(0xFFFF5566.toInt()); textSize = 12f; gravity = Gravity.CENTER; setPadding(0, dp(6), 0, 0) }
        root.addView(status)

        val lp = overlayLp(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
        if (add(root, lp)) { panel = root; refreshTiles(); update() }
    }

    private fun closePanel() { remove(panel); panel = null; ramRing = null; tempRing = null; status = null }

    /** يعيد true إذا كان الجهاز ساخناً */
    private fun update(): Boolean {
        if (rewards.remainingMs() <= 0L) { stopSelf(); return false }
        val s = DeviceMonitor.read(this)
        val rec = Engine.recommend(s, BoostMode.valueOf(store.mode))
        val used = if (s.totalRamMb > 0) (s.totalRamMb - s.availRamMb).toFloat() / s.totalRamMb else 0f
        ramRing?.set(used, "${(used * 100).toInt()}%", "الذاكرة")
        val t = s.tempC
        if (t != null) tempRing?.set(((t - 20f) / 30f), "%.0f°".format(t), "الحرارة") else tempRing?.set(0f, "—", "الحرارة")
        hud?.text = "الذاكرة ${s.availRamMb} MB • ${t?.let { "%.1f°".format(it) } ?: "—"} • ${s.battery}%"
        if (rec.hot) status?.text = Ar.HOT
        else if (status?.text.isNullOrEmpty()) status?.text = "الموصى به: " + Ar.rec(rec)
        if (rec.hot != hotNotified) {
            hotNotified = rec.hot
            getSystemService(NotificationManager::class.java).notify(1, notif(if (rec.hot) "الجهاز ساخن - خفّض إعدادات اللعبة" else "الشريط العائم يعمل"))
        }
        return rec.hot
    }

    override fun onDestroy() {
        h.removeCallbacksAndMessages(null); scope.cancel()
        remove(bar); remove(panel); remove(hud); remove(cross); remove(block)
        bar = null; panel = null; hud = null; cross = null; block = null
        running = false
        super.onDestroy()
    }
}
