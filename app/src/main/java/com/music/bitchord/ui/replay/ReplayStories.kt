package com.music.bitchord.ui.replay

import android.app.Activity
import android.content.ContextWrapper
import android.view.Window
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.stats.ArtistFacts
import com.music.bitchord.data.stats.ReplaySummary
import com.music.bitchord.data.stats.TrackReleaseYears
import com.music.bitchord.data.stats.computeListeningAge
import com.music.bitchord.ui.player.MeshPalette
import com.music.bitchord.ui.replay.year.ReplayYear
import com.music.bitchord.ui.replay.year.YearClipPlayer
import com.music.bitchord.ui.theme.SFProDisplay
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Full-screen Twilight v26 vertical-scroll Replay experience driven by whichever
 * period or historical year was selected on [ReplayScreen].
 *
 * Features borderless top HUD, solid matte action controls (zero liquid glass),
 * automatic HUD hiding during reveal animations, horizontal #1/#2/#3 song & 3D flip
 * album carousels, Spotify-style collectible artist passes, Editorial Soundstage genres,
 * and clean 9:16 share exports.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReplayStories(
    summary: ReplaySummary,
    start: ReplayStoryPage,
    onClose: () -> Unit,
    onShare: (ReplayStoryPage) -> Unit,
    paused: Boolean = false,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val localizedLabel = remember(summary) { summary.localizedLabel(context) }
    val labels = remember(summary, localizedLabel) { periodLabelsFor(summary, localizedLabel) }
    val slides = remember(summary) { buildDeckSlides(summary) }
    val initialIdx = remember(slides, start) { initialSlideIndexFor(slides, start) }
    val pagerState = rememberPagerState(initialPage = initialIdx, pageCount = { slides.size })

    var activeArtistIdx by remember(summary) { mutableIntStateOf(0) }
    var activeSongIdx by remember(summary) { mutableIntStateOf(0) }
    var activeAlbumIdx by remember(summary) { mutableIntStateOf(0) }
    var activeGenreIdx by remember(summary) { mutableIntStateOf(0) }
    var replaySeed by remember { mutableIntStateOf(0) }
    var muted by remember { mutableStateOf(false) }
    var hudHidden by remember { mutableStateOf(false) }
    var showTop20 by remember { mutableStateOf(false) }
    var previewOverride by remember { mutableStateOf<Pair<Song?, String?>?>(null) }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsState()
    val hidden = !lifecycleState.isAtLeast(Lifecycle.State.STARTED)

    // True immersive fullscreen: hide both status bar and navigation bar while Replay is open
    DisposableEffect(view) {
        val window = view.context.findActivityWindow()
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevBehavior = controller?.systemBarsBehavior
        if (controller != null) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (controller != null) {
                controller.show(WindowInsetsCompat.Type.systemBars())
                if (prevBehavior != null) controller.systemBarsBehavior = prevBehavior
            }
        }
    }

    LaunchedEffect(hidden, paused, showTop20) {
        if (!hidden && !paused && !showTop20) {
            val window = view.context.findActivityWindow()
            window?.let {
                val controller = WindowCompat.getInsetsController(it, view)
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    val clipPlayer = remember { YearClipPlayer(context.applicationContext, scope) }
    DisposableEffect(clipPlayer) { onDispose { clipPlayer.release() } }
    LaunchedEffect(muted) { clipPlayer.muted = muted }
    LaunchedEffect(paused, hidden, showTop20) { clipPlayer.hold(paused || hidden) }

    val currentIdx = pagerState.currentPage.coerceIn(0, slides.lastIndex)
    val currentSlide = slides[currentIdx]

    // Auto-hide HUD briefly whenever an entrance/reveal animation plays
    LaunchedEffect(currentIdx, replaySeed) {
        previewOverride = null
        val hideMs = when (slides[currentIdx]) {
            DeckSlide.ListeningTime -> 880L
            DeckSlide.SongRevealCarousel -> 1_320L
            DeckSlide.TopSongsList -> 520L
            DeckSlide.AlbumRevealCarousel -> 620L
            DeckSlide.TopAlbumsList -> 520L
            DeckSlide.TopGenres -> 500L
            DeckSlide.ListeningRhythm -> 780L
            DeckSlide.ListeningAge -> 680L
            else -> 0L
        }
        if (hideMs > 0L) {
            hudHidden = true
            delay(hideMs)
            hudHidden = false
        } else {
            hudHidden = false
        }
    }

    val yearRevision by TrackReleaseYears.revision.collectAsState()
    LaunchedEffect(summary) {
        TrackReleaseYears.ensureInit(context)
        TrackReleaseYears.noticeAll(summary.songs.take(25).map { it.song })
    }
    val ageProfile = remember(summary, yearRevision) { computeListeningAge(summary) }
    val resolvedGenres = remember(summary) { resolvedGenresFor(summary) }

    fun songAndArtFor(slide: DeckSlide): Pair<Song?, String?> {
        val topSong = summary.songs.firstOrNull()?.song
        return when (slide) {
            DeckSlide.Welcome -> topSong to (topSong?.thumbnailUrl ?: summary.artists.firstOrNull()?.artworkUrl)
            DeckSlide.ListeningTime -> topSong to (summary.artists.firstOrNull()?.artworkUrl ?: topSong?.thumbnailUrl)
            DeckSlide.TopArtistsCards -> {
                val artist = summary.artists.getOrNull(activeArtistIdx)
                val byArtist = artist?.let { ReplayYear.topSongBy(summary.songs, it.title, emptySet()) } ?: topSong
                byArtist to (artist?.artworkUrl ?: byArtist?.thumbnailUrl)
            }
            DeckSlide.SongRevealCarousel -> {
                val s = summary.songs.getOrNull(activeSongIdx)?.song ?: topSong
                s to s?.thumbnailUrl
            }
            DeckSlide.TopSongsList -> topSong to topSong?.thumbnailUrl
            DeckSlide.AlbumRevealCarousel -> {
                val album = summary.albums.getOrNull(activeAlbumIdx)
                val track = album?.let { al ->
                    summary.songs.firstOrNull { it.song.albumName.equals(al.title, ignoreCase = true) }?.song
                } ?: topSong
                track to (album?.artworkUrl ?: track?.thumbnailUrl)
            }
            DeckSlide.TopAlbumsList -> {
                val album = summary.albums.firstOrNull()
                val track = album?.let { al ->
                    summary.songs.firstOrNull { it.song.albumName.equals(al.title, ignoreCase = true) }?.song
                } ?: topSong
                track to (album?.artworkUrl ?: track?.thumbnailUrl)
            }
            DeckSlide.TopGenres -> {
                val genre = resolvedGenres.getOrNull(activeGenreIdx)?.title
                val artistForGenre = genre?.let { g ->
                    summary.artists.firstOrNull { g in ArtistFacts.genresFor(it.title) }
                }
                val track = artistForGenre?.let { ReplayYear.topSongBy(summary.songs, it.title, emptySet()) } ?: topSong
                track to (artistForGenre?.artworkUrl ?: track?.thumbnailUrl)
            }
            DeckSlide.ListeningRhythm -> topSong to (summary.albums.firstOrNull()?.artworkUrl ?: topSong?.thumbnailUrl)
            DeckSlide.ListeningAge -> {
                val eraSong = ageProfile?.peakEraSong ?: topSong
                eraSong to (eraSong?.thumbnailUrl ?: topSong?.thumbnailUrl)
            }
            DeckSlide.SummaryPoster -> topSong to topSong?.thumbnailUrl
        }
    }

    val slideSongAndArt = remember(
        summary, resolvedGenres, ageProfile, currentSlide,
        activeArtistIdx, activeSongIdx, activeAlbumIdx, activeGenreIdx,
    ) {
        songAndArtFor(currentSlide)
    }

    val activeSong = previewOverride?.first ?: slideSongAndArt.first

    // Wait for fast flings to settle before switching ExoPlayer tracks, and immediately
    // prime the next slide's audio on the standby deck so scrolling has zero delay.
    val settledIdx = pagerState.settledPage.coerceIn(0, slides.lastIndex)
    val settledSong = remember(
        summary, resolvedGenres, ageProfile, settledIdx,
        activeArtistIdx, activeSongIdx, activeAlbumIdx, activeGenreIdx, previewOverride,
    ) {
        previewOverride?.first ?: songAndArtFor(slides[settledIdx]).first
    }
    val nextSlideSong = remember(
        summary, resolvedGenres, ageProfile, settledIdx,
        activeArtistIdx, activeSongIdx, activeAlbumIdx, activeGenreIdx,
    ) {
        slides.getOrNull(settledIdx + 1)?.let { songAndArtFor(it).first }
    }

    LaunchedEffect(settledSong?.videoId, nextSlideSong?.videoId, pagerState.isScrollInProgress) {
        if (pagerState.isScrollInProgress && previewOverride == null) return@LaunchedEffect
        val song = settledSong
        if (song != null) {
            val clip = clipPlayer.clipFor(song, previewStartMs(song))
            clipPlayer.play(clip)
        }
        val upcoming = nextSlideSong
        if (upcoming != null && upcoming.videoId != song?.videoId) {
            val nextClip = clipPlayer.clipFor(upcoming, previewStartMs(upcoming))
            clipPlayer.prime(nextClip)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF100E18)),
    ) {
        VerticalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize(),
        ) { pageIdx ->
            val slide = slides[pageIdx]
            val isCurrent = pageIdx == pagerState.currentPage
            when (slide) {
                DeckSlide.Welcome -> WelcomeSlide(
                    summary = summary,
                    labels = labels,
                    isCurrent = isCurrent,
                    onSelectSong = { song -> previewOverride = song to song.thumbnailUrl },
                    onContinue = {
                        if (slides.size > 1) {
                            scope.launch { pagerState.animateScrollToPage(1) }
                        }
                    },
                )
                DeckSlide.ListeningTime -> ListeningTimeSlide(
                    summary = summary,
                    labels = labels,
                    isCurrent = isCurrent,
                    onPreviewSong = { song -> previewOverride = song to song.thumbnailUrl },
                )
                DeckSlide.TopArtistsCards -> TopArtistsCardsSlide(
                    summary = summary,
                    labels = labels,
                    activeIndex = activeArtistIdx,
                    onActiveIndexChange = { activeArtistIdx = it },
                    onTapArtist = { idx ->
                        val artist = summary.artists.getOrNull(idx)
                        val track = artist?.let { ReplayYear.topSongBy(summary.songs, it.title, emptySet()) }
                        if (track != null) previewOverride = track to (artist.artworkUrl ?: track.thumbnailUrl)
                    },
                )
                DeckSlide.SongRevealCarousel -> SongRevealCarouselSlide(
                    summary = summary,
                    labels = labels,
                    activeIndex = activeSongIdx,
                    isCurrent = isCurrent,
                    replaySeed = replaySeed,
                    onActiveIndexChange = { activeSongIdx = it },
                    onTapCover = { song -> previewOverride = song to song.thumbnailUrl },
                )
                DeckSlide.TopSongsList -> TopSongsBillboardSlide(
                    summary = summary,
                    labels = labels,
                    muted = muted,
                    isCurrent = isCurrent,
                    onTapSong = { song -> previewOverride = song to song.thumbnailUrl },
                )
                DeckSlide.AlbumRevealCarousel -> AlbumFlipCarouselSlide(
                    summary = summary,
                    labels = labels,
                    activeIndex = activeAlbumIdx,
                    isCurrent = isCurrent,
                    replaySeed = replaySeed,
                    onActiveIndexChange = { activeAlbumIdx = it },
                    onPreviewTrack = { song, art -> previewOverride = song to art },
                )
                DeckSlide.TopAlbumsList -> TopAlbumsCascadeSlide(
                    summary = summary,
                    labels = labels,
                    isCurrent = isCurrent,
                    onPreviewAlbumTrack = { song, art -> previewOverride = song to art },
                )
                DeckSlide.TopGenres -> TopGenresSoundstageSlide(
                    summary = summary,
                    labels = labels,
                    activeGenreIndex = activeGenreIdx,
                    muted = muted,
                    isCurrent = isCurrent,
                    onSelectGenre = { idx ->
                        activeGenreIdx = idx
                        previewOverride = null
                    },
                )
                DeckSlide.ListeningRhythm -> ListeningRhythmSlide(
                    summary = summary,
                    labels = labels,
                    isCurrent = isCurrent,
                )
                DeckSlide.ListeningAge -> ListeningAgeSlide(
                    summary = summary,
                    labels = labels,
                    ageProfile = ageProfile,
                    isCurrent = isCurrent,
                    onTapEraSong = { song -> previewOverride = song to song.thumbnailUrl },
                )
                DeckSlide.SummaryPoster -> SummaryPosterSlide(
                    summary = summary,
                    labels = labels,
                    onPreviewSong = { song -> previewOverride = song to song.thumbnailUrl },
                )
            }
        }

        // Clean Borderless Top HUD (Zero liquid glass — auto-hides during animations)
        AnimatedVisibility(
            visible = !hudHidden,
            enter = fadeIn(tween(260)) + slideInVertically(tween(300)) { -it / 2 },
            exit = fadeOut(tween(220)) + slideOutVertically(tween(260)) { -it / 2 },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color(0xFF0A0910).copy(alpha = 0.62f),
                            0.62f to Color(0xFF0A0910).copy(alpha = 0.18f),
                            1.0f to Color.Transparent,
                        ),
                    )
                    .displayCutoutPadding()
                    .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Close Replay",
                        tint = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(21.dp),
                    )
                }

                Spacer(Modifier.width(8.dp))

                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { muted = !muted }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    EqualizerBars(playing = !muted && activeSong != null)
                    Text(
                        text = buildAnnotatedString {
                            if (activeSong != null) {
                                withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.W600)) {
                                    append(activeSong.title)
                                }
                                if (activeSong.artist.isNotBlank()) {
                                    withStyle(SpanStyle(color = Color.White.copy(alpha = 0.62f), fontWeight = FontWeight.W400)) {
                                        append(" · ")
                                        append(activeSong.artist)
                                    }
                                }
                            } else {
                                withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.W600)) {
                                    append("Replay · ${labels.badgeLabel}")
                                }
                            }
                        },
                        fontFamily = SFProDisplay,
                        fontSize = 12.5.sp,
                        letterSpacing = (-0.1).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable { muted = !muted },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = if (muted) "Unmute" else "Mute",
                        tint = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }

        // Fine Right Progress Thread (auto-hides during reveal animations)
        AnimatedVisibility(
            visible = !hudHidden,
            enter = fadeIn(tween(240)),
            exit = fadeOut(tween(200)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 6.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                slides.indices.forEach { idx ->
                    val active = idx == currentIdx
                    val dotHeight by animateDpAsState(
                        targetValue = if (active) 18.dp else 5.dp,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "railDot",
                    )
                    Box(
                        modifier = Modifier
                            .width(2.5.dp)
                            .height(dotHeight)
                            .clip(CircleShape)
                            .background(if (active) Color.White else Color.White.copy(alpha = 0.24f))
                            .clickable { scope.launch { pagerState.animateScrollToPage(idx) } },
                    )
                }
            }
        }

        // Crisp Solid Bottom Action Bar (Zero liquid glass — auto-hides during animations)
        val isRevealSlide = currentSlide is DeckSlide.SongRevealCarousel || currentSlide is DeckSlide.AlbumRevealCarousel
        val isTopSongsSlide = currentSlide is DeckSlide.TopSongsList && summary.songs.size > 5
        val primaryLabel = when (currentSlide) {
            DeckSlide.Welcome -> "Begin"
            DeckSlide.SummaryPoster -> "Share Poster"
            else -> "Share"
        }

        AnimatedVisibility(
            visible = !hudHidden,
            enter = fadeIn(tween(260)) + slideInVertically(tween(300)) { it / 2 },
            exit = fadeOut(tween(220)) + slideOutVertically(tween(260)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.42f to Color(0xFF0A0910).copy(alpha = 0.14f),
                            1.0f to Color(0xFF0A0910).copy(alpha = 0.62f),
                        ),
                    )
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            ) {
                Row(
                    modifier = Modifier
                        .height(40.dp)
                        .shadow(12.dp, RoundedCornerShape(999.dp), clip = false)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White)
                        .clickable {
                            if (currentSlide is DeckSlide.Welcome && slides.size > 1) {
                                scope.launch { pagerState.animateScrollToPage(1) }
                            } else {
                                ReplayShareSelection.capture(
                                    slide = currentSlide,
                                    artistIndex = activeArtistIdx,
                                    songIndex = activeSongIdx,
                                    albumIndex = activeAlbumIdx,
                                    genreIndex = activeGenreIdx,
                                )
                                onShare(currentSlide.toStoryPage())
                            }
                        }
                        .padding(horizontal = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    if (currentSlide !is DeckSlide.Welcome) {
                        Icon(
                            imageVector = Icons.Rounded.IosShare,
                            contentDescription = null,
                            tint = Color(0xFF0B0A10),
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    Text(
                        text = primaryLabel,
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W700,
                        fontSize = 13.5.sp,
                        letterSpacing = (-0.2).sp,
                        color = Color(0xFF0B0A10),
                        maxLines = 1,
                    )
                }

                ContextSlotVisibility(isRevealSlide) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .shadow(10.dp, CircleShape, clip = false)
                            .clip(CircleShape)
                            .background(Color(0xFF1C1B26))
                            .clickable { replaySeed++ },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Replay reveal",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                ContextSlotVisibility(isTopSongsSlide) {
                    Box(
                        modifier = Modifier
                            .height(40.dp)
                            .shadow(10.dp, RoundedCornerShape(999.dp), clip = false)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xFF1C1B26))
                            .clickable { showTop20 = true }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Top ${summary.songs.size.coerceAtMost(20)}",
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W700,
                            fontSize = 13.sp,
                            color = Color.White,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        if (showTop20) {
            ModalBottomSheet(
                onDismissRequest = { showTop20 = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = Color(0xFF13121A),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            ) {
                Top20SongsSheetContent(
                    summary = summary,
                    labels = labels,
                    onSelectSong = { song ->
                        previewOverride = song to song.thumbnailUrl
                        showTop20 = false
                    },
                    onClose = { showTop20 = false },
                )
            }
        }
    }
}

@Composable
private fun ContextSlotVisibility(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.84f),
        exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.84f),
    ) {
        content()
    }
}

