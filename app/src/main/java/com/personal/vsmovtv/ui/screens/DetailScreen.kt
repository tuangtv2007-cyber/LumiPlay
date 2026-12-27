package com.personal.vsmovtv.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.personal.vsmovtv.data.api.CobephimApi
import com.personal.vsmovtv.data.api.MephimApi
import com.personal.vsmovtv.data.api.MotphimApi
import com.personal.vsmovtv.data.api.NguoncApi
import com.personal.vsmovtv.data.api.PhimApi
import com.personal.vsmovtv.data.api.VsmovApi
import com.personal.vsmovtv.data.local.LocalStore
import com.personal.vsmovtv.data.model.EpisodeServer
import com.personal.vsmovtv.data.model.FavoriteItem
import com.personal.vsmovtv.data.model.MovieDetail
import com.personal.vsmovtv.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object MovieSourceCache {
    private val map = java.util.concurrent.ConcurrentHashMap<String, LinkedHashMap<String, List<EpisodeServer>>>()
    fun put(slug: String, code: String, servers: List<EpisodeServer>) {
        if (servers.isEmpty()) return
        val entry = map.getOrPut(slug) { LinkedHashMap() }
        synchronized(entry) { entry[code] = servers }
    }
    fun get(slug: String): Map<String, List<EpisodeServer>> {
        val entry = map[slug] ?: return emptyMap()
        return synchronized(entry) { LinkedHashMap(entry) }
    }
}

