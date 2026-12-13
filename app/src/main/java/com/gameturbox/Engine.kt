package com.gameturbox

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import android.view.Display
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

data class DeviceSnapshot(
    val totalRamMb: Long, val availRamMb: Long, val lowRamDevice: Boolean, val freeStorageGb: Double,
    val battery: Int, val charging: Boolean, val tempC: Float?, val thermal: Int?,
    val cores: Int, val maxMhz: Int?, val soc: String, val maxRefresh: Int
)

object DeviceMonitor {
    fun read(ctx: Context): DeviceSnapshot {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val b = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val lvl = b?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val sc = b?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val st = b?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val t = b?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val thermal = if (Build.VERSION.SDK_INT >= 29)
            (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).currentThermalStatus else null
        val dm = ctx.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val maxRate = dm.getDisplay(Display.DEFAULT_DISPLAY)?.supportedModes
            ?.maxOfOrNull { Math.round(it.refreshRate) } ?: 60
        val cores = Runtime.getRuntime().availableProcessors()
        val maxKhz = (0 until cores).mapNotNull {
            try { File("/sys/devices/system/cpu/cpu$it/cpufreq/cpuinfo_max_freq").readText().trim().toLong() }
            catch (e: Exception) { null }
        }.maxOrNull()
        val stat = StatFs(Environment.getDataDirectory().path)
        return DeviceSnapshot(
            totalRamMb = mi.totalMem / 1048576, availRamMb = mi.availMem / 1048576,
            lowRamDevice = am.isLowRamDevice,
            freeStorageGb = stat.availableBytes / 1073741824.0,
            battery = if (lvl >= 0 && sc > 0) lvl * 100 / sc else -1,
            charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL,
            tempC = if (t != Int.MIN_VALUE && t > 0) t / 10f else null,
            thermal = thermal, cores = cores, maxMhz = maxKhz?.let { (it / 1000).toInt() },
            soc = if (Build.VERSION.SDK_INT >= 31 && Build.SOC_MODEL.isNotBlank()) Build.SOC_MODEL else Build.HARDWARE,
            maxRefresh = maxRate
        )
    }
}

enum class BoostMode { AUTO, ULTRA, BALANCED, BATTERY, LOW_END }

data class Rec(val tier: Int, val mode: BoostMode, val fps: Int, val quality: String, val res: Int, val hot: Boolean)

object Engine {
    val FPS = listOf(30, 45, 60, 70, 90, 120)
    val QUAL = listOf("Low", "Medium", "High", "Ultra")
    val RES = listOf(720, 1080, 1440)

    /** 0 ضعيف جداً ... 4 قوي جداً. تعتمد على RAM المُبلَّغ عنها وأعلى تردد معالج إن توفّر */
    fun tier(s: DeviceSnapshot): Int {
        val gb = s.totalRamMb / 1024.0
        var t = when {
            gb < 2.5 -> 0; gb < 4.3 -> 1; gb < 6.3 -> 2; gb < 8.3 -> 3; else -> 4
        }
        val mhz = s.maxMhz
        if (mhz != null && mhz < 1800) t = minOf(t, 1)
        if (mhz != null && mhz < 2400) t = minOf(t, 2)
        if (s.lowRamDevice) t = 0
        return t
    }

    fun isHot(s: DeviceSnapshot) = (s.thermal ?: 0) >= 2 || (s.tempC ?: 0f) >= 43f

    fun recommend(s: DeviceSnapshot, pref: BoostMode): Rec {
        val t = tier(s); val hot = isHot(s)
        val mode = if (pref != BoostMode.AUTO) pref else when {
            t <= 1 -> BoostMode.LOW_END
            s.battery in 0..19 && !s.charging -> BoostMode.BATTERY
            hot -> BoostMode.BALANCED
            t >= 3 -> BoostMode.ULTRA
            else -> BoostMode.BALANCED
        }
        var (f, q, r) = when (t) {
            0, 1 -> Triple(0, 0, 0); 2 -> Triple(2, 1, 1); 3 -> Triple(4, 2, 1); else -> Triple(5, 3, 2)
        }
        when (mode) {
            BoostMode.BALANCED -> { f = maxOf(0, f - 1); if (t >= 3) q = maxOf(0, q - 1) }
            BoostMode.BATTERY, BoostMode.LOW_END -> { f = 0; q = 0; r = 0 }
            else -> {}
        }
        if (hot) f = maxOf(0, f - 1)
        while (f > 0 && FPS[f] > s.maxRefresh) f--
        return Rec(t, mode, FPS[f], QUAL[q], RES[r], hot)
    }
}

object Booster {
    private fun avail(am: ActivityManager) =
        ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.availMem / 1048576

    /** ينهي العمليات الخلفية الآمنة لتطبيقات المستخدم فقط (واجهة رسمية) ويقيس الفرق الفعلي */
    suspend fun clean(ctx: Context, exclude: Set<String>): Pair<Long, Long> = withContext(Dispatchers.Default) {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val before = avail(am)
        val pm = ctx.packageManager
        val q = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(q, 0).map { it.activityInfo.applicationInfo }.distinctBy { it.packageName }
            .filter { it.packageName != ctx.packageName && it.packageName !in exclude &&
                (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 }
            .forEach { try { am.killBackgroundProcesses(it.packageName) } catch (e: Exception) { } }
        delay(1500)
        before to avail(am)
    }
}
