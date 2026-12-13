@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.gameturbox

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun App(act: ComponentActivity) {
    val ctx: Context = act
    val store = remember { Store(ctx) }
    val rewards = remember { RewardManager(ctx) }
    val scope = rememberCoroutineScope()
    val snack = remember { SnackbarHostState() }
    var snap by remember { mutableStateOf(DeviceMonitor.read(ctx)) }
    var remMs by remember { mutableLongStateOf(rewards.remainingMs()) }
    var adReady by remember { mutableStateOf(Ads.ready()) }
    var overlayOk by remember { mutableStateOf(Settings.canDrawOverlays(ctx)) }
    var ovOn by remember { mutableStateOf(OverlayService.running) }
    var mode by remember { mutableStateOf(BoostMode.valueOf(store.mode)) }
    var tab by remember { mutableIntStateOf(0) }
    var games by remember { mutableStateOf(emptyList<GameApp>()) }
    var others by remember { mutableStateOf(emptyList<GameApp>()) }
    val rec = Engine.recommend(snap, mode)

    fun toast(s: String) { scope.launch { snack.showSnackbar(s) } }
    fun reload() {
        scope.launch {
            val r = withContext(Dispatchers.Default) { Games.load(ctx, store) }
            games = r.first; others = r.second
        }
    }
    fun needTurbo(): Boolean {
        if (remMs > 0) return false
        toast(ctx.getString(R.string.need_turbo)); tab = 3; return true
    }
    fun startOverlay() {
        if (!Settings.canDrawOverlays(ctx)) { toast(ctx.getString(R.string.overlay_need_perm)); return }
        try { ctx.startForegroundService(Intent(ctx, OverlayService::class.java)) } catch (e: Exception) { }
    }
    fun cleanNow(exclude: Set<String>) {
        scope.launch {
            if (Engine.isHot(snap)) toast(ctx.getString(R.string.hot_warn))
            else {
                val (b, a) = Booster.clean(ctx, exclude)
                toast(ctx.getString(R.string.boost_result, b, a))
            }
        }
    }
    fun play(g: GameApp) {
        val gs = store.settings(g.pkg)
        scope.launch {
            if (remMs > 0) {
                if (Engine.isHot(snap)) { if (gs.heat) toast(ctx.getString(R.string.hot_warn)) }
                else if (gs.clean) {
                    val (b, a) = Booster.clean(ctx, setOf(g.pkg))
                    toast(ctx.getString(R.string.boost_result, b, a))
                }
                if (gs.overlay && Settings.canDrawOverlays(ctx)) startOverlay()
            }
            val li = ctx.packageManager.getLaunchIntentForPackage(g.pkg)
            if (li != null) ctx.startActivity(li) else toast(ctx.getString(R.string.launch_fail))
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val lc = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        lc.repeatOnLifecycle(Lifecycle.State.STARTED) {
            reload()
            while (true) {
                snap = DeviceMonitor.read(ctx)
                remMs = rewards.remainingMs()
                adReady = Ads.ready()
                overlayOk = Settings.canDrawOverlays(ctx)
                ovOn = OverlayService.running
                if (!adReady) Ads.load(ctx)
                delay(2000)
            }
        }
    }

    Scaffold(
        containerColor = Bg,
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            NavigationBar(containerColor = CardBg) {
                val items = listOf(
                    R.string.tab_home to Icons.Filled.Home, R.string.tab_games to Icons.Filled.PlayArrow,
                    R.string.tab_boost to Icons.Filled.Build, R.string.tab_turbo to Icons.Filled.Star)
                items.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(selected = tab == i, onClick = { tab = i },
                        icon = { Icon(icon, null) }, label = { Text(stringResource(label)) })
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> HomeScreen(snap, rec, remMs, games.size,
                    onBoost = { if (!needTurbo()) cleanNow(emptySet()) }, onGames = { tab = 1 })
                1 -> GamesScreen(games, others, snap, rec, store, ::play,
                    onAdd = { store.add(it); reload() }, onRemove = { store.remove(it); reload() })
                2 -> BoostScreen(snap, rec, mode, overlayOk, ovOn,
                    onMode = { mode = it; store.mode = it.name },
                    onBoost = { if (!needTurbo()) cleanNow(emptySet()) },
                    onPerm = {
                        act.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${ctx.packageName}")))
                    },
                    onToggleOverlay = {
                        if (ovOn) ctx.startService(Intent(ctx, OverlayService::class.java).setAction("STOP"))
                        else if (!needTurbo()) startOverlay()
                    })
                else -> TurboScreen(remMs, adReady,
                    onWatch = {
                        Ads.show(act,
                            onReward = { rewards.grant(); remMs = rewards.remainingMs(); toast(ctx.getString(R.string.ad_ok)) },
                            onFail = { toast(ctx.getString(R.string.ad_failed)) })
                    })
            }
        }
    }
}

