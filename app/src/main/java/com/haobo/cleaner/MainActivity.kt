package com.haobo.cleaner

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.haobo.cleaner.ui.AuroraBackdropView
import com.haobo.cleaner.ui.GlassPanel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val allFilesGranted = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val night0 = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.navigationBarColor = if (night0) 0xFF0A1020.toInt() else 0xFFF3F7FF.toInt()
        allFilesGranted.value = Environment.isExternalStorageManager()

        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !night
            isAppearanceLightNavigationBars = !night
        }
        val aurora = AuroraBackdropView(this).apply { setDarkMode(night) }
        val compose = ComposeView(this)

        setContentView(
            FrameLayout(this).apply {
                addView(aurora, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                addView(compose, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            },
        )

        compose.setContent {
            val granted by allFilesGranted
            MaterialTheme(
                colorScheme = if (night) {
                    darkColorScheme(primary = Color(0xFF7FB0FF), onPrimary = Color(0xFF052659))
                } else {
                    lightColorScheme(primary = Color(0xFF0A5CD6), onPrimary = Color.White)
                },
            ) {
                HaoboApp(
                    allFilesGranted = granted,
                    backdrop = aurora,
                    onRequestAllFiles = { openAllFilesSettings() },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        allFilesGranted.value = Environment.isExternalStorageManager()
    }

    private fun openAllFilesSettings() {
        val appIntent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
            data = Uri.parse("package:$packageName")
        }
        runCatching { startActivity(appIntent) }.onFailure {
            runCatching { startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
        }
    }
}

private sealed interface Screen {
    data object Home : Screen
    data class Result(val group: CleanGroup) : Screen
}

@Composable
private fun HaoboApp(
    allFilesGranted: Boolean,
    backdrop: View,
    onRequestAllFiles: () -> Unit,
) {
    val context = LocalContext.current
    val client = remember { ShellClient(context.applicationContext) }
    val direct = remember { DirectBackend(context.applicationContext) }
    val saf = remember { SafBackend(context.applicationContext) }
    val stats = remember { StatsScanner(context.applicationContext) }
    val exclusions = remember { Exclusions(context.applicationContext) }
    val analyzers = remember { Analyzers(context.applicationContext, exclusions) }
    val engine = remember {
        ScanEngine(context.applicationContext, direct, client, saf, stats, analyzers, exclusions)
    }
    val state by client.state.collectAsState()
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    var safGranted by remember { mutableStateOf(saf.granted) }

    val safLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.data
            if (uri != null) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    )
                }
                safGranted = saf.granted
            }
        }
    }

    DisposableEffect(Unit) {
        client.attach()
        onDispose { client.detach() }
    }

    val shizukuReady = state is ShellState.Ready

    when (val current = screen) {
        is Screen.Home -> HomeScreen(
            client = client,
            state = state,
            allFilesGranted = allFilesGranted,
            onRequestAllFiles = onRequestAllFiles,
            safGranted = safGranted,
            onRequestSaf = { safLauncher.launch(saf.requestIntent()) },
            backdrop = backdrop,
            onOpen = { screen = Screen.Result(it) },
        )
        is Screen.Result -> ResultScreen(
            group = current.group,
            engine = engine,
            stats = stats,
            enabled = shizukuReady || allFilesGranted || safGranted,
            backdrop = backdrop,
            onBack = { screen = Screen.Home },
        )
    }
}

