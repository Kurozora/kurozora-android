package app.kurozora.ui.screens.detail.song

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.media.MusicPlaybackMode
import app.kurozora.core.media.MusicStreamingService
import app.kurozora.core.media.SongLinkResolver
import app.kurozora.core.media.SyncedLyricsHelper
import app.kurozora.core.media.WordHighlightState
import app.kurozora.core.util.ExternalLinkUtils
import app.kurozora.core.util.currentAppLocale
import app.kurozora.core.util.formatNumber
import app.kurozora.core.util.isolateLtr
import app.kurozora.core.util.parseHexColor
import app.kurozora.core.util.usableImageUrl
import app.kurozora.ui.components.media.MediaLightboxItem
import app.kurozora.di.kurozoraViewModel
import app.kurozora.ui.R
import app.kurozora.ui.components.ErrorState
import app.kurozora.ui.components.KurozoraGlobalFooter
import app.kurozora.ui.components.SectionHeaderRow
import app.kurozora.ui.components.ShimmerDetailBanner
import app.kurozora.ui.components.cards.AnimeCard
import app.kurozora.ui.components.cards.GameCard
import app.kurozora.ui.screens.contribution.components.CatalogDetailLoadEffect
import app.kurozora.ui.screens.detail.DetailInfoCardModel
import app.kurozora.ui.screens.detail.DetailStatModel
import app.kurozora.ui.screens.detail.DetailStatsStrip
import app.kurozora.ui.screens.detail.ResponsiveInfoGrid
import app.kurozora.ui.screens.detail.SecondaryDetailReviewsSection
import app.kurozora.ui.state.KurozoraAppState
import app.kurozora.ui.theme.KurozoraDimens
import app.kurozora.ui.theme.LocalKurozoraColors
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kurozorakit.data.enums.KKLibrary
import kurozorakit.data.models.song.Song
import kurozorakit.data.models.song.lyric.SongLyric
import java.util.Locale

