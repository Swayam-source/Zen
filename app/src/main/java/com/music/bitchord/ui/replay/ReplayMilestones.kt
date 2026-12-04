package com.music.bitchord.ui.replay

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.music.bitchord.R
import com.music.bitchord.data.stats.ListeningStats
import com.music.bitchord.data.stats.MilestoneTimeline
import com.music.bitchord.data.stats.ReplaySummary
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.theme.SFProDisplay
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal enum class MilestoneCategory(val shortLabel: String, val cardTitle: String, val unit: String) {
    MINUTES("Minutes", "Minutes Listened", "mins"),
    SONGS("Songs", "Songs Played", "songs"),
    ARTISTS("Artists", "Artists Played", "artists"),
}

internal enum class MilestoneMotif {
    STAR4, STAR6, STAR8, BURST10, BURST12, BURST16,
    WAVES2, WAVES3, WAVES4, WAVES5,
    RINGS2, RINGS3, RINGS4,
    DIAL_SPARSE, DIAL_24, DIAL_48, DIAL_ALT_48, DIAL_ALT_56, DIAL_DOUBLE, DIAL_TRIPLE,
}

internal class LiquidGlassPalette(
    val rimColors: IntArray,
    val rimStops: FloatArray,
    val edgeColors: IntArray,
    val dishTint: Int,
    val causticA: Int,
    val causticB: Int,
    val etchTop: Int,
    val etchBot: Int,
    val textTop: Color,
    val textBot: Color,
    val textEnd: Color,
)

internal data class MilestoneBadge(
    val id: String,
    val category: MilestoneCategory,
    val target: Int,
    val current: Int,
    val unlocked: Boolean,
    val reachedDate: LocalDate?,
    val motif: MilestoneMotif,
    val unlockedPalette: LiquidGlassPalette,
) {
    val valueText: String get() = grouped(target.toLong())
    val fullTitle: String get() = when (category) {
        MilestoneCategory.MINUTES -> "$valueText Minutes"
        MilestoneCategory.SONGS -> "$valueText Songs Played"
        MilestoneCategory.ARTISTS -> "$valueText Artists Played"
    }
    val activePalette: LiquidGlassPalette get() = if (unlocked) unlockedPalette else GLASS_IN_PROGRESS
}

private data class MilestoneSpec(
    val id: String,
    val category: MilestoneCategory,
    val target: Int,
    val motif: MilestoneMotif,
    val palette: LiquidGlassPalette,
)

private val GLASS_IN_PROGRESS = LiquidGlassPalette(
    rimColors = intArrayOf(
        0xFF141416.toInt(), 0xFF8E8E94.toInt(), 0xFFF2F2F7.toInt(),
        0xFF242428.toInt(), 0xFFA2A2AA.toInt(), 0xFF121214.toInt(),
        0xFFD4D4DC.toInt(), 0xFF54545C.toInt(), 0xFF2C2C32.toInt(), 0xFF141416.toInt(),
    ),
    rimStops = floatArrayOf(0.00f, 0.10f, 0.21f, 0.34f, 0.48f, 0.60f, 0.72f, 0.84f, 0.94f, 1.00f),
    edgeColors = intArrayOf(0xFF121214.toInt(), 0xFF9A9AA2.toInt(), 0xFF26262A.toInt(), 0xFFB8B8C0.toInt(), 0xFFE4E4EC.toInt(), 0xFF141417.toInt()),
    dishTint = 0xFF161619.toInt(),
    causticA = 0x1AFFFFFF,
    causticB = 0x14D2D2DC,
    etchTop = 0xFFB8B8BE.toInt(),
    etchBot = 0xFF68686F.toInt(),
    textTop = Color(0xFFCECED4),
    textBot = Color(0xFF8E8E94),
    textEnd = Color(0xFF68686F),
)

private val GLASS_CYAN_MINT = LiquidGlassPalette(
    rimColors = intArrayOf(
        0xFF101A36.toInt(), 0xFF4AD5FF.toInt(), 0xFF9CFCE8.toInt(),
        0xFF1A2D66.toInt(), 0xFF5268F5.toInt(), 0xFF0C1228.toInt(),
        0xFF76F6DC.toInt(), 0xFF3FA8FF.toInt(), 0xFF263890.toInt(), 0xFF101A36.toInt(),
    ),
    rimStops = floatArrayOf(0.00f, 0.09f, 0.19f, 0.31f, 0.43f, 0.55f, 0.67f, 0.79f, 0.91f, 1.00f),
    edgeColors = intArrayOf(0xFF0A1524.toInt(), 0xFF4DE8CC.toInt(), 0xFF162854.toInt(), 0xFF5A78FF.toInt(), 0xFF8FFCF0.toInt(), 0xFF0D1729.toInt()),
    dishTint = 0xFF111E3A.toInt(),
    causticA = 0x3874E8FF,
    causticB = 0x336272FF,
    etchTop = 0xFF9EC5FF.toInt(),
    etchBot = 0xFF4E66E8.toInt(),
    textTop = Color(0xFFE2F5FF),
    textBot = Color(0xFF6CBCEB),
    textEnd = Color(0xFF4E66E8),
)

private val GLASS_EMERALD_CYAN = LiquidGlassPalette(
    rimColors = intArrayOf(
        0xFF0B221C.toInt(), 0xFF4EEB90.toInt(), 0xFFE5FFBF.toInt(),
        0xFF113A44.toInt(), 0xFF38D5EE.toInt(), 0xFF091A26.toInt(),
        0xFF34E08C.toInt(), 0xFF7EF5E0.toInt(), 0xFF174A5A.toInt(), 0xFF0B221C.toInt(),
    ),
    rimStops = floatArrayOf(0.00f, 0.10f, 0.22f, 0.34f, 0.48f, 0.60f, 0.72f, 0.84f, 0.93f, 1.00f),
    edgeColors = intArrayOf(0xFF081A14.toInt(), 0xFF4AE68C.toInt(), 0xFF143844.toInt(), 0xFF5AE4EE.toInt(), 0xFFA8FFE4.toInt(), 0xFF09181D.toInt()),
    dishTint = 0xFF0D2528.toInt(),
    causticA = 0x335CECB2,
    causticB = 0x2E42D4EC,
    etchTop = 0xFFA8FAF0.toInt(),
    etchBot = 0xFF32C7C4.toInt(),
    textTop = Color(0xFFE0FCFF),
    textBot = Color(0xFF6ADBE0),
    textEnd = Color(0xFF32C7C4),
)

