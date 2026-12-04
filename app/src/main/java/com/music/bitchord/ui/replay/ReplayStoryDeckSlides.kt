package com.music.bitchord.ui.replay

import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowUp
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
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
import com.music.bitchord.data.stats.ArtistFacts
import com.music.bitchord.data.stats.ReplayPeriod
import com.music.bitchord.data.stats.ListeningAgeProfile
import com.music.bitchord.data.stats.ReplaySummary
import com.music.bitchord.data.stats.TrackReleaseYears
import com.music.bitchord.data.stats.computeListeningAge
import com.music.bitchord.ui.player.MeshGradientBackground
import com.music.bitchord.ui.player.MeshPalette
import com.music.bitchord.ui.player.rememberArtworkColors
import com.music.bitchord.ui.replay.year.ListeningPersonality
import com.music.bitchord.ui.replay.year.ReplayYear
import com.music.bitchord.ui.theme.SFProDisplay
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle as JavaTextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Extra-heavy display cut for oversized Replay hero counters & headlines. */
internal val ReplayHeavyFont = FontFamily(
    Font(R.font.sf_pro_display_heavy, FontWeight.W900),
)

internal val POSTER_MESH_PALETTE = MeshPalette(
    listOf(
        Color(0xFFF5B800),
        Color(0xFFC82333),
        Color(0xFFE87A1E),
        Color(0xFF140705),
    ),
)

internal sealed interface DeckSlide {
    data object Welcome : DeckSlide
    data object ListeningTime : DeckSlide
    data object TopArtistsCards : DeckSlide
    data class SongMosaicReveal(val rank: Int, val songIndex: Int) : DeckSlide
    data object TopSongsList : DeckSlide
    data class AlbumVinylReveal(val rank: Int, val albumIndex: Int) : DeckSlide
    data object TopAlbumsList : DeckSlide
    data object TopGenres : DeckSlide
    data object ListeningRhythm : DeckSlide
    data object ListeningAge : DeckSlide
    data object SummaryPoster : DeckSlide
}

/**
 * Carries the exact slide & card rank selected inside [ReplayStories] over to
 * [ReplayShareSheet] without altering the existing [ReplayStoryPage] callback signature.
 */
internal object ReplayShareSelection {
    @Volatile
    var slide: DeckSlide? = null
    @Volatile
    var artistIndex: Int = 0
    @Volatile
    var genreIndex: Int = 0

    fun capture(slide: DeckSlide, artistIndex: Int, genreIndex: Int) {
        this.slide = slide
        this.artistIndex = artistIndex
        this.genreIndex = genreIndex
    }

    @Volatile
    var pendingStartSlide: DeckSlide? = null

    fun consumePendingStart(): DeckSlide? {
        val next = pendingStartSlide
        pendingStartSlide = null
        return next
    }

    fun clear() {
        slide = null
        artistIndex = 0
        genreIndex = 0
    }
}

internal data class PeriodLabels(
    val stripLabel: String,
    val badgeLabel: String,
    val eyebrowLabel: String,
    val posterHeading: String,
    val sheetLabel: String,
    val welcomePhrase: String,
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
                welcomePhrase = "week",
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
                welcomePhrase = "month",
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
                welcomePhrase = "year",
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
                welcomePhrase = "all-time",
                avgSubline = sub,
                daysInPeriod = 30,
            )
        }
    }
}

internal fun buildDeckSlides(summary: ReplaySummary): List<DeckSlide> = buildList {
    add(DeckSlide.Welcome)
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
    if (summary.genres.isNotEmpty() || summary.artists.isNotEmpty()) add(DeckSlide.TopGenres)
    if (summary.hourOfDay.any { it > 0L } || summary.busiestDay != null) add(DeckSlide.ListeningRhythm)
    if (summary.songs.isNotEmpty()) add(DeckSlide.ListeningAge)
    add(DeckSlide.SummaryPoster)
}

