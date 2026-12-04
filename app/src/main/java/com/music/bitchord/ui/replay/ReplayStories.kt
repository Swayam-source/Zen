package com.music.bitchord.ui.replay

import android.app.Activity
import android.content.ContextWrapper
import android.view.Window
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.ArrowDownward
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
import androidx.compose.ui.graphics.graphicsLayer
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
import com.music.bitchord.ui.player.MeshGradientBackground
import com.music.bitchord.ui.player.MeshPalette
import com.music.bitchord.ui.player.rememberArtworkColors
import com.music.bitchord.ui.replay.year.ReplayYear
import com.music.bitchord.ui.replay.year.YearClipPlayer
import com.music.bitchord.ui.theme.SFProDisplay
import kotlinx.coroutines.launch

/**
 * Full-screen immersive vertical-scroll Replay experience driven directly by whichever
 * period (Weekly, Monthly, Yearly, or Lifetime) was selected on [ReplayScreen].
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
    var activeGenreIdx by remember(summary) { mutableIntStateOf(0) }
    var replaySeed by remember { mutableIntStateOf(0) }
    var muted by remember { mutableStateOf(false) }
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

    LaunchedEffect(currentIdx) {
        previewOverride = null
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
            is DeckSlide.SongMosaicReveal -> {
                val s = summary.songs.getOrNull(slide.songIndex)?.song ?: topSong
                s to s?.thumbnailUrl
            }
            DeckSlide.TopSongsList -> topSong to topSong?.thumbnailUrl
            is DeckSlide.AlbumVinylReveal -> {
                val album = summary.albums.getOrNull(slide.albumIndex)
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

    val slideSongAndArt = remember(summary, resolvedGenres, ageProfile, currentSlide, activeArtistIdx, activeGenreIdx) {
        songAndArtFor(currentSlide)
    }

    val activeSong = previewOverride?.first ?: slideSongAndArt.first
    val activeArtUrl = previewOverride?.second ?: slideSongAndArt.second

    // Wait for fast flings to settle before switching ExoPlayer tracks, and immediately
    // prime the next slide's audio on the standby deck so normal scrolling has zero delay.
    val settledIdx = pagerState.settledPage.coerceIn(0, slides.lastIndex)
    val settledSong = remember(summary, resolvedGenres, ageProfile, settledIdx, activeArtistIdx, activeGenreIdx, previewOverride) {
        previewOverride?.first ?: songAndArtFor(slides[settledIdx]).first
    }
    val nextSlideSong = remember(summary, resolvedGenres, ageProfile, settledIdx, activeArtistIdx, activeGenreIdx) {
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

    val coverPalette = rememberArtworkColors(activeArtUrl)
    val backdropPalette = if (currentSlide is DeckSlide.SummaryPoster) POSTER_MESH_PALETTE else coverPalette
    val backdropKey = if (currentSlide is DeckSlide.SummaryPoster) {
        "summary-poster"
    } else {
        activeArtUrl ?: currentSlide.toString()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        MeshGradientBackground(
            palette = backdropPalette,
            trackKey = backdropKey,
            animated = false,
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to Color.Black.copy(alpha = 0.42f),
                        0.45f to Color.Black.copy(alpha = 0.54f),
                        1.00f to Color.Black.copy(alpha = 0.66f),
                    ),
                ),
        )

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
                    palette = coverPalette,
                    isCurrent = isCurrent,
                    onContinue = {
                        if (slides.size > 1) {
                            scope.launch { pagerState.animateScrollToPage(1) }
                        }
                    },
                )
                DeckSlide.ListeningTime -> ListeningTimeSlide(summary, labels)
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
                is DeckSlide.SongMosaicReveal -> SongMosaicRevealSlide(
                    summary = summary,
                    labels = labels,
                    rank = slide.rank,
                    songIndex = slide.songIndex,
                    isCurrent = isCurrent,
                    replaySeed = replaySeed,
                    onTapCover = { song -> previewOverride = song to song.thumbnailUrl },
                )
                DeckSlide.TopSongsList -> StackedTopListSlide(
                    eyebrow = labels.eyebrowLabel,
                    heading = "Your top songs",
                    rows = remember(summary) { summary.songRows(5) },
                    onTapRow = { idx ->
                        summary.songs.getOrNull(idx)?.song?.let { song ->
                            previewOverride = song to song.thumbnailUrl
                        }
                    },
                )
                is DeckSlide.AlbumVinylReveal -> {
                    val album = summary.albums.getOrNull(slide.albumIndex)
                    val albumPalette = rememberArtworkColors(album?.artworkUrl)
                    AlbumVinylRevealSlide(
                        summary = summary,
                        labels = labels,
                        palette = albumPalette,
                        rank = slide.rank,
                        albumIndex = slide.albumIndex,
                        isCurrent = isCurrent,
                        replaySeed = replaySeed,
                        onTapAlbum = {
                            val track = album?.let { al ->
                                summary.songs.firstOrNull { it.song.albumName.equals(al.title, ignoreCase = true) }?.song
                            }
                            if (track != null) previewOverride = track to (album.artworkUrl ?: track.thumbnailUrl)
                        },
                    )
                }
                DeckSlide.TopAlbumsList -> StackedTopListSlide(
                    eyebrow = labels.eyebrowLabel,
                    heading = "Your top albums",
                    rows = remember(summary) { summary.albumRows(5) },
                    onTapRow = { idx ->
                        val album = summary.albums.getOrNull(idx)
                        val track = album?.let { al ->
                            summary.songs.firstOrNull { it.song.albumName.equals(al.title, ignoreCase = true) }?.song
                        } ?: summary.songs.firstOrNull()?.song
                        if (track != null) previewOverride = track to (album?.artworkUrl ?: track.thumbnailUrl)
                    },
                )
                DeckSlide.TopGenres -> TopGenresSlide(
                    summary = summary,
                    labels = labels,
                    activeGenreIndex = activeGenreIdx,
                    muted = muted,
                    onSelectGenre = { idx ->
                        activeGenreIdx = idx
                        previewOverride = null
                    },
                )
                DeckSlide.ListeningRhythm -> ListeningRhythmSlide(summary, labels)
                DeckSlide.ListeningAge -> ListeningAgeSlide(summary, labels, ageProfile)
                DeckSlide.SummaryPoster -> SummaryPosterSlide(summary, labels)
            }
        }

        // Floating Top HUD (Back | Now Playing Pill | Mute)
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .displayCutoutPadding()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .liquidGlassCircle()
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Close Replay",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }

            Spacer(Modifier.width(10.dp))

            Row(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .height(42.dp)
                    .liquidGlass(RoundedCornerShape(999.dp))
                    .clickable { muted = !muted }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EqualizerBars(playing = !muted && activeSong != null)
                Text(
                    text = buildAnnotatedString {
                        if (activeSong != null) {
                            withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.W600)) {
                                append(activeSong.title)
                            }
                            if (activeSong.artist.isNotBlank()) {
                                withStyle(SpanStyle(color = Color.White.copy(alpha = 0.68f), fontWeight = FontWeight.W400)) {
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
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.width(10.dp))

            Box(
                modifier = Modifier
                    .size(42.dp)
                    .liquidGlassCircle()
                    .clickable { muted = !muted },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = if (muted) "Unmute" else "Mute",
                    tint = Color.White,
                    modifier = Modifier.size(19.dp),
                )
            }
        }

        // Right-Edge Vertical Progress Rail
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(Color(0xFF0A0A0E).copy(alpha = 0.30f))
                .border(0.8.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(999.dp))
                .padding(horizontal = 4.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            slides.indices.forEach { idx ->
                val active = idx == currentIdx
                val dotHeight by animateDpAsState(
                    targetValue = if (active) 22.dp else 7.dp,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "railDot",
                )
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(dotHeight)
                        .clip(CircleShape)
                        .background(if (active) Color.White else Color.White.copy(alpha = 0.32f))
                        .clickable { scope.launch { pagerState.animateScrollToPage(idx) } },
                )
            }
        }

        // Floating Bottom HUD
        val isLast = currentIdx == slides.lastIndex
        val arrowRot by animateFloatAsState(
            targetValue = if (isLast) 180f else 0f,
            animationSpec = tween(280),
            label = "nextArrow",
        )
        val isRevealSlide = currentSlide is DeckSlide.SongMosaicReveal || currentSlide is DeckSlide.AlbumVinylReveal
        val isTopSongsSlide = currentSlide is DeckSlide.TopSongsList && summary.songs.size > 5
        val shareText = when (currentSlide) {
            DeckSlide.Welcome -> "Start Replay"
            DeckSlide.SummaryPoster -> "Share poster"
            DeckSlide.TopArtistsCards -> "Share artist card"
            is DeckSlide.SongMosaicReveal -> "Share #${currentSlide.rank} song"
            is DeckSlide.AlbumVinylReveal -> "Share #${currentSlide.rank} album"
            DeckSlide.ListeningAge -> "Share listening age"
            else -> "Share this story"
        }

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.width(54.dp),
            ) {
                Text(
                    text = if (isLast) "Top" else "Next",
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W600,
                    fontSize = 10.5.sp,
                    color = Color.White.copy(alpha = 0.72f),
                )
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .liquidGlassCircle()
                        .clickable {
                            scope.launch {
                                val next = if (isLast) 0 else currentIdx + 1
                                pagerState.animateScrollToPage(next)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowDownward,
                        contentDescription = if (isLast) "Back to top" else "Next slide",
                        tint = Color.White,
                        modifier = Modifier
                            .size(20.dp)
                            .graphicsLayer { rotationZ = arrowRot },
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp)
                    .height(48.dp)
                    .shadow(16.dp, RoundedCornerShape(999.dp), clip = false)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.95f))
                    .clickable {
                        if (currentSlide is DeckSlide.Welcome && slides.size > 1) {
                            scope.launch { pagerState.animateScrollToPage(1) }
                        } else {
                            ReplayShareSelection.capture(
                                slide = currentSlide,
                                artistIndex = activeArtistIdx,
                                genreIndex = activeGenreIdx,
                            )
                            onShare(currentSlide.toStoryPage())
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = shareText,
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W700,
                    fontSize = 15.sp,
                    color = Color(0xFF09090C),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box(
                modifier = Modifier.size(54.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                ContextSlotVisibility(isRevealSlide) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .liquidGlassCircle()
                            .clickable { replaySeed++ },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Replay animation",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                ContextSlotVisibility(isTopSongsSlide) {
                    Column(
                        modifier = Modifier
                            .size(48.dp)
                            .liquidGlassCircle()
                            .clickable { showTop20 = true },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = "TOP",
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W800,
                            fontSize = 9.5.sp,
                            lineHeight = 10.5.sp,
                            color = Color.White,
                        )
                        Text(
                            text = "${summary.songs.size.coerceAtMost(20)}",
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W800,
                            fontSize = 11.sp,
                            lineHeight = 11.sp,
                            color = Color.White,
                        )
                    }
                }
            }
        }

        if (showTop20) {
            ModalBottomSheet(
                onDismissRequest = { showTop20 = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = Color(0xFF16161C),
                shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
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
        enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.82f),
        exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.82f),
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
