@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.gameturbox

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings as SettingsIcon
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Panel2 = Color(0xFF1B1D24)
private val Green = Color(0xFF2ECC71)
private val Hex = GenericShape { size, _ ->
    val w = size.width; val h = size.height
    moveTo(w * 0.3f, 0f); lineTo(w * 0.7f, 0f); lineTo(w, h * 0.5f); lineTo(w * 0.7f, h); lineTo(w * 0.3f, h); lineTo(0f, h * 0.5f); close()
}

/** يعرض "جاري…" ثم "تم" حول عملية حقيقية، ويعيد نص التأكيد */
typealias ApplyFn = (String, suspend () -> String) -> Unit

fun fmtTime(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
}

@Composable
fun Modifier.bounceClick(onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sc by animateFloatAsState(if (pressed) 0.92f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "bounce")
    return this.graphicsLayer { scaleX = sc; scaleY = sc }.clickable(interactionSource = src, indication = null, onClick = onClick)
}

// ====================== شاشة الافتتاح ======================
@Composable
fun Splash(onDone: () -> Unit) {
    val scaleA = remember { Animatable(0.2f) }
    val alphaA = remember { Animatable(0f) }
    val title = remember { Animatable(0f) }
    val prog = remember { Animatable(0f) }
    val inf = rememberInfiniteTransition(label = "splash")
    val rot by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "rot")
    val glow by inf.animateFloat(0.4f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "glow")
    LaunchedEffect(Unit) {
        launch { scaleA.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow)) }
        launch { alphaA.animateTo(1f, tween(700)) }
        delay(600)
        launch { title.animateTo(1f, tween(1000)) }
        prog.animateTo(1f, tween(2000, easing = FastOutSlowInEasing))
        delay(350)
        onDone()
    }
    Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0xFF2A0710), Bg))), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(210.dp)) {
                Canvas(Modifier.fillMaxSize()) {
                    val st = Stroke(5.dp.toPx(), cap = StrokeCap.Round)
                    drawCircle(Red.copy(alpha = 0.10f * glow), radius = size.minDimension / 2.2f)
                    drawArc(Red.copy(alpha = glow), rot, 110f, false, style = st)
                    drawArc(Color(0xFF8A93A6).copy(alpha = 0.7f), rot + 180f, 70f, false, style = st)
                }
                Text("X", fontSize = 110.sp, fontWeight = FontWeight.Black, color = Red,
                    modifier = Modifier.graphicsLayer { scaleX = scaleA.value; scaleY = scaleA.value; alpha = alphaA.value })
            }
            Row {
                "GAME TURBO X".forEachIndexed { i, c ->
                    val a = (title.value * 16f - i).coerceIn(0f, 1f)
                    Text(c.toString(), fontSize = 30.sp, fontWeight = FontWeight.Black,
                        color = if (i >= 10) Red else Color(0xFFE6E6EC),
                        modifier = Modifier.graphicsLayer { alpha = a; translationY = (1f - a) * 40f })
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("أداء أقوى • لعب أسلس", color = Dim, fontSize = 14.sp, modifier = Modifier.graphicsLayer { alpha = title.value })
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp).width(260.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            LinearProgressIndicator(progress = { prog.value }, Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)), color = Red, trackColor = Panel2)
            Spacer(Modifier.height(6.dp))
            Text("جاري التجهيز…", color = Dim, fontSize = 11.sp)
        }
    }
}

