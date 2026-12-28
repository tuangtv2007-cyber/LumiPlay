package com.personal.vsmovtv.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.personal.vsmovtv.data.api.AppUpdater
import com.personal.vsmovtv.data.api.RemoteSourceSync
import com.personal.vsmovtv.data.api.UpdateInfo
import com.personal.vsmovtv.data.api.VsmovApi
import com.personal.vsmovtv.data.local.LocalStore
import com.personal.vsmovtv.data.model.ApiSourceConfig
import com.personal.vsmovtv.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request

@Composable
fun SettingsScreen(localStore: LocalStore) {
    val scope = rememberCoroutineScope()
    val apiSources by localStore.apiSources.collectAsState()
    val lastSyncTime by localStore.lastSyncTime.collectAsState()
    var statusMap by remember { mutableStateOf<Map<String, Boolean?>>(emptyMap()) }
    var statusTextMap by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var expandedId by remember { mutableStateOf<String?>(null) }
    var showAddForm by remember { mutableStateOf(false) }
    var globalMsg by remember { mutableStateOf<String?>(null) }
    var isSyncing by remember { mutableStateOf(false) }

    var newName by remember { mutableStateOf("") }
    var newUrl by remember { mutableStateOf("") }
    var newType by remember { mutableStateOf("vsmov") }

    suspend fun pingSource(src: ApiSourceConfig): Pair<Boolean, String> {
        val result = withTimeoutOrNull(6000L) {
            withContext(Dispatchers.IO) {
                try {
                    val testUrl = when (src.type) {
                        "cobephim", "mephim", "motphim" -> src.url
                        "kkphim" -> "${src.url.trimEnd('/')}/danh-sach/phim-moi-cap-nhat?page=1"
                        "nguonc" -> "${src.url.trimEnd('/')}/api/films/phim-moi-cap-nhat?page=1"
                        else -> "${src.url.trimEnd('/')}/api/danh-sach/phim-moi-cap-nhat?page=1"
                    }
                    val req = Request.Builder()
                        .url(testUrl)
                        .header("User-Agent", VsmovApi.USER_AGENT)
                        .build()
                    val ok = VsmovApi.okHttpClient.newCall(req).execute().use { it.isSuccessful }
                    if (ok) true to "OK" else false to "Lỗi phản hồi"
                } catch (_: Exception) {
                    false to "Không phản hồi"
                }
            }
        }
        return result ?: (false to "Quá thời gian")
    }

    fun syncAllSources() {
        if (isSyncing) return
        scope.launch {
            isSyncing = true
            globalMsg = "Đang đồng bộ tên miền & kiểm tra song song các nguồn..."
            try {
                RemoteSourceSync.syncFromRemote(localStore)
                localStore.applyActiveSourcesToClients()
                val currentSources = localStore.apiSources.value
                val pairList = coroutineScope {
                    currentSources.map { src ->
                        async {
                            if (!src.enabled) {
                                Triple(src.id, null as Boolean?, "Đang tắt")
                            } else {
                                val (ok, label) = pingSource(src)
                                Triple(src.id, ok as Boolean?, label)
                            }
                        }
                    }.awaitAll()
                }
                val results = mutableMapOf<String, Boolean?>()
                val labels = mutableMapOf<String, String>()
                var okCount = 0
                var enabledCount = 0
                for ((id, ok, label) in pairList) {
                    results[id] = ok
                    labels[id] = label
                    if (ok != null) {
                        enabledCount++
                        if (ok) okCount++
                    }
                }
                statusMap = results
                statusTextMap = labels
                localStore.markSyncedNow()
                localStore.triggerManualRefresh()
                val failCount = enabledCount - okCount
                globalMsg = if (failCount == 0) {
                    "Đồng bộ xong: $okCount/$enabledCount nguồn OK!"
                } else {
                    "Đồng bộ xong: $okCount/$enabledCount nguồn OK ($failCount nguồn không phản hồi/timeout)"
                }
            } catch (_: Exception) {
                globalMsg = "Đồng bộ gặp lỗi mạng. Vui lòng thử lại."
            } finally {
                isSyncing = false
            }
        }
    }

    fun syncSingleSource(src: ApiSourceConfig) {
        scope.launch {
            globalMsg = "Đang kiểm tra & cập nhật ${src.name}..."
            localStore.applyActiveSourcesToClients()
            val (ok, label) = pingSource(src)
            statusMap = statusMap + (src.id to ok)
            statusTextMap = statusTextMap + (src.id to label)
            localStore.triggerManualRefresh()
            globalMsg = if (ok) "${src.name}: OK!" else "${src.name}: $label."
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(BgDark)) {
        val isCompact = maxWidth < 600.dp
        val cardWidthFraction = if (isCompact) 1f else 0.72f
        val hPad = if (isCompact) 16.dp else 28.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = hPad, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Cài Đặt",
                color = TextPrimary,
                fontSize = if (isCompact) 18.sp else 22.sp,
                fontWeight = FontWeight.Bold
            )

            // Top Sync All + Add API buttons
            Row(
                modifier = Modifier.fillMaxWidth(cardWidthFraction),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompactSettingsBtn(
                    label = if (isSyncing) "Đang đồng bộ..." else "Đồng bộ tất cả",
                    isPrimary = true,
                    modifier = Modifier.weight(1.3f),
                    onClick = ::syncAllSources
                )
                CompactSettingsBtn(
                    label = if (showAddForm) "Đóng" else "+ Thêm API",
                    isPrimary = false,
                    modifier = Modifier.weight(1f),
                    onClick = { showAddForm = !showAddForm }
                )
            }

            if (lastSyncTime.isNotBlank()) {
                Text(
                    text = "Tự động đồng bộ mỗi ngày • Lần cập nhật gần nhất: $lastSyncTime",
                    color = TextSecondary,
                    fontSize = 11.sp
                )
            }

            globalMsg?.let { msg ->
                Text(
                    text = msg,
                    color = if (msg.contains("Không")) Color(0xFFFCA5A5) else Color(0xFF86EFAC),
                    fontSize = 11.sp
                )
            }

            // Collapsible Add Custom API Form
            AnimatedVisibility(visible = showAddForm) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(cardWidthFraction)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceDark)
                        .border(1.dp, AccentGold.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Thêm nguồn API mới", color = AccentGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        singleLine = true,
                        placeholder = { Text("Tên nguồn (vd: Ophim, KKPhim)", color = TextSecondary, fontSize = 12.sp) },
                        textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AccentGold,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = SurfaceElevated,
                            unfocusedContainerColor = SurfaceElevated
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newUrl,
                        onValueChange = { newUrl = it },
                        singleLine = true,
                        placeholder = { Text("https://ten-mien.com/", color = TextSecondary, fontSize = 12.sp) },
                        textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AccentGold,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = SurfaceElevated,
                            unfocusedContainerColor = SurfaceElevated
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChipItem(
                            label = "VSMOV/Ophim",
                            selected = newType == "vsmov",
                            onClick = { newType = "vsmov" }
                        )
                        FilterChipItem(
                            label = "Cobephim",
                            selected = newType == "cobephim",
                            onClick = { newType = "cobephim" }
                        )
                    }
                    CompactSettingsBtn(
                        label = "Lưu nguồn mới",
                        isPrimary = true,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            if (newUrl.isNotBlank()) {
                                localStore.addApiSource(newName, newUrl, newType)
                                newName = ""
                                newUrl = ""
                                showAddForm = false
                                globalMsg = "Đã thêm nguồn mới vào danh sách!"
                            }
                        }
                    )
                }
            }

            // Built-in DNS-over-HTTPS (Cloudflare 1.1.1.1) Anti-Block Toggle
            val dohEnabled by localStore.dohEnabled.collectAsState()
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth(cardWidthFraction)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceDark)
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                    .clickable {
                        val next = !dohEnabled
                        localStore.setDohEnabled(next)
                        globalMsg = if (next) {
                            "Đã bật chống chặn DNS (Cloudflare 1.1.1.1)"
                        } else {
                            "Đã tắt DNS 1.1.1.1 (dùng DNS mặc định của mạng)"
                        }
                        syncAllSources()
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(
                        text = "Chống chặn nhà mạng (DNS 1.1.1.1)",
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Tự động dùng DNS-over-HTTPS giúp mở nguồn bị chặn trên 4G/Wi-Fi",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        lineHeight = 14.sp
                    )
                }
                Switch(
                    checked = dohEnabled,
                    onCheckedChange = { next ->
                        localStore.setDohEnabled(next)
                        globalMsg = if (next) {
                            "Đã bật chống chặn DNS (Cloudflare 1.1.1.1)"
                        } else {
                            "Đã tắt DNS 1.1.1.1 (dùng DNS mặc định của mạng)"
                        }
                        syncAllSources()
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = BgDark,
                        checkedTrackColor = AccentGold,
                        uncheckedThumbColor = TextSecondary,
                        uncheckedTrackColor = SurfaceElevated
                    )
                )
            }

            // Compact In-App Update Card (so users who tapped "Để sau" can update anytime)
            val context = LocalContext.current
            val currentVer = remember {
                runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "7.0.2" }
                    .getOrDefault("7.0.2")
            }
            var checkingUpdate by remember { mutableStateOf(false) }
            var foundUpdate by remember { mutableStateOf<UpdateInfo?>(null) }
            var updateStatusText by remember { mutableStateOf<String?>(null) }
            var downloadingUpd by remember { mutableStateOf(false) }
            var updProgress by remember { mutableIntStateOf(0) }

            Column(
                modifier = Modifier
                    .fillMaxWidth(cardWidthFraction)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceDark)
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Cập nhật ứng dụng (v$currentVer)",
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = updateStatusText ?: "Kiểm tra & cài phiên bản LumiPlay mới nhất",
                            color = if (foundUpdate != null) AccentGold else TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                    CompactSettingsBtn(
                        label = when {
                            downloadingUpd -> "$updProgress%"
                            foundUpdate != null -> "Cập nhật"
                            checkingUpdate -> "Đang kiểm..."
                            else -> "Kiểm tra"
                        },
                        isPrimary = foundUpdate != null,
                        onClick = {
                            if (downloadingUpd || checkingUpdate) return@CompactSettingsBtn
                            val pending = foundUpdate
                            if (pending != null) {
                                downloadingUpd = true
                                updProgress = 0
                                updateStatusText = "Đang tải bản ${pending.versionName}..."
                                scope.launch {
                                    val res = AppUpdater.downloadAndInstall(context, pending.apkUrl) { pct ->
                                        updProgress = pct
                                    }
                                    downloadingUpd = false
                                    if (res.isFailure) {
                                        updateStatusText = "Lỗi tải: ${res.exceptionOrNull()?.localizedMessage ?: "Thử lại"}"
                                    } else {
                                        updateStatusText = "Đã tải xong! Bấm Cài đặt để cập nhật."
                                    }
                                }
                            } else {
                                checkingUpdate = true
                                updateStatusText = "Đang kiểm tra bản mới trên GitHub..."
                                scope.launch {
                                    val info = AppUpdater.checkLatestRelease(currentVer)
                                    checkingUpdate = false
                                    foundUpdate = info
                                    updateStatusText = if (info != null) {
                                        "Đã có bản mới ${info.versionName}! Bấm Cập nhật."
                                    } else {
                                        "Bạn đang dùng phiên bản mới nhất!"
                                    }
                                }
                            }
                        }
                    )
                }
            }

            // Compact Folder-Style List of API Sources (tap row to expand & update)
            Text(
                text = "Danh sách nguồn (${apiSources.size}) — bấm để chỉnh sửa",
                color = TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth(cardWidthFraction)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceDark)
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
            ) {
                apiSources.forEachIndexed { idx, src ->
                    val isExpanded = expandedId == src.id
                    ApiSourceListRow(
                        source = src,
                        isExpanded = isExpanded,
                        statusOk = statusMap[src.id],
                        onToggleExpand = { expandedId = if (isExpanded) null else src.id },
                        onToggleEnabled = { localStore.toggleApiSource(src.id) },
                        onSaveUrl = { updatedUrl ->
                            localStore.updateApiSourceUrl(src.id, updatedUrl)
                            globalMsg = "Đã lưu tên miền cho ${src.name}"
                        },
                        onUpdateThis = { syncSingleSource(src) },
                        onDelete = if (src.id != "vsmov_default" && src.id != "cobephim_default" && src.id != "mephim_default" && src.id != "kkphim_default" && src.id != "motphim_default" && src.id != "nguonc_default") {
                            {
                                localStore.removeApiSource(src.id)
                                if (expandedId == src.id) expandedId = null
                            }
                        } else null
                    )
                    if (idx < apiSources.lastIndex) {
                        HorizontalDivider(color = Color.White.copy(alpha = 0.06f), thickness = 1.dp)
                    }
                }
            }

            // Bottom Compact Actions (no clipped text!)
            Row(
                modifier = Modifier.fillMaxWidth(cardWidthFraction),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CompactSettingsBtn(
                    label = "Mặc định",
                    isPrimary = false,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        localStore.resetDefaultSources()
                        globalMsg = "Đã khôi phục nguồn mặc định."
                    }
                )
                CompactSettingsBtn(
                    label = "Xóa lịch sử",
                    isPrimary = false,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        localStore.clearHistory()
                        globalMsg = "Đã xóa lịch sử xem."
                    }
                )
            }
        }
    }
}