private fun android.content.Context.findActivityWindow(): Window? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx.window
        ctx = ctx.baseContext
    }
    return null
}

private fun previewStartMs(song: Song): Long {
    val parts = song.durationText?.split(":")?.mapNotNull { it.trim().toLongOrNull() }.orEmpty()
    val totalSec = when (parts.size) {
        2 -> parts[0] * 60 + parts[1]
        3 -> parts[0] * 3600 + parts[1] * 60 + parts[2]
        else -> return 25_000L
    }
    return ((totalSec * 1000L) / 4L).coerceIn(0L, 35_000L)
}

// ── Shared Internal Helpers (Used by ReplayYearStories & ReplayYearSlides) ──

@Composable
internal fun StoryFrame(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val fitsByWidth = maxWidth / maxHeight < STORY_ASPECT
        Box(
            Modifier
                .then(if (fitsByWidth) Modifier.fillMaxWidth() else Modifier.fillMaxHeight())
                .aspectRatio(STORY_ASPECT),
        ) {
            content()
        }
    }
}

@Composable
internal fun Segment(fraction: Float, modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(2.5.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(Color.White.copy(alpha = 0.28f)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(2.5.dp)
                .background(Color.White),
        )
    }
}

@Composable
internal fun Cover(
    url: String?,
    fallbackText: String,
    size: Dp,
    shape: Shape,
    px: Int,
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
) {
    val base = modifier
        .size(size)
        .let { if (elevated) it.shadow(18.dp, shape, clip = false) else it }
        .clip(shape)
    when {
        url != null -> AsyncImage(
            model = url.artworkAt(px),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = base,
        )
        fallbackText.isNotBlank() -> Box(base) { InitialTile(fallbackText, size, shape) }
        else -> Box(base.background(Color.White.copy(alpha = 0.10f)))
    }
}

internal fun MeshPalette.rotated(degrees: Float): MeshPalette {
    if (degrees == 0f) return this
    return MeshPalette(
        colors.map { color ->
            val hsl = FloatArray(3)
            ColorUtils.colorToHSL(color.toArgb(), hsl)
            hsl[0] = (hsl[0] + degrees) % 360f
            Color(ColorUtils.HSLToColor(hsl))
        },
    )
}

internal val CHROME_HEIGHT = 96.dp
internal const val BACK_ZONE = 0.32f
private const val STORY_ASPECT = 9f / 16f
