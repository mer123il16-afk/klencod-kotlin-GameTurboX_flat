package com.gameturbox

object Ar {
    val tiers = listOf("ضعيف جداً", "ضعيف", "متوسط", "قوي", "قوي جداً")
    val thermal = listOf("عادية", "خفيفة", "متوسطة", "شديدة", "حرجة", "طوارئ", "إغلاق")
    fun mode(m: BoostMode) = when (m) {
        BoostMode.AUTO -> "تلقائي ذكي"; BoostMode.ULTRA -> "أداء أقصى"; BoostMode.BALANCED -> "متوازن"
        BoostMode.BATTERY -> "توفير الطاقة"; BoostMode.LOW_END -> "للأجهزة الضعيفة"
    }
    fun quality(q: String) = when (q) {
        "Low" -> "منخفضة"; "Medium" -> "متوسطة"; "High" -> "عالية"; "Ultra" -> "فائقة"; else -> q
    }
    fun rec(r: Rec) = "${r.fps} إطار/ث • جودة ${quality(r.quality)} • ${r.res}p"
    const val HOT = "الجهاز ساخن: أُوقفت عمليات التحسين. خفّض إعدادات اللعبة واترك الجهاز يبرد."
}