private val GLASS_COBALT = LiquidGlassPalette(
    rimColors = intArrayOf(
        0xFF0C1530.toInt(), 0xFF3CC6FF.toInt(), 0xFF98F5FF.toInt(),
        0xFF182866.toInt(), 0xFF4F60F2.toInt(), 0xFF0B1126.toInt(),
        0xFF58D6FF.toInt(), 0xFF3968F0.toInt(), 0xFF0C1530.toInt(),
    ),
    rimStops = floatArrayOf(0.00f, 0.11f, 0.23f, 0.36f, 0.50f, 0.64f, 0.76f, 0.88f, 1.00f),
    edgeColors = intArrayOf(0xFF0B142C.toInt(), 0xFF4ECDF5.toInt(), 0xFF1C3078.toInt(), 0xFF4E62ED.toInt(), 0xFF8AE8FF.toInt(), 0xFF0B1226.toInt()),
    dishTint = 0xFF0F1B3B.toInt(),
    causticA = 0x3358BAFF,
    causticB = 0x335266F5,
    etchTop = 0xFF9EC2FF.toInt(),
    etchBot = 0xFF466AE6.toInt(),
    textTop = Color(0xFFE4F3FF),
    textBot = Color(0xFF6EB4F2),
    textEnd = Color(0xFF466AE6),
)

private val GLASS_GOLD_AMBER = LiquidGlassPalette(
    rimColors = intArrayOf(
        0xFF2B1504.toInt(), 0xFFF5B82E.toInt(), 0xFFFFF0B8.toInt(),
        0xFF662806.toInt(), 0xFFF0881A.toInt(), 0xFF241003.toInt(),
        0xFFFFD666.toInt(), 0xFFD96412.toInt(), 0xFF2B1504.toInt(),
    ),
    rimStops = floatArrayOf(0.00f, 0.11f, 0.23f, 0.35f, 0.49f, 0.62f, 0.74f, 0.86f, 1.00f),
    edgeColors = intArrayOf(0xFF261204.toInt(), 0xFFF2B632.toInt(), 0xFF6E2B07.toInt(), 0xFFF7C948.toInt(), 0xFFFFEBA0.toInt(), 0xFF241104.toInt()),
    dishTint = 0xFF261708.toInt(),
    causticA = 0x38FFCE56,
    causticB = 0x33E8781A,
    etchTop = 0xFFFFE9A3.toInt(),
    etchBot = 0xFFD98C1E.toInt(),
    textTop = Color(0xFFFFF3CC),
    textBot = Color(0xFFE8AE42),
    textEnd = Color(0xFFD98C1E),
)

private val GLASS_VIOLET_MAGENTA = LiquidGlassPalette(
    rimColors = intArrayOf(
        0xFF1A0D30.toInt(), 0xFF6284FA.toInt(), 0xFFC6B8FF.toInt(),
        0xFF3D1763.toInt(), 0xFFE070EB.toInt(), 0xFF180B29.toInt(),
        0xFFF29BE6.toInt(), 0xFF7A54EB.toInt(), 0xFF1A0D30.toInt(),
    ),
    rimStops = floatArrayOf(0.00f, 0.12f, 0.24f, 0.37f, 0.51f, 0.64f, 0.76f, 0.88f, 1.00f),
    edgeColors = intArrayOf(0xFF1B0D33.toInt(), 0xFF6A84F5.toInt(), 0xFF4B1D78.toInt(), 0xFFE278EB.toInt(), 0xFFF5B8F0.toInt(), 0xFF190C2B.toInt()),
    dishTint = 0xFF1C1133.toInt(),
    causticA = 0x33DC80F5,
    causticB = 0x2E7486FA,
    etchTop = 0xFFE4BDFF.toInt(),
    etchBot = 0xFF9E5BE0.toInt(),
    textTop = Color(0xFFF5E3FF),
    textBot = Color(0xFFC48CF0),
    textEnd = Color(0xFF9E5BE0),
)

private val GLASS_EMERALD_GOLD = LiquidGlassPalette(
    rimColors = intArrayOf(
        0xFF10240C.toInt(), 0xFF6CE052.toInt(), 0xFFF5F29E.toInt(),
        0xFF2A3D0E.toInt(), 0xFFE0C034.toInt(), 0xFF0D1F0B.toInt(),
        0xFF5ED964.toInt(), 0xFFB8E858.toInt(), 0xFF10240C.toInt(),
    ),
    rimStops = floatArrayOf(0.00f, 0.12f, 0.24f, 0.37f, 0.51f, 0.64f, 0.76f, 0.88f, 1.00f),
    edgeColors = intArrayOf(0xFF0E1E0B.toInt(), 0xFF64D952.toInt(), 0xFF3A4A10.toInt(), 0xFFD9C238.toInt(), 0xFFC6F288.toInt(), 0xFF0F210D.toInt()),
    dishTint = 0xFF132410.toInt(),
    causticA = 0x2E84E660,
    causticB = 0x29E8CE48,
    etchTop = 0xFFC4F7B2.toInt(),
    etchBot = 0xFF4CC44B.toInt(),
    textTop = Color(0xFFE8FFE0),
    textBot = Color(0xFF7CE074),
    textEnd = Color(0xFF4CC44B),
)

private val GLASS_ROSE_PRISM = LiquidGlassPalette(
    rimColors = intArrayOf(
        0xFF260C18.toInt(), 0xFFF06A8A.toInt(), 0xFFFFD6E0.toInt(),
        0xFF4F1432.toInt(), 0xFFB65EF0.toInt(), 0xFF210A15.toInt(),
        0xFFF58EA8.toInt(), 0xFFE05678.toInt(), 0xFF260C18.toInt(),
    ),
    rimStops = floatArrayOf(0.00f, 0.12f, 0.24f, 0.38f, 0.52f, 0.65f, 0.77f, 0.89f, 1.00f),
    edgeColors = intArrayOf(0xFF240A16.toInt(), 0xFFEB6C8C.toInt(), 0xFF4D1432.toInt(), 0xFFC26CF0.toInt(), 0xFFFFC4D4.toInt(), 0xFF1F0A14.toInt()),
    dishTint = 0xFF26101B.toInt(),
    causticA = 0x33F57694,
    causticB = 0x2EB666F0,
    etchTop = 0xFFFFC2D1.toInt(),
    etchBot = 0xFFDE5B7B.toInt(),
    textTop = Color(0xFFFFE6EC),
    textBot = Color(0xFFEB8FA6),
    textEnd = Color(0xFFDE5B7B),
)