// ====================== نافذة "جاري… ثم تم" ======================
@Composable
fun ApplyOverlay(state: Pair<Int, String>?) {
    var last by remember { mutableStateOf<Pair<Int, String>?>(null) }
    if (state != null) last = state
    AnimatedVisibility(state != null, enter = fadeIn(tween(200)), exit = fadeOut(tween(300))) {
        Box(Modifier.fillMaxSize().background(Color(0xCC000000))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
            contentAlignment = Alignment.Center) {
            Column(Modifier.width(300.dp).clip(RoundedCornerShape(18.dp)).background(CardBg)
                .border(1.dp, Red.copy(alpha = 0.6f), RoundedCornerShape(18.dp)).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                val cur = last
                AnimatedContent(cur?.first ?: 1,
                    transitionSpec = { (scaleIn(spring(Spring.DampingRatioMediumBouncy)) + fadeIn()) togetherWith fadeOut() },
                    label = "apply") { stage ->
                    if (stage == 1) {
                        var d by remember { mutableIntStateOf(0) }
                        LaunchedEffect(Unit) { while (true) { delay(300); d = (d + 1) % 4 } }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = Red, modifier = Modifier.size(56.dp))
                            Spacer(Modifier.height(14.dp))
                            Text((cur?.second ?: "") + ".".repeat(d), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Spacer(Modifier.height(14.dp))
                            LinearProgressIndicator(Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)), color = Red, trackColor = Bg)
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(64.dp).clip(CircleShape).background(Green), contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(40.dp))
                            }
                            Spacer(Modifier.height(10.dp))
                            Text("تم", fontSize = 26.sp, fontWeight = FontWeight.Black)
                            Text(cur?.second ?: "", color = Dim, fontSize = 13.sp, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

// ====================== شاشة "أضف لعبتك" ======================
@Composable
fun AddPrompt(onAdd: () -> Unit, onLater: () -> Unit) {
    val pulse by rememberInfiniteTransition(label = "pp").animateFloat(1f, 1.12f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "p")
    Box(Modifier.fillMaxSize().background(Color(0xE60A0A0C)), contentAlignment = Alignment.Center) {
        AnimatedVisibility(true, enter = fadeIn(tween(500)) + scaleIn(tween(500), 0.8f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.graphicsLayer { scaleX = pulse; scaleY = pulse }.size(110.dp).clip(CircleShape)
                    .border(3.dp, Red, CircleShape).background(Color(0x22E5112B)).bounceClick(onAdd), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Add, null, tint = Red, modifier = Modifier.size(56.dp))
                }
                Spacer(Modifier.width(28.dp))
                Column(Modifier.widthIn(max = 380.dp)) {
                    Text("أضف لعبتك", fontSize = 34.sp, fontWeight = FontWeight.Black)
                    Spacer(Modifier.height(6.dp))
                    Text("اختر لعبة من هاتفك لتظهر هنا. تبقى محفوظة في قائمتك حتى تحذفها أنت، والحذف من القائمة لا يمسّ اللعبة نفسها.", color = Dim, fontSize = 14.sp)
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = onAdd, colors = ButtonDefaults.buttonColors(containerColor = Red)) { Text("أضف لعبتك") }
                        Spacer(Modifier.width(8.dp))
                        TextButton(onClick = onLater) { Text("لاحقاً", color = Dim) }
                    }
                }
            }
        }
    }
}