@Composable
private fun ApiSourceListRow(
    source: ApiSourceConfig,
    isExpanded: Boolean,
    statusOk: Boolean?,
    onToggleExpand: () -> Unit,
    onToggleEnabled: () -> Unit,
    onSaveUrl: (String) -> Unit,
    onUpdateThis: () -> Unit,
    onDelete: (() -> Unit)?
) {
    var urlDraft by remember(source.url) { mutableStateOf(source.url) }
    var rowFocused by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(if (rowFocused) SurfaceElevated else Color.Transparent)
                .onFocusChanged { rowFocused = it.isFocused }
                .focusable()
                .clickable { onToggleExpand() }
                .padding(horizontal = 12.dp, vertical = 9.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Folder,
                contentDescription = null,
                tint = if (source.enabled) AccentGold else TextSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val codeLabel = when (source.type) {
                        "vsmov" -> "N1"
                        "kkphim" -> "N2"
                        "nguonc" -> "N3"
                        "motphim" -> "N4"
                        "cobephim" -> "N5"
                        "mephim" -> "N6"
                        else -> "N+"
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(AccentGold.copy(alpha = 0.16f))
                            .border(1.dp, AccentGold.copy(alpha = 0.4f), RoundedCornerShape(5.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(text = codeLabel, color = AccentGold, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = source.name,
                        color = if (source.enabled) TextPrimary else TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (statusOk != null) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (statusOk) Color(0xFF4ADE80) else Color(0xFFF87171))
                        )
                    }
                }
                Text(
                    text = source.url,
                    color = TextSecondary,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Switch(
                checked = source.enabled,
                onCheckedChange = { onToggleEnabled() },
                modifier = Modifier.scale(0.75f),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = BgDark,
                    checkedTrackColor = AccentGold
                )
            )
            Icon(
                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }

        AnimatedVisibility(visible = isExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(BgDark.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = urlDraft,
                    onValueChange = { urlDraft = it },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(fontSize = 12.sp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentGold,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = SurfaceElevated,
                        unfocusedContainerColor = SurfaceElevated
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactSettingsBtn(
                        label = "Lưu",
                        isPrimary = true,
                        modifier = Modifier.weight(1f),
                        onClick = { onSaveUrl(urlDraft) }
                    )
                    CompactSettingsBtn(
                        label = "Cập nhật",
                        isPrimary = false,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onSaveUrl(urlDraft)
                            onUpdateThis()
                        }
                    )
                    if (onDelete != null) {
                        CompactSettingsBtn(
                            label = "Xóa",
                            isPrimary = false,
                            onClick = onDelete
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactSettingsBtn(
    label: String,
    isPrimary: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                when {
                    focused && isPrimary -> Color.White
                    isPrimary -> AccentGold
                    focused -> SurfaceElevated
                    else -> SurfaceElevated.copy(alpha = 0.85f)
                }
            )
            .border(
                BorderStroke(
                    width = if (focused) 2.dp else 1.dp,
                    color = if (focused) Color.White else Color.White.copy(alpha = 0.14f)
                ),
                RoundedCornerShape(8.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            color = if (isPrimary) BgDark else Color.White,
            fontSize = 11.sp,
            fontWeight = if (isPrimary || focused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