/**
 * Full Apple Music-inspired milestone lineup (with accessible early tiers so fresh
 * listening history begins unlocking medallions right away alongside high-end goals).
 */
private val MILESTONE_SPECS: List<MilestoneSpec> = listOf(
    // Minutes
    MilestoneSpec("min-100",    MilestoneCategory.MINUTES, 100,     MilestoneMotif.DIAL_SPARSE, GLASS_VIOLET_MAGENTA),
    MilestoneSpec("min-500",    MilestoneCategory.MINUTES, 500,     MilestoneMotif.DIAL_SPARSE, GLASS_COBALT),
    MilestoneSpec("min-1000",   MilestoneCategory.MINUTES, 1_000,   MilestoneMotif.DIAL_24,     GLASS_CYAN_MINT),
    MilestoneSpec("min-2500",   MilestoneCategory.MINUTES, 2_500,   MilestoneMotif.DIAL_SPARSE, GLASS_VIOLET_MAGENTA),
    MilestoneSpec("min-5000",   MilestoneCategory.MINUTES, 5_000,   MilestoneMotif.DIAL_24,     GLASS_COBALT),
    MilestoneSpec("min-7500",   MilestoneCategory.MINUTES, 7_500,   MilestoneMotif.DIAL_48,     GLASS_EMERALD_CYAN),
    MilestoneSpec("min-10000",  MilestoneCategory.MINUTES, 10_000,  MilestoneMotif.DIAL_ALT_48, GLASS_EMERALD_GOLD),
    MilestoneSpec("min-25000",  MilestoneCategory.MINUTES, 25_000,  MilestoneMotif.DIAL_ALT_56, GLASS_GOLD_AMBER),
    MilestoneSpec("min-50000",  MilestoneCategory.MINUTES, 50_000,  MilestoneMotif.DIAL_DOUBLE, GLASS_ROSE_PRISM),
    MilestoneSpec("min-100000", MilestoneCategory.MINUTES, 100_000, MilestoneMotif.DIAL_TRIPLE, GLASS_GOLD_AMBER),

    // Songs (unique)
    MilestoneSpec("sng-25",     MilestoneCategory.SONGS, 25,     MilestoneMotif.WAVES2, GLASS_VIOLET_MAGENTA),
    MilestoneSpec("sng-100",    MilestoneCategory.SONGS, 100,    MilestoneMotif.RINGS2, GLASS_COBALT),
    MilestoneSpec("sng-250",    MilestoneCategory.SONGS, 250,    MilestoneMotif.WAVES2, GLASS_VIOLET_MAGENTA),
    MilestoneSpec("sng-500",    MilestoneCategory.SONGS, 500,    MilestoneMotif.RINGS2, GLASS_COBALT),
    MilestoneSpec("sng-1000",   MilestoneCategory.SONGS, 1_000,  MilestoneMotif.WAVES3, GLASS_EMERALD_CYAN),
    MilestoneSpec("sng-2500",   MilestoneCategory.SONGS, 2_500,  MilestoneMotif.RINGS3, GLASS_CYAN_MINT),
    MilestoneSpec("sng-5000",   MilestoneCategory.SONGS, 5_000,  MilestoneMotif.WAVES4, GLASS_EMERALD_GOLD),
    MilestoneSpec("sng-10000",  MilestoneCategory.SONGS, 10_000, MilestoneMotif.RINGS4, GLASS_ROSE_PRISM),
    MilestoneSpec("sng-20000",  MilestoneCategory.SONGS, 20_000, MilestoneMotif.WAVES5, GLASS_GOLD_AMBER),

    // Artists (unique)
    MilestoneSpec("art-10",     MilestoneCategory.ARTISTS, 10,    MilestoneMotif.STAR4,   GLASS_VIOLET_MAGENTA),
    MilestoneSpec("art-50",     MilestoneCategory.ARTISTS, 50,    MilestoneMotif.STAR4,   GLASS_COBALT),
    MilestoneSpec("art-100",    MilestoneCategory.ARTISTS, 100,   MilestoneMotif.STAR4,   GLASS_VIOLET_MAGENTA),
    MilestoneSpec("art-250",    MilestoneCategory.ARTISTS, 250,   MilestoneMotif.STAR6,   GLASS_CYAN_MINT),
    MilestoneSpec("art-500",    MilestoneCategory.ARTISTS, 500,   MilestoneMotif.STAR8,   GLASS_EMERALD_CYAN),
    MilestoneSpec("art-1000",   MilestoneCategory.ARTISTS, 1_000, MilestoneMotif.BURST10, GLASS_EMERALD_GOLD),
    MilestoneSpec("art-2000",   MilestoneCategory.ARTISTS, 2_000, MilestoneMotif.BURST12, GLASS_ROSE_PRISM),
    MilestoneSpec("art-5000",   MilestoneCategory.ARTISTS, 5_000, MilestoneMotif.BURST16, GLASS_GOLD_AMBER),
)

private val MINUTE_TIER_TARGETS = MILESTONE_SPECS.filter { it.category == MilestoneCategory.MINUTES }.map { it.target }
private val SONG_TIER_TARGETS = MILESTONE_SPECS.filter { it.category == MilestoneCategory.SONGS }.map { it.target }
private val ARTIST_TIER_TARGETS = MILESTONE_SPECS.filter { it.category == MilestoneCategory.ARTISTS }.map { it.target }

