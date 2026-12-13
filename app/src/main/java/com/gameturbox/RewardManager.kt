package com.gameturbox

import android.app.Activity
import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.OnUserEarnedRewardListener
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback

/**
 * الوقت المتبقي يُحفظ كنقطة مرجعية (المتبقي + عدّاد boot + elapsedRealtime + الساعة).
 * - نفس الإقلاع: يُحسب بـ elapsedRealtime فلا يؤثر تغيير ساعة الهاتف.
 * - بعد إعادة التشغيل: يُحسب بفارق الساعة، وإرجاع الساعة للخلف يوقف العدّ ولا يزيد الوقت.
 */
class RewardManager(ctx: Context) {
    private val app = ctx.applicationContext
    private val sp = app.getSharedPreferences("turbo", Context.MODE_PRIVATE)

    companion object {
        const val GRANT_MS = 120 * 60_000L
        const val CAP_MS = 240 * 60_000L
    }

    private fun boot() = Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT, -1)

    private fun save(rem: Long) {
        sp.edit().putLong("rem", rem).putInt("boot", boot())
            .putLong("el", SystemClock.elapsedRealtime()).putLong("wall", System.currentTimeMillis()).apply()
    }

    @Synchronized
    fun remainingMs(): Long {
        val saved = sp.getLong("rem", 0L)
        if (saved <= 0L) return 0L
        val nowE = SystemClock.elapsedRealtime(); val nowW = System.currentTimeMillis()
        val el = sp.getLong("el", 0L)
        val used = if (sp.getInt("boot", -2) == boot() && nowE >= el) nowE - el
        else maxOf(0L, nowW - sp.getLong("wall", nowW))
        val rem = maxOf(0L, saved - used)
        save(rem)
        return rem
    }

    @Synchronized
    fun grant() { save(minOf(remainingMs() + GRANT_MS, CAP_MS)) }
}

object Ads {
    private var ad: RewardedAd? = null
    private var loading = false

    fun init(ctx: Context) { MobileAds.initialize(ctx) {}; load(ctx) }
    fun ready() = ad != null

    fun load(ctx: Context) {
        if (loading || ad != null) return
        loading = true
        RewardedAd.load(ctx.applicationContext, BuildConfig.REWARDED_UNIT_ID, AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(a: RewardedAd) { ad = a; loading = false }
                override fun onAdFailedToLoad(e: LoadAdError) { ad = null; loading = false }
            })
    }

    /** المكافأة تُمنح مرة واحدة فقط وبعد اكتمال المشاهدة (callback المكافأة) ثم إغلاق الإعلان */
    fun show(act: Activity, onReward: () -> Unit, onFail: () -> Unit) {
        val a = ad ?: run { load(act); onFail(); return }
        ad = null
        var earned = false
        a.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                if (earned) onReward() else onFail()
                load(act)
            }
            override fun onAdFailedToShowFullScreenContent(e: AdError) { onFail(); load(act) }
        }
        a.show(act, OnUserEarnedRewardListener { earned = true })
    }
}