@Composable
private fun HomeScreen(
    client: ShellClient,
    state: ShellState,
    allFilesGranted: Boolean,
    onRequestAllFiles: () -> Unit,
    safGranted: Boolean,
    onRequestSaf: () -> Unit,
    backdrop: View,
    onOpen: (CleanGroup) -> Unit,
) {
    // 权限或 SAF 状态变化时重新读取存储占用，避免停留在旧数字
    var storage by remember { mutableStateOf(readStorage()) }
    LaunchedEffect(allFilesGranted, safGranted) { storage = readStorage() }

    val ratio = if (storage.total > 0) {
        (storage.used.toFloat() / storage.total.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val shizukuReady = state is ShellState.Ready

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "颢博清理",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "本地清理 · 无广告",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(14.dp))

        // 主存储卡：蓝色液态玻璃
        GlassPanel(
            backdrop = backdrop,
            modifier = Modifier.fillMaxWidth(),
            corner = 28.dp,
            tint = 0xD90A5CD6,
            dispersion = 0.28f,
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = "存储空间",
                    fontSize = 12.sp,
                    color = Color(0xCCFFFFFF),
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = formatBytes(storage.used),
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        text = " / ${formatBytes(storage.total)}",
                        fontSize = 13.sp,
                        color = Color(0xB3FFFFFF),
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .background(Color(0x33FFFFFF), RoundedCornerShape(3.dp)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(ratio)
                            .fillMaxHeight()
                            .background(Color(0xF2FFFFFF), RoundedCornerShape(3.dp)),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row {
                    Text(
                        text = "已用 ${(ratio * 100).toInt()}%",
                        fontSize = 11.sp,
                        color = Color(0xB3FFFFFF),
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "可用 ${formatBytes((storage.total - storage.used).coerceAtLeast(0L))}",
                        fontSize = 11.sp,
                        color = Color(0xB3FFFFFF),
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Text(
            text = "权限",
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )

        PermissionCard(
            backdrop = backdrop,
            title = if (allFilesGranted) "文件访问：已授权" else "文件访问：未授权",
            detail = if (allFilesGranted) {
                "常规清理、大文件、安装包、空文件夹都可用"
            } else {
                "授予「所有文件访问」后可用，不需要 Shizuku"
            },
            actionText = if (allFilesGranted) null else "去授权",
            onAction = onRequestAllFiles,
        )

        Spacer(Modifier.height(8.dp))

        PermissionCard(
            backdrop = backdrop,
            title = if (safGranted) "Android 目录：已授权" else "Android 目录：未授权",
            detail = if (safGranted) {
                "应用清理、残留清理可用，不走 Shizuku"
            } else {
                "在系统选择器里选 Android 文件夹，一次授权即可"
            },
            actionText = if (safGranted) null else "去授权",
            onAction = onRequestSaf,
        )

        Spacer(Modifier.height(8.dp))

        PermissionCard(
            backdrop = backdrop,
            title = stateTitle(state),
            detail = stateHint(state),
            actionText = when (state) {
                is ShellState.NoPermission -> "授权"
                is ShellState.NotInstalled, is ShellState.NotRunning -> "重试"
                else -> null
            },
            onAction = {
                if (state is ShellState.NoPermission) client.requestPermission() else client.refresh()
            },
        )

        Spacer(Modifier.height(18.dp))
        Text(
            text = "清理模块",
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )

        CleanGroup.entries.chunked(2).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                row.forEach { group ->
                    val needsAppData = group == CleanGroup.APP || group == CleanGroup.RESIDUAL
                    val enabled = when {
                        needsAppData -> safGranted || shizukuReady
                        group == CleanGroup.APPS -> true
                        else -> allFilesGranted || shizukuReady
                    }
                    ModuleCard(
                        backdrop = backdrop,
                        group = group,
                        modifier = Modifier.weight(1f),
                        enabled = enabled,
                        needsAppData = needsAppData,
                        onClick = { onOpen(group) },
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun PermissionCard(
    backdrop: View,
    title: String,
    detail: String,
    actionText: String?,
    onAction: () -> Unit,
) {
    GlassPanel(
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
        corner = 20.dp,
        tint = 0x38FFFFFF,
        dispersion = 0.16f,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (actionText != null) {
                Spacer(Modifier.width(8.dp))
                Button(onClick = onAction) { Text(actionText) }
            }
        }
    }
}

@Composable
private fun ModuleCard(
    backdrop: View,
    group: CleanGroup,
    modifier: Modifier,
    enabled: Boolean,
    needsAppData: Boolean,
    onClick: () -> Unit,
) {
    GlassPanel(
        backdrop = backdrop,
        modifier = modifier,
        onClick = if (enabled) onClick else null,
        corner = 20.dp,
        tint = if (enabled) 0x30FFFFFF else 0x14FFFFFF,
        dispersion = 0.16f,
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = group.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = group.desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.55f),
            )
            if (needsAppData) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "需授权 Android 目录",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
        }
    }
}

@Composable
private fun ResultScreen(
    group: CleanGroup,
    engine: ScanEngine,
    stats: StatsScanner,
    enabled: Boolean,
    backdrop: View,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var items by remember { mutableStateOf(emptyList<JunkItem>()) }
    var scanning by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var stage by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }

    LaunchedEffect(group, enabled) {
        if (!enabled || loaded) return@LaunchedEffect
        loaded = true
        scanning = true
        val result = engine.scan(group) { stage = it }
        items = result.items
        message = result.error ?: if (result.items.isEmpty()) "没有找到可清理的内容" else null
        scanning = false
    }

    val selected = items.filter { it.checked }
    val selectedBytes = selected.sumOf { it.size }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp),
    ) {
        BackHandler { onBack() }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = onBack,
                modifier = Modifier.height(44.dp).width(70.dp),
            ) { Text("返回") }
            Spacer(Modifier.width(4.dp))
            Column {
                Text(
                    text = group.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = if (scanning) "扫描中 · $stage" else "共 ${items.size} 项",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        message?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(8.dp))
        }

        if (group == CleanGroup.APP) {
            TextButton(onClick = { stats.openUsageAccessSettings(context) }) {
                Text("授予「使用情况访问」权限")
            }
            Spacer(Modifier.height(4.dp))
        }

        if (scanning) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(2.dp)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.4f)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)),
                )
            }
            Spacer(Modifier.height(12.dp))
        }

        GlassPanel(
            backdrop = backdrop,
            modifier = Modifier.fillMaxWidth().weight(1f),
            corner = 20.dp,
            tint = 0x2EFFFFFF,
            dispersion = 0.14f,
            fillContent = true,
        ) {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 6.dp)) {
                itemsIndexed(items, key = { _, it -> "${it.path}#${it.ruleName}" }) { index, item ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = item.checked,
                            onCheckedChange = {
                                // 只翻转当前这一项：相同 path 的其他条目不受影响
                                val next = items.toMutableList()
                                next[index] = item.copy(checked = !item.checked)
                                items = next
                            },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = item.path,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (item.size > 0) formatBytes(item.size) else "—",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        HorizontalDivider()
        Spacer(Modifier.height(8.dp))
        if (group.isAnalysis) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "合计 ${formatBytes(items.sumOf { it.size })}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                TextButton(onClick = onBack) { Text("完成") }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "已选 ${selected.size} 项",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = formatBytes(selectedBytes),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                Button(
                    enabled = !busy && !scanning && selected.isNotEmpty(),
                    onClick = {
                        scope.launch {
                            busy = true
                            val report = engine.delete(selected)
                            message = buildString {
                                append("释放 ${formatBytes(report.freedBytes)}")
                                if (report.failed.isNotEmpty()) {
                                    append("，${report.failed.size} 项失败")
                                }
                            }
                            // 只移除清理成功的条目，失败项留在列表里可重试
                            val failedPaths = report.failedPaths.toSet()
                            items = items.filter { !it.checked || it.path in failedPaths }
                            busy = false
                        }
                    },
                ) { Text(if (busy) "清理中…" else "清理选中") }
            }
        }
    }
}

private data class StorageInfo(val total: Long, val used: Long)

private fun readStorage(): StorageInfo = runCatching {
    val stat = StatFs(Environment.getExternalStorageDirectory().absolutePath)
    val total = stat.totalBytes
    val free = stat.availableBytes
    StorageInfo(total = total, used = total - free)
}.getOrDefault(StorageInfo(0L, 0L))

private fun stateTitle(state: ShellState): String = when (state) {
    is ShellState.Ready -> "Shizuku：已就绪"
    is ShellState.NoPermission -> "Shizuku：等待授权"
    is ShellState.NotRunning -> "Shizuku：未运行"
    is ShellState.NotInstalled -> "Shizuku：未安装"
}

private fun stateHint(state: ShellState): String = when (state) {
    is ShellState.Ready -> "可以读取 Android/data，应用清理与残留清理可用"
    is ShellState.NoPermission -> "点右侧按钮，在弹窗里允许"
    is ShellState.NotRunning -> "可选。装上并启动后，可清理其他应用的外部缓存"
    is ShellState.NotInstalled -> "可选。不装也能用其余五个模块"
}