/**
 * `SongDetailScreen` (`/songs/{id}`) rendering live `Song`, live synced `SongLyric`,
 * `As Heard On Anime`, `As Heard On Games`, live `Reviews`, real external streaming intents,
 * and real Android `LocalClipboardManager` copy actions with confirmation banner.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SongDetailScreen(
    songId: String,
    appState: KurozoraAppState,
    viewModel: SongDetailViewModel = kurozoraViewModel(key = "song:$songId")
) {
    val colors = LocalKurozoraColors.current
    val locale = currentAppLocale()
    val context = LocalContext.current
    val resources = LocalResources.current
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    val state by viewModel.state.collectAsState()

    CatalogDetailLoadEffect(
        appState = appState,
        kind = kurozorakit.data.enums.ContributionEntryKind.SONG,
        entryId = songId,
        resolvedId = state.song?.id,
    ) { forceRefresh ->
        viewModel.fetchSongDetails(songId, forceRefresh = forceRefresh)
    }

    var clipboardBanner by remember(songId) { mutableStateOf<String?>(null) }
    var activeMoreSubmenu by remember(songId) { mutableStateOf<String?>(null) }
    LaunchedEffect(clipboardBanner) {
        if (clipboardBanner != null) {
            delay(2600L)
            clipboardBanner = null
        }
    }

    if (state.isLoading && state.song == null) {
        ShimmerDetailBanner()
        return
    }
    if (state.errorMessage != null && state.song == null) {
        ErrorState(
            message = state.errorMessage.orEmpty(),
            onRetry = { viewModel.fetchSongDetails(songId, forceRefresh = true) }
        )
        return
    }
    val song = state.song ?: return
    val attrs = song.attributes
    val isThisSongActive = appState.nowPlayingSong?.id == song.id
    val isPlaying = isThisSongActive && appState.isSongPlaying
    val isBuffering = isThisSongActive && appState.isSongBuffering
    val playbackError = if (isThisSongActive) appState.songPlaybackError else null
    val preferredServiceEnum = remember(
        song.id,
        attrs.amID,
        attrs.spotifyID,
        attrs.youtubeID,
        attrs.deezerID,
        attrs.amazonID,
        appState.preferredMusicService,
    ) {
        ExternalLinkUtils.resolvePreferredStreamingService(song, appState.preferredMusicService)
    }
    val preferredService = preferredServiceEnum.displayName
    val launchStreamingService: (MusicStreamingService) -> Unit = { service ->
        coroutineScope.launch {
            val resolved = ExternalLinkUtils.resolvePreferredStreamingService(song, service)
            val url = SongLinkResolver.shared.resolveServiceUrl(song, resolved)
            if (!ExternalLinkUtils.openExternalUrl(context, url)) {
                appState.presentAlert(resolved.displayName, url)
            }
        }
    }
    val artworkBg = parseHexColor(attrs.artwork?.backgroundColor, Color(0xFF1D4ED8))
    val artworkUrl = attrs.artwork.usableImageUrl()
    val score = attrs.stats?.ratingAverage ?: 0.0
    val ratingCount = attrs.stats?.ratingCount?.toInt() ?: 0
    val reviewsCount = state.reviews.size + appState.getSubmittedReviewsFor("song", song.id).size
    val songUrl = "https://kurozora.app/songs/${song.id}"

    val copyToClipboard: (label: String, text: String) -> Unit = { label, text ->
        clipboardManager.setText(AnnotatedString(text))
        clipboardBanner = resources.getString(R.string.song_copied_banner, label)
    }

    val availablePlatforms = remember(song.id, attrs.amID, attrs.spotifyID, attrs.youtubeID, attrs.deezerID, attrs.amazonID) {
        buildList {
            if (attrs.amID != null) add("Apple Music")
            if (!attrs.spotifyID.isNullOrBlank()) add("Spotify")
            if (!attrs.youtubeID.isNullOrBlank()) add("YouTube")
            if (attrs.deezerID != null) add("Deezer")
            if (!attrs.amazonID.isNullOrBlank()) add("Amazon Music")
        }
    }

    val reviewsStatLabel = stringResource(R.string.detail_stat_reviews_fmt, formatNumber(maxOf(ratingCount, reviewsCount), locale))
    val statsItems = remember(song.id, score, ratingCount, reviewsCount, attrs.stats?.rankGlobal, attrs.artist, attrs.copyright, locale, reviewsStatLabel) {
        buildList {
            add(
                DetailStatModel(
                    label = reviewsStatLabel,
                    value = if (score > 0.0) isolateLtr(String.format(locale, "%.1f", score)) else "NR",
                    iconKey = "review",
                    onClick = { appState.navigate("/songs/${song.id}/reviews") }
                )
            )
            attrs.stats?.rankGlobal?.takeIf { it > 0 }?.let { rank ->
                add(
                    DetailStatModel(
                        label = "Song Chart",
                        value = isolateLtr("#$rank"),
                        iconKey = "chart",
                        onClick = { appState.navigate("/charts/songs") }
                    )
                )
            }
            if (attrs.artist.isNotBlank()) {
                add(
                    DetailStatModel(
                        label = "Artist",
                        value = attrs.artist,
                        iconKey = "artist"
                    )
                )
            }
            attrs.copyright?.trim()?.takeIf { it.isNotBlank() }?.let { copyright ->
                add(
                    DetailStatModel(
                        label = "Copyright",
                        value = copyright,
                        iconKey = "copyright"
                    )
                )
            }
        }
    }

    val availableViaMoreMenu = stringResource(R.string.song_available_more_menu)
    val topSongsLabel = stringResource(R.string.song_top_songs)
    val infoCards = remember(song.id, attrs, availablePlatforms, state.lyricsTracks.size) {
        buildList {
            if (attrs.artist.isNotBlank()) {
                add(DetailInfoCardModel(title = "Artist", value = attrs.artist))
            }
            attrs.originalTitle?.takeIf { it.isNotBlank() && it != attrs.title }?.let { orig ->
                add(DetailInfoCardModel(title = "Original Title", value = orig))
            }
            attrs.copyright?.trim()?.takeIf { it.isNotBlank() }?.let { copyright ->
                add(DetailInfoCardModel(title = "Copyright", value = copyright))
            }
            if (availablePlatforms.isNotEmpty()) {
                add(
                    DetailInfoCardModel(
                        title = "Streaming",
                        value = availablePlatforms.joinToString(", "),
                        subtitle = availableViaMoreMenu
                    )
                )
            }
            if (state.lyricsTracks.isNotEmpty()) {
                val langs = state.lyricsTracks
                    .mapNotNull { it.attributes.language?.let(ExternalLinkUtils::languageDisplayName) }
                    .distinct()
                add(
                    DetailInfoCardModel(
                        title = "Synced Lyrics",
                        value = "${state.lyricsTracks.size} ${if (state.lyricsTracks.size == 1) "track" else "tracks"}",
                        subtitle = langs.joinToString(", ")
                    )
                )
            }
            attrs.stats?.rankGlobal?.takeIf { it > 0 }?.let { rank ->
                add(
                    DetailInfoCardModel(
                        title = "Chart Rank",
                        value = "#$rank",
                        subtitle = topSongsLabel,
                        onClick = { appState.navigate("/charts/songs") }
                    )
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .clickable { appState.navigateBack() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.action_back),
                tint = colors.tint,
                modifier = Modifier.size(16.dp)
            )
            Text(stringResource(R.string.action_back), color = colors.tint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }

        if (clipboardBanner != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(KurozoraDimens.ShapeLg)
                    .background(colors.successGreen.copy(alpha = 0.16f))
                    .border(1.dp, colors.successGreen.copy(alpha = 0.55f), KurozoraDimens.ShapeLg)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Check, contentDescription = null, tint = colors.successGreen, modifier = Modifier.size(16.dp))
                Text(
                    text = clipboardBanner.orEmpty(),
                    color = colors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val albumFallbackPainter = painterResource(R.drawable.placeholder_music_album)
            val artworkSubtitle = attrs.artist.takeIf { it.isNotBlank() } ?: stringResource(R.string.lightbox_artwork)
            Box(
                modifier = Modifier
                    .size(210.dp)
                    .shadow(16.dp, KurozoraDimens.ShapeXl)
                    .clip(KurozoraDimens.ShapeXl)
                    .background(Brush.linearGradient(listOf(artworkBg, Color(0xFF0F172A))))
                    .border(1.dp, colors.iconFrameBorder, KurozoraDimens.ShapeXl)
                    .then(
                        if (!artworkUrl.isNullOrBlank()) {
                            Modifier.clickable {
                                appState.openMediaLightbox(
                                    items = listOf(
                                        MediaLightboxItem(
                                            url = artworkUrl,
                                            title = attrs.title,
                                            subtitle = artworkSubtitle,
                                        )
                                    )
                                )
                            }
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (!artworkUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = artworkUrl,
                        contentDescription = attrs.title,
                        error = albumFallbackPainter,
                        fallback = albumFallbackPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Image(
                        painter = albumFallbackPainter,
                        contentDescription = attrs.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Text(attrs.title, color = colors.textPrimary, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            attrs.originalTitle?.takeIf { it.isNotBlank() && it != attrs.title }?.let { orig ->
                Text(orig, color = colors.textSecondary, fontSize = 14.sp, textAlign = TextAlign.Center)
            }
            Text(attrs.artist, color = colors.tint, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)

            // Primary Playback, Share, Edit & More Actions Row
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(KurozoraDimens.ShapeFull)
                        .background(colors.tint)
                        .clickable(enabled = !isBuffering) {
                            appState.handleSongPlayAction(
                                song = song,
                                lyrics = state.lyrics,
                                lyricsList = state.lyricsTracks,
                                onOpenExternalSong = { _, svc -> launchStreamingService(svc) },
                            )
                        }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isBuffering) {
                        CircularProgressIndicator(
                            color = colors.btnTintedText,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = colors.btnTintedText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = when {
                            isBuffering -> stringResource(R.string.song_loading)
                            isPlaying -> stringResource(R.string.song_stop_preview)
                            appState.musicPlaybackMode == MusicPlaybackMode.IN_APP_YOUTUBE_VIDEO && !attrs.youtubeID.isNullOrBlank() ->
                                stringResource(R.string.music_mode_full_video_short)
                            appState.musicPlaybackMode == MusicPlaybackMode.OPEN_PREFERRED_SERVICE ->
                                stringResource(R.string.music_listen_full_on, preferredService)
                            else -> stringResource(R.string.song_preview)
                        },
                        color = colors.btnTintedText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.borderPrimary, CircleShape)
                        .clickable {
                            if (!ExternalLinkUtils.shareTextLink(context, attrs.title, songUrl)) {
                                appState.activeShareUrl = attrs.title to songUrl
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Share, contentDescription = stringResource(R.string.action_share), tint = colors.tint, modifier = Modifier.size(16.dp))
                }

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(colors.bgSecondary)
                        .border(1.dp, colors.borderPrimary, CircleShape)
                        .clickable { appState.navigate("/songs/${song.id}/edit") },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.action_edit), tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                }

                Box {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, CircleShape)
                            .clickable { viewModel.setMoreMenuOpen(true) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.MoreHoriz, contentDescription = stringResource(R.string.player_more_settings), tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(
                        expanded = state.isMoreMenuOpen,
                        onDismissRequest = {
                            viewModel.setMoreMenuOpen(false)
                            activeMoreSubmenu = null
                        },
                        modifier = Modifier
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
                    ) {
                        when (activeMoreSubmenu) {
                            null -> {
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                                                Text(stringResource(R.string.player_view_on), color = colors.textPrimary, fontSize = 13.sp)
                                            }
                                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                                        }
                                    },
                                    onClick = { activeMoreSubmenu = "view_on" }
                                )
                                HorizontalDivider(color = colors.borderPrimary)
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                                                Text(stringResource(R.string.action_copy), color = colors.textPrimary, fontSize = 13.sp)
                                            }
                                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                                        }
                                    },
                                    onClick = { activeMoreSubmenu = "copy" }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_share), color = colors.textPrimary, fontSize = 13.sp) },
                                    onClick = {
                                        viewModel.setMoreMenuOpen(false)
                                        if (!ExternalLinkUtils.shareTextLink(context, attrs.title, songUrl)) {
                                            appState.activeShareUrl = attrs.title to songUrl
                                        }
                                    }
                                )
                                if (appState.canContribute) {
                                    HorizontalDivider(color = colors.borderPrimary)
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.contrib_suggest_edit), color = colors.textPrimary, fontSize = 13.sp) },
                                        onClick = {
                                            viewModel.setMoreMenuOpen(false)
                                            appState.navigate("/songs/${song.id}/edit")
                                        }
                                    )
                                }
                            }

                            "view_on" -> {
                                DropdownMenuItem(
                                    text = {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = colors.tint, modifier = Modifier.size(16.dp))
                                            Text(stringResource(R.string.player_view_on), color = colors.tint, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        }
                                    },
                                    onClick = { activeMoreSubmenu = null }
                                )
                                HorizontalDivider(color = colors.borderPrimary)
                                MusicStreamingService.ConcreteServices.forEach { service ->
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.player_view_on_service, service.displayName), color = colors.textPrimary, fontSize = 13.sp) },
                                        onClick = {
                                            viewModel.setMoreMenuOpen(false)
                                            activeMoreSubmenu = null
                                            launchStreamingService(service)
                                        }
                                    )
                                }
                            }

                            "copy" -> {
                                DropdownMenuItem(
                                    text = {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = colors.tint, modifier = Modifier.size(16.dp))
                                            Text(stringResource(R.string.action_copy), color = colors.tint, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        }
                                    },
                                    onClick = { activeMoreSubmenu = null }
                                )
                                HorizontalDivider(color = colors.borderPrimary)
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.player_copy_title), color = colors.textPrimary, fontSize = 13.sp) },
                                    onClick = {
                                        viewModel.setMoreMenuOpen(false)
                                        activeMoreSubmenu = null
                                        copyToClipboard(attrs.title, attrs.title)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.player_copy_link), color = colors.textPrimary, fontSize = 13.sp) },
                                    onClick = {
                                        viewModel.setMoreMenuOpen(false)
                                        activeMoreSubmenu = null
                                        copyToClipboard(songUrl, songUrl)
                                    }
                                )
                            }
                        }
                    }
                }
            }
            if (playbackError != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(KurozoraDimens.ShapeLg)
                        .background(colors.dangerRed.copy(alpha = 0.14f))
                        .border(1.dp, colors.dangerRed.copy(alpha = 0.45f), KurozoraDimens.ShapeLg)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = playbackError,
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        modifier = Modifier
                            .padding(start = 10.dp)
                            .clip(KurozoraDimens.ShapeFull)
                            .background(colors.bgSecondary)
                            .border(1.dp, colors.tint, KurozoraDimens.ShapeFull)
                            .clickable { launchStreamingService(preferredServiceEnum) }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.song_open_service_plain, preferredService),
                            color = colors.tint,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = stringResource(R.string.song_open_service_plain, preferredService),
                            tint = colors.tint,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }

        // 4. Shared Reference DetailStatsStrip
        DetailStatsStrip(stats = statsItems)

        // 5. Live Ratings & Reviews (before Information & As Heard On shelves)
        SecondaryDetailReviewsSection(
            targetId = song.id,
            targetKind = "song",
            targetTitle = attrs.title,
            score = score,
            ratingCount = ratingCount,
            reviews = state.reviews,
            reviewsError = state.reviewsError,
            seeAllRoute = "/songs/${song.id}/reviews",
            appState = appState,
            onRefreshReviews = { viewModel.refreshReviews() },
            onVoteReview = { revId, helpful -> viewModel.voteReview(revId, helpful) },
            onDeleteReview = { revId -> viewModel.deleteReview(revId) },
            showHorizontalList = true,
            givenRating = attrs.library?.rating,
            givenReview = attrs.library?.review,
        )

        // 7. Information (ResponsiveInfoGrid)
        ResponsiveInfoGrid(
            title = stringResource(R.string.detail_information),
            items = infoCards
        )

        // 8. As Heard On Anime
        if (state.relatedShows.isNotEmpty()) {
            SectionHeaderRow(
                title = stringResource(R.string.song_as_heard_anime),
                seeAllText = stringResource(R.string.action_see_all),
                onSeeAllClick = { appState.navigate("/songs/${song.id}/anime") }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = state.relatedShows,
                    key = { idx, show -> "song-show_${song.id}_${show.id}_$idx" }
                ) { _, show ->
                    AnimeCard(
                        show = show,
                        libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.SHOWS, show.id, show.attributes.library?.status),
                        onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.SHOWS, show.id, it) },
                        onClick = { appState.navigate("/anime/${show.id}") }
                    )
                }
            }
        }

        // 9. As Heard On Games
        if (state.relatedGames.isNotEmpty()) {
            SectionHeaderRow(
                title = stringResource(R.string.song_as_heard_games),
                seeAllText = stringResource(R.string.action_see_all),
                onSeeAllClick = { appState.navigate("/songs/${song.id}/games") }
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(
                    items = state.relatedGames,
                    key = { idx, game -> "song-game_${song.id}_${game.id}_$idx" }
                ) { _, game ->
                    GameCard(
                        game = game,
                        libraryStatus = appState.getLibraryStatus(KKLibrary.Kind.GAMES, game.id, game.attributes.library?.status),
                        onStatusSelected = { appState.setLibraryStatus(KKLibrary.Kind.GAMES, game.id, it) },
                        onClick = { appState.navigate("/games/${game.id}") }
                    )
                }
            }
        }

        // 10. Global Footer
        KurozoraGlobalFooter(
            onNavigate = { appState.navigate(it) }
        )
        Spacer(modifier = Modifier.height(80.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InlineSyncedLyricsCard(
    song: Song,
    lyricsTracks: List<SongLyric>,
    selectedIndex: Int,
    isLoading: Boolean,
    isActiveSong: Boolean,
    playbackPositionMs: Long,
    showRomaji: Boolean,
    translationLang: String,
    onSelectTrack: (Int) -> Unit,
    onToggleRomaji: () -> Unit,
    onSelectTranslation: (String) -> Unit,
    onSeekToLine: (Long) -> Unit,
    onOpenFullscreen: () -> Unit,
) {
    val colors = LocalKurozoraColors.current
    val activeTrack = lyricsTracks.getOrNull(selectedIndex) ?: lyricsTracks.firstOrNull()
    val lines = activeTrack?.attributes?.lines.orEmpty()
    val lyricOffsetMs = activeTrack?.attributes?.lyricOffsetMs
    val effectiveLyricPositionMs = if (isActiveSong && playbackPositionMs >= 0L) {
        SyncedLyricsHelper.computeEffectiveLyricPositionMs(playbackPositionMs, lyricOffsetMs)
    } else {
        -1L
    }
    val nonBlankLines = remember(lines) {
        lines.filter { it.text.isNotBlank() || it.words.isNotEmpty() }
    }
    val activeLineIndex = if (effectiveLyricPositionMs >= 0L) {
        SyncedLyricsHelper.findActiveLineIndex(nonBlankLines, effectiveLyricPositionMs)
    } else {
        -1
    }
    val agentTypes = remember(activeTrack) {
        activeTrack?.attributes?.agents.orEmpty().associate { it.key to (it.type ?: "vocal") }
    }
    val translationLanguages = remember(lines) {
        lines.flatMap { it.translations }.map { it.language.trim() }.filter { it.isNotBlank() }.distinct()
    }
    val hasRomaji = remember(lines) {
        lines.any { it.transliterations.any { t -> t.text.isNotBlank() } }
    }
    val staticFallback = song.attributes.lyrics?.takeIf { it.isNotBlank() }
        ?: song.attributes.originalLyrics?.takeIf { it.isNotBlank() }

    if (!isLoading && lines.isEmpty() && staticFallback == null) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(KurozoraDimens.ShapeXl)
            .background(colors.bgSecondary)
            .border(1.dp, colors.borderPrimary, KurozoraDimens.ShapeXl)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (lines.isNotEmpty()) stringResource(R.string.player_synced_lyrics) else stringResource(R.string.song_lyrics),
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                if (lines.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.song_timed_lines, lines.size) + (activeTrack?.attributes?.language?.let { " · ${ExternalLinkUtils.languageDisplayName(it)}" }.orEmpty()),
                        color = colors.textSecondary,
                        fontSize = 11.sp
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(KurozoraDimens.ShapeFull)
                    .background(colors.tint.copy(alpha = 0.16f))
                    .border(1.dp, colors.tint, KurozoraDimens.ShapeFull)
                    .clickable(onClick = onOpenFullscreen)
                    .padding(horizontal = 11.dp, vertical = 5.dp)
            ) {
                Text(stringResource(R.string.song_open_fullscreen), color = colors.tint, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (lyricsTracks.size > 1) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                lyricsTracks.forEachIndexed { idx, track ->
                    val active = idx == selectedIndex
                    val label = track.attributes.language?.let { ExternalLinkUtils.languageDisplayName(it) }
                        ?: track.attributes.source
                        ?: stringResource(R.string.player_lyrics_track_fmt, idx + 1)
                    Box(
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeFull)
                            .background(if (active) colors.tint else colors.bgPrimary)
                            .border(1.dp, if (active) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeFull)
                            .clickable { onSelectTrack(idx) }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(label, color = if (active) colors.btnTintedText else colors.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (hasRomaji || translationLanguages.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (hasRomaji) {
                    Box(
                        modifier = Modifier
                            .clip(KurozoraDimens.ShapeFull)
                            .background(if (showRomaji) colors.tint.copy(alpha = 0.2f) else colors.bgPrimary)
                            .border(1.dp, if (showRomaji) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeFull)
                            .clickable(onClick = onToggleRomaji)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = if (showRomaji) "Romaji ✓" else "Romaji",
                            color = if (showRomaji) colors.tint else colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                if (translationLanguages.isNotEmpty()) {
                    (listOf("") + translationLanguages).forEach { code ->
                        val active = translationLang.equals(code, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .clip(KurozoraDimens.ShapeFull)
                                .background(if (active) colors.tint.copy(alpha = 0.2f) else colors.bgPrimary)
                                .border(1.dp, if (active) colors.tint else colors.borderPrimary, KurozoraDimens.ShapeFull)
                                .clickable { onSelectTranslation(code) }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (code.isBlank()) stringResource(R.string.song_no_translation) else ExternalLinkUtils.languageDisplayName(code),
                                color = if (active) colors.tint else colors.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        when {
            isLoading && lines.isEmpty() -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(color = colors.tint, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Text(stringResource(R.string.song_fetching_lyrics), color = colors.textSecondary, fontSize = 12.sp)
                }
            }
            nonBlankLines.isNotEmpty() -> {
                val windowSize = 8
                val windowStart = if (activeLineIndex >= 0 && nonBlankLines.size > windowSize) {
                    (activeLineIndex - 2).coerceIn(0, (nonBlankLines.size - windowSize).coerceAtLeast(0))
                } else {
                    0
                }
                val windowEnd = (windowStart + windowSize).coerceAtMost(nonBlankLines.size)
                val previewWindow = nonBlankLines.subList(windowStart, windowEnd)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    previewWindow.forEachIndexed { localIdx, line ->
                        val globalIdx = windowStart + localIdx
                        val isLineActive = globalIdx == activeLineIndex
                        val isLinePast = activeLineIndex >= 0 && globalIdx < activeLineIndex
                        val lineText = line.text.ifBlank {
                            line.words.joinToString("") { w -> if (w.trailingSpace) "${w.text} " else w.text }.trim()
                        }
                        val romaji = line.transliterations.firstOrNull()?.text.orEmpty()
                        val translation = if (translationLang.isNotBlank()) {
                            line.translations.firstOrNull { it.language.startsWith(translationLang, ignoreCase = true) }?.text.orEmpty()
                        } else ""
                        val agentTag = line.agent?.takeIf { it.isNotBlank() }?.let { key ->
                            val type = agentTypes[key]
                            if (!type.isNullOrBlank()) "$key ($type)" else key
                        }
                        val seekTargetMs = line.beginMs?.toLong()?.let { ts ->
                            SyncedLyricsHelper.lyricTimestampToPlaybackMs(ts, lyricOffsetMs)
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KurozoraDimens.ShapeLg)
                                .background(if (isLineActive) colors.bgPrimary.copy(alpha = 0.7f) else Color.Transparent)
                                .then(
                                    if (seekTargetMs != null) {
                                        Modifier.clickable { onSeekToLine(seekTargetMs) }
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(horizontal = if (isLineActive) 8.dp else 2.dp, vertical = if (isLineActive) 6.dp else 2.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (line.beginMs != null) {
                                    Text(
                                        text = ExternalLinkUtils.formatLyricTimestamp(line.beginMs),
                                        color = if (isLineActive) colors.tint else colors.tint.copy(alpha = 0.75f),
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (agentTag != null) {
                                    Text(
                                        text = agentTag.uppercase(),
                                        color = colors.textSecondary,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            if (showRomaji && romaji.isNotBlank()) {
                                Text(
                                    text = romaji,
                                    color = if (isLineActive) colors.tint else colors.textSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isLineActive && SyncedLyricsHelper.hasTimedWords(line) && effectiveLyricPositionMs >= 0L) {
                                val annotated = buildAnnotatedString {
                                    line.words.forEach { word ->
                                        val wordState = SyncedLyricsHelper.resolveWordHighlightState(
                                            word = word,
                                            effectivePositionMs = effectiveLyricPositionMs,
                                            lineIsActive = true,
                                            lineIsPast = false,
                                        )
                                        val wordColor = when (wordState) {
                                            WordHighlightState.ACTIVE -> colors.tint
                                            WordHighlightState.SUNG -> colors.textPrimary
                                            WordHighlightState.UPCOMING -> colors.textPrimary.copy(alpha = 0.5f)
                                        }
                                        withStyle(
                                            SpanStyle(
                                                color = wordColor,
                                                fontWeight = if (wordState == WordHighlightState.ACTIVE) FontWeight.ExtraBold else FontWeight.SemiBold
                                            )
                                        ) {
                                            append(word.text)
                                            if (word.trailingSpace) append(" ")
                                        }
                                    }
                                }
                                Text(text = annotated, fontSize = 14.sp)
                            } else {
                                Text(
                                    text = lineText,
                                    color = when {
                                        isLineActive -> colors.textPrimary
                                        activeLineIndex >= 0 && isLinePast -> colors.textPrimary.copy(alpha = 0.55f)
                                        activeLineIndex >= 0 -> colors.textPrimary.copy(alpha = 0.65f)
                                        else -> colors.textPrimary
                                    },
                                    fontSize = 14.sp,
                                    fontWeight = if (isLineActive) FontWeight.Bold else FontWeight.SemiBold
                                )
                            }
                            if (translation.isNotBlank()) {
                                Text(translation, color = colors.textSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                    if (nonBlankLines.size > previewWindow.size) {
                        Text(
                            text = stringResource(R.string.song_lyrics_preview_more, nonBlankLines.size),
                            color = colors.tint,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable(onClick = onOpenFullscreen)
                        )
                    }
                }
            }
            staticFallback != null -> {
                Text(
                    text = staticFallback,
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    maxLines = 12,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