@Composable
fun App(act: ComponentActivity) {
    val ctx: Context = act
    val store = remember { Store(ctx) }
    val rewards = remember { RewardManager(ctx) }
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    var splash by rememberSaveable { mutableStateOf(true) }
    var promptDismissed by rememberSaveable { mutableStateOf(false) }
    var snap by remember { mutableStateOf(DeviceMonitor.read(ctx)) }
    var remMs by remember { mutableLongStateOf(rewards.remainingMs()) }
    var adReady by remember { mutableStateOf(Ads.ready()) }
    var mode by remember { mutableStateOf(BoostMode.valueOf(store.mode)) }
    var screen by remember { mutableIntStateOf(0) }
    var selPkg by remember { mutableStateOf("") }
    var games by remember { mutableStateOf(emptyList<GameApp>()) }
    var others by remember { mutableStateOf(emptyList<GameApp>()) }
    var loaded by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    var gameDlg by remember { mutableStateOf<GameApp?>(null) }
    var removeDlg by remember { mutableStateOf<GameApp?>(null) }
    var lastClean by remember { mutableStateOf("") }
    var apply by remember { mutableStateOf<Pair<Int, String>?>(null) }
    val rec = Engine.recommend(snap, mode)

    fun toast(s: String) { scope.launch { snack.showSnackbar(s) } }
    suspend fun load() {
        val r = withContext(Dispatchers.Default) { Games.load(ctx, store) }
        games = r.first; others = r.second; loaded = true
    }
    fun reload() { scope.launch { load() } }
    val runApply: ApplyFn = { work, action ->
        scope.launch {
            apply = 1 to work
            val t = System.currentTimeMillis()
            val doneText = try { action() } catch (e: Exception) { "" }
            val el = System.currentTimeMillis() - t
            if (el < 1100) delay(1100 - el)
            apply = 2 to doneText
            delay(1200)
            apply = null
        }
    }
    fun needTurbo(): Boolean {
        if (remMs > 0) return false
        toast("شاهد إعلاناً لتفعيل Turbo أولاً"); showTime = true; return true
    }
    fun startOverlay() {
        if (!Settings.canDrawOverlays(ctx)) { toast("امنح صلاحية الظهور فوق التطبيقات من الإعدادات ← الأدوات"); return }
        try { ctx.startForegroundService(Intent(ctx, OverlayService::class.java)) } catch (e: Exception) { }
    }
    fun cleanNow(exclude: Set<String> = emptySet()) {
        if (Engine.isHot(snap)) { toast(Ar.HOT); return }
        runApply("جاري تنظيف الذاكرة بسرعة") {
            val (b, a) = Booster.clean(ctx, exclude)
            lastClean = "الذاكرة المتاحة قبل: $b MB، بعد: $a MB"
            lastClean
        }
    }
    fun play(g: GameApp) {
        val gs = store.settings(g.pkg)
        scope.launch {
            if (remMs > 0) {
                if (Engine.isHot(snap)) { if (gs.heat) toast(Ar.HOT) }
                else if (gs.clean) {
                    val (b, a) = Booster.clean(ctx, setOf(g.pkg))
                    toast("الذاكرة المتاحة قبل: $b MB، بعد: $a MB")
                }
                if (gs.overlay && Settings.canDrawOverlays(ctx)) startOverlay()
            } else toast("Turbo غير مفعّل: تُشغَّل اللعبة بدون تحسين")
            val li = ctx.packageManager.getLaunchIntentForPackage(g.pkg)
            if (li != null) ctx.startActivity(li) else toast("تعذّر تشغيل اللعبة")
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val lc = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(splash) {
        if (!splash && Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    LaunchedEffect(Unit) {
        lc.repeatOnLifecycle(Lifecycle.State.STARTED) {
            load()
            while (true) {
                snap = DeviceMonitor.read(ctx)
                remMs = rewards.remainingMs()
                adReady = Ads.ready()
                if (!adReady) Ads.load(ctx)
                delay(2000)
            }
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(Modifier.fillMaxSize().background(Bg)) {
            if (splash) {
                Splash { splash = false }
            } else {
                Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                    AnimatedContent(screen, transitionSpec = {
                        (fadeIn(tween(300)) + slideInHorizontally(tween(300)) { if (targetState > initialState) it / 4 else -it / 4 }) togetherWith fadeOut(tween(200))
                    }, label = "screen") { sc ->
                        if (sc == 0) {
                            val sel = games.firstOrNull { it.pkg == selPkg } ?: games.firstOrNull()
                            HomeScreen(snap, rec, remMs, games, sel,
                                onSelect = { selPkg = it.pkg },
                                onPlay = { sel?.let(::play) },
                                onGameSettings = { gameDlg = sel },
                                onAddGame = { showAdd = true }, onAddTime = { showTime = true },
                                onClean = { if (!needTurbo()) cleanNow() },
                                onSettings = { screen = 1 }, onExit = { act.finish() })
                        } else {
                            SettingsScreen(act, store, snap, rec, mode, lastClean, runApply,
                                onMode = { mode = it; store.mode = it.name },
                                onClean = { if (!needTurbo()) cleanNow() },
                                onStartBar = { if (!needTurbo()) startOverlay() },
                                onBack = { screen = 0 })
                        }
                    }
                    SnackbarHost(snack, Modifier.align(Alignment.BottomCenter))
                }
                if (loaded && games.isEmpty() && !promptDismissed && !showAdd && apply == null)
                    AddPrompt(onAdd = { showAdd = true }, onLater = { promptDismissed = true })
                ApplyOverlay(apply)
            }
        }

        if (!splash && showTime) AlertDialog(
            onDismissRequest = { showTime = false },
            title = { Text("إضافة وقت Turbo") },
            text = {
                Column {
                    Text("شاهد إعلاناً واحداً لتحصل على ساعتين (120 دقيقة) إضافيتين.")
                    Spacer(Modifier.height(6.dp))
                    Text("الوقت الحالي: " + if (remMs > 0) fmtTime(remMs) else "غير مفعّل", color = Dim)
                    Text("الحد الأقصى المتراكم 4 ساعات. يستمر العدّاد بعد إغلاق التطبيق.", color = Dim, fontSize = 12.sp)
                    if (!adReady) Text("جارٍ تحميل الإعلان…", color = Red, fontSize = 12.sp)
                }
            },
            confirmButton = {
                Button(enabled = adReady && remMs < RewardManager.CAP_MS, colors = ButtonDefaults.buttonColors(containerColor = Red),
                    onClick = {
                        showTime = false
                        Ads.show(act,
                            onReward = {
                                runApply("جاري إضافة الوقت") { rewards.grant(); remMs = rewards.remainingMs(); "أُضيفت 120 دقيقة Turbo" }
                            },
                            onFail = { toast("لم تُمنح المكافأة: أُغلق الإعلان قبل اكتماله أو فشل") })
                    }) { Text("شاهد الإعلان") }
            },
            dismissButton = { TextButton(onClick = { showTime = false }) { Text("إلغاء") } }
        )

        if (!splash && showAdd) {
            var query by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { showAdd = false },
                confirmButton = { TextButton(onClick = { showAdd = false }) { Text("إغلاق") } },
                title = { Text("اختر لعبتك") },
                text = {
                    Column {
                        OutlinedTextField(value = query, onValueChange = { query = it }, singleLine = true,
                            placeholder = { Text("ابحث باسم اللعبة") }, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                        Text("الألعاب المعروفة للنظام تظهر أولاً وعليها علامة 🎮", color = Dim, fontSize = 11.sp)
                        LazyColumn(Modifier.heightIn(max = 240.dp)) {
                            items(others.filter { it.name.contains(query, ignoreCase = true) }, key = { it.pkg }) { a ->
                                Row(Modifier.fillMaxWidth().clickable {
                                    showAdd = false
                                    runApply("جاري إضافة اللعبة بسرعة") {
                                        store.add(a.pkg); selPkg = a.pkg; load(); "تمت إضافة ${a.name} وستبقى محفوظة"
                                    }
                                }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    a.icon?.let { Image(it, null, Modifier.size(36.dp).clip(RoundedCornerShape(8.dp))) }
                                    Spacer(Modifier.width(10.dp))
                                    Text(a.name, Modifier.weight(1f), maxLines = 1)
                                    if (a.isGame) Text("🎮", fontSize = 16.sp)
                                }
                            }
                        }
                    }
                })
        }

        if (!splash) gameDlg?.let { g ->
            GameSettingsDialog(g, snap, rec, store, runApply,
                onRemove = { gameDlg = null; removeDlg = g }) { gameDlg = null }
        }
        if (!splash) removeDlg?.let { g ->
            AlertDialog(
                onDismissRequest = { removeDlg = null },
                title = { Text("إزالة ${g.name}؟") },
                text = { Text("ستُزال من قائمتك فقط، ولن تُحذف اللعبة من هاتفك. يمكنك إضافتها لاحقاً.") },
                confirmButton = {
                    Button(colors = ButtonDefaults.buttonColors(containerColor = Red), onClick = {
                        removeDlg = null
                        runApply("جاري الإزالة") { store.remove(g.pkg); load(); "أُزيلت ${g.name} من القائمة" }
                    }) { Text("موافق") }
                },
                dismissButton = { TextButton(onClick = { removeDlg = null }) { Text("إلغاء") } })
        }
    }
}

@Composable
fun IconBtn(icon: ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).background(Panel2).bounceClick(onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Color.White)
    }
}

@Composable
fun BatteryIcon(pct: Int) {
    Box(Modifier.size(34.dp, 16.dp).border(1.5.dp, Color.White, RoundedCornerShape(3.dp)).padding(2.dp)) {
        Box(Modifier.fillMaxHeight().fillMaxWidth((pct.coerceIn(0, 100)) / 100f)
            .background(if (pct < 20) Red else Green, RoundedCornerShape(1.dp)))
    }
}

@Composable
fun HomeScreen(
    s: DeviceSnapshot, rec: Rec, remMs: Long, games: List<GameApp>, sel: GameApp?,
    onSelect: (GameApp) -> Unit, onPlay: () -> Unit, onGameSettings: () -> Unit, onAddGame: () -> Unit,
    onAddTime: () -> Unit, onClean: () -> Unit, onSettings: () -> Unit, onExit: () -> Unit
) {
    val time = remember(s) { SimpleDateFormat("hh:mm", Locale("ar")).format(Date()) }
    val pulse by rememberInfiniteTransition(label = "hp").animateFloat(1f, 1.07f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "h")
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF14161C), Bg)))) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).align(Alignment.TopStart),
            verticalAlignment = Alignment.CenterVertically) {
            Text("GAME TURBO ", color = Color(0xFFD8D8DE), fontSize = 22.sp, fontWeight = FontWeight.Black)
            Text("X", color = Red, fontSize = 30.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.width(26.dp))
            Text(time, color = Dim, fontSize = 12.sp)
            Spacer(Modifier.width(12.dp))
            BatteryIcon(s.battery)
            Spacer(Modifier.width(6.dp))
            Text("${s.battery}%", fontSize = 13.sp)
            Spacer(Modifier.width(18.dp))
            Text("⚡ " + if (remMs > 0) fmtTime(remMs) else "غير مفعّل", color = if (remMs > 0) Color.White else Dim, fontSize = 14.sp)
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Filled.Add, "إضافة وقت", Modifier.size(34.dp).bounceClick(onAddTime), tint = Color.White)
            Spacer(Modifier.weight(1f))
            IconBtn(Icons.Filled.ArrowBack, onExit); Spacer(Modifier.width(10.dp))
            IconBtn(Icons.Filled.Delete, onClean); Spacer(Modifier.width(10.dp))
            IconBtn(Icons.Filled.SettingsIcon, onSettings)
        }
        Text("X", Modifier.align(Alignment.Center).graphicsLayer { scaleX = 1f + (pulse - 1f) * 0.3f; scaleY = 1f + (pulse - 1f) * 0.3f },
            fontSize = 240.sp, fontWeight = FontWeight.Black,
            style = TextStyle(brush = Brush.verticalGradient(listOf(Color(0xFF8FA0B8), Color(0xFF1C2230), Color(0xFF445066)))))
        Column(Modifier.align(Alignment.CenterStart).padding(top = 64.dp, bottom = 90.dp).width(250.dp)) {
            if (games.isEmpty()) Text("اضغط + لإضافة لعبتك", color = Red, modifier = Modifier.padding(16.dp).graphicsLayer { scaleX = pulse; scaleY = pulse })
            LazyColumn {
                items(games, key = { it.pkg }) { g ->
                    var vis by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { vis = true }
                    AnimatedVisibility(vis, enter = fadeIn(tween(350)) + slideInHorizontally(tween(350)) { -it / 2 }) {
                        val on = g.pkg == sel?.pkg
                        Row(Modifier.fillMaxWidth().clickable { onSelect(g) }
                            .drawBehind {
                                if (on) {
                                    drawLine(Red, Offset(0f, 0f), Offset(size.width, 0f), 2.dp.toPx())
                                    drawLine(Red, Offset(0f, size.height), Offset(size.width, size.height), 2.dp.toPx())
                                }
                            }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            g.icon?.let { Image(it, null, Modifier.size(56.dp).clip(RoundedCornerShape(14.dp))) }
                            Spacer(Modifier.width(14.dp))
                            Column {
                                if (g.version.isNotEmpty()) Text("الإصدار ${g.version}", color = Dim, fontSize = 11.sp, maxLines = 1)
                                Text(g.name, fontSize = 16.sp, maxLines = 2)
                            }
                        }
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.BottomStart).padding(16.dp).size(58.dp).clip(RoundedCornerShape(8.dp))
            .background(Panel2).bounceClick(onAddGame), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Add, "إضافة لعبة", tint = Color.White)
        }
        AnimatedContent(sel, Modifier.align(Alignment.CenterEnd).padding(end = 24.dp, top = 60.dp), transitionSpec = {
            (slideInHorizontally(tween(350)) { it / 3 } + fadeIn(tween(350))) togetherWith (slideOutHorizontally(tween(250)) { -it / 3 } + fadeOut(tween(250)))
        }, label = "selgame") { g ->
            if (g != null) Column(horizontalAlignment = Alignment.End) {
                Text(g.name, fontSize = 38.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, maxLines = 2)
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(width = 230.dp, height = 56.dp).clip(RoundedCornerShape(6.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF7A0A18), Color(0xFF3A0610)))).bounceClick(onPlay),
                        contentAlignment = Alignment.Center) { Text("ابدأ اللعب", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.size(58.dp).clip(Hex).border(1.5.dp, Red, Hex).bounceClick(onGameSettings),
                        contentAlignment = Alignment.Center) { Icon(Icons.Filled.SettingsIcon, "إعدادات اللعبة", tint = Color.White) }
                }
            }
        }
        Text("الذاكرة المتاحة ${s.availRamMb} MB  •  الحرارة ${s.tempC?.let { "%.1f°".format(it) } ?: "غير متاحة"}  •  فئة الجهاز: ${Ar.tiers[rec.tier]}  •  الموصى به: ${Ar.rec(rec)}",
            Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp), color = Dim, fontSize = 11.sp)
        if (rec.hot) Text(Ar.HOT, Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp), color = Red, fontSize = 11.sp)
    }
}

