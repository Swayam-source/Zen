package com.music.bitchord.ui.replay

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.graphics.ColorUtils
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.model.CARD_ART_PX
import com.music.bitchord.data.model.HEADER_ART_PX
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.stats.ReplayPeriod
import com.music.bitchord.data.stats.ReplaySummary
import com.music.bitchord.ui.player.MeshPalette
import com.music.bitchord.ui.replay.year.ListeningPersonality
import com.music.bitchord.ui.replay.year.ReplayYear
import com.music.bitchord.ui.theme.SFProDisplay
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.random.Random

/** Extra-heavy display cut for oversized Replay hero counters. */
internal val ReplayHeavyFont = FontFamily(
    Font(R.font.sf_pro_display_heavy, FontWeight.W900),
)

internal sealed interface DeckSlide {
    data object ListeningTime : DeckSlide
    data object TopArtistsCards : DeckSlide
    data class SongMosaicReveal(val rank: Int, val songIndex: Int) : DeckSlide
    data object TopSongsList : DeckSlide
    data class AlbumVinylReveal(val rank: Int, val albumIndex: Int) : DeckSlide
    data object TopAlbumsList : DeckSlide
    data object TopGenres : DeckSlide
    data object ListeningRhythm : DeckSlide
    data object SummaryPoster : DeckSlide
}

internal data class PeriodLabels(
    val stripLabel: String,
    val badgeLabel: String,
    val eyebrowLabel: String,
    val posterHeading: String,
    val sheetLabel: String,
    val avgSubline: String,
    val daysInPeriod: Int,
)

internal fun periodLabelsFor(summary: ReplaySummary, localizedLabel: String): PeriodLabels {
    val today = LocalDate.now()
    val year = today.year
    val monthName = today.month.getDisplayName(JavaTextStyle.FULL, Locale.getDefault())
    val mins = (summary.totalMs / 60_000L).coerceAtLeast(0L)

    return when (summary.period) {
        ReplayPeriod.THIS_WEEK -> {
            val avg = (mins / 7L).coerceAtLeast(1L)
            PeriodLabels(
                stripLabel = "WEEKLY REPLAY",
                badgeLabel = "This Week",
                eyebrowLabel = "WEEKLY REPLAY",
                posterHeading = "This Week",
                sheetLabel = "This Week",
                avgSubline = "${grouped(avg)} mins per day on average · past 7 days",
                daysInPeriod = 7,
            )
        }
        ReplayPeriod.THIS_MONTH -> {
            val days = today.dayOfMonth.coerceAtLeast(1)
            val avg = (mins / days.toLong()).coerceAtLeast(1L)
            PeriodLabels(
                stripLabel = "MONTHLY REPLAY",
                badgeLabel = localizedLabel,
                eyebrowLabel = "MONTHLY · ${monthName.uppercase(Locale.ROOT)}",
                posterHeading = monthName,
                sheetLabel = localizedLabel,
                avgSubline = "${grouped(avg)} mins per day on average · this month",
                daysInPeriod = days,
            )
        }
        ReplayPeriod.THIS_YEAR -> {
            val days = today.dayOfYear.coerceAtLeast(1)
            val avg = (mins / days.toLong()).coerceAtLeast(1L)
            PeriodLabels(
                stripLabel = "$year REPLAY",
                badgeLabel = year.toString(),
                eyebrowLabel = "YEARLY · $year",
                posterHeading = year.toString(),
                sheetLabel = year.toString(),
                avgSubline = "${grouped(avg)} mins per day on average · ${grouped(mins / 1_440L)} full days of music",
                daysInPeriod = days,
            )
        }
        ReplayPeriod.ALL_TIME -> {
            val fullDays = (mins / 1_440L)
            val sub = if (fullDays >= 1L) {
                "${grouped(summary.totalPlays.toLong())} plays · ${grouped(fullDays)} full days of music"
            } else {
                "${grouped(summary.totalPlays.toLong())} plays across your library"
            }
            PeriodLabels(
                stripLabel = "ALL-TIME REPLAY",
                badgeLabel = "All Time",
                eyebrowLabel = "ALL TIME",
                posterHeading = "All Time",
                sheetLabel = "All Time",
                avgSubline = sub,
                daysInPeriod = 30,
            )
        }
    }
}

internal fun buildDeckSlides(summary: ReplaySummary): List<DeckSlide> = buildList {
    add(DeckSlide.ListeningTime)
    if (summary.artists.isNotEmpty()) add(DeckSlide.TopArtistsCards)
    if (summary.songs.size >= 3) add(DeckSlide.SongMosaicReveal(rank = 3, songIndex = 2))
    if (summary.songs.size >= 2) add(DeckSlide.SongMosaicReveal(rank = 2, songIndex = 1))
    if (summary.songs.isNotEmpty()) add(DeckSlide.SongMosaicReveal(rank = 1, songIndex = 0))
    if (summary.songs.size >= 2) add(DeckSlide.TopSongsList)
    if (summary.albums.size >= 3) add(DeckSlide.AlbumVinylReveal(rank = 3, albumIndex = 2))
    if (summary.albums.size >= 2) add(DeckSlide.AlbumVinylReveal(rank = 2, albumIndex = 1))
    if (summary.albums.isNotEmpty()) add(DeckSlide.AlbumVinylReveal(rank = 1, albumIndex = 0))
    if (summary.albums.size >= 2) add(DeckSlide.TopAlbumsList)
    if (summary.genres.isNotEmpty()) add(DeckSlide.TopGenres)
    if (summary.hourOfDay.any { it > 0L } || summary.busiestDay != null) add(DeckSlide.ListeningRhythm)
    add(DeckSlide.SummaryPoster)
}

internal fun initialSlideIndexFor(slides: List<DeckSlide>, start: ReplayStoryPage): Int {
    val target = when (start) {
        ReplayStoryPage.INTRO, ReplayStoryPage.MINUTES -> slides.indexOfFirst { it is DeckSlide.ListeningTime }
        ReplayStoryPage.ARTISTS -> slides.indexOfFirst { it is DeckSlide.TopArtistsCards }
        ReplayStoryPage.SONGS -> slides.indexOfFirst { it is DeckSlide.SongMosaicReveal }
            .takeIf { it >= 0 } ?: slides.indexOfFirst { it is DeckSlide.TopSongsList }
        ReplayStoryPage.ALBUMS -> slides.indexOfFirst { it is DeckSlide.AlbumVinylReveal }
            .takeIf { it >= 0 } ?: slides.indexOfFirst { it is DeckSlide.TopAlbumsList }
        ReplayStoryPage.GENRES -> slides.indexOfFirst { it is DeckSlide.TopGenres }
        ReplayStoryPage.HABITS -> slides.indexOfFirst { it is DeckSlide.ListeningRhythm }
        ReplayStoryPage.SUMMARY -> slides.indexOfFirst { it is DeckSlide.SummaryPoster }
    }
    return target.coerceIn(0, (slides.size - 1).coerceAtLeast(0))
}