@Composable
fun StatCard(modifier: Modifier = Modifier, label: String, value: String, progress: Float? = null) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = CardBg)) {
        Column(Modifier.padding(14.dp)) {
            Text(label, color = Dim, fontSize = 12.sp)
            Text(value, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            if (progress != null) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, Modifier.fillMaxWidth(),
                    color = Red, trackColor = Bg)
            }
        }
    }
}

fun fmtTime(ms: Long): String {
    val s = ms / 1000
    return "%02d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
}

@Composable
fun HomeScreen(s: DeviceSnapshot, rec: Rec, remMs: Long, gamesCount: Int, onBoost: () -> Unit, onGames: () -> Unit) {
    val tiers = stringArrayResource(R.array.tier_names)
    val th = stringArrayResource(R.array.thermal_names)
    val na = stringResource(R.string.na)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("GAME TURBO X", color = Red, fontSize = 26.sp, fontWeight = FontWeight.Black)
        Card(colors = CardDefaults.cardColors(containerColor = CardBg), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text(stringResource(R.string.perf_status), color = Dim, fontSize = 12.sp)
                Text(tiers[rec.tier], fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(rec.mode.name, color = Red, fontSize = 13.sp)
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.rec_fmt, rec.fps, rec.quality, rec.res), color = Dim, fontSize = 13.sp)
            }
        }
        if (rec.hot) Text(stringResource(R.string.hot_warn), color = Red)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(Modifier.weight(1f), stringResource(R.string.battery),
                if (s.battery >= 0) "${s.battery}%" else na, if (s.battery >= 0) s.battery / 100f else null)
            StatCard(Modifier.weight(1f), stringResource(R.string.temp), s.tempC?.let { "%.1f°C".format(it) } ?: na)
        }
        StatCard(Modifier.fillMaxWidth(), stringResource(R.string.thermal),
            s.thermal?.let { th[it.coerceIn(0, 6)] } ?: na)
        StatCard(Modifier.fillMaxWidth(), stringResource(R.string.ram),
            stringResource(R.string.ram_fmt, s.availRamMb, s.totalRamMb),
            if (s.totalRamMb > 0) (s.totalRamMb - s.availRamMb).toFloat() / s.totalRamMb else null)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(Modifier.weight(1f), stringResource(R.string.storage), stringResource(R.string.storage_fmt, s.freeStorageGb))
            StatCard(Modifier.weight(1f), stringResource(R.string.display), stringResource(R.string.display_fmt, s.maxRefresh))
        }
        StatCard(Modifier.fillMaxWidth(), stringResource(R.string.cpu),
            stringResource(R.string.cpu_fmt, s.cores, s.soc + (s.maxMhz?.let { " • $it MHz" } ?: "")))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard(Modifier.weight(1f), stringResource(R.string.turbo_left),
                if (remMs > 0) fmtTime(remMs) else stringResource(R.string.turbo_off))
            StatCard(Modifier.weight(1f), stringResource(R.string.tab_games), stringResource(R.string.games_count, gamesCount))
        }
        Button(onClick = onBoost, Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Red)) {
            Text(stringResource(R.string.btn_boost))
        }
        OutlinedButton(onClick = onGames, Modifier.fillMaxWidth()) { Text(stringResource(R.string.btn_play)) }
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
fun GameSettingsDialog(g: GameApp, s: DeviceSnapshot, rec: Rec, store: Store, onClose: () -> Unit) {
    var gs by remember(g.pkg) { mutableStateOf(store.settings(g.pkg)) }
    fun upd(n: GameSettings) { gs = n; store.save(g.pkg, n) }
    val auto = stringResource(R.string.auto)
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.btn_close)) } },
        title = { Text(g.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.game_note), color = Dim, fontSize = 12.sp)
                Text(stringResource(R.string.rec_title) + ": " + stringResource(R.string.rec_fmt, rec.fps, rec.quality, rec.res),
                    color = Red, fontSize = 13.sp)
                Text(stringResource(R.string.fps), fontWeight = FontWeight.Bold)
                Chips(listOf(auto) + Engine.FPS.map { "$it" }, if (gs.fps == 0) 0 else Engine.FPS.indexOf(gs.fps) + 1,
                    enabled = { it == 0 || Engine.FPS[it - 1] <= s.maxRefresh },
                    onSel = { upd(gs.copy(fps = if (it == 0) 0 else Engine.FPS[it - 1])) })
                Text(stringResource(R.string.quality), fontWeight = FontWeight.Bold)
                Chips(listOf(auto) + Engine.QUAL, if (gs.quality.isEmpty()) 0 else Engine.QUAL.indexOf(gs.quality) + 1,
                    enabled = { true }, onSel = { upd(gs.copy(quality = if (it == 0) "" else Engine.QUAL[it - 1])) })
                Text(stringResource(R.string.resolution), fontWeight = FontWeight.Bold)
                Chips(listOf(auto) + Engine.RES.map { "${it}p" }, if (gs.res == 0) 0 else Engine.RES.indexOf(gs.res) + 1,
                    enabled = { true }, onSel = { upd(gs.copy(res = if (it == 0) 0 else Engine.RES[it - 1])) })
                SwitchRow(stringResource(R.string.opt_clean), gs.clean) { upd(gs.copy(clean = it)) }
                SwitchRow(stringResource(R.string.opt_overlay), gs.overlay) { upd(gs.copy(overlay = it)) }
                SwitchRow(stringResource(R.string.opt_heat), gs.heat) { upd(gs.copy(heat = it)) }
            }
        }
    )
}