@Composable
internal fun rememberMilestones(summary: ReplaySummary?): List<MilestoneBadge> {
    var timeline by remember(summary?.period, summary?.totalMs, summary?.distinctSongs, summary?.distinctArtists) {
        mutableStateOf(MilestoneTimeline())
    }
    LaunchedEffect(summary?.period, summary?.totalMs, summary?.distinctSongs, summary?.distinctArtists) {
        if (summary == null || summary.isEmpty) {
            timeline = MilestoneTimeline()
            return@LaunchedEffect
        }
        timeline = ListeningStats.milestoneTimeline(
            period = summary.period,
            minuteTiers = MINUTE_TIER_TARGETS,
            songTiers = SONG_TIER_TARGETS,
            artistTiers = ARTIST_TIER_TARGETS,
        )
    }

    return remember(summary, timeline) {
        if (summary == null || summary.isEmpty) return@remember emptyList()
        val totalMins = (summary.totalMs / 60_000L).toInt()
        val songs = summary.distinctSongs
        val artists = summary.distinctArtists
        val fallbackToday = LocalDate.now()

        val built = MILESTONE_SPECS.map { spec ->
            val current = when (spec.category) {
                MilestoneCategory.MINUTES -> totalMins
                MilestoneCategory.SONGS -> songs
                MilestoneCategory.ARTISTS -> artists
            }
            val unlocked = current >= spec.target
            val date = if (unlocked) {
                when (spec.category) {
                    MilestoneCategory.MINUTES -> timeline.minuteDates[spec.target]
                    MilestoneCategory.SONGS -> timeline.songDates[spec.target]
                    MilestoneCategory.ARTISTS -> timeline.artistDates[spec.target]
                } ?: fallbackToday
            } else null

            MilestoneBadge(
                id = spec.id,
                category = spec.category,
                target = spec.target,
                current = current,
                unlocked = unlocked,
                reachedDate = date,
                motif = spec.motif,
                unlockedPalette = spec.palette,
            )
        }

        val unlockedList = built.filter { it.unlocked }
            .sortedWith(compareByDescending<MilestoneBadge> { it.reachedDate }.thenByDescending { it.target })
        val inProgressList = built.filter { !it.unlocked }
            .sortedWith(
                compareByDescending<MilestoneBadge> { it.current.toFloat() / it.target.toFloat() }
                    .thenBy { it.target },
            )
        unlockedList + inProgressList
    }
}

private fun formatMilestoneDate(date: LocalDate?, includeYear: Boolean = false): String {
    if (date == null) return "In Progress"
    val pattern = if (includeYear) "d MMMM yyyy" else "d MMMM"
    return date.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
}

// ── Replay Screen Horizontal Section ("Your Milestones >" on Pure Black) ────

@Composable
internal fun ReplayMilestonesSection(
    badges: List<MilestoneBadge>,
    dark: Boolean = true,
    onOpenAll: () -> Unit,
    onSelectBadge: (MilestoneBadge) -> Unit,
) {
    if (badges.isEmpty()) return
    val textColor = if (dark) Color.White else Color.Black
    val subColor = if (dark) Color.White.copy(alpha = 0.56f) else Color.Black.copy(alpha = 0.56f)
    val unlocked = remember(badges) { badges.filter { it.unlocked } }
    val preview = remember(badges, unlocked) {
        if (unlocked.size >= 4) unlocked.take(10)
        else (unlocked + badges.filter { !it.unlocked }.take(6 - unlocked.size)).take(8)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 24.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenAll)
                .padding(horizontal = PAGE_GUTTER + 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Your Milestones",
                fontFamily = SFProDisplay,
                fontWeight = FontWeight.W800,
                fontSize = 22.sp,
                letterSpacing = (-0.45).sp,
                color = textColor,
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = BitChordIcons.ChevronRight,
                contentDescription = "All milestones",
                tint = textColor.copy(alpha = 0.48f),
                modifier = Modifier.size(20.dp),
            )
        }

        Spacer(Modifier.height(14.dp))

        LazyRow(
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER + 4.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            items(preview, key = { it.id }) { badge ->
                Column(
                    modifier = Modifier
                        .width(156.dp)
                        .clickable { onSelectBadge(badge) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    LiquidGlassMedallion(
                        badge = badge,
                        modifier = Modifier.size(154.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = badge.category.cardTitle,
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W600,
                        fontSize = 15.sp,
                        letterSpacing = (-0.2).sp,
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (badge.unlocked) "Reached ${formatMilestoneDate(badge.reachedDate)}" else "In Progress",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W400,
                        fontSize = 13.sp,
                        color = subColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

// ── Full-Screen 3-Column Milestones Gallery (Pure #000000 Black) ────────────

@Composable
internal fun MilestonesFullScreenDialog(
    periodSubtitle: String,
    badges: List<MilestoneBadge>,
    onSelectBadge: (MilestoneBadge) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.04f)),
                        ),
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }

            Spacer(Modifier.height(18.dp))

            Column(Modifier.padding(horizontal = 4.dp)) {
                Text(
                    text = "Milestones",
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W700,
                    fontSize = 34.sp,
                    letterSpacing = (-0.8).sp,
                    color = Color.White,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = periodSubtitle,
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W400,
                    fontSize = 17.sp,
                    color = Color(0xFF8E8E93),
                )
            }

            Spacer(Modifier.height(22.dp))

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 32.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(26.dp),
            ) {
                items(badges, key = { it.id }) { badge ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectBadge(badge) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        LiquidGlassMedallion(
                            badge = badge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f),
                        )
                        Spacer(Modifier.height(9.dp))
                        Text(
                            text = if (badge.unlocked) formatMilestoneDate(badge.reachedDate) else "In Progress",
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W400,
                            fontSize = 12.sp,
                            color = Color(0xFF8E8E93),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = badge.category.shortLabel,
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W600,
                            fontSize = 14.5.sp,
                            letterSpacing = (-0.2).sp,
                            color = Color.White,
                            maxLines = 1,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

// ── Interactive 3D Liquid-Glass Inspection & Share Dialog ───────────────────

@Composable
internal fun MilestoneInspectDialog(
    badge: MilestoneBadge,
    periodSubtitle: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val shareLayer = rememberGraphicsLayer()

    var tiltX by remember(badge.id) { mutableFloatStateOf(0f) }
    var tiltY by remember(badge.id) { mutableFloatStateOf(0f) }
    var sharing by remember(badge.id) { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            // Off-screen 9:16 shareable card recorded only when Share is tapped
            if (sharing) {
                MilestoneShareCard(
                    badge = badge,
                    periodSubtitle = periodSubtitle,
                    modifier = Modifier
                        .requiredSize(405.dp, 720.dp)
                        .graphicsLayer { alpha = 0.01f }
                        .drawWithContent {
                            shareLayer.record { this@drawWithContent.drawContent() }
                            drawLayer(shareLayer)
                        }
                        .clipToBounds(),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.04f)),
                                ),
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                            .clickable(onClick = onDismiss),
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

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(252.dp)
                            .pointerInput(badge.id) {
                                detectDragGestures(
                                    onDragEnd = {
                                        tiltX = 0f
                                        tiltY = 0f
                                    },
                                    onDragCancel = {
                                        tiltX = 0f
                                        tiltY = 0f
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        tiltX = (tiltX + dragAmount.x / 180f).coerceIn(-1f, 1f)
                                        tiltY = (tiltY + dragAmount.y / 180f).coerceIn(-1f, 1f)
                                    },
                                )
                            }
                            .graphicsLayer {
                                rotationX = -tiltY * 20f
                                rotationY = tiltX * 22f
                                cameraDistance = 14f * density
                            },
                    ) {
                        LiquidGlassMedallion(
                            badge = badge,
                            tiltX = tiltX,
                            tiltY = tiltY,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    Spacer(Modifier.height(26.dp))

                    Text(
                        text = badge.fullTitle,
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W700,
                        fontSize = 26.sp,
                        letterSpacing = (-0.6).sp,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = if (badge.unlocked) {
                            "Reached ${formatMilestoneDate(badge.reachedDate, includeYear = true)}"
                        } else {
                            "In Progress"
                        },
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W400,
                        fontSize = 15.sp,
                        color = Color(0xFF8E8E93),
                        textAlign = TextAlign.Center,
                    )

                    if (!badge.unlocked) {
                        val frac = (badge.current.toFloat() / badge.target.toFloat()).coerceIn(0f, 0.99f)
                        val pct = (frac * 100f).roundToInt()
                        Spacer(Modifier.height(18.dp))
                        Column(Modifier.width(256.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${grouped(badge.current.toLong())} / ${grouped(badge.target.toLong())} ${badge.category.unit}",
                                    fontFamily = SFProDisplay,
                                    fontWeight = FontWeight.W500,
                                    fontSize = 12.5.sp,
                                    color = Color(0xFF8E8E93),
                                )
                                Text(
                                    text = "$pct%",
                                    fontFamily = SFProDisplay,
                                    fontWeight = FontWeight.W600,
                                    fontSize = 12.5.sp,
                                    color = Color(0xFFAEAEB2),
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.White.copy(alpha = 0.12f)),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(frac.coerceAtLeast(0.02f))
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(
                                            Brush.horizontalGradient(listOf(Color(0xFFA1A1AA), Color.White)),
                                        ),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Drag across glass to tilt & refract",
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.W400,
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.34f),
                    )
                }

                if (badge.unlocked) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.06f)),
                                ),
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(999.dp))
                            .clickable(enabled = !sharing) {
                                sharing = true
                                scope.launch {
                                    delay(240L)
                                    val bmp = runCatching {
                                        shareLayer.toImageBitmap()
                                            .asAndroidBitmap()
                                            .copy(Bitmap.Config.ARGB_8888, false)
                                    }.getOrNull()
                                    sharing = false
                                    if (bmp != null) {
                                        val uri = cacheForSharing(context, bmp, "milestone.png")
                                        if (uri != null) {
                                            context.startActivity(
                                                Intent.createChooser(
                                                    sendIntent(uri),
                                                    context.getString(R.string.share_your_replay),
                                                ),
                                            )
                                        }
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (sharing) "Preparing card…" else "Share Milestone",
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.W600,
                            fontSize = 15.5.sp,
                            color = Color.White,
                        )
                    }
                } else {
                    Spacer(Modifier.height(50.dp))
                }
            }
        }
    }
}