@Composable
fun DetailScreen(
    slug: String,
    source: String = "vsmov",
    localStore: LocalStore,
    onBack: () -> Unit = {},
    onPlayEpisode: (MovieDetail, List<EpisodeServer>, Int, Int, Long) -> Unit
) {
    var detail by remember { mutableStateOf<MovieDetail?>(null) }
    var servers by remember { mutableStateOf<List<EpisodeServer>>(emptyList()) }
    var activeSource by remember(slug, source) { mutableStateOf(source) }
    var vsmovServers by remember { mutableStateOf<List<EpisodeServer>>(emptyList()) }
    var phimapiServers by remember { mutableStateOf<List<EpisodeServer>>(emptyList()) }
    var cobephimServers by remember { mutableStateOf<List<EpisodeServer>>(emptyList()) }
    var mephimServers by remember { mutableStateOf<List<EpisodeServer>>(emptyList()) }
    var motphimServers by remember { mutableStateOf<List<EpisodeServer>>(emptyList()) }
    var nguoncServers by remember { mutableStateOf<List<EpisodeServer>>(emptyList()) }
    var selectedServer by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var isFav by remember { mutableStateOf(localStore.isFavorite(slug)) }
    var expandDesc by remember { mutableStateOf(false) }
    val savedProgress = remember(slug) { localStore.getMovieProgress(slug) }

    LaunchedEffect(slug, source) {
        isLoading = true
        activeSource = source
        vsmovServers = emptyList()
        phimapiServers = emptyList()
        cobephimServers = emptyList()
        mephimServers = emptyList()
        motphimServers = emptyList()
        nguoncServers = emptyList()
        try {
            when (source) {
                "phimapi" -> {
                    val (m, eps) = PhimApi.fetchDetailAndEpisodes(slug)
                    detail = m
                    phimapiServers = eps
                    servers = eps
                }
                "nguonc" -> {
                    val (m, eps) = NguoncApi.fetchDetailAndEpisodes(slug)
                    detail = m
                    nguoncServers = eps
                    servers = eps
                }
                "motphim" -> {
                    val (m, eps) = MotphimApi.fetchDetailAndEpisodes(slug)
                    detail = m
                    motphimServers = eps
                    servers = eps
                }
                "cobephim" -> {
                    val (m, eps) = CobephimApi.fetchDetailAndEpisodes(slug)
                    detail = m
                    cobephimServers = eps
                    servers = eps
                }
                "mephim" -> {
                    val (m, eps) = MephimApi.fetchDetailAndEpisodes(slug)
                    detail = m
                    mephimServers = eps
                    servers = eps
                }
                else -> {
                    val resp = VsmovApi.instance.getMovieDetail(slug)
                    detail = resp.movie
                    vsmovServers = resp.episodes
                    servers = resp.episodes
                }
            }

            if (vsmovServers.isNotEmpty()) MovieSourceCache.put(slug, "N1", vsmovServers)
            if (phimapiServers.isNotEmpty()) MovieSourceCache.put(slug, "N2", phimapiServers)
            if (nguoncServers.isNotEmpty()) MovieSourceCache.put(slug, "N3", nguoncServers)
            if (motphimServers.isNotEmpty()) MovieSourceCache.put(slug, "N4", motphimServers)
            if (cobephimServers.isNotEmpty()) MovieSourceCache.put(slug, "N5", cobephimServers)
            if (mephimServers.isNotEmpty()) MovieSourceCache.put(slug, "N6", mephimServers)

            if (savedProgress != null && savedProgress.serverIndex in servers.indices) {
                selectedServer = savedProgress.serverIndex
            }
            // Show page IMMEDIATELY once primary source loads!
            isLoading = false

            // Clean title & slug for parallel cross-source matching (N1-N6 simultaneously)
            val rawName = detail?.name.orEmpty()
            val searchKey = rawName
                .replace(Regex("^(Xem\\s+phim|Phim)\\s+", RegexOption.IGNORE_CASE), "")
                .substringBefore("(")
                .replace(":", " ")
                .replace(Regex("\\s+(Full|Tập\\s+\\d+|Vietsub|Thuyết\\s+Minh|CAM|HD).*$", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s+"), " ")
                .trim()
            val originKey = detail?.originName?.substringBefore("(")?.replace(":", " ")?.trim().orEmpty()
            val targetSlug = detail?.slug?.ifBlank { slug } ?: slug
            val year = detail?.year ?: 0
            val yearSlug = if (year > 0 && !targetSlug.endsWith("-$year")) "$targetSlug-$year" else ""

            if (searchKey.isNotBlank() || targetSlug.isNotBlank()) {
                if (vsmovServers.isEmpty()) {
                    launch(Dispatchers.IO) {
                        val direct = runCatching { VsmovApi.instance.getMovieDetail(targetSlug) }.getOrNull()
                        val vsDetail = if (direct != null && direct.episodes.isNotEmpty()) direct else {
                            val found = runCatching { VsmovApi.instance.searchMovies(searchKey, 1).items.firstOrNull() }.getOrNull()
                            if (found != null) runCatching { VsmovApi.instance.getMovieDetail(found.slug) }.getOrNull() else null
                        }
                        if (vsDetail != null && vsDetail.episodes.isNotEmpty()) {
                            MovieSourceCache.put(slug, "N1", vsDetail.episodes)
                            withContext(Dispatchers.Main) {
                                vsmovServers = vsDetail.episodes
                                if (servers.isEmpty()) {
                                    activeSource = "vsmov"
                                    servers = vsDetail.episodes
                                }
                            }
                        }
                    }
                }
                if (phimapiServers.isEmpty()) {
                    launch(Dispatchers.IO) {
                        val (_, directEps) = runCatching { PhimApi.fetchDetailAndEpisodes(targetSlug) }.getOrDefault(null to emptyList())
                        val eps = when {
                            directEps.isNotEmpty() -> directEps
                            yearSlug.isNotBlank() -> runCatching { PhimApi.fetchDetailAndEpisodes(yearSlug).second }.getOrDefault(emptyList())
                            else -> emptyList()
                        }.ifEmpty {
                            val found = runCatching {
                                PhimApi.searchMovies(searchKey, 5).firstOrNull()
                                    ?: originKey.takeIf { it.isNotBlank() }?.let { PhimApi.searchMovies(it, 5).firstOrNull() }
                            }.getOrNull()
                            if (found != null) runCatching { PhimApi.fetchDetailAndEpisodes(found.slug).second }.getOrDefault(emptyList()) else emptyList()
                        }
                        if (eps.isNotEmpty()) {
                            MovieSourceCache.put(slug, "N2", eps)
                            withContext(Dispatchers.Main) { phimapiServers = eps }
                        }
                    }
                }
                if (nguoncServers.isEmpty()) {
                    launch(Dispatchers.IO) {
                        val (_, directEps) = runCatching { NguoncApi.fetchDetailAndEpisodes(targetSlug) }.getOrDefault(null to emptyList())
                        val eps = when {
                            directEps.isNotEmpty() -> directEps
                            yearSlug.isNotBlank() -> runCatching { NguoncApi.fetchDetailAndEpisodes(yearSlug).second }.getOrDefault(emptyList())
                            else -> emptyList()
                        }.ifEmpty {
                            val found = runCatching {
                                NguoncApi.searchMovies(searchKey).firstOrNull()
                                    ?: originKey.takeIf { it.isNotBlank() }?.let { NguoncApi.searchMovies(it).firstOrNull() }
                            }.getOrNull()
                            if (found != null) runCatching { NguoncApi.fetchDetailAndEpisodes(found.slug).second }.getOrDefault(emptyList()) else emptyList()
                        }
                        if (eps.isNotEmpty()) {
                            MovieSourceCache.put(slug, "N3", eps)
                            withContext(Dispatchers.Main) { nguoncServers = eps }
                        }
                    }
                }
                if (motphimServers.isEmpty()) {
                    launch(Dispatchers.IO) {
                        val (_, directEps) = runCatching { MotphimApi.fetchDetailAndEpisodes(targetSlug) }.getOrDefault(null to emptyList())
                        val eps = when {
                            directEps.isNotEmpty() -> directEps
                            yearSlug.isNotBlank() -> runCatching { MotphimApi.fetchDetailAndEpisodes(yearSlug).second }.getOrDefault(emptyList())
                            else -> emptyList()
                        }.ifEmpty {
                            val found = runCatching {
                                MotphimApi.searchMovies(searchKey).firstOrNull()
                                    ?: originKey.takeIf { it.isNotBlank() }?.let { MotphimApi.searchMovies(it).firstOrNull() }
                            }.getOrNull()
                            if (found != null) runCatching { MotphimApi.fetchDetailAndEpisodes(found.slug).second }.getOrDefault(emptyList()) else emptyList()
                        }
                        if (eps.isNotEmpty()) {
                            MovieSourceCache.put(slug, "N4", eps)
                            withContext(Dispatchers.Main) { motphimServers = eps }
                        }
                    }
                }
                if (cobephimServers.isEmpty()) {
                    launch(Dispatchers.IO) {
                        val (_, directEps) = runCatching { CobephimApi.fetchDetailAndEpisodes(targetSlug) }.getOrDefault(null to emptyList())
                        val eps = directEps.ifEmpty {
                            val found = runCatching {
                                CobephimApi.instance.searchMovies(searchKey).result.firstOrNull()
                                    ?: originKey.takeIf { it.isNotBlank() }?.let { CobephimApi.instance.searchMovies(it).result.firstOrNull() }
                            }.getOrNull()
                            if (found != null) runCatching { CobephimApi.fetchDetailAndEpisodes(found.slug).second }.getOrDefault(emptyList()) else emptyList()
                        }
                        if (eps.isNotEmpty()) {
                            MovieSourceCache.put(slug, "N5", eps)
                            withContext(Dispatchers.Main) { cobephimServers = eps }
                        }
                    }
                }
                if (mephimServers.isEmpty()) {
                    launch(Dispatchers.IO) {
                        val (_, directEps) = runCatching { MephimApi.fetchDetailAndEpisodes(targetSlug) }.getOrDefault(null to emptyList())
                        val eps = directEps.ifEmpty {
                            val found = runCatching {
                                MephimApi.searchMovies(searchKey).firstOrNull()
                                    ?: originKey.takeIf { it.isNotBlank() }?.let { MephimApi.searchMovies(it).firstOrNull() }
                                    ?: originKey.substringAfter(":").trim().takeIf { it.length >= 4 }?.let { MephimApi.searchMovies(it).firstOrNull() }
                            }.getOrNull()
                            if (found != null) runCatching { MephimApi.fetchDetailAndEpisodes(found.slug).second }.getOrDefault(emptyList()) else emptyList()
                        }
                        if (eps.isNotEmpty()) {
                            MovieSourceCache.put(slug, "N6", eps)
                            withContext(Dispatchers.Main) { mephimServers = eps }
                        }
                    }
                }
            }
        } catch (_: Exception) {
        } finally {
            isLoading = false
        }
    }

    if (isLoading) {
        Box(modifier = Modifier.fillMaxSize().background(BgDark), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AccentGold)
        }
        return
    }

    val movie = detail
    if (movie == null) {
        Box(modifier = Modifier.fillMaxSize().background(BgDark), contentAlignment = Alignment.Center) {
            Text("Không tải được thông tin phim.", color = TextPrimary, fontSize = 16.sp)
        }
        return
    }

    val currentEps = servers.getOrNull(selectedServer)?.serverData.orEmpty()
    val resumeEpIndex = savedProgress?.let { prog ->
        currentEps.indexOfFirst { it.slug == prog.episodeSlug }.takeIf { it >= 0 }
    } ?: 0
    val playLabel = if (savedProgress != null && currentEps.isNotEmpty()) {
        "Tiếp tục Tập ${currentEps[resumeEpIndex].name}"
    } else {
        "Xem Ngay"
    }
    val cleanContent = movie.content.replace(Regex("<[^>]*>"), "").trim()
    val metaParts = buildList {
        if (movie.year > 0) add(movie.year.toString())
        movie.quality?.takeIf { it.isNotBlank() }?.let { add(it) }
        movie.lang?.takeIf { it.isNotBlank() }?.let { add(it) }
        movie.time?.takeIf { it.isNotBlank() }?.let { add(it) }
        movie.episodeCurrent?.takeIf { it.isNotBlank() }?.let { add(it) }
    }

    fun triggerPlay() {
        if (currentEps.isEmpty()) return
        val startPos = if (savedProgress?.episodeSlug == currentEps[resumeEpIndex].slug) {
            savedProgress.positionMs
        } else 0L
        onPlayEpisode(movie, servers, selectedServer, resumeEpIndex, startPos)
    }

    fun triggerFavorite() {
        isFav = localStore.toggleFavorite(
            FavoriteItem(
                slug = movie.slug,
                name = movie.name,
                originName = movie.originName,
                posterUrl = movie.fullPosterUrl(),
                thumbUrl = movie.fullThumbUrl(),
                year = movie.year,
                addedAt = System.currentTimeMillis(),
                source = source
            )
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(BgDark)) {
        val isTv = LocalIsTv.current
        val screenClass = screenClassFor(maxWidth, isTv)
        val isCompact = screenClass == ScreenClass.COMPACT
        val hPad = horizontalPaddingFor(screenClass)
        val epCols = when (screenClass) {
            ScreenClass.COMPACT -> 4
            ScreenClass.MEDIUM -> 6
            ScreenClass.EXPANDED -> 8
        }

        // Backdrop image
        AsyncImage(
            model = movie.fullThumbUrl(),
            contentDescription = movie.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isCompact) 320.dp else 440.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            BgDark.copy(alpha = 0.35f),
                            BgDark.copy(alpha = 0.88f),
                            BgDark
                        ),
                        startY = 0f,
                        endY = if (isCompact) 720f else 820f
                    )
                )
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(
                start = hPad,
                end = hPad,
                top = if (isCompact) 12.dp else 28.dp,
                bottom = 36.dp
            )
        ) {
            // Top back button for touchscreens
            if (!isTv) {
                item {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f))
                            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                            .clickable { onBack() }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Quay lại",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }

            if (isCompact) {
                // MOBILE VERTICAL CINEMATIC LAYOUT
                item {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        AsyncImage(
                            model = movie.fullPosterUrl(),
                            contentDescription = movie.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(156.dp)
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = movie.name,
                            color = TextPrimary,
                            fontSize = 22.sp,
                            lineHeight = 28.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center
                        )
                        if (movie.originName.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = movie.originName,
                                color = AccentGold,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (metaParts.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(metaParts.size) { idx ->
                                    Box(
                                        modifier = Modifier
                                            .background(SurfaceElevated, RoundedCornerShape(6.dp))
                                            .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = metaParts[idx],
                                            color = TextPrimary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Full-width horizontal action buttons (never squeezed vertically!)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (currentEps.isNotEmpty()) {
                                DetailPrimaryButton(
                                    label = playLabel,
                                    onClick = ::triggerPlay,
                                    modifier = Modifier.weight(1.45f)
                                )
                            }
                            DetailFavoriteButton(
                                isFav = isFav,
                                onClick = ::triggerFavorite,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (movie.category.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Thể loại: ${movie.category.joinToString(", ") { it.name }}",
                                color = TextSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (cleanContent.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = cleanContent,
                                color = TextPrimary.copy(alpha = 0.86f),
                                fontSize = 13.sp,
                                lineHeight = 20.sp,
                                maxLines = if (expandDesc) 20 else 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { expandDesc = !expandDesc }
                            )
                        }
                    }
                }
            } else {
                // TABLET / TV WIDE 2-COLUMN LAYOUT
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(26.dp)
                    ) {
                        AsyncImage(
                            model = movie.fullPosterUrl(),
                            contentDescription = movie.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(176.dp)
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
                        )

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = movie.name,
                                color = TextPrimary,
                                fontSize = 28.sp,
                                lineHeight = 34.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            if (movie.originName.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = movie.originName,
                                    color = AccentGold,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            if (metaParts.isNotEmpty()) {
                                Text(
                                    text = metaParts.joinToString("  •  "),
                                    color = TextPrimary.copy(alpha = 0.9f),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            if (movie.category.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Thể loại: ${movie.category.joinToString(", ") { it.name }}",
                                    color = TextSecondary,
                                    fontSize = 13.sp
                                )
                            }

                            if (cleanContent.isNotBlank()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = cleanContent,
                                    color = TextPrimary.copy(alpha = 0.86f),
                                    fontSize = 14.sp,
                                    lineHeight = 21.sp,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.height(20.dp))

                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                if (currentEps.isNotEmpty()) {
                                    DetailPrimaryButton(
                                        label = playLabel,
                                        onClick = ::triggerPlay
                                    )
                                }
                                DetailFavoriteButton(
                                    isFav = isFav,
                                    onClick = ::triggerFavorite
                                )
                            }
                        }
                    }
                }
            }

            // Multi-source switcher (VSMOV | CineStream | NguonC | MotPhim | Cobephim | MePhim) inside the same movie!
            if (vsmovServers.isNotEmpty() || phimapiServers.isNotEmpty() || nguoncServers.isNotEmpty() || motphimServers.isNotEmpty() || cobephimServers.isNotEmpty() || mephimServers.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(20.dp))
                    Text(
                        text = "Nguồn Phim",
                        color = TextPrimary,
                        fontSize = if (isCompact) 14.sp else 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (vsmovServers.isNotEmpty()) {
                            item {
                                FilterChipItem(
                                    label = "N1 (${vsmovServers.size})",
                                    selected = activeSource == "vsmov",
                                    onClick = {
                                        activeSource = "vsmov"
                                        servers = vsmovServers
                                        selectedServer = 0
                                    }
                                )
                            }
                        }
                        if (phimapiServers.isNotEmpty()) {
                            item {
                                FilterChipItem(
                                    label = "N2 (${phimapiServers.size})",
                                    selected = activeSource == "phimapi",
                                    onClick = {
                                        activeSource = "phimapi"
                                        servers = phimapiServers
                                        selectedServer = 0
                                    }
                                )
                            }
                        }
                        if (nguoncServers.isNotEmpty()) {
                            item {
                                FilterChipItem(
                                    label = "N3 (${nguoncServers.size})",
                                    selected = activeSource == "nguonc",
                                    onClick = {
                                        activeSource = "nguonc"
                                        servers = nguoncServers
                                        selectedServer = 0
                                    }
                                )
                            }
                        }
                        if (motphimServers.isNotEmpty()) {
                            item {
                                FilterChipItem(
                                    label = "N4 (${motphimServers.size})",
                                    selected = activeSource == "motphim",
                                    onClick = {
                                        activeSource = "motphim"
                                        servers = motphimServers
                                        selectedServer = 0
                                    }
                                )
                            }
                        }
                        if (cobephimServers.isNotEmpty()) {
                            item {
                                FilterChipItem(
                                    label = "N5 (${cobephimServers.size})",
                                    selected = activeSource == "cobephim",
                                    onClick = {
                                        activeSource = "cobephim"
                                        servers = cobephimServers
                                        selectedServer = 0
                                    }
                                )
                            }
                        }
                        if (mephimServers.isNotEmpty()) {
                            item {
                                FilterChipItem(
                                    label = "N6 (${mephimServers.size})",
                                    selected = activeSource == "mephim",
                                    onClick = {
                                        activeSource = "mephim"
                                        servers = mephimServers
                                        selectedServer = 0
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (servers.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(24.dp))
                    Text(
                        text = "Chọn Server",
                        color = TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        itemsIndexed(servers) { idx, srv ->
                            FilterChipItem(
                                label = srv.cleanServerName(),
                                selected = idx == selectedServer,
                                onClick = { selectedServer = idx }
                            )
                        }
                    }
                }

                if (currentEps.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(20.dp))
                        Text(
                            text = "Danh Sách Tập (${currentEps.size})",
                            color = TextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    val chunked = currentEps.withIndex().chunked(epCols)
                    items(chunked.size) { rowIdx ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                        ) {
                            chunked[rowIdx].forEach { (epIdx, ep) ->
                                val isWatchedEp = savedProgress?.episodeSlug == ep.slug
                                EpisodeButton(
                                    label = if (ep.name.all { it.isDigit() }) "Tập ${ep.name}" else ep.name,
                                    isCurrent = isWatchedEp,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        val startPos = if (isWatchedEp) savedProgress?.positionMs ?: 0L else 0L
                                        onPlayEpisode(movie, servers, selectedServer, epIdx, startPos)
                                    }
                                )
                            }
                            repeat(epCols - chunked[rowIdx].size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailPrimaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(if (focused) Color.White else AccentGold)
            .border(
                BorderStroke(if (focused) 2.5.dp else 0.dp, AccentGold),
                RoundedCornerShape(24.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = BgDark, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            color = BgDark,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DetailFavoriteButton(
    isFav: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(SurfaceElevated)
            .border(
                BorderStroke(if (focused) 2.5.dp else 1.dp, if (focused) AccentGold else Color.White.copy(alpha = 0.2f)),
                RoundedCornerShape(24.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Icon(
            imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
            contentDescription = null,
            tint = if (isFav) AccentGold else Color.White,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = if (isFav) "Đã Thích" else "Yêu Thích",
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun EpisodeButton(
    label: String,
    isCurrent: Boolean,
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
                    focused -> AccentGold
                    isCurrent -> AccentGold.copy(alpha = 0.22f)
                    else -> SurfaceElevated
                }
            )
            .border(
                BorderStroke(
                    width = if (focused) 2.dp else 1.dp,
                    color = when {
                        focused -> Color.White
                        isCurrent -> AccentGold
                        else -> Color.White.copy(alpha = 0.12f)
                    }
                ),
                RoundedCornerShape(8.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            color = if (focused) BgDark else Color.White,
            fontSize = 13.sp,
            fontWeight = if (focused || isCurrent) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