internal fun initialSlideIndexFor(slides: List<DeckSlide>, start: ReplayStoryPage): Int {
    ReplayShareSelection.consumePendingStart()?.let { hinted ->
        val idx = slides.indexOf(hinted)
        if (idx >= 0) return idx
    }
    val target = when (start) {
        ReplayStoryPage.INTRO -> slides.indexOfFirst { it is DeckSlide.Welcome }
        ReplayStoryPage.MINUTES -> slides.indexOfFirst { it is DeckSlide.ListeningTime }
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
    DeckSlide.Welcome -> ReplayStoryPage.INTRO
    DeckSlide.ListeningTime -> ReplayStoryPage.MINUTES
    DeckSlide.TopArtistsCards -> ReplayStoryPage.ARTISTS
    is DeckSlide.SongMosaicReveal, DeckSlide.TopSongsList -> ReplayStoryPage.SONGS
    is DeckSlide.AlbumVinylReveal, DeckSlide.TopAlbumsList -> ReplayStoryPage.ALBUMS
    DeckSlide.TopGenres -> ReplayStoryPage.GENRES
    DeckSlide.ListeningRhythm -> ReplayStoryPage.HABITS
    DeckSlide.ListeningAge -> ReplayStoryPage.HABITS
    DeckSlide.SummaryPoster -> ReplayStoryPage.SUMMARY
}

internal fun resolveShareSlide(summary: ReplaySummary, page: ReplayStoryPage?): Triple<DeckSlide, Int, Int> {
    if (page == null) return Triple(DeckSlide.SummaryPoster, 0, 0)
    val captured = ReplayShareSelection.slide
    if (captured != null && captured.toStoryPage() == page) {
        return Triple(captured, ReplayShareSelection.artistIndex, ReplayShareSelection.genreIndex)
    }
    val fallback = when (page) {
        ReplayStoryPage.INTRO -> DeckSlide.SummaryPoster
        ReplayStoryPage.MINUTES -> DeckSlide.ListeningTime
        ReplayStoryPage.ARTISTS -> if (summary.artists.isNotEmpty()) DeckSlide.TopArtistsCards else DeckSlide.SummaryPoster
        ReplayStoryPage.SONGS -> if (summary.songs.isNotEmpty()) DeckSlide.SongMosaicReveal(1, 0) else DeckSlide.SummaryPoster
        ReplayStoryPage.ALBUMS -> if (summary.albums.isNotEmpty()) DeckSlide.AlbumVinylReveal(1, 0) else DeckSlide.SummaryPoster
        ReplayStoryPage.GENRES -> DeckSlide.TopGenres
        ReplayStoryPage.HABITS -> DeckSlide.ListeningRhythm
        ReplayStoryPage.SUMMARY -> DeckSlide.SummaryPoster
    }
    return Triple(fallback, 0, 0)
}

internal fun formatMinsOnly(ms: Long): String {
    val mins = (ms / 60_000L).coerceAtLeast(if (ms > 0L) 1L else 0L)
    return "${grouped(mins)} mins"
}

internal fun minsNumberOnly(ms: Long): String {
    val mins = (ms / 60_000L).coerceAtLeast(if (ms > 0L) 1L else 0L)
    return grouped(mins)
}

internal fun resolvedGenresFor(summary: ReplaySummary): List<ReplayRow> {
    val direct = summary.genreRows(5)
    if (direct.isNotEmpty()) return direct
    val msByGenre = LinkedHashMap<String, Long>()
    val playsByGenre = LinkedHashMap<String, Int>()
    summary.artists.forEach { artist ->
        ArtistFacts.genresFor(artist.title).forEach { raw ->
            val key = raw.trim()
            if (key.isNotEmpty()) {
                msByGenre[key] = (msByGenre[key] ?: 0L) + artist.ms
                playsByGenre[key] = (playsByGenre[key] ?: 0) + artist.plays
            }
        }
    }
    return msByGenre.entries
        .sortedByDescending { it.value }
        .take(5)
        .mapIndexed { idx, (name, ms) ->
            ReplayRow(
                key = name,
                rank = idx + 1,
                title = name,
                subtitle = null,
                artworkUrl = null,
                ms = ms,
                plays = playsByGenre[name] ?: 0,
            )
        }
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

private fun easeOutCubicLocal(x: Float): Float {
    val inv = 1f - x.coerceIn(0f, 1f)
    return 1f - inv * inv * inv
}

private fun easeOutBackLocal(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    val c1 = 1.4f
    val c3 = c1 + 1f
    val y = t - 1f
    return 1f + c3 * y * y * y + c1 * y * y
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

// ── Slide 0: Animated Welcome Intro (Clean, No Spoiler Stats) ───────────────

@Composable
internal fun WelcomeSlide(
    summary: ReplaySummary,
    labels: PeriodLabels,
    palette: MeshPalette,
    isCurrent: Boolean,
    onContinue: () -> Unit,
) {
    val accent = remember(palette) { accentColorFromPalette(palette) }
    val covers = remember(summary) {
        (summary.songs.mapNotNull { it.song.thumbnailUrl } +
            summary.albums.mapNotNull { it.artworkUrl } +
            summary.artists.mapNotNull { it.artworkUrl })
            .distinct()
            .take(5)
    }

    val enter = remember { Animatable(0f) }
    LaunchedEffect(isCurrent) {
        if (isCurrent) {
            enter.snapTo(0f)
            enter.animateTo(1f, tween(850, easing = FastOutSlowInEasing))
        }
    }

    val ambient = rememberInfiniteTransition(label = "welcomeAmbient")
    val orbitPhase by ambient.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(14_000, easing = LinearEasing), RepeatMode.Restart),
        label = "orbitPhase",
    )
    val cueBob by ambient.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1_200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "cueBob",
    )

    val particles = remember {
        val rng = Random(42)
        FloatArray(28 * 4) { i ->
            when (i % 4) {
                0 -> rng.nextFloat()
                1 -> rng.nextFloat()
                2 -> 1.8f + rng.nextFloat() * 3.8f
                else -> rng.nextFloat() * (2.0 * PI).toFloat()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable { onContinue() },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.48f
            val minDim = size.minDimension

            val orb1 = Offset(
                cx + cos(orbitPhase) * minDim * 0.28f,
                cy + sin(orbitPhase * 1.3f) * minDim * 0.24f,
            )
            val orb2 = Offset(
                cx + cos(orbitPhase + 2.4f) * minDim * 0.30f,
                cy + sin(orbitPhase * 0.8f + 1.1f) * minDim * 0.26f,
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.28f), Color.Transparent),
                    center = orb1,
                    radius = minDim * 0.58f,
                ),
                center = orb1,
                radius = minDim * 0.58f,
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.14f), Color.Transparent),
                    center = orb2,
                    radius = minDim * 0.46f,
                ),
                center = orb2,
                radius = minDim * 0.46f,
            )

            val ringRadii = floatArrayOf(0.32f, 0.46f, 0.62f)
            ringRadii.forEachIndexed { idx, frac ->
                val pulse = 1f + 0.03f * sin(orbitPhase * (idx + 1) + idx)
                val r = minDim * frac * pulse
                drawCircle(
                    color = Color.White.copy(alpha = 0.10f - idx * 0.02f),
                    radius = r,
                    center = Offset(cx, cy),
                    style = Stroke(
                        width = 1.dp.toPx(),
                        pathEffect = if (idx == 1) PathEffect.dashPathEffect(floatArrayOf(12f, 16f)) else null,
                    ),
                )
                val dotAngle = orbitPhase * (if (idx % 2 == 0) 1f else -1.2f) + idx * 2.1f
                val dotCenter = Offset(cx + cos(dotAngle) * r, cy + sin(dotAngle) * r)
                drawCircle(
                    color = Color.White.copy(alpha = 0.55f),
                    radius = (3.2f - idx * 0.5f).dp.toPx(),
                    center = dotCenter,
                )
            }

            for (i in 0 until 28) {
                val b = i * 4
                val bx = particles[b] * size.width
                val by = particles[b + 1] * size.height
                val rad = particles[b + 2].dp.toPx()
                val ph = particles[b + 3]
                val px = bx + cos(orbitPhase + ph) * 18.dp.toPx()
                val py = by + sin(orbitPhase * 1.15f + ph) * 24.dp.toPx()
                val a = 0.14f + 0.24f * (0.5f + 0.5f * sin(orbitPhase * 2f + ph))
                drawCircle(
                    color = if (i % 3 == 0) accent.copy(alpha = a) else Color.White.copy(alpha = a * 0.75f),
                    radius = rad,
                    center = Offset(px, py),
                )
            }
        }

        val anchors = remember {
            listOf(
                Triple(Alignment.TopStart, 22.dp to 114.dp, -10f),
                Triple(Alignment.TopEnd, (-20).dp to 148.dp, 9f),
                Triple(Alignment.BottomStart, 18.dp to (-136).dp, 8f),
                Triple(Alignment.BottomEnd, (-22).dp to (-122).dp, -9f),
            )
        }
        covers.take(4).forEachIndexed { idx, url ->
            val (align, xy, baseTilt) = anchors[idx]
            val artSize = if (idx % 2 == 0) 72.dp else 62.dp
            val isCircle = idx == 1 || idx == 2
            Box(
                modifier = Modifier
                    .align(align)
                    .offset(x = xy.first, y = xy.second)
                    .graphicsLayer {
                        val p = easeOutCubicLocal(enter.value)
                        val waveX = cos(orbitPhase + idx * 1.6f) * 10.dp.toPx()
                        val waveY = sin(orbitPhase * 1.2f + idx * 1.4f) * 14.dp.toPx()
                        translationX = waveX
                        translationY = waveY + (1f - p) * 26.dp.toPx()
                        rotationZ = baseTilt + sin(orbitPhase + idx) * 4f
                        scaleX = 0.82f + 0.18f * p
                        scaleY = 0.82f + 0.18f * p
                        alpha = 0.52f * p
                    },
            ) {
                Cover(
                    url = url,
                    fallbackText = "",
                    size = artSize,
                    shape = if (isCircle) CircleShape else RoundedCornerShape(16.dp),
                    px = CARD_ART_PX,
                    elevated = true,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .displayCutoutPadding()
                .padding(top = 74.dp, bottom = 100.dp, start = 28.dp, end = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Row(
                modifier = Modifier
                    .graphicsLayer {
                        val p = easeOutCubicLocal((enter.value * 1.4f).coerceAtMost(1f))
                        alpha = p
                        translationY = (1f - p) * 18.dp.toPx()
                    }
                    .liquidGlass(RoundedCornerShape(999.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_logo),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(width = 18.dp, height = 12.dp),
                )
                Text(
                    text = labels.stripLabel,
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W700,
                    fontSize = 11.5.sp,
                    letterSpacing = 1.4.sp,
                    color = Color.White.copy(alpha = 0.92f),
                )
            }

            Spacer(Modifier.height(22.dp))

            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = Color.White.copy(alpha = 0.84f))) {
                        append("Let's see how music shaped your ")
                    }
                    withStyle(SpanStyle(color = Color.White)) {
                        append(labels.welcomePhrase)
                        append(".")
                    }
                },
                fontFamily = ReplayHeavyFont,
                fontWeight = FontWeight.W900,
                fontSize = 37.sp,
                lineHeight = 41.sp,
                letterSpacing = (-1.3).sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    val p = easeOutCubicLocal(((enter.value - 0.12f) / 0.88f).coerceIn(0f, 1f))
                    alpha = p
                    translationY = (1f - p) * 28.dp.toPx()
                    val s = 0.94f + 0.06f * p
                    scaleX = s
                    scaleY = s
                },
            )

            Spacer(Modifier.height(32.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.graphicsLayer {
                    val p = easeOutCubicLocal(((enter.value - 0.35f) / 0.65f).coerceIn(0f, 1f))
                    alpha = p * (0.55f + 0.35f * cueBob)
                    translationY = -cueBob * 6.dp.toPx()
                },
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Swipe up to begin",
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W600,
                    fontSize = 13.sp,
                    color = Color.White,
                )
            }
        }
    }
}