@Composable
private fun MilestoneShareCard(
    badge: MilestoneBadge,
    periodSubtitle: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(Color.Black)
            .padding(horizontal = 28.dp, vertical = 38.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "${periodSubtitle.uppercase(Locale.ROOT)} MILESTONE",
            fontFamily = SFProDisplay,
            fontWeight = FontWeight.W700,
            fontSize = 12.sp,
            letterSpacing = 1.6.sp,
            color = Color.White.copy(alpha = 0.56f),
        )

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            LiquidGlassMedallion(
                badge = badge,
                modifier = Modifier.size(276.dp),
            )
            Spacer(Modifier.height(28.dp))
            Text(
                text = badge.fullTitle,
                fontFamily = ReplayHeavyFont,
                fontWeight = FontWeight.W900,
                fontSize = 30.sp,
                letterSpacing = (-0.8).sp,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Reached ${formatMilestoneDate(badge.reachedDate, includeYear = true)}",
                fontFamily = SFProDisplay,
                fontWeight = FontWeight.W500,
                fontSize = 15.sp,
                color = Color(0xFF8E8E93),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "ZEN REPLAY",
                fontFamily = SFProDisplay,
                fontWeight = FontWeight.W700,
                fontSize = 11.5.sp,
                letterSpacing = 1.4.sp,
                color = Color.White.copy(alpha = 0.54f),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_logo),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.82f),
                    modifier = Modifier.size(width = 18.dp, height = 12.dp),
                )
                Text(
                    text = "zen",
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W800,
                    fontSize = 16.sp,
                    letterSpacing = (-0.4).sp,
                    color = Color.White.copy(alpha = 0.86f),
                )
            }
        }
    }
}

// ── Optical Liquid-Glass Medallion Renderer (Zero Neon Fog, Pure Glass) ─────