@Composable
fun SwitchRow(label: String, v: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = v, onCheckedChange = onChange)
    }
}

@Composable
fun GamesScreen(
    games: List<GameApp>, others: List<GameApp>, s: DeviceSnapshot, rec: Rec, store: Store,
    onPlay: (GameApp) -> Unit, onAdd: (String) -> Unit, onRemove: (String) -> Unit
) {
    var settingsFor by remember { mutableStateOf<GameApp?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.games_count, games.size), Modifier.weight(1f), fontWeight = FontWeight.Bold)
            Button(onClick = { showAdd = true }, colors = ButtonDefaults.buttonColors(containerColor = Red)) {
                Text(stringResource(R.string.btn_add))
            }
        }
        Spacer(Modifier.height(10.dp))
        if (games.isEmpty()) Text(stringResource(R.string.no_games), color = Dim)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(games, key = { it.pkg }) { g ->
                Card(colors = CardDefaults.cardColors(containerColor = CardBg), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            g.icon?.let { Image(it, null, Modifier.size(44.dp)) }
                            Spacer(Modifier.width(12.dp))
                            Text(g.name, Modifier.weight(1f), fontWeight = FontWeight.Bold, maxLines = 2)
                            Button(onClick = { onPlay(g) }, colors = ButtonDefaults.buttonColors(containerColor = Red)) {
                                Text(stringResource(R.string.btn_play))
                            }
                        }
                        Row {
                            TextButton(onClick = { settingsFor = g }) { Text(stringResource(R.string.tab_boost)) }
                            TextButton(onClick = { onRemove(g.pkg) }) { Text(stringResource(R.string.btn_remove), color = Dim) }
                        }
                    }
                }
            }
        }
    }
    settingsFor?.let { GameSettingsDialog(it, s, rec, store) { settingsFor = null } }
    if (showAdd) AlertDialog(
        onDismissRequest = { showAdd = false },
        confirmButton = { TextButton(onClick = { showAdd = false }) { Text(stringResource(R.string.btn_close)) } },
        title = { Text(stringResource(R.string.add_title)) },
        text = {
            LazyColumn {
                items(others, key = { it.pkg }) { a ->
                    Row(Modifier.fillMaxWidth().clickable { onAdd(a.pkg); showAdd = false }.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        a.icon?.let { Image(it, null, Modifier.size(36.dp)) }
                        Spacer(Modifier.width(10.dp))
                        Text(a.name)
                    }
                }
            }
        }
    )
}