internal fun DeckSlide.toStoryPage(): ReplayStoryPage = when (this) {
    DeckSlide.ListeningTime -> ReplayStoryPage.MINUTES
    DeckSlide.TopArtistsCards -> ReplayStoryPage.ARTISTS
    is DeckSlide.SongMosaicReveal, DeckSlide.TopSongsList -> ReplayStoryPage.SONGS
    is DeckSlide.AlbumVinylReveal, DeckSlide.TopAlbumsList -> ReplayStoryPage.ALBUMS
    DeckSlide.TopGenres -> ReplayStoryPage.GENRES
    DeckSlide.ListeningRhythm -> ReplayStoryPage.HABITS
    DeckSlide.SummaryPoster -> ReplayStoryPage.SUMMARY
}

internal fun formatMinsOnly(ms: Long): String {
    val mins = (ms / 60_000L).coerceAtLeast(if (ms > 0L) 1L else 0L)
    return "${grouped(mins)} mins"
}

internal fun minsNumberOnly(ms: Long): String {
    val mins = (ms / 60_000L).coerceAtLeast(if (ms > 0L) 1L else 0L)
    return grouped(mins)
}

// ── Shared Liquid-Glass Surfaces ────────────────────────────────────────────

internal val GlassSurfaceBrush = Brush.linearGradient(
    colors = listOf(
        Color.White.copy(alpha = 0.16f),
        Color.White.copy(alpha = 0.06f),
        Color.White.copy(alpha = 0.09f),
    ),
)

internal val GlassBorderColor = Color.White.copy(alpha = 0.16f)

internal fun Modifier.liquidGlass(shape: RoundedCornerShape): Modifier = this
    .clip(shape)
    .background(Color(0xFF14141A).copy(alpha = 0.56f), shape)
    .background(GlassSurfaceBrush, shape)
    .border(1.dp, GlassBorderColor, shape)

internal fun Modifier.liquidGlassCircle(): Modifier = this
    .clip(CircleShape)
    .background(Color(0xFF14141A).copy(alpha = 0.58f), CircleShape)
    .background(GlassSurfaceBrush, CircleShape)
    .border(1.dp, GlassBorderColor, CircleShape)

private fun Modifier.rotateClockwise90(): Modifier = this.layout { measurable, constraints ->
    val loose = constraints.copy(
        minWidth = 0,
        maxWidth = constraints.maxHeight,
        minHeight = 0,
        maxHeight = constraints.maxWidth,
    )
    val placeable = measurable.measure(loose)
    layout(placeable.height, placeable.width) {
        placeable.placeWithLayer(
            x = (placeable.height - placeable.width) / 2,
            y = (placeable.width - placeable.height) / 2,
        ) {
            rotationZ = 90f
        }
    }
}

internal fun accentColorFromPalette(palette: MeshPalette): Color {
    val hsl = FloatArray(3)
    val best = palette.colors.maxByOrNull { c ->
        ColorUtils.colorToHSL(c.toArgb(), hsl)
        hsl[1] * (1f - kotlin.math.abs(hsl[2] - 0.5f))
    } ?: return Color(0xFFFA2D48)
    ColorUtils.colorToHSL(best.toArgb(), hsl)
    hsl[1] = hsl[1].coerceIn(0.55f, 0.88f)
    hsl[2] = hsl[2].coerceIn(0.46f, 0.62f)
    return Color(ColorUtils.HSLToColor(hsl))
}

// ── Animated Equalizer Bars ─────────────────────────────────────────────────

@Composable
internal fun EqualizerBars(playing: Boolean, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "eq")
    val b1 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(460, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eq1",
    )
    val b2 by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(380, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eq2",
    )
    val b3 by transition.animateFloat(
        initialValue = 0.5f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(520, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "eq3",
    )
    val bars = if (playing) floatArrayOf(b1, b2, b3) else floatArrayOf(0.24f, 0.24f, 0.24f)
    Row(
        modifier = modifier.height(13.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        bars.forEach { frac ->
            Box(
                Modifier
                    .width(2.5.dp)
                    .fillMaxHeight(frac)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = if (playing) 1f else 0.45f)),
            )
        }
    }
}

// ── Slide 0: Listening Time ─────────────────────────────────────────────────

