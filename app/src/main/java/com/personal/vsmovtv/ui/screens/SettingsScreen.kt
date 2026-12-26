package com.personal.vsmovtv.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.vsmovtv.BuildConfig
import com.personal.vsmovtv.data.api.CobephimApi
import com.personal.vsmovtv.data.api.VsmovApi
import com.personal.vsmovtv.data.local.LocalStore
import com.personal.vsmovtv.data.model.ApiSourceConfig
import com.personal.vsmovtv.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request

@Composable
fun SettingsScreen(localStore: LocalStore) {
    val scope = rememberCoroutineScope()
    val apiSources by localStore.apiSources.collectAsState()
    var statusMap by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var globalMsg by remember { mutableStateOf<String?>(null) }
    var isSyncing by remember { mutableStateOf(false) }

    // Add custom source form
    var newName by remember { mutableStateOf("") }
    var newUrl by remember { mutableStateOf("") }
    var newType by remember { mutableStateOf("vsmov") }

    fun syncAllSources() {
        if (isSyncing) return
        scope.launch {
            isSyncing = true
            globalMsg = "Đang đồng bộ & kiểm tra ${apiSources.size} nguồn..."
            val results = mutableMapOf<String, String>()
            localStore.applyActiveSourcesToClients()
            for (src in apiSources) {
                if (!src.enabled) {
                    results[src.id] = "Đang tắt"
                    continue
                }
                val ok = withContext(Dispatchers.IO) {
                    try {
                        val testUrl = if (src.type == "cobephim") {
                            src.url
                        } else {
                            "${src.url.trimEnd('/')}/api/danh-sach/phim-moi-cap-nhat?page=1"
                        }
                        val req = Request.Builder()
                            .url(testUrl)
                            .header("User-Agent", VsmovApi.USER_AGENT)
                            .build()
                        VsmovApi.okHttpClient.newCall(req).execute().use { it.isSuccessful }
                    } catch (_: Exception) {
                        false
                    }
                }
                results[src.id] = if (ok) "Hoạt động tốt" else "Không kết nối được"
            }
            statusMap = results
            localStore.triggerManualRefresh()
            globalMsg = "Đã đồng bộ xong! Dữ liệu phim mới đã được làm mới."
            isSyncing = false
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(BgDark)) {
        val isCompact = maxWidth < 600.dp
        val cardWidthFraction = if (isCompact) 1f else 0.78f
        val hPad = if (isCompact) 16.dp else 28.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = hPad, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Cài Đặt & Nguồn Phim",
                color = TextPrimary,
                fontSize = if (isCompact) 19.sp else 24.sp,
                fontWeight = FontWeight.Bold
            )

            // Quick Sync & Manual Refresh Bar
            Row(
                modifier = Modifier.fillMaxWidth(cardWidthFraction),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingsActionButton(
                    label = if (isSyncing) "Đang đồng bộ..." else "Đồng bộ tên miền",
                    isPrimary = true,
                    modifier = Modifier.weight(1f),
                    onClick = ::syncAllSources
                )
                SettingsActionButton(
                    label = "Cập nhật phim ngay",
                    isPrimary = false,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        localStore.applyActiveSourcesToClients()
                        localStore.triggerManualRefresh()
                        globalMsg = "Đã yêu cầu cập nhật danh sách phim mới nhất!"
                    }
                )
            }

            globalMsg?.let { msg ->
                Text(
                    text = msg,
                    color = Color(0xFF86EFAC),
                    fontSize = 12.sp
                )
            }

            // Saved API Sources List
            Text(
                text = "Danh Sách Nguồn API (${apiSources.size})",
                color = AccentGold,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )

            apiSources.forEach { src ->
                ApiSourceCard(
                    source = src,
                    statusText = statusMap[src.id],
                    widthFraction = cardWidthFraction,
                    onSaveUrl = { updatedUrl ->
                        localStore.updateApiSourceUrl(src.id, updatedUrl)
                        globalMsg = "Đã lưu tên miền cho ${src.name}"
                    },
                    onToggle = { localStore.toggleApiSource(src.id) },
                    onDelete = if (src.id != "vsmov_default" && src.id != "cobephim_default") {
                        { localStore.removeApiSource(src.id) }
                    } else null
                )
            }

            // Add Custom API Source Card
            Column(
                modifier = Modifier
                    .fillMaxWidth(cardWidthFraction)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceDark)
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Thêm Nguồn API Mới",
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    placeholder = { Text("Tên nguồn (vd: Ophim, KKPhim...)", color = TextSecondary, fontSize = 12.sp) },
                    textStyle = LocalTextStyle.current.copy(fontSize = 13.sp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentGold,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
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
                    placeholder = { Text("https://ten-mien-moi.com/", color = TextSecondary, fontSize = 12.sp) },
                    textStyle = LocalTextStyle.current.copy(fontSize = 13.sp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentGold,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = SurfaceElevated,
                        unfocusedContainerColor = SurfaceElevated
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChipItem(
                        label = "Chuẩn VSMOV/Ophim",
                        selected = newType == "vsmov",
                        onClick = { newType = "vsmov" }
                    )
                    FilterChipItem(
                        label = "Chuẩn Cobephim",
                        selected = newType == "cobephim",
                        onClick = { newType = "cobephim" }
                    )
                }
                SettingsActionButton(
                    label = "+ Thêm vào danh sách",
                    isPrimary = true,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        if (newUrl.isNotBlank()) {
                            localStore.addApiSource(newName, newUrl, newType)
                            newName = ""
                            newUrl = ""
                            globalMsg = "Đã thêm nguồn mới vào danh sách!"
                        }
                    }
                )
            }

            // Personal Data Card
            Column(
                modifier = Modifier
                    .fillMaxWidth(cardWidthFraction)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceDark)
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Dữ liệu cá nhân",
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingsActionButton(
                        label = "Khôi phục mặc định",
                        isPrimary = false,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            localStore.resetDefaultSources()
                            globalMsg = "Đã khôi phục VSMOV & Cobephim mặc định."
                        }
                    )
                    SettingsActionButton(
                        label = "Xóa lịch sử xem",
                        isPrimary = false,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            localStore.clearHistory()
                            globalMsg = "Đã xóa toàn bộ lịch sử xem."
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ApiSourceCard(
    source: ApiSourceConfig,
    statusText: String?,
    widthFraction: Float,
    onSaveUrl: (String) -> Unit,
    onToggle: () -> Unit,
    onDelete: (() -> Unit)?
) {
    var urlDraft by remember(source.url) { mutableStateOf(source.url) }

    Column(
        modifier = Modifier
            .fillMaxWidth(widthFraction)
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceDark)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = source.name,
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                statusText?.let { st ->
                    Text(
                        text = st,
                        color = if (st.contains("tốt")) Color(0xFF86EFAC) else TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }
            Switch(
                checked = source.enabled,
                onCheckedChange = { onToggle() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = BgDark,
                    checkedTrackColor = AccentGold
                )
            )
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Xóa", tint = Color(0xFFFCA5A5), modifier = Modifier.size(18.dp))
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                modifier = Modifier.weight(1f)
            )
            SettingsActionButton(
                label = "Lưu",
                isPrimary = true,
                onClick = { onSaveUrl(urlDraft) }
            )
        }
    }
}

@Composable
private fun SettingsActionButton(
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
                    else -> SurfaceElevated.copy(alpha = 0.7f)
                }
            )
            .border(
                BorderStroke(
                    width = if (focused) 2.dp else 1.dp,
                    color = if (focused) Color.White else Color.White.copy(alpha = 0.15f)
                ),
                RoundedCornerShape(8.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            color = if (isPrimary) BgDark else Color.White,
            fontSize = 12.sp,
            fontWeight = if (isPrimary || focused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}