@Composable
fun Chips(options: List<String>, selected: Int, enabled: (Int) -> Boolean, onSel: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEachIndexed { i, o ->
            FilterChip(selected = selected == i, enabled = enabled(i), onClick = { onSel(i) }, label = { Text(o) })
        }
    }
}

@Composable
fun SwitchRow(title: String, desc: String, v: Boolean, onChange: (Boolean) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Switch(checked = v, onCheckedChange = onChange,
                colors = SwitchDefaults.colors(checkedTrackColor = Red, checkedThumbColor = Color.White))
        }
        if (desc.isNotEmpty()) Text(desc, color = Dim, fontSize = 12.sp)
        HorizontalDivider(Modifier.padding(top = 8.dp), color = Panel2)
    }
}

@Composable
fun GameSettingsDialog(
    g: GameApp, s: DeviceSnapshot, rec: Rec, store: Store, onApply: ApplyFn, onRemove: () -> Unit, onClose: () -> Unit
) {
    var gs by remember(g.pkg) { mutableStateOf(store.settings(g.pkg)) }
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = {
            Button(colors = ButtonDefaults.buttonColors(containerColor = Red), onClick = {
                val saved = gs
                onClose()
                onApply("جاري حفظ إعدادات ${g.name} بسرعة") { store.save(g.pkg, saved); "حُفظت إعدادات ${g.name}" }
            }) { Text("موافق") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onClose) { Text("إلغاء") }
                TextButton(onClick = onRemove) { Text("إزالة من القائمة", color = Dim) }
            }
        },
        title = { Text(g.name) },
        text = {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("هذه قيم مقترحة تضبطها من إعدادات اللعبة نفسها، فلا يستطيع أي تطبيق فرض FPS أو دقة على لعبة أخرى. الخيارات الأعلى من معدل تحديث شاشتك (${s.maxRefresh}Hz) معطّلة.",
                        color = Dim, fontSize = 12.sp)
                    Text("الموصى به لجهازك: " + Ar.rec(rec), color = Red, fontSize = 13.sp)
                    Text("تعديل معدل الإطارات", fontWeight = FontWeight.Bold)
                    Chips(listOf("تلقائي") + Engine.FPS.map { "$it" }, if (gs.fps == 0) 0 else Engine.FPS.indexOf(gs.fps) + 1,
                        enabled = { it == 0 || Engine.FPS[it - 1] <= s.maxRefresh },
                        onSel = { gs = gs.copy(fps = if (it == 0) 0 else Engine.FPS[it - 1]) })
                    Text("الجودة", fontWeight = FontWeight.Bold)
                    Chips(listOf("تلقائي") + Engine.QUAL.map { Ar.quality(it) }, if (gs.quality.isEmpty()) 0 else Engine.QUAL.indexOf(gs.quality) + 1,
                        enabled = { true }, onSel = { gs = gs.copy(quality = if (it == 0) "" else Engine.QUAL[it - 1]) })
                    Text("الدقة", fontWeight = FontWeight.Bold)
                    Chips(listOf("تلقائي") + Engine.RES.map { "${it}p" }, if (gs.res == 0) 0 else Engine.RES.indexOf(gs.res) + 1,
                        enabled = { true }, onSel = { gs = gs.copy(res = if (it == 0) 0 else Engine.RES[it - 1]) })
                    SwitchRow("تنظيف الذاكرة قبل التشغيل", "", gs.clean) { gs = gs.copy(clean = it) }
                    SwitchRow("إظهار الشريط العائم", "", gs.overlay) { gs = gs.copy(overlay = it) }
                    SwitchRow("تنبيه عند ارتفاع الحرارة", "", gs.heat) { gs = gs.copy(heat = it) }
                }
            }
        })
}