@Composable
internal fun ListeningTimeSlide(summary: ReplaySummary, labels: PeriodLabels) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(top = 74.dp, bottom = 96.dp, start = 24.dp, end = 24.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.padding(top = 12.dp)) {
            Text(
                text = "LISTENING TIME · ${labels.eyebrowLabel}",
                fontFamily = SFProDisplay,
                fontWeight = FontWeight.W700,
                fontSize = 11.5.sp,
                letterSpacing = 1.4.sp,
                color = Color.White.copy(alpha = 0.58f),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = formatMinutes(summary.totalMs),
                fontFamily = ReplayHeavyFont,
                fontWeight = FontWeight.W900,
                fontSize = 66.sp,
                lineHeight = 64.sp,
                letterSpacing = (-2.2).sp,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "minutes listened",
                fontFamily = SFProDisplay,
                fontWeight = FontWeight.W700,
                fontSize = 20.sp,
                color = Color.White.copy(alpha = 0.82f),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = labels.avgSubline,
                fontFamily = SFProDisplay,
                fontWeight = FontWeight.W400,
                fontSize = 14.5.sp,
                lineHeight = 20.sp,
                color = Color.White.copy(alpha = 0.66f),
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassStatTile(grouped(summary.totalPlays.toLong()), "Total plays", Modifier.weight(1f))
                GlassStatTile(grouped(summary.distinctSongs.toLong()), "Unique songs", Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassStatTile(grouped(summary.distinctArtists.toLong()), "Artists explored", Modifier.weight(1f))
                GlassStatTile(grouped(summary.distinctAlbums.toLong()), "Albums played", Modifier.weight(1f))
            }
            summary.busiestDay?.let { day ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(999.dp))
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Peak Day · ${formatDay(context, day)}",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W500,
                        fontSize = 13.sp,
                        color = Color.White.copy(alpha = 0.68f),
                    )
                    Text(
                        text = formatMinsOnly(summary.busiestDayMs),
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W700,
                        fontSize = 13.sp,
                        color = Color.White,
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassStatTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    valueSize: Dp? = null,
) {
    Column(
        modifier = modifier
            .liquidGlass(RoundedCornerShape(24.dp))
            .padding(horizontal = 16.dp, vertical = 15.dp),
    ) {
        Text(
            text = value,
            fontFamily = SFProDisplay,
            fontWeight = FontWeight.W800,
            fontSize = if (valueSize != null) valueSize.value.sp else 23.sp,
            letterSpacing = (-0.5).sp,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            fontFamily = SFProDisplay,
            fontWeight = FontWeight.W500,
            fontSize = 12.sp,
            color = Color.White.copy(alpha = 0.65f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ── Slide 1: Top Artists Collectible Cards (#1–#5) ──────────────────────────

private val ORDINALS = listOf("1ST", "2ND", "3RD", "4TH", "5TH")
private val KICKERS = listOf("My Top Artist", "My #2 Artist", "My #3 Artist", "My #4 Artist", "My #5 Artist")

@Composable
internal fun TopArtistsCardsSlide(
    summary: ReplaySummary,
    labels: PeriodLabels,
    activeIndex: Int,
    onActiveIndexChange: (Int) -> Unit,
    onTapArtist: (Int) -> Unit,
) {
    val artists = remember(summary) { summary.artistRows(5) }
    if (artists.isEmpty()) return
    val safeStart = activeIndex.coerceIn(0, artists.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeStart, pageCount = { artists.size })
    val scope = rememberCoroutineScope()

    LaunchedEffect(pagerState.settledPage) {
        onActiveIndexChange(pagerState.settledPage)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(top = 68.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val currentIdx = pagerState.currentPage.coerceIn(0, artists.lastIndex)
        Text(
            text = "${KICKERS[currentIdx]} · ${labels.badgeLabel}",
            fontFamily = SFProDisplay,
            fontWeight = FontWeight.W700,
            fontSize = 19.sp,
            letterSpacing = (-0.3).sp,
            color = Color.White.copy(alpha = 0.90f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Spacer(Modifier.height(14.dp))

        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 42.dp),
            pageSpacing = 18.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(424.dp),
        ) { idx ->
            val artist = artists[idx]
            val isCurrent = idx == pagerState.currentPage
            val scale by animateFloatAsState(
                targetValue = if (isCurrent) 1f else 0.93f,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "cardScale",
            )
            val tilt by animateFloatAsState(
                targetValue = if (isCurrent) -1.8f else -2.6f,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "cardTilt",
            )
            val cardAlpha by animateFloatAsState(
                targetValue = if (isCurrent) 1f else 0.72f,
                animationSpec = tween(240),
                label = "cardAlpha",
            )

            ArtistCollectorCard(
                artist = artist,
                rankIndex = idx,
                stripLabel = labels.stripLabel,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        rotationZ = tilt
                        alpha = cardAlpha
                    }
                    .clickable {
                        if (idx != pagerState.currentPage) {
                            scope.launch { pagerState.animateScrollToPage(idx) }
                        } else {
                            onTapArtist(idx)
                        }
                    },
            )
        }

        if (artists.size > 1) {
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier
                    .liquidGlass(RoundedCornerShape(999.dp))
                    .padding(5.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                artists.indices.forEach { idx ->
                    val selected = idx == pagerState.currentPage
                    Box(
                        modifier = Modifier
                            .height(36.dp)
                            .width(46.dp)
                            .clip(CircleShape)
                            .background(if (selected) Color.White else Color.Transparent)
                            .clickable { scope.launch { pagerState.animateScrollToPage(idx) } },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "#${idx + 1}",
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W800,
                            fontSize = 13.sp,
                            color = if (selected) Color(0xFF09090C) else Color.White.copy(alpha = 0.72f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistCollectorCard(
    artist: ReplayRow,
    rankIndex: Int,
    stripLabel: String,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(topStart = 124.dp, topEnd = 22.dp, bottomEnd = 22.dp, bottomStart = 22.dp)
    val baseGradient = remember {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFFF9D999),
                Color(0xFF96D1F3),
                Color(0xFF6E73E8),
                Color(0xFF593DD4),
                Color(0xFF68BEB4),
            ),
            start = Offset(0f, 0f),
            end = Offset(900f, 1200f),
        )
    }

    Box(
        modifier = modifier
            .shadow(28.dp, cardShape, clip = false)
            .clip(cardShape)
            .background(baseGradient)
            .border(1.2.dp, Color.White.copy(alpha = 0.34f), cardShape)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFFFD685).copy(alpha = 0.72f), Color.Transparent),
                        center = Offset(size.width * 0.14f, size.height * 0.08f),
                        radius = size.width * 0.65f,
                    ),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF74EBB6).copy(alpha = 0.55f), Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.94f),
                        radius = size.width * 0.6f,
                    ),
                )
                val sparkles = listOf(
                    0.14f to 0.62f, 0.22f to 0.71f, 0.31f to 0.56f, 0.18f to 0.79f,
                    0.42f to 0.66f, 0.56f to 0.58f, 0.27f to 0.48f, 0.64f to 0.46f,
                    0.11f to 0.69f, 0.49f to 0.42f,
                )
                sparkles.forEachIndexed { idx, (fx, fy) ->
                    drawCircle(
                        color = Color.White.copy(alpha = if (idx % 2 == 0) 0.55f else 0.35f),
                        radius = (if (idx % 3 == 0) 1.6f else 1.1f).dp.toPx(),
                        center = Offset(size.width * fx, size.height * fy),
                    )
                }
            },
    ) {
        Row(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(start = 18.dp, end = 14.dp, top = 18.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .size(182.dp)
                        .align(Alignment.CenterHorizontally)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(Color.White.copy(alpha = 0.92f), Color.White.copy(alpha = 0.28f)),
                            ),
                        )
                        .padding(3.dp),
                ) {
                    Cover(
                        url = artist.artworkUrl,
                        fallbackText = artist.title,
                        size = 176.dp,
                        shape = CircleShape,
                        px = HEADER_ART_PX,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = artist.title,
                        fontFamily = ReplayHeavyFont,
                        fontWeight = FontWeight.W900,
                        fontSize = 31.sp,
                        lineHeight = 31.sp,
                        letterSpacing = (-1.1).sp,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    HorizontalDivider(thickness = 1.5.dp, color = Color.White.copy(alpha = 0.82f))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1.28f)) {
                            Text(
                                text = "MINUTES LISTENED",
                                fontFamily = SFProDisplay,
                                fontWeight = FontWeight.W800,
                                fontSize = 9.5.sp,
                                letterSpacing = 0.8.sp,
                                color = Color.White.copy(alpha = 0.86f),
                                maxLines = 1,
                            )
                            Spacer(Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = minsNumberOnly(artist.ms),
                                    fontFamily = ReplayHeavyFont,
                                    fontWeight = FontWeight.W900,
                                    fontSize = 23.sp,
                                    letterSpacing = (-0.8).sp,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "mins",
                                    fontFamily = SFProDisplay,
                                    fontWeight = FontWeight.W700,
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.88f),
                                    modifier = Modifier.padding(bottom = 2.dp),
                                )
                            }
                        }
                        Column(Modifier.weight(0.72f)) {
                            Text(
                                text = "PLAYS",
                                fontFamily = SFProDisplay,
                                fontWeight = FontWeight.W800,
                                fontSize = 9.5.sp,
                                letterSpacing = 0.8.sp,
                                color = Color.White.copy(alpha = 0.86f),
                                maxLines = 1,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = grouped(artist.plays.toLong()),
                                fontFamily = ReplayHeavyFont,
                                fontWeight = FontWeight.W900,
                                fontSize = 23.sp,
                                letterSpacing = (-0.8).sp,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .width(48.dp)
                    .fillMaxHeight()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.44f),
                                Color.White.copy(alpha = 0.16f),
                                Color.White.copy(alpha = 0.28f),
                            ),
                        ),
                    )
                    .drawBehind {
                        drawLine(
                            color = Color.White.copy(alpha = 0.26f),
                            start = Offset(0f, 0f),
                            end = Offset(0f, size.height),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                    .padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_logo),
                        contentDescription = null,
                        tint = Color(0xFF0B0B0F),
                        modifier = Modifier.size(width = 22.dp, height = 15.dp),
                    )
                    Text(
                        text = stripLabel,
                        fontFamily = ReplayHeavyFont,
                        fontWeight = FontWeight.W900,
                        fontSize = 14.sp,
                        letterSpacing = (-0.3).sp,
                        color = Color(0xFF0B0B0F),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.rotateClockwise90(),
                    )
                }

                Text(
                    text = "${ORDINALS.getOrElse(rankIndex) { "${rankIndex + 1}TH" }} TOP ARTIST",
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W700,
                    fontSize = 9.5.sp,
                    letterSpacing = 1.2.sp,
                    color = Color(0xFF0B0B0F).copy(alpha = 0.78f),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.rotateClockwise90(),
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        Modifier
                            .width(18.dp)
                            .height(1.dp)
                            .background(Color(0xFF0B0B0F).copy(alpha = 0.28f)),
                    )
                    Text(
                        text = "ZEN",
                        fontFamily = ReplayHeavyFont,
                        fontWeight = FontWeight.W900,
                        fontSize = 11.sp,
                        letterSpacing = 1.2.sp,
                        color = Color(0xFF0B0B0F).copy(alpha = 0.82f),
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.rotateClockwise90(),
                    )
                }
            }
        }
    }
}

