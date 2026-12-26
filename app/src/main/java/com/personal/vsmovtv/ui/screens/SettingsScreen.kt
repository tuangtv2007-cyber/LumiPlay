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
import com.personal.vsmovtv.data.api.VsmovApi
import com.personal.vsmovtv.data.local.LocalStore
import com.personal.vsmovtv.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(localStore: LocalStore) {
    val scope = rememberCoroutineScope()
    val savedBaseUrl by localStore.baseUrl.collectAsState()
    var urlInput by remember(savedBaseUrl) { mutableStateOf(savedBaseUrl) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var isTesting by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(BgDark)) {
        val isCompact = maxWidth < 600.dp
        val cardWidthFraction = if (isCompact) 1f else 0.75f
        val hPad = if (isCompact) 16.dp else 32.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = hPad, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
        Text(
            text = "Cài Đặt Ứng Dụng",
            color = TextPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )

        Column(
            modifier = Modifier
                .fillMaxWidth(cardWidthFraction)
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceDark)
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Tên miền nguồn phim (API Domain)",
                color = TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Nếu sau này vsmov.com đổi tên miền mới, bạn chỉ cần nhập địa chỉ mới vào đây và bấm Lưu & Kiểm tra.",
                color = TextSecondary,
                fontSize = 13.sp
            )

            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                singleLine = true,
                placeholder = { Text("https://vsmov.com/", color = TextSecondary) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentOrange,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedContainerColor = SurfaceElevated,
                    unfocusedContainerColor = SurfaceElevated
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsActionButton(
                    label = if (isTesting) "Đang kiểm tra..." else "Lưu & Kiểm tra",
                    isPrimary = true,
                    onClick = {
                        if (isTesting) return@SettingsActionButton
                        val normalized = localStore.setBaseUrl(urlInput)
                        urlInput = normalized
                        VsmovApi.updateBaseUrl(normalized)
                        scope.launch {
                            isTesting = true
                            statusMessage = null
                            try {
                                val resp = VsmovApi.instance.getMovieList("phim-moi-cap-nhat", 1)
                                statusMessage = if (resp.items.isNotEmpty()) {
                                    "Kết nối thành công tới $normalized (${resp.items.size} phim mới nhất)"
                                } else {
                                    "Đã lưu $normalized nhưng không thấy danh sách phim."
                                }
                            } catch (e: Exception) {
                                statusMessage = "Lỗi kết nối tới $normalized: ${e.localizedMessage ?: "Không thể truy cập"}"
                            } finally {
                                isTesting = false
                            }
                        }
                    }
                )

                SettingsActionButton(
                    label = "Khôi phục mặc định",
                    isPrimary = false,
                    onClick = {
                        val def = localStore.resetBaseUrl()
                        urlInput = def
                        VsmovApi.updateBaseUrl(def)
                        statusMessage = "Đã khôi phục mặc định: $def"
                    }
                )
            }

            statusMessage?.let { msg ->
                Text(
                    text = msg,
                    color = if (msg.startsWith("Lỗi")) Color(0xFFFCA5A5) else Color(0xFF86EFAC),
                    fontSize = 13.sp
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth(cardWidthFraction)
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceDark)
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Dữ liệu cá nhân trên TV",
                color = TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            SettingsActionButton(
                label = "Xóa toàn bộ lịch sử xem",
                isPrimary = false,
                onClick = {
                    localStore.clearHistory()
                    statusMessage = "Đã xóa lịch sử xem."
                }
            )
        }
    }
    }
}

@Composable
private fun SettingsActionButton(
    label: String,
    isPrimary: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(
                when {
                    focused && isPrimary -> AccentOrangeLight
                    isPrimary -> AccentOrange
                    focused -> SurfaceElevated
                    else -> BgDark
                }
            )
            .border(
                BorderStroke(
                    width = if (focused) 2.5.dp else 1.dp,
                    color = if (focused) Color.White else Color.White.copy(alpha = 0.2f)
                ),
                RoundedCornerShape(8.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(horizontal = 18.dp, vertical = 11.dp)
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = if (isPrimary || focused) FontWeight.Bold else FontWeight.Medium
        )
    }
}