// ── Slide 1: Listening Time ─────────────────────────────────────────────────

@Composable
internal fun ListeningTimeSlide(
    summary: ReplaySummary,
    labels: PeriodLabels,
    forShare: Boolean = false,
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (forShare) Modifier else Modifier.displayCutoutPadding())
            .padding(
                top = if (forShare) 38.dp else 74.dp,
                bottom = if (forShare) 54.dp else 94.dp,
                start = 24.dp,
                end = 24.dp,
            ),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.padding(top = 10.dp)) {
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
                fontSize = 64.sp,
                lineHeight = 62.sp,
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

        Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                GlassStatTile(grouped(summary.totalPlays.toLong()), "Total plays", Modifier.weight(1f))
                GlassStatTile(grouped(summary.distinctSongs.toLong()), "Unique songs", Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                GlassStatTile(grouped(summary.distinctArtists.toLong()), "Artists explored", Modifier.weight(1f))
                GlassStatTile(grouped(summary.distinctAlbums.toLong()), "Albums played", Modifier.weight(1f))
            }
            summary.busiestDay?.let { day ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(999.dp))
                        .padding(horizontal = 20.dp, vertical = 13.dp),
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
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text(
            text = value,
            fontFamily = SFProDisplay,
            fontWeight = FontWeight.W800,
            fontSize = if (valueSize != null) valueSize.value.sp else 22.sp,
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

// ── Slide 2: Top Artists Collectible Cards (#1–#5) ──────────────────────────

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
            .displayCutoutPadding()
            .padding(top = 68.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val currentIdx = pagerState.currentPage.coerceIn(0, artists.lastIndex)
        Text(
            text = "${KICKERS[currentIdx]} · ${labels.badgeLabel}",
            fontFamily = SFProDisplay,
            fontWeight = FontWeight.W700,
            fontSize = 18.5.sp,
            letterSpacing = (-0.3).sp,
            color = Color.White.copy(alpha = 0.90f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Spacer(Modifier.height(12.dp))

        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 42.dp),
            pageSpacing = 18.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(408.dp),
        ) { idx ->
            val artist = artists[idx]
            val isCurrent = idx == pagerState.currentPage
            val scale by animateFloatAsState(
                targetValue = if (isCurrent) 1f else 0.93f,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "cardScale",
            )
            val tilt by animateFloatAsState(
                targetValue = if (isCurrent) -1.6f else -2.5f,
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
            Spacer(Modifier.height(14.dp))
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
                            .height(34.dp)
                            .width(44.dp)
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
internal fun ArtistCollectorCard(
    artist: ReplayRow,
    rankIndex: Int,
    stripLabel: String,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(topStart = 120.dp, topEnd = 22.dp, bottomEnd = 22.dp, bottomStart = 22.dp)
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
                    .padding(start = 18.dp, end = 14.dp, top = 16.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .size(174.dp)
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
                        size = 168.dp,
                        shape = CircleShape,
                        px = HEADER_ART_PX,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text(
                        text = artist.title,
                        fontFamily = ReplayHeavyFont,
                        fontWeight = FontWeight.W900,
                        fontSize = 30.sp,
                        lineHeight = 30.sp,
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
                                    fontSize = 22.sp,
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
                                fontSize = 22.sp,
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
                    .width(46.dp)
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
                    .padding(vertical = 15.dp),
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
                        modifier = Modifier.size(width = 21.dp, height = 14.dp),
                    )
                    Text(
                        text = stripLabel,
                        fontFamily = ReplayHeavyFont,
                        fontWeight = FontWeight.W900,
                        fontSize = 13.5.sp,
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
                    fontSize = 9.sp,
                    letterSpacing = 1.2.sp,
                    color = Color(0xFF0B0B0F).copy(alpha = 0.78f),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.rotateClockwise90(),
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Box(
                        Modifier
                            .width(16.dp)
                            .height(1.dp)
                            .background(Color(0xFF0B0B0F).copy(alpha = 0.28f)),
                    )
                    Text(
                        text = "ZEN",
                        fontFamily = ReplayHeavyFont,
                        fontWeight = FontWeight.W900,
                        fontSize = 10.5.sp,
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

// ── Slides 3, 4, 5: Butter-Smooth GPU Cover Mosaic Reveal (Zero Recomp) ─────

private const val MOSAIC_COLS = 5
private const val MOSAIC_ROWS = 9
private const val MOSAIC_COUNT = MOSAIC_COLS * MOSAIC_ROWS
private const val MOSAIC_WINNER = 22

@Composable
internal fun SongMosaicRevealSlide(
    summary: ReplaySummary,
    labels: PeriodLabels,
    rank: Int,
    songIndex: Int,
    isCurrent: Boolean,
    replaySeed: Int,
    onTapCover: (Song) -> Unit,
    staticSettled: Boolean = false,
) {
    val entry = summary.songs.getOrNull(songIndex) ?: return
    val song = entry.song
    val isGold = rank == 1

    val tiles = remember(summary, songIndex) {
        val pool = buildList {
            summary.songs.take(24).forEach { it.song.thumbnailUrl?.let(::add) }
            summary.albums.take(10).forEach { it.artworkUrl?.let(::add) }
        }
        List(MOSAIC_COUNT) { i ->
            if (i == MOSAIC_WINNER) song.thumbnailUrl
            else if (pool.isEmpty()) null
            else pool[(i * 11 + rank * 7 + ((i * i) % 5)) % pool.size]
        }
    }

    val schedule = remember(songIndex, replaySeed) {
        val rng = Random(rank * 997 + replaySeed * 37)
        val first = FloatArray(MOSAIC_COUNT) { idx ->
            if (idx == MOSAIC_WINNER) -1f else rng.nextFloat() * 0.44f
        }
        val second = FloatArray(MOSAIC_COUNT) { idx ->
            if (idx == MOSAIC_WINNER) -1f else 0.24f + rng.nextFloat() * 0.34f
        }
        first to second
    }

    val progress = remember(songIndex, staticSettled) { Animatable(if (staticSettled) 1f else 0f) }
    var revealed by remember(songIndex, staticSettled) { mutableStateOf(staticSettled) }

    LaunchedEffect(isCurrent, replaySeed, staticSettled) {
        if (staticSettled) {
            progress.snapTo(1f)
            revealed = true
            return@LaunchedEffect
        }
        if (!isCurrent) {
            revealed = false
            progress.snapTo(0f)
            return@LaunchedEffect
        }
        revealed = false
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 3_600, easing = LinearEasing),
        )
        revealed = true
    }

    val tileShape = RoundedCornerShape(9.dp)

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 10.dp)
                .graphicsLayer {
                    val t = progress.value
                    val fade = ((t - 0.80f) / 0.16f).coerceIn(0f, 1f)
                    alpha = 1f - 0.80f * easeOutCubicLocal(fade)
                    val s = 1f + 0.06f * easeOutCubicLocal(fade)
                    scaleX = s
                    scaleY = s
                },
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for (row in 0 until MOSAIC_ROWS) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (col in 0 until MOSAIC_COLS) {
                        val idx = row * MOSAIC_COLS + col
                        val isWinner = idx == MOSAIC_WINNER
                        val p1 = schedule.first[idx]
                        val p2 = schedule.second[idx]

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .zIndex(if (isWinner) 12f else 0f)
                                .graphicsLayer {
                                    val t = progress.value
                                    if (isWinner) {
                                        val lock = easeOutBackLocal(((t - 0.66f) / 0.16f).coerceIn(0f, 1f))
                                        val fadeOut = easeOutCubicLocal(((t - 0.82f) / 0.11f).coerceIn(0f, 1f))
                                        val s = (0.96f + 1.04f * lock) * (1f + 0.12f * fadeOut)
                                        scaleX = s
                                        scaleY = s
                                        alpha = (0.55f + 0.45f * lock) * (1f - fadeOut)
                                    } else {
                                        val w1 = ((t - p1) / 0.24f).let { u ->
                                            if (u in 0f..1f) sin(u * PI.toFloat()) else 0f
                                        }
                                        val w2 = ((t - p2) / 0.22f).let { u ->
                                            if (u in 0f..1f) sin(u * PI.toFloat()) else 0f
                                        }
                                        val wave = maxOf(w1, w2)
                                        val dim = easeOutCubicLocal(((t - 0.64f) / 0.15f).coerceIn(0f, 1f))
                                        val s = (0.96f + 0.22f * wave) * (1f - 0.08f * dim)
                                        scaleX = s
                                        scaleY = s
                                        alpha = (0.36f + 0.64f * wave) * (1f - 0.68f * dim)
                                    }
                                }
                                .clip(tileShape)
                                .background(Color(0xFF141418))
                                .border(
                                    width = if (isWinner) 1.4.dp else 0.5.dp,
                                    color = if (isWinner) Color.White.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.10f),
                                    shape = tileShape,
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

        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (staticSettled) Modifier else Modifier.displayCutoutPadding())
                .padding(
                    top = if (staticSettled) 36.dp else 74.dp,
                    bottom = if (staticSettled) 52.dp else 94.dp,
                    start = 24.dp,
                    end = 24.dp,
                )
                .graphicsLayer {
                    val raw = ((progress.value - 0.81f) / 0.19f).coerceIn(0f, 1f)
                    val eased = easeOutBackLocal(raw)
                    alpha = easeOutCubicLocal((raw * 1.45f).coerceAtMost(1f))
                    val s = 0.76f + 0.24f * eased
                    scaleX = s
                    scaleY = s
                    translationY = (1f - easeOutCubicLocal(raw)) * 18.dp.toPx()
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            RankBadgePill(text = "#$rank SONG · ${labels.badgeLabel.uppercase(Locale.ROOT)}", isGold = isGold)
            Spacer(Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .size(220.dp)
                    .shadow(if (isGold) 36.dp else 28.dp, RoundedCornerShape(26.dp), clip = false)
                    .clip(RoundedCornerShape(26.dp))
                    .border(
                        width = if (isGold) 2.dp else 1.2.dp,
                        color = if (isGold) Color(0xFFFFE08A).copy(alpha = 0.55f) else Color.White.copy(alpha = 0.24f),
                        shape = RoundedCornerShape(26.dp),
                    )
                    .clickable(enabled = revealed && !staticSettled) { onTapCover(song) },
            ) {
                Cover(
                    url = song.thumbnailUrl,
                    fallbackText = song.title,
                    size = 220.dp,
                    shape = RoundedCornerShape(26.dp),
                    px = HEADER_ART_PX,
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = song.title,
                fontFamily = ReplayHeavyFont,
                fontWeight = FontWeight.W900,
                fontSize = 29.sp,
                lineHeight = 31.sp,
                letterSpacing = (-0.9).sp,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = song.artist,
                fontFamily = SFProDisplay,
                fontWeight = FontWeight.W500,
                fontSize = 15.5.sp,
                color = Color.White.copy(alpha = 0.74f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HeroStatBox(grouped(entry.plays.toLong()), "Total plays", Modifier.weight(1f))
                HeroStatBox(minsNumberOnly(entry.ms), "Minutes listened", Modifier.weight(1f))
            }
            song.albumName?.takeIf { it.isNotBlank() }?.let { albumName ->
                Spacer(Modifier.height(12.dp))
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

// ── Slides 7, 8, 9: Albums Sleeve Pull + Spinning Vinyl Reveal ──────────────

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
    staticSettled: Boolean = false,
) {
    val album = summary.albums.getOrNull(albumIndex) ?: return
    val isGold = rank == 1
    val labelTint = remember(palette) { accentColorFromPalette(palette) }
    val albumSongs = remember(summary, album.title) {
        summary.songs.filter { it.song.albumName.equals(album.title, ignoreCase = true) }
    }

    var sleeveEntered by remember(albumIndex, staticSettled) { mutableStateOf(staticSettled) }
    var vinylOut by remember(albumIndex, staticSettled) { mutableStateOf(staticSettled) }

    LaunchedEffect(isCurrent, replaySeed, staticSettled) {
        if (staticSettled) {
            sleeveEntered = true
            vinylOut = true
            return@LaunchedEffect
        }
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

    val spinAngle = if (staticSettled) {
        24f
    } else {
        val spinTransition = rememberInfiniteTransition(label = "vinylSpin")
        val deg by spinTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(4600, easing = LinearEasing), RepeatMode.Restart),
            label = "vinylDeg",
        )
        if (isCurrent && vinylOut) deg else 0f
    }

    val sleeveOffsetY by animateDpAsState(
        targetValue = if (sleeveEntered) 0.dp else 44.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
        label = "sleeveY",
    )
    val sleeveOffsetX by animateDpAsState(
        targetValue = if (vinylOut) (-34).dp else 0.dp,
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
        targetValue = if (vinylOut) 70.dp else 0.dp,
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
        animationSpec = tween(460, delayMillis = if (staticSettled) 0 else 90),
        label = "metaAlpha",
    )
    val metaOffsetY by animateDpAsState(
        targetValue = if (vinylOut) 0.dp else 16.dp,
        animationSpec = tween(480, delayMillis = if (staticSettled) 0 else 90, easing = FastOutSlowInEasing),
        label = "metaY",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (staticSettled) Modifier else Modifier.displayCutoutPadding())
            .padding(
                top = if (staticSettled) 36.dp else 74.dp,
                bottom = if (staticSettled) 52.dp else 94.dp,
                start = 24.dp,
                end = 24.dp,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.graphicsLayer { alpha = metaAlpha }) {
            RankBadgePill(text = "#$rank ALBUM · ${labels.badgeLabel.uppercase(Locale.ROOT)}", isGold = isGold)
        }
        Spacer(Modifier.height(18.dp))

        Box(
            modifier = Modifier
                .size(194.dp)
                .clickable(enabled = vinylOut && !staticSettled) { onTapAlbum() },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(178.dp)
                    .graphicsLayer {
                        translationX = vinylOffsetX.toPx()
                        alpha = vinylAlpha
                    },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationZ = spinAngle },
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
                    .size(194.dp)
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
                    size = 194.dp,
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

        Spacer(Modifier.height(18.dp))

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
                fontSize = 29.sp,
                lineHeight = 31.sp,
                letterSpacing = (-0.9).sp,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            album.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                Spacer(Modifier.height(5.dp))
                Text(
                    text = sub,
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W500,
                    fontSize = 15.5.sp,
                    color = Color.White.copy(alpha = 0.74f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HeroStatBox(grouped(album.plays.toLong()), "Total plays", Modifier.weight(1f))
                HeroStatBox(minsNumberOnly(album.ms), "Minutes listened", Modifier.weight(1f))
            }
            if (isGold && albumSongs.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    albumSongs.take(3).forEach { ranked ->
                        Box(
                            modifier = Modifier
                                .liquidGlass(RoundedCornerShape(999.dp))
                                .padding(horizontal = 13.dp, vertical = 6.dp),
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
            .padding(horizontal = 14.dp, vertical = 13.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            fontFamily = ReplayHeavyFont,
            fontWeight = FontWeight.W900,
            fontSize = 24.sp,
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

// ── Slides 6 & 10: Stacked Top 5 Lists (Songs & Albums) ─────────────────────

@Composable
internal fun StackedTopListSlide(
    eyebrow: String,
    heading: String,
    rows: List<ReplayRow>,
    onTapRow: (Int) -> Unit,
    forShare: Boolean = false,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (forShare) Modifier else Modifier.displayCutoutPadding())
            .padding(
                top = if (forShare) 36.dp else 74.dp,
                bottom = if (forShare) 52.dp else 94.dp,
                start = 24.dp,
                end = 24.dp,
            ),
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
            fontSize = 25.sp,
            letterSpacing = (-0.5).sp,
            color = Color.White,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            rows.forEachIndexed { idx, row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(enabled = !forShare) { onTapRow(idx) }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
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
                        size = 60.dp,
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
                            fontSize = 17.sp,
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
                                fontSize = 13.sp,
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

// ── Slide 11: Interactive Top Genres (With Graceful Sync Fallback) ──────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TopGenresSlide(
    summary: ReplaySummary,
    labels: PeriodLabels,
    activeGenreIndex: Int,
    muted: Boolean,
    onSelectGenre: (Int) -> Unit,
    forShare: Boolean = false,
) {
    val genres = remember(summary) { resolvedGenresFor(summary) }
    val totalMs = remember(genres) { genres.sumOf { it.ms }.coerceAtLeast(1L) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (forShare) Modifier else Modifier.displayCutoutPadding())
            .padding(
                top = if (forShare) 36.dp else 74.dp,
                bottom = if (forShare) 52.dp else 94.dp,
                start = 24.dp,
                end = 24.dp,
            ),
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
            fontSize = 25.sp,
            letterSpacing = (-0.5).sp,
            color = Color.White,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(18.dp))

        if (genres.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(RoundedCornerShape(28.dp))
                    .padding(horizontal = 22.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "Genres are still syncing",
                    fontFamily = ReplayHeavyFont,
                    fontWeight = FontWeight.W900,
                    fontSize = 22.sp,
                    letterSpacing = (-0.5).sp,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Artist genre metadata hasn't finished loading for this period yet. Check back shortly after listening.",
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W400,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = Color.White.copy(alpha = 0.68f),
                    textAlign = TextAlign.Center,
                )
                val artists = summary.artists.take(4)
                if (artists.isNotEmpty()) {
                    Spacer(Modifier.height(18.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        artists.forEach { artist ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.White.copy(alpha = 0.10f))
                                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
                                    .padding(horizontal = 13.dp, vertical = 7.dp),
                            ) {
                                Text(
                                    text = artist.title,
                                    fontFamily = SFProDisplay,
                                    fontWeight = FontWeight.W600,
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.88f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            HorizontalDivider(color = Color.White.copy(alpha = 0.16f))
            genres.forEachIndexed { idx, genre ->
                val playing = idx == activeGenreIndex
                val pct = ((genre.ms.toDouble() / totalMs) * 100.0).roundToInt().coerceIn(1, 100)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !forShare) { onSelectGenre(idx) }
                        .padding(horizontal = 4.dp, vertical = 14.dp),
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
                            fontSize = 16.5.sp,
                            color = if (playing || forShare) Color.White else Color.White.copy(alpha = 0.55f),
                            modifier = Modifier.width(20.dp).padding(top = 4.dp),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = genre.title.replaceFirstChar { it.titlecase(Locale.getDefault()) },
                                fontFamily = ReplayHeavyFont,
                                fontWeight = FontWeight.W900,
                                fontSize = 25.sp,
                                letterSpacing = (-0.8).sp,
                                color = if (playing || (forShare && idx == 0)) Color.White else Color.White.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (playing && !forShare) {
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = "Tap to change tracks · ${formatMinsOnly(genre.ms)}",
                                    fontFamily = SFProDisplay,
                                    fontWeight = FontWeight.W400,
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.65f),
                                )
                            } else if (forShare) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = formatMinsOnly(genre.ms),
                                    fontFamily = SFProDisplay,
                                    fontWeight = FontWeight.W400,
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.62f),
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
                            color = if (playing || forShare) Color.White else Color.White.copy(alpha = 0.55f),
                        )
                        if (!forShare) {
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
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.16f))
            }
        }
    }
}

// ── Slide 12: Listening Rhythm ──────────────────────────────────────────────

@Composable
internal fun ListeningRhythmSlide(
    summary: ReplaySummary,
    labels: PeriodLabels,
    forShare: Boolean = false,
) {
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
            .then(if (forShare) Modifier else Modifier.displayCutoutPadding())
            .padding(
                top = if (forShare) 38.dp else 74.dp,
                bottom = if (forShare) 54.dp else 94.dp,
                start = 24.dp,
                end = 24.dp,
            ),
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
                fontSize = 29.sp,
                letterSpacing = (-0.8).sp,
                color = Color.White,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = personaSub,
                fontFamily = SFProDisplay,
                fontWeight = FontWeight.W400,
                fontSize = 13.5.sp,
                color = Color.White.copy(alpha = 0.66f),
            )
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                GlassStatTile(peakText, "Peak hour", Modifier.weight(1f), valueSize = 19.dp)
                GlassStatTile(busiestText, "Peak day", Modifier.weight(1f), valueSize = 19.dp)
            }
            Spacer(Modifier.height(11.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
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
                .padding(horizontal = 16.dp, vertical = 15.dp),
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
            Spacer(Modifier.height(12.dp))
            val hours = summary.hourOfDay
            val maxMs = remember(hours) { hours.maxOrNull()?.coerceAtLeast(1L) ?: 1L }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp),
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

// ── Slide 12.5: Listening Age (Playtime-Weighted Musical Era) ───────────────

@Composable
internal fun ListeningAgeSlide(
    summary: ReplaySummary,
    labels: PeriodLabels,
    ageProfile: ListeningAgeProfile?,
    forShare: Boolean = false,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (forShare) Modifier else Modifier.displayCutoutPadding())
            .padding(
                top = if (forShare) 38.dp else 74.dp,
                bottom = if (forShare) 54.dp else 94.dp,
                start = 24.dp,
                end = 24.dp,
            ),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        if (ageProfile == null) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(28.dp))
                        .padding(horizontal = 24.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "LISTENING AGE · ${labels.eyebrowLabel}",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W700,
                        fontSize = 11.sp,
                        letterSpacing = 1.4.sp,
                        color = Color.White.copy(alpha = 0.56f),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Calculating your era…",
                        fontFamily = ReplayHeavyFont,
                        fontWeight = FontWeight.W900,
                        fontSize = 26.sp,
                        letterSpacing = (-0.7).sp,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Matching release years across your top tracks to calculate your musical listening age.",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W400,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = Color.White.copy(alpha = 0.68f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            Column(Modifier.padding(top = 8.dp)) {
                Text(
                    text = "LISTENING AGE · ${labels.eyebrowLabel}",
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W700,
                    fontSize = 11.5.sp,
                    letterSpacing = 1.4.sp,
                    color = Color.White.copy(alpha = 0.58f),
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = ageProfile.age.toString(),
                        fontFamily = ReplayHeavyFont,
                        fontWeight = FontWeight.W900,
                        fontSize = 84.sp,
                        lineHeight = 76.sp,
                        letterSpacing = (-3.0).sp,
                        color = Color.White,
                    )
                    Text(
                        text = "years old",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W700,
                        fontSize = 21.sp,
                        color = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .liquidGlass(RoundedCornerShape(999.dp))
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = ageProfile.eraTitle,
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W700,
                        fontSize = 13.sp,
                        color = Color.White,
                    )
                    Text(
                        text = "·  Avg ${ageProfile.averageYear}",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W500,
                        fontSize = 12.5.sp,
                        color = Color.White.copy(alpha = 0.68f),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = ageProfile.eraDescription,
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W400,
                    fontSize = 14.5.sp,
                    lineHeight = 20.sp,
                    color = Color.White.copy(alpha = 0.70f),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Decade Breakdown Liquid-Glass Card
                if (ageProfile.decades.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(RoundedCornerShape(26.dp))
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Your Sound by Decade",
                                fontFamily = SFProDisplay,
                                fontWeight = FontWeight.W700,
                                fontSize = 13.5.sp,
                                color = Color.White,
                            )
                            Text(
                                text = "Peak ${ageProfile.peakDecade}s",
                                fontFamily = SFProDisplay,
                                fontWeight = FontWeight.W600,
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.65f),
                            )
                        }
                        ageProfile.decades.forEach { d ->
                            val isPeak = d.decade == ageProfile.peakDecade
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = d.label,
                                    fontFamily = SFProDisplay,
                                    fontWeight = FontWeight.W700,
                                    fontSize = 12.5.sp,
                                    color = if (isPeak) Color.White else Color.White.copy(alpha = 0.62f),
                                    modifier = Modifier.width(34.dp),
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Color.White.copy(alpha = 0.12f)),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(d.fraction.coerceIn(0.05f, 1f))
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(if (isPeak) Color.White else Color.White.copy(alpha = 0.45f)),
                                    )
                                }
                                Text(
                                    text = "${d.percent}%",
                                    fontFamily = SFProDisplay,
                                    fontWeight = FontWeight.W600,
                                    fontSize = 12.sp,
                                    color = if (isPeak) Color.White else Color.White.copy(alpha = 0.58f),
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(36.dp),
                                )
                            }
                        }
                    }
                }

                // Oldest & Newest Track Tiles
                val oldest = ageProfile.oldestTrack
                val newest = ageProfile.newestTrack
                if (oldest != null && newest != null && oldest.first.videoId != newest.first.videoId) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                        GlassStatTile(
                            value = oldest.second.toString(),
                            label = "Oldest · ${oldest.first.title}",
                            modifier = Modifier.weight(1f),
                            valueSize = 20.dp,
                        )
                        GlassStatTile(
                            value = newest.second.toString(),
                            label = "Newest · ${newest.first.title}",
                            modifier = Modifier.weight(1f),
                            valueSize = 20.dp,
                        )
                    }
                } else if (oldest != null) {
                    GlassStatTile(
                        value = oldest.second.toString(),
                        label = "Defining track · ${oldest.first.title}",
                        modifier = Modifier.fillMaxWidth(),
                        valueSize = 20.dp,
                    )
                }
            }
        }
    }
}