// ── Slides 2, 3, 4: Songs 8x10 Cover Mosaic Pop-Out Reveal ──────────────────

private enum class MosaicPhase { IDLE, SEARCHING, LOCKED, REVEALED }

@Composable
internal fun SongMosaicRevealSlide(
    summary: ReplaySummary,
    labels: PeriodLabels,
    rank: Int,
    songIndex: Int,
    isCurrent: Boolean,
    replaySeed: Int,
    onTapCover: (Song) -> Unit,
) {
    val entry = summary.songs.getOrNull(songIndex) ?: return
    val song = entry.song
    val isGold = rank == 1

    val winnerIndex = 35
    val tiles = remember(summary, songIndex) {
        val pool = buildList {
            summary.songs.take(24).forEach { it.song.thumbnailUrl?.let(::add) }
            summary.albums.take(10).forEach { it.artworkUrl?.let(::add) }
        }
        List(80) { i ->
            if (i == winnerIndex) song.thumbnailUrl
            else if (pool.isEmpty()) null
            else pool[(i * 17 + rank * 13 + ((i * i) % 7)) % pool.size]
        }
    }

    var phase by remember(songIndex) { mutableStateOf(MosaicPhase.IDLE) }
    var brightTiles by remember(songIndex) { mutableStateOf(emptySet<Int>()) }
    var softTiles by remember(songIndex) { mutableStateOf(emptySet<Int>()) }

    LaunchedEffect(isCurrent, replaySeed) {
        if (!isCurrent) {
            phase = MosaicPhase.IDLE
            brightTiles = emptySet()
            softTiles = emptySet()
            return@LaunchedEffect
        }
        val rng = Random(rank * 997 + replaySeed * 31)
        phase = MosaicPhase.SEARCHING
        val waves = 9
        for (w in 0 until waves) {
            val brightCount = if (w < waves - 2) 6 else 4
            val chosen = LinkedHashSet<Int>()
            while (chosen.size < brightCount + 4) {
                val pick = rng.nextInt(80)
                if (pick != winnerIndex) chosen.add(pick)
            }
            val list = chosen.toList()
            brightTiles = list.take(brightCount).toSet()
            softTiles = list.drop(brightCount).toSet()
            delay(135L)
        }
        brightTiles = emptySet()
        softTiles = emptySet()
        phase = MosaicPhase.LOCKED
        delay(380L)
        phase = MosaicPhase.REVEALED
    }

    val gridAlpha by animateFloatAsState(
        targetValue = when (phase) {
            MosaicPhase.REVEALED -> 0.22f
            MosaicPhase.IDLE -> 0.35f
            else -> 1f
        },
        animationSpec = tween(520),
        label = "gridAlpha",
    )
    val gridScale by animateFloatAsState(
        targetValue = if (phase == MosaicPhase.REVEALED) 1.06f else 1f,
        animationSpec = tween(620, easing = FastOutSlowInEasing),
        label = "gridScale",
    )

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(top = 64.dp, bottom = 84.dp, start = 8.dp, end = 8.dp)
                .graphicsLayer {
                    alpha = gridAlpha
                    scaleX = gridScale
                    scaleY = gridScale
                },
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            for (row in 0 until 10) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    for (col in 0 until 8) {
                        val idx = row * 8 + col
                        val isWinner = idx == winnerIndex
                        val isPop = idx in brightTiles
                        val isSoft = idx in softTiles
                        val tileScale by animateFloatAsState(
                            targetValue = when {
                                phase == MosaicPhase.LOCKED && isWinner -> 2.1f
                                phase == MosaicPhase.LOCKED -> 0.86f
                                isPop -> 1.48f
                                isSoft -> 1.22f
                                else -> 0.96f
                            },
                            animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
                            label = "tileScale",
                        )
                        val tileAlpha by animateFloatAsState(
                            targetValue = when {
                                phase == MosaicPhase.LOCKED && isWinner -> 1f
                                phase == MosaicPhase.LOCKED -> 0.16f
                                isPop -> 1f
                                isSoft -> 0.88f
                                phase == MosaicPhase.SEARCHING -> 0.50f
                                else -> 0.72f
                            },
                            animationSpec = tween(180),
                            label = "tileAlpha",
                        )
                        val z = when {
                            phase == MosaicPhase.LOCKED && isWinner -> 20f
                            isPop -> 12f
                            isSoft -> 6f
                            else -> 0f
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .zIndex(z)
                                .graphicsLayer {
                                    scaleX = tileScale
                                    scaleY = tileScale
                                    alpha = tileAlpha
                                }
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFF141418))
                                .border(
                                    width = if (isPop || (phase == MosaicPhase.LOCKED && isWinner)) 1.5.dp else 0.5.dp,
                                    color = if (isPop || (phase == MosaicPhase.LOCKED && isWinner)) {
                                        Color.White.copy(alpha = 0.92f)
                                    } else {
                                        Color.White.copy(alpha = 0.08f)
                                    },
                                    shape = RoundedCornerShape(7.dp),
                                ),
                        ) {
                            val artUrl = tiles[idx]
                            if (artUrl != null) {
                                AsyncImage(
                                    model = artUrl.artworkAt(ROW_ART_PX),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
            }
        }

        val heroAlpha by animateFloatAsState(
            targetValue = if (phase == MosaicPhase.REVEALED) 1f else 0f,
            animationSpec = tween(420),
            label = "heroAlpha",
        )
        val heroScale by animateFloatAsState(
            targetValue = if (phase == MosaicPhase.REVEALED) 1f else 0.78f,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
            label = "heroScale",
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(top = 74.dp, bottom = 96.dp, start = 24.dp, end = 24.dp)
                .graphicsLayer {
                    alpha = heroAlpha
                    scaleX = heroScale
                    scaleY = heroScale
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            RankBadgePill(text = "#$rank SONG · ${labels.badgeLabel.uppercase(Locale.ROOT)}", isGold = isGold)
            Spacer(Modifier.height(20.dp))
            Box(
                modifier = Modifier
                    .size(232.dp)
                    .shadow(if (isGold) 36.dp else 28.dp, RoundedCornerShape(28.dp), clip = false)
                    .clip(RoundedCornerShape(28.dp))
                    .border(
                        width = if (isGold) 2.dp else 1.2.dp,
                        color = if (isGold) Color(0xFFFFE08A).copy(alpha = 0.55f) else Color.White.copy(alpha = 0.24f),
                        shape = RoundedCornerShape(28.dp),
                    )
                    .clickable(enabled = phase == MosaicPhase.REVEALED) { onTapCover(song) },
            ) {
                Cover(
                    url = song.thumbnailUrl,
                    fallbackText = song.title,
                    size = 232.dp,
                    shape = RoundedCornerShape(28.dp),
                    px = HEADER_ART_PX,
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = song.title,
                fontFamily = ReplayHeavyFont,
                fontWeight = FontWeight.W900,
                fontSize = 30.sp,
                lineHeight = 32.sp,
                letterSpacing = (-0.9).sp,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = song.artist,
                fontFamily = SFProDisplay,
                fontWeight = FontWeight.W500,
                fontSize = 16.sp,
                color = Color.White.copy(alpha = 0.74f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HeroStatBox(grouped(entry.plays.toLong()), "Total plays", Modifier.weight(1f))
                HeroStatBox(minsNumberOnly(entry.ms), "Minutes listened", Modifier.weight(1f))
            }
            song.albumName?.takeIf { it.isNotBlank() }?.let { albumName ->
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .liquidGlass(RoundedCornerShape(999.dp))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = albumName,
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W500,
                        fontSize = 12.5.sp,
                        color = Color.White.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

// ── Slides 6, 7, 8: Albums Sleeve Pull + Spinning Vinyl Reveal ──────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AlbumVinylRevealSlide(
    summary: ReplaySummary,
    labels: PeriodLabels,
    palette: MeshPalette,
    rank: Int,
    albumIndex: Int,
    isCurrent: Boolean,
    replaySeed: Int,
    onTapAlbum: () -> Unit,
) {
    val album = summary.albums.getOrNull(albumIndex) ?: return
    val isGold = rank == 1
    val labelTint = remember(palette) { accentColorFromPalette(palette) }
    val albumSongs = remember(summary, album.title) {
        summary.songs.filter { it.song.albumName.equals(album.title, ignoreCase = true) }
    }

    var sleeveEntered by remember(albumIndex) { mutableStateOf(false) }
    var vinylOut by remember(albumIndex) { mutableStateOf(false) }

    LaunchedEffect(isCurrent, replaySeed) {
        if (!isCurrent) {
            sleeveEntered = false
            vinylOut = false
            return@LaunchedEffect
        }
        sleeveEntered = false
        vinylOut = false
        delay(60L)
        sleeveEntered = true
        delay(440L)
        vinylOut = true
    }

    val spinTransition = rememberInfiniteTransition(label = "vinylSpin")
    val spinAngle by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4600, easing = LinearEasing), RepeatMode.Restart),
        label = "vinylDeg",
    )

    val sleeveOffsetY by animateDpAsState(
        targetValue = if (sleeveEntered) 0.dp else 48.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
        label = "sleeveY",
    )
    val sleeveOffsetX by animateDpAsState(
        targetValue = if (vinylOut) (-36).dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow),
        label = "sleeveX",
    )
    val sleeveScale by animateFloatAsState(
        targetValue = if (sleeveEntered) 1f else 0.86f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
        label = "sleeveScale",
    )
    val sleeveAlpha by animateFloatAsState(
        targetValue = if (sleeveEntered) 1f else 0f,
        animationSpec = tween(380),
        label = "sleeveAlpha",
    )
    val vinylOffsetX by animateDpAsState(
        targetValue = if (vinylOut) 76.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessLow),
        label = "vinylX",
    )
    val vinylAlpha by animateFloatAsState(
        targetValue = if (vinylOut) 1f else 0f,
        animationSpec = tween(420),
        label = "vinylAlpha",
    )
    val metaAlpha by animateFloatAsState(
        targetValue = if (vinylOut) 1f else 0f,
        animationSpec = tween(460, delayMillis = 90),
        label = "metaAlpha",
    )
    val metaOffsetY by animateDpAsState(
        targetValue = if (vinylOut) 0.dp else 16.dp,
        animationSpec = tween(480, delayMillis = 90, easing = FastOutSlowInEasing),
        label = "metaY",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(top = 74.dp, bottom = 96.dp, start = 24.dp, end = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.graphicsLayer { alpha = metaAlpha }) {
            RankBadgePill(text = "#$rank ALBUM · ${labels.badgeLabel.uppercase(Locale.ROOT)}", isGold = isGold)
        }
        Spacer(Modifier.height(22.dp))

        Box(
            modifier = Modifier
                .size(204.dp)
                .clickable(enabled = vinylOut) { onTapAlbum() },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(188.dp)
                    .graphicsLayer {
                        translationX = vinylOffsetX.toPx()
                        alpha = vinylAlpha
                    },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationZ = if (isCurrent && vinylOut) spinAngle else 0f },
                ) {
                    val r = size.minDimension / 2f
                    drawCircle(color = Color(0xFF0B0B0E), radius = r)
                    var groove = r * 0.42f
                    while (groove < r * 0.96f) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.055f),
                            radius = groove,
                            style = Stroke(width = 1.dp.toPx()),
                        )
                        groove += 4.2.dp.toPx()
                    }
                    drawCircle(color = Color.White.copy(alpha = 0.12f), radius = r - 1.5.dp.toPx(), style = Stroke(1.dp.toPx()))
                    drawCircle(color = Color.White.copy(alpha = 0.08f), radius = r * 0.44f, style = Stroke(1.dp.toPx()))
                    val labelR = r * 0.36f
                    drawCircle(color = Color.Black.copy(alpha = 0.6f), radius = labelR + 2.dp.toPx())
                    drawCircle(color = labelTint, radius = labelR)
                    drawCircle(
                        color = Color.White.copy(alpha = 0.45f),
                        radius = labelR * 0.78f,
                        style = Stroke(
                            width = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                        ),
                    )
                    drawCircle(color = Color.White.copy(alpha = 0.34f), radius = 7.dp.toPx())
                    drawCircle(color = Color(0xFF09090C), radius = 5.5.dp.toPx())
                }
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(
                        brush = Brush.sweepGradient(
                            0.00f to Color.White.copy(alpha = 0.20f),
                            0.12f to Color.Transparent,
                            0.35f to Color.Transparent,
                            0.50f to Color.White.copy(alpha = 0.15f),
                            0.64f to Color.Transparent,
                            0.88f to Color.Transparent,
                            1.00f to Color.White.copy(alpha = 0.20f),
                        ),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(204.dp)
                    .graphicsLayer {
                        translationX = sleeveOffsetX.toPx()
                        translationY = sleeveOffsetY.toPx()
                        scaleX = sleeveScale
                        scaleY = sleeveScale
                        alpha = sleeveAlpha
                    }
                    .shadow(28.dp, RoundedCornerShape(18.dp), clip = false)
                    .clip(RoundedCornerShape(18.dp))
                    .border(
                        width = if (isGold) 1.5.dp else 1.dp,
                        color = if (isGold) Color(0xFFFFE08A).copy(alpha = 0.48f) else Color.White.copy(alpha = 0.20f),
                        shape = RoundedCornerShape(18.dp),
                    ),
            ) {
                Cover(
                    url = album.artworkUrl,
                    fallbackText = album.title,
                    size = 204.dp,
                    shape = RoundedCornerShape(18.dp),
                    px = HEADER_ART_PX,
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                0.0f to Color.White.copy(alpha = 0.22f),
                                0.03f to Color.Black.copy(alpha = 0.22f),
                                0.07f to Color.Transparent,
                            ),
                        ),
                )
            }
        }

        Spacer(Modifier.height(22.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = metaAlpha
                    translationY = metaOffsetY.toPx()
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = album.title,
                fontFamily = ReplayHeavyFont,
                fontWeight = FontWeight.W900,
                fontSize = 30.sp,
                lineHeight = 32.sp,
                letterSpacing = (-0.9).sp,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            album.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                Spacer(Modifier.height(6.dp))
                Text(
                    text = sub,
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W500,
                    fontSize = 16.sp,
                    color = Color.White.copy(alpha = 0.74f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HeroStatBox(grouped(album.plays.toLong()), "Total plays", Modifier.weight(1f))
                HeroStatBox(minsNumberOnly(album.ms), "Minutes listened", Modifier.weight(1f))
            }
            if (isGold && albumSongs.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    albumSongs.take(3).forEach { ranked ->
                        Box(
                            modifier = Modifier
                                .liquidGlass(RoundedCornerShape(999.dp))
                                .padding(horizontal = 13.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = ranked.song.title,
                                fontFamily = SFProDisplay,
                                fontWeight = FontWeight.W600,
                                fontSize = 11.5.sp,
                                color = Color.White.copy(alpha = 0.90f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RankBadgePill(text: String, isGold: Boolean) {
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = if (isGold) {
            Modifier
                .clip(shape)
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFFFFD666).copy(alpha = 0.30f), Color(0xFFFF5E76).copy(alpha = 0.26f)),
                    ),
                )
                .border(1.dp, Color(0xFFFFE082).copy(alpha = 0.55f), shape)
                .padding(horizontal = 16.dp, vertical = 7.dp)
        } else {
            Modifier
                .liquidGlass(shape)
                .padding(horizontal = 16.dp, vertical = 7.dp)
        },
    ) {
        Text(
            text = text,
            fontFamily = SFProDisplay,
            fontWeight = FontWeight.W700,
            fontSize = 11.5.sp,
            letterSpacing = 1.sp,
            color = if (isGold) Color(0xFFFFE8A3) else Color.White,
            maxLines = 1,
        )
    }
}

@Composable
private fun HeroStatBox(value: String, label: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .liquidGlass(RoundedCornerShape(24.dp))
            .padding(horizontal = 14.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            fontFamily = ReplayHeavyFont,
            fontWeight = FontWeight.W900,
            fontSize = 25.sp,
            letterSpacing = (-0.6).sp,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            fontFamily = SFProDisplay,
            fontWeight = FontWeight.W600,
            fontSize = 11.5.sp,
            color = Color.White.copy(alpha = 0.65f),
            maxLines = 1,
        )
    }
}

// ── Slides 5 & 9: Stacked Top 5 Lists (Songs & Albums) ──────────────────────

@Composable
internal fun StackedTopListSlide(
    eyebrow: String,
    heading: String,
    rows: List<ReplayRow>,
    onTapRow: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(top = 74.dp, bottom = 96.dp, start = 24.dp, end = 24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = eyebrow,
            fontFamily = SFProDisplay,
            fontWeight = FontWeight.W700,
            fontSize = 11.sp,
            letterSpacing = 1.4.sp,
            color = Color.White.copy(alpha = 0.54f),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = heading,
            fontFamily = SFProDisplay,
            fontWeight = FontWeight.W800,
            fontSize = 26.sp,
            letterSpacing = (-0.5).sp,
            color = Color.White,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(18.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEachIndexed { idx, row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onTapRow(idx) }
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${row.rank}",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W700,
                        fontSize = 15.sp,
                        color = Color.White.copy(alpha = 0.56f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(22.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Cover(
                        url = row.artworkUrl,
                        fallbackText = row.title,
                        size = 66.dp,
                        shape = RoundedCornerShape(10.dp),
                        px = CARD_ART_PX,
                        elevated = true,
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = row.title,
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W800,
                            fontSize = 18.sp,
                            letterSpacing = (-0.3).sp,
                            color = if (idx == 0) Color.White else Color.White.copy(alpha = 0.90f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        row.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                            Text(
                                text = sub,
                                fontFamily = SFProDisplay,
                                fontWeight = FontWeight.W400,
                                fontSize = 13.5.sp,
                                color = Color.White.copy(alpha = 0.68f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "${grouped(row.plays.toLong())} plays · ${formatMinsOnly(row.ms)}",
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W600,
                            fontSize = 11.5.sp,
                            color = Color.White.copy(alpha = 0.48f),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

// ── Slide 10: Interactive Top Genres ────────────────────────────────────────

@Composable
internal fun TopGenresSlide(
    summary: ReplaySummary,
    labels: PeriodLabels,
    activeGenreIndex: Int,
    muted: Boolean,
    onSelectGenre: (Int) -> Unit,
) {
    val genres = remember(summary) { summary.genreRows(5) }
    val totalMs = remember(genres) { genres.sumOf { it.ms }.coerceAtLeast(1L) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(top = 74.dp, bottom = 96.dp, start = 24.dp, end = 24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = labels.eyebrowLabel,
            fontFamily = SFProDisplay,
            fontWeight = FontWeight.W700,
            fontSize = 11.sp,
            letterSpacing = 1.4.sp,
            color = Color.White.copy(alpha = 0.54f),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Your top genres",
            fontFamily = SFProDisplay,
            fontWeight = FontWeight.W800,
            fontSize = 26.sp,
            letterSpacing = (-0.5).sp,
            color = Color.White,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(18.dp))
        HorizontalDivider(color = Color.White.copy(alpha = 0.16f))
        genres.forEachIndexed { idx, genre ->
            val playing = idx == activeGenreIndex
            val pct = ((genre.ms.toDouble() / totalMs) * 100.0).roundToInt().coerceIn(1, 100)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectGenre(idx) }
                    .padding(horizontal = 4.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = "${idx + 1}",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W700,
                        fontSize = 17.sp,
                        color = if (playing) Color.White else Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.width(20.dp).padding(top = 4.dp),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = genre.title.replaceFirstChar { it.titlecase(Locale.getDefault()) },
                            fontFamily = ReplayHeavyFont,
                            fontWeight = FontWeight.W900,
                            fontSize = 27.sp,
                            letterSpacing = (-0.8).sp,
                            color = if (playing) Color.White else Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (playing) {
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = "Tap to change tracks · ${formatMinsOnly(genre.ms)}",
                                fontFamily = SFProDisplay,
                                fontWeight = FontWeight.W400,
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.65f),
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "$pct%",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W700,
                        fontSize = 13.5.sp,
                        color = if (playing) Color.White else Color.White.copy(alpha = 0.55f),
                    )
                    Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                        if (playing) {
                            EqualizerBars(playing = !muted)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.65f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.16f))
        }
    }
}

// ── Slide 11: Listening Rhythm ──────────────────────────────────────────────

@Composable
internal fun ListeningRhythmSlide(summary: ReplaySummary, labels: PeriodLabels) {
    val context = LocalContext.current
    val personality = remember(summary) { ReplayYear.personalityOf(summary.hourOfDay) }
    val personaTitle = when (personality) {
        ListeningPersonality.NIGHT_OWL -> "Late-Night Listener"
        ListeningPersonality.EARLY_BIRD -> "Early Bird"
        ListeningPersonality.GOLDEN_HOUR -> "Evening Listener"
        ListeningPersonality.DAYTIME -> "Daytime Listener"
        ListeningPersonality.ALL_DAY, null -> "All-Day Listener"
    }
    val personaSub = when (personality) {
        ListeningPersonality.NIGHT_OWL -> "Your listening peaks when the rest of the world slows down."
        ListeningPersonality.EARLY_BIRD -> "Your day gets going with music from the start."
        ListeningPersonality.GOLDEN_HOUR -> "Evenings are when your rotation comes alive."
        ListeningPersonality.DAYTIME -> "Music keeps you moving through the middle of the day."
        ListeningPersonality.ALL_DAY, null -> "A steady soundtrack from morning through night."
    }

    val peakHour = summary.peakHour
    val peakText = peakHour?.let { formatHour(context, it) } ?: "—"
    val busiestText = summary.busiestDay?.let { formatDay(context, it) } ?: "—"
    val dailyAvgMins = ((summary.totalMs / 60_000L) / labels.daysInPeriod.toLong()).coerceAtLeast(1L)
    val dailyTracks = (summary.totalPlays / labels.daysInPeriod).coerceAtLeast(1)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(top = 74.dp, bottom = 96.dp, start = 24.dp, end = 24.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text(
                text = "LISTENING RHYTHM · ${labels.eyebrowLabel}",
                fontFamily = SFProDisplay,
                fontWeight = FontWeight.W700,
                fontSize = 11.5.sp,
                letterSpacing = 1.4.sp,
                color = Color.White.copy(alpha = 0.58f),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = personaTitle,
                fontFamily = ReplayHeavyFont,
                fontWeight = FontWeight.W900,
                fontSize = 31.sp,
                letterSpacing = (-0.8).sp,
                color = Color.White,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = personaSub,
                fontFamily = SFProDisplay,
                fontWeight = FontWeight.W400,
                fontSize = 14.sp,
                color = Color.White.copy(alpha = 0.66f),
            )
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassStatTile(peakText, "Peak hour", Modifier.weight(1f), valueSize = 19.dp)
                GlassStatTile(busiestText, "Peak day", Modifier.weight(1f), valueSize = 19.dp)
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassStatTile("${grouped(dailyAvgMins)} mins", "$dailyTracks tracks / day", Modifier.weight(1f), valueSize = 19.dp)
                GlassStatTile(
                    "${grouped(summary.distinctArtists.toLong())} artists",
                    "${grouped(summary.distinctSongs.toLong())} unique songs",
                    Modifier.weight(1f),
                    valueSize = 19.dp,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(RoundedCornerShape(26.dp))
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "24-Hour Listening Curve",
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W700,
                    fontSize = 13.5.sp,
                    color = Color.White,
                )
                peakHour?.let {
                    Text(
                        text = "Peak ${formatHour(context, it)}",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W500,
                        fontSize = 11.5.sp,
                        color = Color.White.copy(alpha = 0.65f),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            val hours = summary.hourOfDay
            val maxMs = remember(hours) { hours.maxOrNull()?.coerceAtLeast(1L) ?: 1L }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(78.dp),
            ) {
                val gap = 4.dp.toPx()
                val barW = ((size.width - gap * 23f) / 24f).coerceAtLeast(2f)
                val peakHr = peakHour ?: -1
                for (h in 0 until 24) {
                    val v = hours.getOrElse(h) { 0L }
                    val frac = (v.toFloat() / maxMs.toFloat()).coerceIn(0.08f, 1f)
                    val barH = size.height * frac
                    val x = h * (barW + gap)
                    val isNearPeak = peakHr >= 0 && (kotlin.math.abs(h - peakHr) <= 1 || kotlin.math.abs(h - peakHr) == 23)
                    drawRoundRect(
                        color = if (isNearPeak && v > 0L) Color.White else Color.White.copy(alpha = 0.24f),
                        topLeft = Offset(x, size.height - barH),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("12 AM", "6 AM", "12 PM", "6 PM", "11 PM").forEach { tick ->
                    Text(
                        text = tick,
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W500,
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.48f),
                    )
                }
            }
        }
    }
}

// ── Slide 12: Apple Music Replay Poster Summary ─────────────────────────────

@Composable
internal fun SummaryPosterSlide(summary: ReplaySummary, labels: PeriodLabels) {
    val topArtists = remember(summary) { summary.artistRows(3) }
    val topSongs = remember(summary) { summary.songRows(3) }
    val topAlbums = remember(summary) { summary.albumRows(3) }
    val topGenre = summary.genres.firstOrNull()?.title?.replaceFirstChar { it.titlecase(Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(top = 64.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Replay",
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W800,
                    fontSize = 23.sp,
                    letterSpacing = (-0.5).sp,
                    color = Color.White,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_logo),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(width = 24.dp, height = 16.dp),
                    )
                    Text(
                        text = "zen",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W800,
                        fontSize = 21.sp,
                        letterSpacing = (-0.5).sp,
                        color = Color.White,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = labels.posterHeading,
                fontFamily = ReplayHeavyFont,
                fontWeight = FontWeight.W900,
                fontSize = 36.sp,
                letterSpacing = (-1.1).sp,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = buildString {
                    append("${formatMinutes(summary.totalMs)} minutes")
                    if (topGenre != null) {
                        append("  ·  ")
                        append(topGenre)
                    }
                },
                fontFamily = SFProDisplay,
                fontWeight = FontWeight.W600,
                fontSize = 14.5.sp,
                color = Color.White.copy(alpha = 0.68f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = 22.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1.08f)
                    .fillMaxHeight()
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.SpaceEvenly,
            ) {
                if (topArtists.isNotEmpty()) {
                    PosterListBlock(title = "Top Artists", rows = topArtists, showSubtitle = false)
                }
                if (topSongs.isNotEmpty()) {
                    PosterListBlock(title = "Top Songs", rows = topSongs, showSubtitle = true)
                }
                if (topAlbums.isNotEmpty()) {
                    PosterListBlock(title = "Top Albums", rows = topAlbums, showSubtitle = true)
                }
            }

            Box(
                modifier = Modifier
                    .weight(0.92f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Column(
                    modifier = Modifier.offset(x = 14.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.Center,
                ) {
                    val leadArtist = topArtists.firstOrNull()
                    val leadSong = topSongs.firstOrNull()
                    val leadAlbum = topAlbums.firstOrNull()

                    if (leadArtist != null) {
                        Box(
                            modifier = Modifier
                                .zIndex(3f)
                                .offset(x = (-4).dp, y = 20.dp)
                                .size(144.dp)
                                .shadow(24.dp, CircleShape, clip = false)
                                .clip(CircleShape)
                                .border(1.5.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                        ) {
                            Cover(
                                url = leadArtist.artworkUrl,
                                fallbackText = leadArtist.title,
                                size = 144.dp,
                                shape = CircleShape,
                                px = CARD_ART_PX,
                            )
                        }
                    }
                    if (leadSong != null) {
                        Box(
                            modifier = Modifier
                                .zIndex(2f)
                                .size(148.dp)
                                .shadow(24.dp, RoundedCornerShape(16.dp), clip = false)
                                .clip(RoundedCornerShape(16.dp)),
                        ) {
                            Cover(
                                url = leadSong.artworkUrl,
                                fallbackText = leadSong.title,
                                size = 148.dp,
                                shape = RoundedCornerShape(16.dp),
                                px = CARD_ART_PX,
                            )
                        }
                    }
                    if (leadAlbum != null) {
                        Box(
                            modifier = Modifier
                                .zIndex(1f)
                                .offset(y = (-14).dp)
                                .size(148.dp)
                                .shadow(22.dp, RoundedCornerShape(16.dp), clip = false)
                                .clip(RoundedCornerShape(16.dp)),
                        ) {
                            Cover(
                                url = leadAlbum.artworkUrl,
                                fallbackText = leadAlbum.title,
                                size = 148.dp,
                                shape = RoundedCornerShape(16.dp),
                                px = CARD_ART_PX,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PosterListBlock(title: String, rows: List<ReplayRow>, showSubtitle: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            text = title,
            fontFamily = SFProDisplay,
            fontWeight = FontWeight.W800,
            fontSize = 18.sp,
            letterSpacing = (-0.4).sp,
            color = Color.White,
        )
        rows.forEach { row ->
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${row.rank}",
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W500,
                    fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.46f),
                    modifier = Modifier.width(12.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        text = row.title,
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W700,
                        fontSize = 13.5.sp,
                        lineHeight = 16.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (showSubtitle && !row.subtitle.isNullOrBlank()) {
                        Text(
                            text = row.subtitle,
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W400,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            color = Color.White.copy(alpha = 0.58f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

// ── Top 20 Songs Bottom Sheet Content ───────────────────────────────────────

@Composable
internal fun Top20SongsSheetContent(
    summary: ReplaySummary,
    labels: PeriodLabels,
    onSelectSong: (Song) -> Unit,
    onClose: () -> Unit,
) {
    val songs = remember(summary) { summary.songs.take(20) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.84f)
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 22.dp, end = 18.dp, top = 4.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Top ${songs.size} Songs · ${labels.sheetLabel}",
                fontFamily = SFProDisplay,
                fontWeight = FontWeight.W800,
                fontSize = 20.sp,
                letterSpacing = (-0.4).sp,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .liquidGlassCircle()
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(songs, key = { idx, item -> "$idx-${item.song.videoId}" }) { idx, entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(20.dp))
                        .clickable { onSelectSong(entry.song) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${idx + 1}",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W700,
                        fontSize = 13.5.sp,
                        color = Color.White.copy(alpha = 0.48f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.width(24.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Cover(
                        url = entry.song.thumbnailUrl,
                        fallbackText = entry.song.title,
                        size = 44.dp,
                        shape = RoundedCornerShape(12.dp),
                        px = ROW_ART_PX,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = entry.song.title,
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W600,
                            fontSize = 14.5.sp,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = entry.song.artist,
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W400,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.64f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "${grouped(entry.plays.toLong())} plays",
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W700,
                            fontSize = 13.5.sp,
                            color = Color.White,
                        )
                        Text(
                            text = formatMinsOnly(entry.ms),
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W500,
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.50f),
                        )
                    }
                }
            }
        }
    }
}
