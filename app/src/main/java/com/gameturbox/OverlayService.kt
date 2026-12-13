package com.gameturbox

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.ServiceCompat
import kotlin.math.abs

class OverlayService : Service() {
    companion object { @Volatile var running = false }

    private val h = Handler(Looper.getMainLooper())
    private lateinit var wm: WindowManager
    private lateinit var store: Store
    private lateinit var rewards: RewardManager
    private var root: LinearLayout? = null
    private var panel: LinearLayout? = null
    private var info: TextView? = null
    private lateinit var lp: WindowManager.LayoutParams
    private var started = false
    private var hotNotified = false

    private val tick = object : Runnable {
        override fun run() {
            val hot = update()
            h.postDelayed(this, if (hot) 6000L else 3000L)   // أقل نشاطاً عند الحرارة
        }
    }

    override fun onBind(i: Intent?): IBinder? = null

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        store = Store(this); rewards = RewardManager(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("gtx", "GAME TURBO X", NotificationManager.IMPORTANCE_LOW))
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, 1, notif(getString(R.string.svc_running)), type)
    }

    private fun notif(text: String): Notification {
        val pi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, "gtx").setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(getString(R.string.app_name)).setContentText(text)
            .setContentIntent(pi).setOngoing(true).build()
    }

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        if (i?.action == "STOP") { stopSelf(); return START_NOT_STICKY }
        if (!started) {
            started = true; running = true
            buildOverlay()
            h.post(tick)
        }
        return START_NOT_STICKY
    }

    private fun pill(label: String, color: Int, onClick: () -> Unit) = TextView(this).apply {
        text = label; setTextColor(Color.WHITE); textSize = 12f; gravity = Gravity.CENTER
        setPadding(dp(10), dp(6), dp(10), dp(6))
        background = GradientDrawable().apply { setColor(color); cornerRadius = dp(10).toFloat() }
        setOnClickListener { onClick() }
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { setMargins(dp(2), 0, dp(2), 0) }
    }

    private fun buildOverlay() {
        if (!Settings.canDrawOverlays(this)) return
        val btn = TextView(this).apply {
            text = "T"; setTextColor(Color.WHITE); textSize = 18f; gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD; alpha = 0.85f
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFFE5112B.toInt()) }
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
        }
        info = TextView(this).apply { setTextColor(Color.WHITE); textSize = 12f }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
            addView(pill(getString(R.string.ov_hide), 0xFF3A3A44.toInt()) { panel?.visibility = View.GONE })
            addView(pill(getString(R.string.ov_open), 0xFF3A3A44.toInt()) {
                startActivity(Intent(this@OverlayService, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            })
            addView(pill(getString(R.string.ov_stop), 0xFFE5112B.toInt()) { stopSelf() })
        }
        panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; visibility = View.GONE
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                setColor(0xEE101014.toInt()); cornerRadius = dp(14).toFloat(); setStroke(dp(1), 0xFFE5112B.toInt())
            }
            addView(info); addView(row)
        }
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(btn); addView(panel) }
        lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.LEFT; x = store.ovX; y = store.ovY }

        var sx = 0; var sy = 0; var tx = 0f; var ty = 0f; var moved = false
        btn.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = lp.x; sy = lp.y; tx = e.rawX; ty = e.rawY; moved = false; true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - tx).toInt(); val dy = (e.rawY - ty).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    if (moved) { lp.x = sx + dx; lp.y = sy + dy; wm.updateViewLayout(root, lp) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) { store.ovX = lp.x; store.ovY = lp.y }
                    else panel?.visibility = if (panel?.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                    true
                }
                else -> false
            }
        }
        try { wm.addView(root, lp) } catch (e: Exception) { root = null }
    }

    /** يعيد true إذا كان الجهاز ساخناً */
    private fun update(): Boolean {
        val remMin = rewards.remainingMs() / 60000
        if (rewards.remainingMs() <= 0L) { stopSelf(); return false }
        val s = DeviceMonitor.read(this)
        val rec = Engine.recommend(s, BoostMode.valueOf(store.mode))
        val temp = s.tempC?.let { "%.1f°C".format(it) } ?: getString(R.string.na)
        var text = getString(R.string.ov_info, rec.mode.name, s.battery, temp, s.availRamMb, remMin)
        if (rec.hot) text += "\n" + getString(R.string.svc_hot)
        info?.text = text
        info?.setTextColor(if (rec.hot) 0xFFFF5566.toInt() else Color.WHITE)
        if (rec.hot != hotNotified) {
            hotNotified = rec.hot
            getSystemService(NotificationManager::class.java).notify(1,
                notif(getString(if (rec.hot) R.string.svc_hot else R.string.svc_running)))
        }
        return rec.hot
    }

    override fun onDestroy() {
        h.removeCallbacksAndMessages(null)
        root?.let { try { wm.removeView(it) } catch (e: Exception) { } }
        root = null; running = false
        super.onDestroy()
    }
}