// ── Slide 13: Apple Music Replay Poster Summary ─────────────────────────────

@Composable
internal fun SummaryPosterSlide(
    summary: ReplaySummary,
    labels: PeriodLabels,
    forShare: Boolean = false,
) {
    val topArtists = remember(summary) { summary.artistRows(3) }
    val topSongs = remember(summary) { summary.songRows(3) }
    val topAlbums = remember(summary) { summary.albumRows(3) }
    val topGenre = remember(summary) { resolvedGenresFor(summary).firstOrNull()?.title }
        ?.replaceFirstChar { it.titlecase(Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (forShare) Modifier else Modifier.displayCutoutPadding())
            .padding(
                top = if (forShare) 30.dp else 64.dp,
                bottom = if (forShare) 24.dp else 92.dp,
            ),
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
                fontSize = 34.sp,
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
                fontSize = 14.sp,
                color = Color.White.copy(alpha = 0.68f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = 22.dp, top = 6.dp, bottom = 4.dp),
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
                                .offset(x = (-4).dp, y = 16.dp)
                                .size(134.dp)
                                .shadow(24.dp, CircleShape, clip = false)
                                .clip(CircleShape)
                                .border(1.5.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                        ) {
                            Cover(
                                url = leadArtist.artworkUrl,
                                fallbackText = leadArtist.title,
                                size = 134.dp,
                                shape = CircleShape,
                                px = CARD_ART_PX,
                            )
                        }
                    }
                    if (leadSong != null) {
                        Box(
                            modifier = Modifier
                                .zIndex(2f)
                                .size(138.dp)
                                .shadow(24.dp, RoundedCornerShape(16.dp), clip = false)
                                .clip(RoundedCornerShape(16.dp)),
                        ) {
                            Cover(
                                url = leadSong.artworkUrl,
                                fallbackText = leadSong.title,
                                size = 138.dp,
                                shape = RoundedCornerShape(16.dp),
                                px = CARD_ART_PX,
                            )
                        }
                    }
                    if (leadAlbum != null) {
                        Box(
                            modifier = Modifier
                                .zIndex(1f)
                                .offset(y = (-12).dp)
                                .size(138.dp)
                                .shadow(22.dp, RoundedCornerShape(16.dp), clip = false)
                                .clip(RoundedCornerShape(16.dp)),
                        ) {
                            Cover(
                                url = leadAlbum.artworkUrl,
                                fallbackText = leadAlbum.title,
                                size = 138.dp,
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
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            fontFamily = SFProDisplay,
            fontWeight = FontWeight.W800,
            fontSize = 17.sp,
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
                        fontSize = 13.sp,
                        lineHeight = 15.5.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (showSubtitle && !row.subtitle.isNullOrBlank()) {
                        Text(
                            text = row.subtitle,
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W400,
                            fontSize = 11.5.sp,
                            lineHeight = 14.5.sp,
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

// ── New 9:16 Shareable Card Renderer (Matches New Replay Slides 1:1) ────────

@Composable
internal fun ReplayDeckShareCard(
    summary: ReplaySummary,
    slide: DeckSlide,
    artistIndex: Int,
    genreIndex: Int,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val localizedLabel = remember(summary) { summary.localizedLabel(context) }
    val labels = remember(summary, localizedLabel) { periodLabelsFor(summary, localizedLabel) }
    val resolvedGenres = remember(summary) { resolvedGenresFor(summary) }
    val effectiveSlide = if (slide is DeckSlide.Welcome) DeckSlide.SummaryPoster else slide

    val artUrl: String? = remember(summary, effectiveSlide, artistIndex, genreIndex, resolvedGenres) {
        val topSongArt = summary.songs.firstOrNull()?.song?.thumbnailUrl
        when (effectiveSlide) {
            DeckSlide.Welcome, DeckSlide.SummaryPoster -> topSongArt
            DeckSlide.ListeningTime -> summary.artists.firstOrNull()?.artworkUrl ?: topSongArt
            DeckSlide.TopArtistsCards -> summary.artists.getOrNull(artistIndex)?.artworkUrl ?: topSongArt
            is DeckSlide.SongMosaicReveal -> summary.songs.getOrNull(effectiveSlide.songIndex)?.song?.thumbnailUrl ?: topSongArt
            DeckSlide.TopSongsList -> topSongArt
            is DeckSlide.AlbumVinylReveal -> summary.albums.getOrNull(effectiveSlide.albumIndex)?.artworkUrl ?: topSongArt
            DeckSlide.TopAlbumsList -> summary.albums.firstOrNull()?.artworkUrl ?: topSongArt
            DeckSlide.TopGenres -> {
                val g = resolvedGenres.getOrNull(genreIndex)?.title
                val artistForGenre = g?.let { name -> summary.artists.firstOrNull { name in ArtistFacts.genresFor(it.title) } }
                artistForGenre?.artworkUrl ?: topSongArt
            }
            DeckSlide.ListeningRhythm -> summary.albums.firstOrNull()?.artworkUrl ?: topSongArt
            DeckSlide.ListeningAge -> computeListeningAge(summary)?.peakEraSong?.thumbnailUrl ?: topSongArt
        }
    }

    val coverPalette = rememberArtworkColors(artUrl)
    val backdropPalette = if (effectiveSlide is DeckSlide.SummaryPoster) POSTER_MESH_PALETTE else coverPalette
    val backdropKey = if (effectiveSlide is DeckSlide.SummaryPoster) "share-poster" else (artUrl ?: effectiveSlide.toString())

    Box(modifier = modifier.background(Color.Black)) {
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
                        0.00f to Color.Black.copy(alpha = 0.36f),
                        0.45f to Color.Black.copy(alpha = 0.48f),
                        1.00f to Color.Black.copy(alpha = 0.64f),
                    ),
                ),
        )

        when (effectiveSlide) {
            DeckSlide.ListeningTime -> ListeningTimeSlide(summary, labels, forShare = true)
            DeckSlide.TopArtistsCards -> {
                val artists = remember(summary) { summary.artistRows(5) }
                val safeIdx = artistIndex.coerceIn(0, (artists.size - 1).coerceAtLeast(0))
                val artist = artists.getOrNull(safeIdx)
                if (artist != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 44.dp, bottom = 56.dp, start = 30.dp, end = 30.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "${KICKERS.getOrElse(safeIdx) { "My #${safeIdx + 1} Artist" }} · ${labels.badgeLabel}",
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W700,
                            fontSize = 19.sp,
                            letterSpacing = (-0.3).sp,
                            color = Color.White.copy(alpha = 0.92f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(18.dp))
                        ArtistCollectorCard(
                            artist = artist,
                            rankIndex = safeIdx,
                            stripLabel = labels.stripLabel,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(438.dp)
                                .graphicsLayer { rotationZ = -1.6f },
                        )
                    }
                } else {
                    SummaryPosterSlide(summary, labels, forShare = true)
                }
            }
            is DeckSlide.SongMosaicReveal -> SongMosaicRevealSlide(
                summary = summary,
                labels = labels,
                rank = effectiveSlide.rank,
                songIndex = effectiveSlide.songIndex,
                isCurrent = true,
                replaySeed = 0,
                onTapCover = {},
                staticSettled = true,
            )
            DeckSlide.TopSongsList -> StackedTopListSlide(
                eyebrow = labels.eyebrowLabel,
                heading = "Your top songs",
                rows = remember(summary) { summary.songRows(5) },
                onTapRow = {},
                forShare = true,
            )
            is DeckSlide.AlbumVinylReveal -> {
                val album = summary.albums.getOrNull(effectiveSlide.albumIndex)
                val albumPalette = rememberArtworkColors(album?.artworkUrl)
                AlbumVinylRevealSlide(
                    summary = summary,
                    labels = labels,
                    palette = albumPalette,
                    rank = effectiveSlide.rank,
                    albumIndex = effectiveSlide.albumIndex,
                    isCurrent = true,
                    replaySeed = 0,
                    onTapAlbum = {},
                    staticSettled = true,
                )
            }
            DeckSlide.TopAlbumsList -> StackedTopListSlide(
                eyebrow = labels.eyebrowLabel,
                heading = "Your top albums",
                rows = remember(summary) { summary.albumRows(5) },
                onTapRow = {},
                forShare = true,
            )
            DeckSlide.TopGenres -> TopGenresSlide(
                summary = summary,
                labels = labels,
                activeGenreIndex = genreIndex,
                muted = true,
                onSelectGenre = {},
                forShare = true,
            )
            DeckSlide.ListeningRhythm -> ListeningRhythmSlide(summary, labels, forShare = true)
            DeckSlide.ListeningAge -> ListeningAgeSlide(
                summary = summary,
                labels = labels,
                ageProfile = remember(summary) { computeListeningAge(summary) },
                forShare = true,
            )
            DeckSlide.Welcome, DeckSlide.SummaryPoster -> SummaryPosterSlide(summary, labels, forShare = true)
        }

        // Clean brand footer on non-poster cards (poster already has Replay + zen header)
        if (effectiveSlide !is DeckSlide.SummaryPoster) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = labels.stripLabel,
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W700,
                    fontSize = 11.sp,
                    letterSpacing = 1.2.sp,
                    color = Color.White.copy(alpha = 0.56f),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_logo),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.size(width = 18.dp, height = 12.dp),
                    )
                    Text(
                        text = "zen",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W800,
                        fontSize = 15.sp,
                        letterSpacing = (-0.4).sp,
                        color = Color.White.copy(alpha = 0.82f),
                    )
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