@Composable
fun ModeCard(modifier: Modifier, title: String, rec: Rec, selected: Boolean, onClick: () -> Unit) {
    val sc by animateFloatAsState(if (selected) 1.04f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "mc")
    val col by animateColorAsState(if (selected) Red else Color(0xFF3A3A44), label = "mcc")
    Column(modifier.graphicsLayer { scaleX = sc; scaleY = sc }.clip(RoundedCornerShape(10.dp)).background(Color(0xFF0E0E12))
        .border(if (selected) 2.dp else 1.dp, col, RoundedCornerShape(10.dp))
        .bounceClick(onClick).padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("${rec.fps}", fontSize = 34.sp, fontWeight = FontWeight.Black, color = if (selected) Red else Color.White)
        Text("إطار/ث", color = Dim, fontSize = 11.sp)
        Spacer(Modifier.height(6.dp))
        Text("جودة ${Ar.quality(rec.quality)} • ${rec.res}p", fontSize = 12.sp, color = Dim)
        Spacer(Modifier.height(8.dp))
        Text(title, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Ring(frac: Float, big: String, small: String) {
    val f by animateFloatAsState(frac.coerceIn(0f, 1f), tween(700), label = "ring")
    Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(8.dp)) {
            val st = Stroke(12.dp.toPx(), cap = StrokeCap.Round)
            drawArc(Color(0xFF2A2A30), 135f, 270f, false, style = st)
            drawArc(Red, 135f, 270f * f, false, style = st)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(big, fontSize = 26.sp, fontWeight = FontWeight.Black)
            Text(small, color = Dim, fontSize = 11.sp)
        }
    }
}

@Composable
fun PermRow(title: String, desc: String, ok: Boolean, onGrant: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(desc, color = Dim, fontSize = 12.sp)
            }
            if (ok) Text("ممنوحة ✓", color = Green)
            else Button(onClick = onGrant, colors = ButtonDefaults.buttonColors(containerColor = Red)) { Text("منح") }
        }
        HorizontalDivider(Modifier.padding(top = 8.dp), color = Panel2)
    }
}