@Composable
fun BoostScreen(
    s: DeviceSnapshot, rec: Rec, mode: BoostMode, overlayOk: Boolean, ovOn: Boolean,
    onMode: (BoostMode) -> Unit, onBoost: () -> Unit, onPerm: () -> Unit, onToggleOverlay: () -> Unit
) {
    val names = mapOf(
        BoostMode.AUTO to stringResource(R.string.mode_auto), BoostMode.ULTRA to stringResource(R.string.mode_ultra),
        BoostMode.BALANCED to stringResource(R.string.mode_balanced), BoostMode.BATTERY to stringResource(R.string.mode_battery),
        BoostMode.LOW_END to stringResource(R.string.mode_lowend))
    val tiers = stringArrayResource(R.array.tier_names)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = CardBg), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text(stringResource(R.string.rec_title), color = Dim, fontSize = 12.sp)
                Text(tiers[rec.tier] + " • " + (names[rec.mode] ?: ""), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(stringResource(R.string.rec_fmt, rec.fps, rec.quality, rec.res), color = Red)
            }
        }
        if (rec.hot) Text(stringResource(R.string.hot_warn), color = Red)
        Text(stringResource(R.string.mode_title), fontWeight = FontWeight.Bold)
        BoostMode.values().forEach { m ->
            Row(Modifier.fillMaxWidth().clickable { onMode(m) }, verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = mode == m, onClick = { onMode(m) })
                Text(names[m] ?: m.name)
            }
        }
        Button(onClick = onBoost, Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Red)) {
            Text(stringResource(R.string.btn_boost))
        }
        Text(stringResource(R.string.boost_about), color = Dim, fontSize = 12.sp)
        if (!overlayOk) OutlinedButton(onClick = onPerm, Modifier.fillMaxWidth()) { Text(stringResource(R.string.overlay_perm)) }
        else OutlinedButton(onClick = onToggleOverlay, Modifier.fillMaxWidth()) {
            Text(stringResource(if (ovOn) R.string.overlay_stop else R.string.overlay_start))
        }
    }
}

@Composable
fun TurboScreen(remMs: Long, adReady: Boolean, onWatch: () -> Unit) {
    var shown by remember(remMs) { mutableLongStateOf(remMs) }
    LaunchedEffect(remMs) { while (shown > 0) { delay(1000); shown = maxOf(0L, shown - 1000) } }
    Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)) {
        Text(stringResource(R.string.turbo_left), color = Dim)
        Text(if (shown > 0) fmtTime(shown) else stringResource(R.string.turbo_off), color = Red,
            fontSize = 42.sp, fontWeight = FontWeight.Black)
        Button(onClick = onWatch, enabled = adReady && remMs < RewardManager.CAP_MS, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Red)) {
            Text(stringResource(if (adReady) R.string.watch_ad else R.string.ad_loading))
        }
        Text(stringResource(R.string.turbo_features), color = Dim, fontSize = 13.sp)
        Text(stringResource(R.string.turbo_cap), color = Dim, fontSize = 12.sp)
    }
}