@Composable
internal fun LiquidGlassMedallion(
    badge: MilestoneBadge,
    modifier: Modifier = Modifier,
    tiltX: Float = 0f,
    tiltY: Float = 0f,
) {
    val palette = badge.activePalette
    val label = badge.valueText

    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val diameterDp: Dp = if (maxWidth < maxHeight) maxWidth else maxHeight
        val fontSp = remember(diameterDp, label.length) {
            val scale = diameterDp.value / 200f
            val base = when {
                label.length >= 7 -> 23.5f
                label.length >= 6 -> 26.5f
                label.length >= 5 -> 30.0f
                label.length >= 4 -> 34.5f
                else -> 39.0f
            }
            (base * scale).sp
        }
        val textOffsetX = (diameterDp.value * (0.018f + tiltX * 0.011f)).dp
        val textOffsetY = (diameterDp.value * (tiltY * 0.011f)).dp

        // Layer 1: 3D Extruded Glass Wall + Dichroic Bevel Rim + Smoked Crystal Cavity + Suspended Etched Motif
        Canvas(Modifier.fillMaxSize()) {
            val dim = size.minDimension
            val s = dim / 440f
            val native = drawContext.canvas.nativeCanvas
            val faceX = (228f + tiltX * 5f) * s
            val faceY = (220f + tiltY * 5f) * s
            val r = 182f * s
            val wallX = faceX - (18f + tiltX * 14f) * s
            val wallY = faceY + (1f - tiltY * 10f) * s

            val paint = Paint(Paint.ANTI_ALIAS_FLAG)

            // 1. 3D Thick Solid Glass Edge Wall
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(
                wallX - r, wallY - r, wallX + r * 0.2f, wallY + r,
                palette.edgeColors, null, Shader.TileMode.CLAMP,
            )
            native.drawCircle(wallX, wallY, r, paint)

            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.color = 0x94000000.toInt()
            paint.strokeWidth = 5f * s
            native.drawCircle((wallX + faceX) * 0.5f, (wallY + faceY) * 0.5f, r - 2f * s, paint)

            paint.color = 0x66FFFFFF
            paint.strokeWidth = 1.6f * s
            native.drawCircle(wallX, wallY, r - 0.8f * s, paint)

            // 2. Curved Dichroic Liquid-Glass Outer Bevel Ring
            val rimShader = SweepGradient(faceX, faceY, palette.rimColors, palette.rimStops)
            val rimMatrix = Matrix().apply {
                postRotate(-148f + tiltX * 38f + tiltY * 20f, faceX, faceY)
            }
            rimShader.setLocalMatrix(rimMatrix)

            paint.style = Paint.Style.FILL
            paint.shader = rimShader
            native.drawCircle(faceX, faceY, r, paint)

            // Cylindrical glass bevel profile shading
            paint.shader = RadialGradient(
                faceX, faceY, r,
                intArrayOf(0xB8000000.toInt(), 0x4DFFFFFF, 0x10FFFFFF, 0x3DFFFFFF, 0xA3000000.toInt()),
                floatArrayOf(0.84f, 0.88f, 0.93f, 0.97f, 1.00f),
                Shader.TileMode.CLAMP,
            )
            native.drawCircle(faceX, faceY, r, paint)

            // 3. Smoked Crystal Inner Cavity
            val dishR = r - 20f * s
            val dishClip = Path().apply { addCircle(faceX, faceY, dishR, Path.Direction.CW) }
            native.save()
            native.clipPath(dishClip)

            paint.shader = RadialGradient(
                faceX - (22f - tiltX * 26f) * s,
                faceY - (34f - tiltY * 26f) * s,
                (dishR * 1.05f).coerceAtLeast(1f),
                intArrayOf(palette.dishTint, 0xFF06070B.toInt(), 0xFF020204.toInt()),
                floatArrayOf(0f, 0.58f, 1f),
                Shader.TileMode.CLAMP,
            )
            native.drawCircle(faceX, faceY, dishR, paint)

            // Subtle internal caustic pools
            val c1x = faceX - dishR * 0.58f + tiltX * 24f * s
            val c1y = faceY + dishR * 0.52f + tiltY * 18f * s
            paint.shader = RadialGradient(
                c1x, c1y, (dishR * 0.68f).coerceAtLeast(1f),
                intArrayOf(palette.causticA, 0x00000000),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
            native.drawCircle(faceX, faceY, dishR, paint)

            val c2x = faceX + dishR * 0.58f - tiltX * 22f * s
            val c2y = faceY - dishR * 0.44f - tiltY * 18f * s
            paint.shader = RadialGradient(
                c2x, c2y, (dishR * 0.64f).coerceAtLeast(1f),
                intArrayOf(palette.causticB, 0x00000000),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
            native.drawCircle(faceX, faceY, dishR, paint)

            // Thin optical inner wall bounce
            paint.style = Paint.Style.STROKE
            paint.shader = rimShader
            paint.alpha = if (badge.unlocked) 82 else 60
            paint.strokeWidth = 6.2f * s
            native.drawCircle(faceX, faceY, dishR - 3f * s, paint)
            paint.alpha = 255

            // 4. Precision Etched Motif Suspended Inside the Glass (Zero Neon Glow)
            val strokeW = when (badge.motif) {
                MilestoneMotif.DIAL_48, MilestoneMotif.DIAL_ALT_48, MilestoneMotif.DIAL_ALT_56,
                MilestoneMotif.DIAL_DOUBLE, MilestoneMotif.DIAL_TRIPLE, MilestoneMotif.BURST16,
                -> 3.5f * s
                MilestoneMotif.WAVES4, MilestoneMotif.WAVES5, MilestoneMotif.RINGS3,
                MilestoneMotif.RINGS4, MilestoneMotif.BURST10, MilestoneMotif.BURST12,
                -> 4.4f * s
                else -> 5.4f * s
            }
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND

            // Recessed shadow under motif
            native.save()
            native.translate(0f, 2.4f * s)
            paint.shader = null
            paint.color = 0xB8000000.toInt()
            paint.strokeWidth = strokeW + 1.4f * s
            drawMilestoneMotif(native, badge.motif, faceX, faceY, s, paint)
            native.restore()

            // Frosted optical tinted etch
            paint.shader = LinearGradient(
                faceX - 80f * s, faceY - 110f * s, faceX + 80f * s, faceY + 110f * s,
                palette.etchTop, palette.etchBot, Shader.TileMode.CLAMP,
            )
            paint.alpha = if (badge.unlocked) 230 else 194
            paint.strokeWidth = strokeW
            drawMilestoneMotif(native, badge.motif, faceX, faceY, s, paint)

            // Micro glass edge catch-light on etched groove
            native.save()
            native.translate(-0.6f * s, -0.6f * s)
            paint.shader = null
            paint.color = 0x47FFFFFF
            paint.strokeWidth = strokeW * 0.26f
            drawMilestoneMotif(native, badge.motif, faceX, faceY, s, paint)
            native.restore()

            native.restore() // end dishClip
        }

        // Layer 2: Suspended SF Pro Typography Inside the Glass
        Box(
            modifier = Modifier.offset(x = textOffsetX, y = textOffsetY),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                fontFamily = SFProDisplay,
                fontWeight = FontWeight.W600,
                fontSize = fontSp,
                letterSpacing = (-0.8).sp,
                color = Color.Black.copy(alpha = 0.72f),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.offset(y = (diameterDp.value * 0.008f).dp),
            )
            Text(
                text = label,
                style = TextStyle(
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.W600,
                    fontSize = fontSp,
                    letterSpacing = (-0.8).sp,
                    brush = Brush.verticalGradient(
                        0.0f to palette.textTop,
                        0.52f to palette.textBot,
                        1.0f to palette.textEnd,
                    ),
                ),
                maxLines = 1,
                softWrap = false,
            )
        }

        // Layer 3: Liquid-Glass Meniscus Dome Reflection & Wet-Glass Rim Catch-Lights (Over Text)
        Canvas(Modifier.fillMaxSize()) {
            val dim = size.minDimension
            val s = dim / 440f
            val native = drawContext.canvas.nativeCanvas
            val faceX = (228f + tiltX * 5f) * s
            val faceY = (220f + tiltY * 5f) * s
            val r = 182f * s
            val dishR = r - 20f * s
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)

            val dishClip = Path().apply { addCircle(faceX, faceY, dishR, Path.Direction.CW) }
            native.save()
            native.clipPath(dishClip)

            // Curved upper liquid meniscus reflection
            val domeX = faceX - (18f - tiltX * 42f) * s
            val domeY = faceY - (82f - tiltY * 36f) * s
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(
                domeX, domeY - 72f * s, domeX + 20f * s, domeY + 76f * s,
                intArrayOf(0x38FFFFFF, 0x0FFFFFFF, 0x03FFFFFF, 0x00FFFFFF),
                floatArrayOf(0.0f, 0.38f, 0.75f, 1.0f),
                Shader.TileMode.CLAMP,
            )
            native.save()
            native.rotate(-10f + tiltX * 8f, domeX, domeY)
            native.drawOval(
                domeX - dishR * 0.78f,
                domeY - dishR * 0.44f,
                domeX + dishR * 0.78f,
                domeY + dishR * 0.44f,
                paint,
            )
            native.restore()

            // Secondary bottom-right crystal bounce
            val bx = faceX + (46f - tiltX * 34f) * s
            val by = faceY + (114f - tiltY * 24f) * s
            paint.shader = RadialGradient(
                bx, by, (68f * s).coerceAtLeast(1f),
                intArrayOf(0x24FFFFFF, 0x00FFFFFF),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
            native.drawCircle(bx, by, 68f * s, paint)

            // Sharp frosted inner lip bevel
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.color = 0x42FFFFFF
            paint.strokeWidth = 1.6f * s
            native.drawCircle(faceX, faceY, dishR - 0.8f * s, paint)

            native.restore()

            // Wet-glass outer specular rim streaks
            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.ROUND
            val specR = r - 3.5f * s

            paint.shader = LinearGradient(
                faceX - r, faceY - r, faceX + r * 0.4f, faceY - r * 0.4f,
                intArrayOf(0x00FFFFFF, 0xEBFFFFFF.toInt(), 0xBFFFFFFF.toInt(), 0x00FFFFFF),
                floatArrayOf(0f, 0.35f, 0.70f, 1f),
                Shader.TileMode.CLAMP,
            )
            paint.strokeWidth = 3.2f * s
            native.drawArc(
                faceX - specR, faceY - specR, faceX + specR, faceY + specR,
                -144f + tiltX * 12f, 97f, false, paint,
            )

            paint.shader = LinearGradient(
                faceX, faceY + r, faceX + r, faceY,
                intArrayOf(0x00FFFFFF, 0xB8FFFFFF.toInt(), 0x00FFFFFF),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
            paint.strokeWidth = 2.6f * s
            native.drawArc(
                faceX - specR, faceY - specR, faceX + specR, faceY + specR,
                25f - tiltX * 10f, 72f, false, paint,
            )

            // Outer glass hairline
            paint.shader = null
            paint.color = 0x38FFFFFF
            paint.strokeWidth = 1.2f * s
            native.drawCircle(faceX, faceY, r - 0.6f * s, paint)
        }
    }
}

private fun drawMilestoneMotif(
    canvas: android.graphics.Canvas,
    motif: MilestoneMotif,
    cx: Float,
    cy: Float,
    s: Float,
    paint: Paint,
) {
    when (motif) {
        MilestoneMotif.STAR4 -> drawConcaveStar(canvas, cx, cy, 4, 124f * s, 46f * s, paint)
        MilestoneMotif.STAR6 -> drawConcaveStar(canvas, cx, cy, 6, 120f * s, 76f * s, paint)
        MilestoneMotif.STAR8 -> drawConcaveStar(canvas, cx, cy, 8, 122f * s, 86f * s, paint)
        MilestoneMotif.BURST10 -> drawSharpBurst(canvas, cx, cy, 10, 126f * s, 62f * s, 174f * s, 62f * s, s, paint)
        MilestoneMotif.BURST12 -> drawSharpBurst(canvas, cx, cy, 12, 128f * s, 60f * s, 178f * s, 62f * s, s, paint)
        MilestoneMotif.BURST16 -> drawSharpBurst(canvas, cx, cy, 16, 130f * s, 56f * s, 178f * s, 62f * s, s, paint)
        MilestoneMotif.WAVES2 -> drawQuadrantWaves(canvas, cx, cy, 2, s, paint)
        MilestoneMotif.WAVES3 -> drawQuadrantWaves(canvas, cx, cy, 3, s, paint)
        MilestoneMotif.WAVES4 -> drawQuadrantWaves(canvas, cx, cy, 4, s, paint)
        MilestoneMotif.WAVES5 -> drawQuadrantWaves(canvas, cx, cy, 5, s, paint)
        MilestoneMotif.RINGS2 -> drawConcentricRings(canvas, cx, cy, 2, 0f, 0f, s, paint)
        MilestoneMotif.RINGS3 -> drawConcentricRings(canvas, cx, cy, 3, 170f * s, 58f * s, s, paint)
        MilestoneMotif.RINGS4 -> drawConcentricRings(canvas, cx, cy, 4, 184f * s, 58f * s, s, paint)
        MilestoneMotif.DIAL_SPARSE -> drawStaggeredDial(canvas, cx, cy, listOf(106f * s to 124f * s), 12, 0.0f, paint)
        MilestoneMotif.DIAL_24 -> drawStaggeredDial(canvas, cx, cy, listOf(98f * s to 124f * s), 24, 0.0f, paint)
        MilestoneMotif.DIAL_48 -> drawStaggeredDial(canvas, cx, cy, listOf(96f * s to 124f * s), 48, 0.0f, paint)
        MilestoneMotif.DIAL_ALT_48 -> drawAlternatingDial(canvas, cx, cy, 48, s, paint)
        MilestoneMotif.DIAL_ALT_56 -> drawAlternatingDial(canvas, cx, cy, 56, s, paint)
        MilestoneMotif.DIAL_DOUBLE -> drawStaggeredDial(
            canvas, cx, cy,
            listOf(66f * s to 90f * s, 96f * s to 124f * s),
            36, 0.28f, paint,
        )
        MilestoneMotif.DIAL_TRIPLE -> drawStaggeredDial(
            canvas, cx, cy,
            listOf(58f * s to 76f * s, 82f * s to 101f * s, 107f * s to 128f * s),
            44, 0.28f, paint,
        )
    }
}

private fun drawConcaveStar(
    canvas: android.graphics.Canvas,
    cx: Float,
    cy: Float,
    points: Int,
    rOuter: Float,
    rInner: Float,
    paint: Paint,
) {
    val path = Path()
    val step = (PI / points).toFloat()
    for (i in 0 until points) {
        val a0 = (-PI / 2.0).toFloat() + i * 2f * step
        val aMid = a0 + step
        val a1 = a0 + 2f * step
        val x0 = cx + cos(a0) * rOuter
        val y0 = cy + sin(a0) * rOuter
        val xm = cx + cos(aMid) * rInner
        val ym = cy + sin(aMid) * rInner
        val x1 = cx + cos(a1) * rOuter
        val y1 = cy + sin(a1) * rOuter
        if (i == 0) path.moveTo(x0, y0)
        path.quadTo(xm, ym, x1, y1)
    }
    path.close()
    canvas.drawPath(path, paint)
}

private fun drawSharpBurst(
    canvas: android.graphics.Canvas,
    cx: Float,
    cy: Float,
    points: Int,
    rOuter: Float,
    rInner: Float,
    maskW: Float,
    maskH: Float,
    s: Float,
    paint: Paint,
) {
    val mask = Path().apply {
        fillType = Path.FillType.EVEN_ODD
        addRect(cx - 170f * s, cy - 170f * s, cx + 170f * s, cy + 170f * s, Path.Direction.CW)
        addRect(cx - maskW * 0.5f, cy - maskH * 0.5f, cx + maskW * 0.5f, cy + maskH * 0.5f, Path.Direction.CW)
    }
    val burst = Path()
    val total = points * 2
    for (i in 0 until total) {
        val a = (-PI / 2.0 + i * PI / points).toFloat()
        val rad = if (i % 2 == 0) rOuter else rInner
        val x = cx + cos(a) * rad
        val y = cy + sin(a) * rad
        if (i == 0) burst.moveTo(x, y) else burst.lineTo(x, y)
    }
    burst.close()
    canvas.save()
    canvas.clipPath(mask)
    canvas.drawPath(burst, paint)
    canvas.restore()
}

private fun drawQuadrantWaves(
    canvas: android.graphics.Canvas,
    cx: Float,
    cy: Float,
    count: Int,
    s: Float,
    paint: Paint,
) {
    val startR = 126f * s
    val step = (if (count >= 5) 16f else if (count == 4) 19f else 23f) * s
    for (i in 0 until count) {
        val r = startR - i * step
        canvas.drawArc(cx - r, cy - r, cx + r, cy + r, -86.4f, 75.6f, false, paint)
        canvas.drawArc(cx - r, cy - r, cx + r, cy + r, 93.6f, 75.6f, false, paint)
    }
}

private fun drawConcentricRings(
    canvas: android.graphics.Canvas,
    cx: Float,
    cy: Float,
    count: Int,
    maskW: Float,
    maskH: Float,
    s: Float,
    paint: Paint,
) {
    canvas.save()
    if (maskW > 0f) {
        val mask = Path().apply {
            fillType = Path.FillType.EVEN_ODD
            addRect(cx - 170f * s, cy - 170f * s, cx + 170f * s, cy + 170f * s, Path.Direction.CW)
            addRect(cx - maskW * 0.5f, cy - maskH * 0.5f, cx + maskW * 0.5f, cy + maskH * 0.5f, Path.Direction.CW)
        }
        canvas.clipPath(mask)
    }
    val startR = 128f * s
    val step = (if (count >= 4) 17f else if (count == 3) 21f else 25f) * s
    for (i in 0 until count) {
        canvas.drawCircle(cx, cy, startR - i * step, paint)
    }
    canvas.restore()
}

private fun drawAlternatingDial(
    canvas: android.graphics.Canvas,
    cx: Float,
    cy: Float,
    count: Int,
    s: Float,
    paint: Paint,
) {
    for (i in 0 until count) {
        val a = (i.toDouble() / count.toDouble() * 2.0 * PI - PI / 2.0).toFloat()
        if (abs(sin(a)) < 0.24f) continue
        val isLong = i % 2 == 0
        val rIn = (if (isLong) 74f else 92f) * s
        val rOut = (if (isLong) 125f else 123f) * s
        canvas.drawLine(
            cx + cos(a) * rIn, cy + sin(a) * rIn,
            cx + cos(a) * rOut, cy + sin(a) * rOut,
            paint,
        )
    }
}

private fun drawStaggeredDial(
    canvas: android.graphics.Canvas,
    cx: Float,
    cy: Float,
    rings: List<Pair<Float, Float>>,
    countPerRing: Int,
    minSinY: Float,
    paint: Paint,
) {
    rings.forEachIndexed { ringIdx, (rIn, rOut) ->
        val offset = (ringIdx % 2) * (PI / countPerRing).toFloat()
        for (i in 0 until countPerRing) {
            val a = (i.toDouble() / countPerRing.toDouble() * 2.0 * PI - PI / 2.0).toFloat() + offset
            if (abs(sin(a)) < minSinY) continue
            canvas.drawLine(
                cx + cos(a) * rIn, cy + sin(a) * rIn,
                cx + cos(a) * rOut, cy + sin(a) * rOut,
                paint,
            )
        }
    }
}