@Composable
fun SettingsScreen(
    act: ComponentActivity, store: Store, s: DeviceSnapshot, rec: Rec, mode: BoostMode, lastClean: String, onApply: ApplyFn,
    onMode: (BoostMode) -> Unit, onClean: () -> Unit, onStartBar: () -> Unit, onBack: () -> Unit
) {
    val tabs = listOf("إعداد التحسين", "الأداء", "الذاكرة", "الأدوات والصلاحيات", "حول التطبيق")
    var tab by remember { mutableIntStateOf(0) }
    val pkgUri = Uri.parse("package:${act.packageName}")
    fun setMode(m: BoostMode) { onApply("جاري تطبيق الوضع بسرعة") { onMode(m); "تم تفعيل: ${Ar.mode(m)}" } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().background(CardBg).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Icons.Filled.ArrowBack, onBack)
            Spacer(Modifier.width(14.dp))
            Text("الإعدادات", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Row(Modifier.weight(1f)) {
            Column(Modifier.width(250.dp).fillMaxHeight().background(CardBg).verticalScroll(rememberScrollState())) {
                tabs.forEachIndexed { i, t ->
                    Box(Modifier.fillMaxWidth().clickable { tab = i }
                        .background(if (tab == i) Brush.horizontalGradient(listOf(Color(0xFF2A2F4A), Color(0xFF5A1626))) else Brush.horizontalGradient(listOf(CardBg, CardBg)))
                        .drawBehind { if (tab == i) drawLine(Red, Offset(size.width, 0f), Offset(size.width, size.height), 4.dp.toPx()) }
                        .padding(horizontal = 20.dp, vertical = 22.dp)) {
                        Text(t, Modifier.fillMaxWidth(), textAlign = TextAlign.End, fontSize = 15.sp)
                    }
                }
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AnimatedContent(tab, Modifier.weight(1f).fillMaxHeight(), transitionSpec = {
                    (fadeIn(tween(250)) + slideInVertically(tween(250)) { it / 12 }) togetherWith fadeOut(tween(150))
                }, label = "tab") { tb ->
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
                        when (tb) {
                            0 -> {
                                Text("اختر وضع التحسين. الأرقام توصيات حقيقية محسوبة من إمكانيات جهازك (${Ar.tiers[rec.tier]}) وشاشتك (${s.maxRefresh}Hz).", color = Dim, fontSize = 13.sp)
                                Spacer(Modifier.height(14.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    listOf(BoostMode.BATTERY to "وضع توفير الطاقة", BoostMode.BALANCED to "الوضع المتوازن", BoostMode.ULTRA to "وضع التسريع").forEach { (m, t) ->
                                        ModeCard(Modifier.weight(1f), t, Engine.recommend(s, m), mode == m) { setMode(m) }
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(selected = mode == BoostMode.AUTO, onClick = { setMode(BoostMode.AUTO) }, label = { Text("تلقائي ذكي") })
                                    FilterChip(selected = mode == BoostMode.LOW_END, onClick = { setMode(BoostMode.LOW_END) }, label = { Text("للأجهزة الضعيفة") })
                                }
                                Spacer(Modifier.height(10.dp))
                                Text("الوضع الفعلي الآن: ${Ar.mode(rec.mode)} • الموصى به: ${Ar.rec(rec)}", color = Red, fontSize = 13.sp)
                                if (rec.hot) Text(Ar.HOT, color = Red, fontSize = 13.sp)
                            }
                            1 -> {
                                var c by remember { mutableStateOf(store.defClean) }
                                var o by remember { mutableStateOf(store.defOverlay) }
                                var h by remember { mutableStateOf(store.defHeat) }
                                Text("الإعدادات الافتراضية للألعاب الجديدة (يمكن تغييرها لكل لعبة).", color = Dim, fontSize = 13.sp)
                                SwitchRow("تنظيف الذاكرة قبل اللعب", "ينهي العمليات الخلفية الآمنة لتطبيقات المستخدم فقط عبر واجهة Android الرسمية.", c) { c = it; store.defClean = it }
                                SwitchRow("إظهار الشريط العائم تلقائياً", "يظهر فوق اللعبة ويفتح لوحة التحكم.", o) { o = it; store.defOverlay = it }
                                SwitchRow("تنبيه عند ارتفاع الحرارة", "يوقف التنظيف ويعرض تحذيراً ويقترح تخفيض الإعدادات.", h) { h = it; store.defHeat = it }
                                Spacer(Modifier.height(8.dp))
                                val cr = act.contentResolver
                                val canWrite = Settings.System.canWrite(act)
                                var br by remember { mutableFloatStateOf(try { Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128).toFloat() } catch (e: Exception) { 128f }) }
                                var ps by remember { mutableFloatStateOf(try { Settings.System.getInt(cr, "pointer_speed", 0).toFloat() } catch (e: Exception) { 0f }) }
                                val sc = SliderDefaults.colors(thumbColor = Red, activeTrackColor = Red)
                                fun needWrite() { act.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkgUri)) }
                                Text("سطوع الشاشة: ${(br / 255f * 100).toInt()}%", fontWeight = FontWeight.Bold)
                                Slider(br, { br = it }, valueRange = 1f..255f, colors = sc, onValueChangeFinished = {
                                    if (canWrite) try {
                                        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, 0)
                                        Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, br.toInt())
                                    } catch (e: Exception) { } else needWrite()
                                })
                                Text("سرعة المؤشر: ${ps.toInt()}", fontWeight = FontWeight.Bold)
                                Slider(ps, { ps = it }, valueRange = -7f..7f, steps = 13, colors = sc, onValueChangeFinished = {
                                    if (canWrite) try { Settings.System.putInt(cr, "pointer_speed", ps.toInt()) } catch (e: Exception) { } else needWrite()
                                })
                                Text("سرعة المؤشر تؤثر على الماوس ولوحة اللمس الخارجية فقط، ولا تغيّر حساسية شاشة اللمس. يلزم منح إذن تعديل إعدادات النظام.", color = Dim, fontSize = 12.sp)
                                Spacer(Modifier.height(10.dp))
                                Button(onClick = onStartBar, colors = ButtonDefaults.buttonColors(containerColor = Red)) {
                                    Text(if (OverlayService.running) "الشريط العائم يعمل" else "تشغيل الشريط العائم الآن")
                                }
                            }
                            2 -> {
                                val used = if (s.totalRamMb > 0) (s.totalRamMb - s.availRamMb).toFloat() / s.totalRamMb else 0f
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Ring(used, "${(used * 100).toInt()}%", "المستخدمة")
                                    Spacer(Modifier.width(24.dp))
                                    Column {
                                        Text("المتاحة: ${s.availRamMb} MB من ${s.totalRamMb} MB", fontSize = 15.sp)
                                        Text("المساحة الحرة: %.1f GB".format(s.freeStorageGb), color = Dim)
                                        Spacer(Modifier.height(10.dp))
                                        Button(onClick = onClean, colors = ButtonDefaults.buttonColors(containerColor = Red)) { Text("تنظيف الذاكرة الآن") }
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                if (lastClean.isNotEmpty()) Text(lastClean, color = Red)
                                Text("قد يعيد النظام تشغيل بعض التطبيقات، ولذلك تُعرض النتيجة الفعلية بالأرقام. يتطلب التنظيف وقت Turbo فعّالاً.", color = Dim, fontSize = 12.sp)
                            }
                            3 -> {
                                val nm = act.getSystemService(NotificationManager::class.java)
                                PermRow("الظهور فوق التطبيقات", "ضروري للشريط العائم ولوحة التحكم داخل اللعبة.", Settings.canDrawOverlays(act)) {
                                    act.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkgUri))
                                }
                                PermRow("الوصول إلى عدم الإزعاج", "لزر عدم الإزعاج في اللوحة (يمنع الإشعارات أثناء اللعب).", nm.isNotificationPolicyAccessGranted) {
                                    act.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                                }
                                PermRow("تعديل إعدادات النظام", "لأزرار التدوير والسطوع التلقائي ولشرائح السطوع وسرعة المؤشر.", Settings.System.canWrite(act)) {
                                    act.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkgUri))
                                }
                            }
                            else -> {
                                Text("GAME TURBO X • الإصدار 1.0", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                Spacer(Modifier.height(10.dp))
                                Text("ما يفعله التطبيق فعلياً:", color = Red, fontWeight = FontWeight.Bold)
                                Text("• قراءة حقيقية للذاكرة والحرارة والبطارية والتخزين وشاشة الجهاز.\n• تنظيف الذاكرة بواجهة رسمية وعرض الفرق الفعلي.\n• أدوات داخل اللعبة: عدم الإزعاج، التدوير والسطوع التلقائي، منع اللمس، التقاطع، شاشة البيانات.\n• توصيات FPS والجودة والدقة حسب فئة جهازك.", fontSize = 13.sp)
                                Spacer(Modifier.height(10.dp))
                                Text("ما لا يستطيع أي تطبيق عادي فعله (لذلك لم نضعه):", color = Red, fontWeight = FontWeight.Bold)
                                Text("• فرض FPS أو دقة داخل لعبة أخرى.\n• تغيير تردد المعالج أو المعالج الرسومي أو تبريده فيزيائياً.\n• قراءة حِمل المعالج الفعلي (يمنعها Android منذ الإصدار 8).\n• تغيير حساسية شاشة اللمس أو احتكاك التمرير على مستوى النظام.", fontSize = 13.sp, color = Dim)
                            }
                        }
                    }
                }
            }
        }
    }
}
