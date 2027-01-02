package com.music.bitchord.ui.replay

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.Image
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sin
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import com.music.bitchord.data.stats.ReplayPeriod
import androidx.compose.foundation.lazy.grid.rememberLazyGridState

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
    val wallBase: IntArray,
    val wallTopLeftHi: Int,
    val wallTopLeftMid: Int,
    val wallMidShadow: Int,
    val wallBotLeftCore: Int,
    val wallBotLeftMid: Int,
    val wallBotAccent: Int,
    val wallBotRightCore: Int,
    val wallBotRightMid: Int,
    val wallMidRightCore: Int,
    val wallMidRightMid: Int,
    val wallTopRightCore: Int,
    val wallTopRightMid: Int,
    val bezelBase: IntArray,
    val bezelChannelDark: Int,
    val bezelLeftCore: Int,
    val bezelTopArc: Int,
    val bezelRightCrescent: IntArray,
    val bezelRightRibbon: Int,
    val bezelRightMid: IntArray,
    val bezelRightMidRibbon: Int,
    val bezelPocketDark: Int,
    val bezelBotLeftGlow: Int,
    val innerRing: IntArray,
    val faceTopSheen: Int,
    val faceTopSheenMid: Int,
    val faceBotSheen: Int,
    val faceRightBleed: Int,
    val faceRightBleedMid: Int,
    val starAmbient: Int,
    val motifBloomWide: Int,
    val motifBloomTight: Int,
    val motifDepthEdge: Int,
    val motifStroke: IntArray,
    val motifHi: IntArray,
    val numGlowWide: Int,
    val numGlowTight: Int,
    val numFill: IntArray,
    val numRim: IntArray,
    val flareCore: Int,
    val flareMid: Int,
    val haloColor: Int,
    val backInk: Int,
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
    wallBase = intArrayOf(0xFF565862.toInt(), 0xFF34363E.toInt(), 0xFF18191E.toInt(), 0xFF4B4D57.toInt(), 0xFF5E616C.toInt()),
    wallTopLeftHi = 0xFFD4D7E2.toInt(),
    wallTopLeftMid = 0xFF7C808E.toInt(),
    wallMidShadow = 0xFF0E0F14.toInt(),
    wallBotLeftCore = 0xFFF4F5FA.toInt(),
    wallBotLeftMid = 0xFFA6A9B6.toInt(),
    wallBotAccent = 0xFF545864.toInt(),
    wallBotRightCore = 0xFFD8DCE6.toInt(),
    wallBotRightMid = 0xFF707482.toInt(),
    wallMidRightCore = 0xFFE2E4EC.toInt(),
    wallMidRightMid = 0xFF848896.toInt(),
    wallTopRightCore = 0xFFF2F3F8.toInt(),
    wallTopRightMid = 0xFF9498A6.toInt(),
    bezelBase = intArrayOf(0xFF646772.toInt(), 0xFF3A3C44.toInt(), 0xFF222329.toInt(), 0xFF18191E.toInt(), 0xFF444650.toInt()),
    bezelChannelDark = 0xFF141519.toInt(),
    bezelLeftCore = 0xFF32343C.toInt(),
    bezelTopArc = 0xFF5A5D68.toInt(),
    bezelRightCrescent = intArrayOf(0x00444854, 0xCC8A8E9C.toInt(), 0xE6CFD2DC.toInt(), 0xCC9A9EAE.toInt(), 0x00646874),
    bezelRightRibbon = 0xFFECEEF4.toInt(),
    bezelRightMid = intArrayOf(0x00525662, 0xCCA8ACB8.toInt(), 0xCC8E92A0.toInt(), 0x00484C58),
    bezelRightMidRibbon = 0xFFF2F4FA.toInt(),
    bezelPocketDark = 0xFF121318.toInt(),
    bezelBotLeftGlow = 0xFFB8BCC8.toInt(),
    innerRing = intArrayOf(0xFFEAECEF.toInt(), 0xFF9E9FA8.toInt(), 0xFF4A4B52.toInt(), 0xFF6A6C76.toInt(), 0xFFD8DAE2.toInt(), 0xFF8C909C.toInt()),
    faceTopSheen = 0xFF1B2028.toInt(),
    faceTopSheenMid = 0xFF11141A.toInt(),
    faceBotSheen = 0xFF191920.toInt(),
    faceRightBleed = 0xFF6E7482.toInt(),
    faceRightBleedMid = 0xFF252832.toInt(),
    starAmbient = 0xFF5A5E6A.toInt(),
    motifBloomWide = 0xFF727684.toInt(),
    motifBloomTight = 0xFF989CA8.toInt(),
    motifDepthEdge = 0xFF1F2026.toInt(),
    motifStroke = intArrayOf(0xFF808490.toInt(), 0xFFA2A6B2.toInt(), 0xFFC2C5D0.toInt(), 0xFF9094A0.toInt()),
    motifHi = intArrayOf(0xFFC8CCD6.toInt(), 0xFFF0F2F7.toInt(), 0xFFD4D7E0.toInt(), 0xFFA4A8B4.toInt()),
    numGlowWide = 0xFF6C707E.toInt(),
    numGlowTight = 0xFF9EA2AE.toInt(),
    numFill = intArrayOf(0xFF969AA6.toInt(), 0xFFC6C9D4.toInt(), 0xFFE6E8F0.toInt(), 0xFFB8BCC8.toInt(), 0xFF8C909C.toInt()),
    numRim = intArrayOf(0xFFD2D5DF.toInt(), 0xFFF4F6FA.toInt(), 0xFFA2A6B2.toInt()),
    flareCore = 0xFFE4E6EE.toInt(),
    flareMid = 0xFF9C9FA8.toInt(),
    haloColor = 0xFF565A66.toInt(),
    backInk = 0xFF9E9FA8.toInt(),
)

// Exact Apple Music 3D Crystal Violet/Cobalt/Aqua Palette (matched from milestone-badge-v3)
private val GLASS_VIOLET_MAGENTA = LiquidGlassPalette(
    wallBase = intArrayOf(0xFF35A6FF.toInt(), 0xFF2754D8.toInt(), 0xFF191B68.toInt(), 0xFF6B44E0.toInt(), 0xFF38A6FF.toInt()),
    wallTopLeftHi = 0xFF62D2FF.toInt(),
    wallTopLeftMid = 0xFF2D88FF.toInt(),
    wallMidShadow = 0xFF0B0E3E.toInt(),
    wallBotLeftCore = 0xFFFFF2FF.toInt(),
    wallBotLeftMid = 0xFFF6C2FF.toInt(),
    wallBotAccent = 0xFF3A74FF.toInt(),
    wallBotRightCore = 0xFF7CE8FF.toInt(),
    wallBotRightMid = 0xFF1DA2FF.toInt(),
    wallMidRightCore = 0xFFE4B2FF.toInt(),
    wallMidRightMid = 0xFF945EFF.toInt(),
    wallTopRightCore = 0xFFFFF0FF.toInt(),
    wallTopRightMid = 0xFFB480FF.toInt(),
    bezelBase = intArrayOf(0xFF8B4CF0.toInt(), 0xFF5622C8.toInt(), 0xFF34138A.toInt(), 0xFF221368.toInt(), 0xFF4E2EC8.toInt()),
    bezelChannelDark = 0xFF180A4E.toInt(),
    bezelLeftCore = 0xFF3C1394.toInt(),
    bezelTopArc = 0xFF3D38E8.toInt(),
    bezelRightCrescent = intArrayOf(0x002260FF, 0xF21D96FF.toInt(), 0xFF5CD8FF.toInt(), 0xF296E4FF.toInt(), 0x00D4B8FF),
    bezelRightRibbon = 0xFFB6F2FF.toInt(),
    bezelRightMid = intArrayOf(0x007A42E8, 0xF5D89EFF.toInt(), 0xEBB888FF.toInt(), 0x003868FF),
    bezelRightMidRibbon = 0xFFF0D4FF.toInt(),
    bezelPocketDark = 0xFF121444.toInt(),
    bezelBotLeftGlow = 0xFFCAA2FF.toInt(),
    innerRing = intArrayOf(0xFFFFE8FF.toInt(), 0xFFB986FF.toInt(), 0xFF582ED0.toInt(), 0xFF7048E8.toInt(), 0xFFE4C6FF.toInt(), 0xFF9A88FF.toInt()),
    faceTopSheen = 0xFF0D3B5C.toInt(),
    faceTopSheenMid = 0xFF09243D.toInt(),
    faceBotSheen = 0xFF211330.toInt(),
    faceRightBleed = 0xFF1CA0FF.toInt(),
    faceRightBleedMid = 0xFF073274.toInt(),
    starAmbient = 0xFF7C20E8.toInt(),
    motifBloomWide = 0xFF8A20F8.toInt(),
    motifBloomTight = 0xFFB634FF.toInt(),
    motifDepthEdge = 0xFF340A72.toInt(),
    motifStroke = intArrayOf(0xFF7A46EE.toInt(), 0xFF9E36FA.toInt(), 0xFFC236FF.toInt(), 0xFFA420F5.toInt()),
    motifHi = intArrayOf(0xFFC2A4FF.toInt(), 0xFFF2C4FF.toInt(), 0xFFE090FF.toInt(), 0xFFB858FF.toInt()),
    numGlowWide = 0xFFA828FF.toInt(),
    numGlowTight = 0xFFD052FF.toInt(),
    numFill = intArrayOf(0xFF9F42F0.toInt(), 0xFFD27AFF.toInt(), 0xFFF2B8FF.toInt(), 0xFFE870FF.toInt(), 0xFFCF36FF.toInt()),
    numRim = intArrayOf(0xFFD8A8FF.toInt(), 0xFFFFE4FF.toInt(), 0xFFD868FF.toInt()),
    flareCore = 0xFFFFE6FF.toInt(),
    flareMid = 0xFFCF88FF.toInt(),
    haloColor = 0xFF4F22E8.toInt(),
    backInk = 0xFFC8B6FF.toInt(),
)

private val GLASS_COBALT = LiquidGlassPalette(
    wallBase = intArrayOf(0xFF46DCFF.toInt(), 0xFF2464F2.toInt(), 0xFF0E1B5E.toInt(), 0xFF4C5AF4.toInt(), 0xFF3CC8FF.toInt()),
    wallTopLeftHi = 0xFF88F4FF.toInt(),
    wallTopLeftMid = 0xFF2DA2FF.toInt(),
    wallMidShadow = 0xFF081038.toInt(),
    wallBotLeftCore = 0xFFE8F6FF.toInt(),
    wallBotLeftMid = 0xFF8EC8FF.toInt(),
    wallBotAccent = 0xFF2858F8.toInt(),
    wallBotRightCore = 0xFF7CF4FF.toInt(),
    wallBotRightMid = 0xFF1AA4FF.toInt(),
    wallMidRightCore = 0xFF9CC2FF.toInt(),
    wallMidRightMid = 0xFF4E6CF8.toInt(),
    wallTopRightCore = 0xFFEBF8FF.toInt(),
    wallTopRightMid = 0xFF72A8FF.toInt(),
    bezelBase = intArrayOf(0xFF4C72F5.toInt(), 0xFF2440C8.toInt(), 0xFF122276.toInt(), 0xFF0C1854.toInt(), 0xFF3052D6.toInt()),
    bezelChannelDark = 0xFF0A1444.toInt(),
    bezelLeftCore = 0xFF183094.toInt(),
    bezelTopArc = 0xFF2484F5.toInt(),
    bezelRightCrescent = intArrayOf(0x001858FF, 0xF222A4FF.toInt(), 0xFF72ECFF.toInt(), 0xF2B2F6FF.toInt(), 0x0088C2FF),
    bezelRightRibbon = 0xFFD6FAFF.toInt(),
    bezelRightMid = intArrayOf(0x003456E8, 0xF596BEFF.toInt(), 0xEB6E94FF.toInt(), 0x002460FF),
    bezelRightMidRibbon = 0xFFE4F0FF.toInt(),
    bezelPocketDark = 0xFF0A143C.toInt(),
    bezelBotLeftGlow = 0xFF8EC2FF.toInt(),
    innerRing = intArrayOf(0xFFE6F6FF.toInt(), 0xFF7EB6FF.toInt(), 0xFF2E54D8.toInt(), 0xFF4678F0.toInt(), 0xFFC2E8FF.toInt(), 0xFF6CA4FF.toInt()),
    faceTopSheen = 0xFF0B3860.toInt(),
    faceTopSheenMid = 0xFF082240.toInt(),
    faceBotSheen = 0xFF101936.toInt(),
    faceRightBleed = 0xFF24B4FF.toInt(),
    faceRightBleedMid = 0xFF07347A.toInt(),
    starAmbient = 0xFF2E68F5.toInt(),
    motifBloomWide = 0xFF2A62F8.toInt(),
    motifBloomTight = 0xFF4C9EFF.toInt(),
    motifDepthEdge = 0xFF0E206E.toInt(),
    motifStroke = intArrayOf(0xFF3E6EF5.toInt(), 0xFF46A2FF.toInt(), 0xFF72D4FF.toInt(), 0xFF4278F8.toInt()),
    motifHi = intArrayOf(0xFFA8D6FF.toInt(), 0xFFE2F6FF.toInt(), 0xFF9CD8FF.toInt(), 0xFF6CA2FF.toInt()),
    numGlowWide = 0xFF3474FF.toInt(),
    numGlowTight = 0xFF62B8FF.toInt(),
    numFill = intArrayOf(0xFF4C7CF8.toInt(), 0xFF78C2FF.toInt(), 0xFFD8F4FF.toInt(), 0xFF82CCFF.toInt(), 0xFF4A86FF.toInt()),
    numRim = intArrayOf(0xFFAED8FF.toInt(), 0xFFEBF8FF.toInt(), 0xFF72B0FF.toInt()),
    flareCore = 0xFFE6F8FF.toInt(),
    flareMid = 0xFF7AC8FF.toInt(),
    haloColor = 0xFF265CE8.toInt(),
    backInk = 0xFFAED4FF.toInt(),
)

private val GLASS_CYAN_MINT = LiquidGlassPalette(
    wallBase = intArrayOf(0xFF5AFCE0.toInt(), 0xFF24B8E8.toInt(), 0xFF0E2852.toInt(), 0xFF3E78F2.toInt(), 0xFF52F4DC.toInt()),
    wallTopLeftHi = 0xFFA4FFF0.toInt(),
    wallTopLeftMid = 0xFF34D4EE.toInt(),
    wallMidShadow = 0xFF081B34.toInt(),
    wallBotLeftCore = 0xFFE8FFF8.toInt(),
    wallBotLeftMid = 0xFF8CF8E4.toInt(),
    wallBotAccent = 0xFF2896F2.toInt(),
    wallBotRightCore = 0xFF90FFE8.toInt(),
    wallBotRightMid = 0xFF22D4C8.toInt(),
    wallMidRightCore = 0xFFA2E8FF.toInt(),
    wallMidRightMid = 0xFF4EA6F8.toInt(),
    wallTopRightCore = 0xFFE8FFFC.toInt(),
    wallTopRightMid = 0xFF76E4F0.toInt(),
    bezelBase = intArrayOf(0xFF3AC8C0.toInt(), 0xFF1A78A8.toInt(), 0xFF0F3666.toInt(), 0xFF0B2246.toInt(), 0xFF2484B8.toInt()),
    bezelChannelDark = 0xFF081E38.toInt(),
    bezelLeftCore = 0xFF144E78.toInt(),
    bezelTopArc = 0xFF28B8DE.toInt(),
    bezelRightCrescent = intArrayOf(0x001888CC, 0xF22ADCA8.toInt(), 0xFF7CFCE4.toInt(), 0xF2BAFFF2.toInt(), 0x0078D8FF),
    bezelRightRibbon = 0xFFD8FFF8.toInt(),
    bezelRightMid = intArrayOf(0x002688C8, 0xF58EE8FF.toInt(), 0xEB5EC2F8.toInt(), 0x002468CC),
    bezelRightMidRibbon = 0xFFE4FAFF.toInt(),
    bezelPocketDark = 0xFF092036.toInt(),
    bezelBotLeftGlow = 0xFF8CF2E6.toInt(),
    innerRing = intArrayOf(0xFFE6FFFA.toInt(), 0xFF7EECE0.toInt(), 0xFF2684B8.toInt(), 0xFF3EB4D8.toInt(), 0xFFC2FAF4.toInt(), 0xFF66CAE8.toInt()),
    faceTopSheen = 0xFF0A4248.toInt(),
    faceTopSheenMid = 0xFF082834.toInt(),
    faceBotSheen = 0xFF0E2034.toInt(),
    faceRightBleed = 0xFF34ECC8.toInt(),
    faceRightBleedMid = 0xFF084256.toInt(),
    starAmbient = 0xFF24B8CC.toInt(),
    motifBloomWide = 0xFF22B8C8.toInt(),
    motifBloomTight = 0xFF4CECD4.toInt(),
    motifDepthEdge = 0xFF0A3444.toInt(),
    motifStroke = intArrayOf(0xFF3498F2.toInt(), 0xFF38D4D8.toInt(), 0xFF6CFCE0.toInt(), 0xFF34B8DC.toInt()),
    motifHi = intArrayOf(0xFFA2F4EE.toInt(), 0xFFE4FFFA.toInt(), 0xFF9CF2F8.toInt(), 0xFF6AC6E8.toInt()),
    numGlowWide = 0xFF28C2CC.toInt(),
    numGlowTight = 0xFF5CEEE0.toInt(),
    numFill = intArrayOf(0xFF46A8F0.toInt(), 0xFF6EE6DC.toInt(), 0xFFD8FFF8.toInt(), 0xFF7CEAE6.toInt(), 0xFF3EBAD8.toInt()),
    numRim = intArrayOf(0xFFA8F6EE.toInt(), 0xFFE8FFFC.toInt(), 0xFF6CD6D8.toInt()),
    flareCore = 0xFFE6FFFC.toInt(),
    flareMid = 0xFF74ECD8.toInt(),
    haloColor = 0xFF1FA6B8.toInt(),
    backInk = 0xFFA2F0E8.toInt(),
)

private val GLASS_EMERALD_CYAN = LiquidGlassPalette(
    wallBase = intArrayOf(0xFF6AF29E.toInt(), 0xFF20B87C.toInt(), 0xFF0B2E28.toInt(), 0xFF28B4CC.toInt(), 0xFF4CE8A0.toInt()),
    wallTopLeftHi = 0xFFC2FFCA.toInt(),
    wallTopLeftMid = 0xFF34DC8C.toInt(),
    wallMidShadow = 0xFF071E18.toInt(),
    wallBotLeftCore = 0xFFEBFFF0.toInt(),
    wallBotLeftMid = 0xFF98F6B8.toInt(),
    wallBotAccent = 0xFF22B496.toInt(),
    wallBotRightCore = 0xFF8CF4FF.toInt(),
    wallBotRightMid = 0xFF22C4D8.toInt(),
    wallMidRightCore = 0xFFA0F8D0.toInt(),
    wallMidRightMid = 0xFF38CE98.toInt(),
    wallTopRightCore = 0xFFEFFFF4.toInt(),
    wallTopRightMid = 0xFF7AE8B8.toInt(),
    bezelBase = intArrayOf(0xFF34C484.toInt(), 0xFF167A5A.toInt(), 0xFF0C3C34.toInt(), 0xFF082624.toInt(), 0xFF1E8474.toInt()),
    bezelChannelDark = 0xFF07221C.toInt(),
    bezelLeftCore = 0xFF12543E.toInt(),
    bezelTopArc = 0xFF2CC87C.toInt(),
    bezelRightCrescent = intArrayOf(0x00168898, 0xF224CAD8.toInt(), 0xFF7CF4F0.toInt(), 0xF2C0FFF6.toInt(), 0x006CE0B0),
    bezelRightRibbon = 0xFFDCFFF8.toInt(),
    bezelRightMid = intArrayOf(0x00249674, 0xF58AF6B8.toInt(), 0xEB52D8A0.toInt(), 0x001A7478),
    bezelRightMidRibbon = 0xFFE4FFF0.toInt(),
    bezelPocketDark = 0xFF07221C.toInt(),
    bezelBotLeftGlow = 0xFF96F2BA.toInt(),
    innerRing = intArrayOf(0xFFE8FFF0.toInt(), 0xFF7CE8A8.toInt(), 0xFF208468.toInt(), 0xFF34B8A8.toInt(), 0xFFC2FCE2.toInt(), 0xFF5ED4AC.toInt()),
    faceTopSheen = 0xFF0B4036.toInt(),
    faceTopSheenMid = 0xFF082824.toInt(),
    faceBotSheen = 0xFF0B241E.toInt(),
    faceRightBleed = 0xFF34DCE0.toInt(),
    faceRightBleedMid = 0xFF084244.toInt(),
    starAmbient = 0xFF24BC88.toInt(),
    motifBloomWide = 0xFF20B87C.toInt(),
    motifBloomTight = 0xFF4AE8A4.toInt(),
    motifDepthEdge = 0xFF083424.toInt(),
    motifStroke = intArrayOf(0xFF32C87E.toInt(), 0xFF3CE0AC.toInt(), 0xFF6EF4D4.toInt(), 0xFF2EC49E.toInt()),
    motifHi = intArrayOf(0xFFA2F8CC.toInt(), 0xFFE6FFF4.toInt(), 0xFF9CF2E4.toInt(), 0xFF62D4A8.toInt()),
    numGlowWide = 0xFF24C086.toInt(),
    numGlowTight = 0xFF56ECA8.toInt(),
    numFill = intArrayOf(0xFF3CD08C.toInt(), 0xFF6CEAB8.toInt(), 0xFFD8FFF0.toInt(), 0xFF76ECE0.toInt(), 0xFF38C8B0.toInt()),
    numRim = intArrayOf(0xFFA6F8D0.toInt(), 0xFFE8FFF6.toInt(), 0xFF66D8B4.toInt()),
    flareCore = 0xFFE8FFF4.toInt(),
    flareMid = 0xFF72ECAC.toInt(),
    haloColor = 0xFF1CA674.toInt(),
    backInk = 0xFFA2F2CC.toInt(),
)

private val GLASS_EMERALD_GOLD = LiquidGlassPalette(
    wallBase = intArrayOf(0xFFB8F05C.toInt(), 0xFF5CC438.toInt(), 0xFF1A2E0E.toInt(), 0xFFC8A824.toInt(), 0xFF9AE04A.toInt()),
    wallTopLeftHi = 0xFFF2FF9E.toInt(),
    wallTopLeftMid = 0xFF7EE048.toInt(),
    wallMidShadow = 0xFF101E08.toInt(),
    wallBotLeftCore = 0xFFFCFFE4.toInt(),
    wallBotLeftMid = 0xFFDCF28C.toInt(),
    wallBotAccent = 0xFF8CC42A.toInt(),
    wallBotRightCore = 0xFFFFEA8A.toInt(),
    wallBotRightMid = 0xFFE0B424.toInt(),
    wallMidRightCore = 0xFFD4FA96.toInt(),
    wallMidRightMid = 0xFF82D648.toInt(),
    wallTopRightCore = 0xFFFDFFEA.toInt(),
    wallTopRightMid = 0xFFB8E86C.toInt(),
    bezelBase = intArrayOf(0xFF88C83C.toInt(), 0xFF4A7E1E.toInt(), 0xFF243C0E.toInt(), 0xFF18280A.toInt(), 0xFF6A8C1E.toInt()),
    bezelChannelDark = 0xFF142208.toInt(),
    bezelLeftCore = 0xFF325614.toInt(),
    bezelTopArc = 0xFF78CC32.toInt(),
    bezelRightCrescent = intArrayOf(0x00886814, 0xF2D8B228.toInt(), 0xFFFCE672.toInt(), 0xF2FFF6B6.toInt(), 0x00A8D848),
    bezelRightRibbon = 0xFFFFFAD2.toInt(),
    bezelRightMid = intArrayOf(0x004A8824, 0xF5B6F27C.toInt(), 0xEB84D64A.toInt(), 0x0078841E),
    bezelRightMidRibbon = 0xFFF0FFD8.toInt(),
    bezelPocketDark = 0xFF142208.toInt(),
    bezelBotLeftGlow = 0xFFD2F288.toInt(),
    innerRing = intArrayOf(0xFFF6FFE0.toInt(), 0xFFAEE668.toInt(), 0xFF4E8220.toInt(), 0xFF9CB428.toInt(), 0xFFECF8A8.toInt(), 0xFF84CC46.toInt()),
    faceTopSheen = 0xFF1D3B14.toInt(),
    faceTopSheenMid = 0xFF12240C.toInt(),
    faceBotSheen = 0xFF24240D.toInt(),
    faceRightBleed = 0xFFE6C834.toInt(),
    faceRightBleedMid = 0xFF42380A.toInt(),
    starAmbient = 0xFF72B828.toInt(),
    motifBloomWide = 0xFF68BA26.toInt(),
    motifBloomTight = 0xFF9CE64C.toInt(),
    motifDepthEdge = 0xFF20360A.toInt(),
    motifStroke = intArrayOf(0xFF6CD446.toInt(), 0xFFA6E048.toInt(), 0xFFE8D84C.toInt(), 0xFF88CC3C.toInt()),
    motifHi = intArrayOf(0xFFC8F69E.toInt(), 0xFFF8FFE0.toInt(), 0xFFEDF29E.toInt(), 0xFFA2D664.toInt()),
    numGlowWide = 0xFF74C22E.toInt(),
    numGlowTight = 0xFFB0EA5C.toInt(),
    numFill = intArrayOf(0xFF78D84C.toInt(), 0xFFB6EC68.toInt(), 0xFFF4FFD4.toInt(), 0xFFE8E46C.toInt(), 0xFF96CC3C.toInt()),
    numRim = intArrayOf(0xFFD0F8A4.toInt(), 0xFFFAFFE4.toInt(), 0xFFAFDC68.toInt()),
    flareCore = 0xFFFAFFE4.toInt(),
    flareMid = 0xFFB4EC68.toInt(),
    haloColor = 0xFF62A622.toInt(),
    backInk = 0xFFC8F09C.toInt(),
)

private val GLASS_GOLD_AMBER = LiquidGlassPalette(
    wallBase = intArrayOf(0xFFFFD85A.toInt(), 0xFFE08C18.toInt(), 0xFF3E1C06.toInt(), 0xFFCC6810.toInt(), 0xFFF5B82E.toInt()),
    wallTopLeftHi = 0xFFFFF2B0.toInt(),
    wallTopLeftMid = 0xFFF5B428.toInt(),
    wallMidShadow = 0xFF261004.toInt(),
    wallBotLeftCore = 0xFFFFF8DC.toInt(),
    wallBotLeftMid = 0xFFFFD884.toInt(),
    wallBotAccent = 0xFFD97214.toInt(),
    wallBotRightCore = 0xFFFFEA98.toInt(),
    wallBotRightMid = 0xFFF5A420.toInt(),
    wallMidRightCore = 0xFFFFDE96.toInt(),
    wallMidRightMid = 0xFFE69624.toInt(),
    wallTopRightCore = 0xFFFFF8E0.toInt(),
    wallTopRightMid = 0xFFF5C458.toInt(),
    bezelBase = intArrayOf(0xFFD68C22.toInt(), 0xFF8C480C.toInt(), 0xFF4A2006.toInt(), 0xFF301404.toInt(), 0xFF9E5610.toInt()),
    bezelChannelDark = 0xFF281104.toInt(),
    bezelLeftCore = 0xFF662A08.toInt(),
    bezelTopArc = 0xFFE69A1E.toInt(),
    bezelRightCrescent = intArrayOf(0x00A84E08, 0xF2F09C1C.toInt(), 0xFFFFD866.toInt(), 0xF2FFF0B8.toInt(), 0x00D87C18),
    bezelRightRibbon = 0xFFFFF6CE.toInt(),
    bezelRightMid = intArrayOf(0x009E4E0E, 0xF5FFD67E.toInt(), 0xEBF2A634.toInt(), 0x008C400A),
    bezelRightMidRibbon = 0xFFFFF2C8.toInt(),
    bezelPocketDark = 0xFF241004.toInt(),
    bezelBotLeftGlow = 0xFFFFD67E.toInt(),
    innerRing = intArrayOf(0xFFFFF4CC.toInt(), 0xFFF5BE4E.toInt(), 0xFF964A0E.toInt(), 0xFFC8781A.toInt(), 0xFFFFE6A0.toInt(), 0xFFE09C34.toInt()),
    faceTopSheen = 0xFF42280B.toInt(),
    faceTopSheenMid = 0xFF281808.toInt(),
    faceBotSheen = 0xFF2B1609.toInt(),
    faceRightBleed = 0xFFF5B228.toInt(),
    faceRightBleedMid = 0xFF562C08.toInt(),
    starAmbient = 0xFFD98216.toInt(),
    motifBloomWide = 0xFFD67812.toInt(),
    motifBloomTight = 0xFFF5AE2E.toInt(),
    motifDepthEdge = 0xFF441A04.toInt(),
    motifStroke = intArrayOf(0xFFE0881A.toInt(), 0xFFF5B632.toInt(), 0xFFFFD866.toInt(), 0xFFE0921E.toInt()),
    motifHi = intArrayOf(0xFFFFE096.toInt(), 0xFFFFF8DC.toInt(), 0xFFFFE294.toInt(), 0xFFE6A644.toInt()),
    numGlowWide = 0xFFDC7E14.toInt(),
    numGlowTight = 0xFFF8BA3C.toInt(),
    numFill = intArrayOf(0xFFE69622.toInt(), 0xFFFAC656.toInt(), 0xFFFFF4CC.toInt(), 0xFFFFD06A.toInt(), 0xFFE09020.toInt()),
    numRim = intArrayOf(0xFFFFE4A0.toInt(), 0xFFFFF8DE.toInt(), 0xFFEBAA48.toInt()),
    flareCore = 0xFFFFF6D8.toInt(),
    flareMid = 0xFFFFCA62.toInt(),
    haloColor = 0xFFC26E10.toInt(),
    backInk = 0xFFFFE09C.toInt(),
)

private val GLASS_ROSE_PRISM = LiquidGlassPalette(
    wallBase = intArrayOf(0xFFFF7AA2.toInt(), 0xFFD83872.toInt(), 0xFF380C24.toInt(), 0xFFA244E6.toInt(), 0xFFF26C98.toInt()),
    wallTopLeftHi = 0xFFFFC6DA.toInt(),
    wallTopLeftMid = 0xFFF0588A.toInt(),
    wallMidShadow = 0xFF240818.toInt(),
    wallBotLeftCore = 0xFFFFECF2.toInt(),
    wallBotLeftMid = 0xFFFFA8C8.toInt(),
    wallBotAccent = 0xFFC23688.toInt(),
    wallBotRightCore = 0xFFECA8FF.toInt(),
    wallBotRightMid = 0xFFC252F2.toInt(),
    wallMidRightCore = 0xFFFFB2D2.toInt(),
    wallMidRightMid = 0xFFE65C98.toInt(),
    wallTopRightCore = 0xFFFFEEF4.toInt(),
    wallTopRightMid = 0xFFF296BA.toInt(),
    bezelBase = intArrayOf(0xFFD64E84.toInt(), 0xFF8C1E50.toInt(), 0xFF4A0E2C.toInt(), 0xFF2E0A1E.toInt(), 0xFF962872.toInt()),
    bezelChannelDark = 0xFF240818.toInt(),
    bezelLeftCore = 0xFF641438.toInt(),
    bezelTopArc = 0xFFE24C84.toInt(),
    bezelRightCrescent = intArrayOf(0x008A227A, 0xF2CC52F0.toInt(), 0xFFF49EFF.toInt(), 0xF2FFD2FF.toInt(), 0x00E8689E),
    bezelRightRibbon = 0xFFFFE4FF.toInt(),
    bezelRightMid = intArrayOf(0x00A62C66, 0xF5FFA6C8.toInt(), 0xEBF26C9E.toInt(), 0x00922C80),
    bezelRightMidRibbon = 0xFFFFE0EC.toInt(),
    bezelPocketDark = 0xFF220818.toInt(),
    bezelBotLeftGlow = 0xFFFFAAC8.toInt(),
    innerRing = intArrayOf(0xFFFFE4EE.toInt(), 0xFFF58AB2.toInt(), 0xFF942258.toInt(), 0xFFC44C9A.toInt(), 0xFFFFC8DE.toInt(), 0xFFE076A8.toInt()),
    faceTopSheen = 0xFF421228.toInt(),
    faceTopSheenMid = 0xFF280B1A.toInt(),
    faceBotSheen = 0xFF260E28.toInt(),
    faceRightBleed = 0xFFDC62F2.toInt(),
    faceRightBleedMid = 0xFF4A1254.toInt(),
    starAmbient = 0xFFD63878.toInt(),
    motifBloomWide = 0xFFD43072.toInt(),
    motifBloomTight = 0xFFF5629E.toInt(),
    motifDepthEdge = 0xFF440A22.toInt(),
    motifStroke = intArrayOf(0xFFE0487E.toInt(), 0xFFF568A2.toInt(), 0xFFDF68F8.toInt(), 0xFFD8468E.toInt()),
    motifHi = intArrayOf(0xFFFFB2CC.toInt(), 0xFFFFE6F0.toInt(), 0xFFF8B8FF.toInt(), 0xFFE87CAE.toInt()),
    numGlowWide = 0xFFDC387A.toInt(),
    numGlowTight = 0xFFF86EA8.toInt(),
    numFill = intArrayOf(0xFFE8528C.toInt(), 0xFFFF8CB8.toInt(), 0xFFFFD8E8.toInt(), 0xFFF68EE8.toInt(), 0xFFD84CA6.toInt()),
    numRim = intArrayOf(0xFFFFB8D2.toInt(), 0xFFFFE8F2.toInt(), 0xFFEC84BE.toInt()),
    flareCore = 0xFFFFE6F0.toInt(),
    flareMid = 0xFFFF8EB6.toInt(),
    haloColor = 0xFFC22868.toInt(),
    backInk = 0xFFFFB8D2.toInt(),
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

private const val COIN_REST_YAW = 26f
private const val COIN_REST_PITCH = -3f

@Composable
internal fun rememberMilestones(summary: ReplaySummary?): List<MilestoneBadge> {
    var timeline by remember(summary?.period, summary?.year, summary?.month, summary?.totalMs, summary?.distinctSongs, summary?.distinctArtists) {
        mutableStateOf(MilestoneTimeline())
    }
    LaunchedEffect(summary?.period, summary?.year, summary?.month, summary?.totalMs, summary?.distinctSongs, summary?.distinctArtists) {
        if (summary == null || summary.isEmpty) {
            timeline = MilestoneTimeline()
            return@LaunchedEffect
        }
        timeline = ListeningStats.milestoneTimeline(
            period = summary.period,
            minuteTiers = MINUTE_TIER_TARGETS,
            songTiers = SONG_TIER_TARGETS,
            artistTiers = ARTIST_TIER_TARGETS,
            year = summary.year,
            month = summary.month?.let { runCatching { java.time.YearMonth.parse(it) }.getOrNull() },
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

private val DATE_FMT_SHORT: DateTimeFormatter by lazy {
    DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault())
}
private val DATE_FMT_LONG: DateTimeFormatter by lazy {
    DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.getDefault())
}

private fun formatMilestoneDate(date: LocalDate?, includeYear: Boolean = false): String {
    if (date == null) return "In Progress"
    return date.format(if (includeYear) DATE_FMT_LONG else DATE_FMT_SHORT)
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

    val coinTypeface = rememberCoinTypeface()
    val density = LocalDensity.current
    val previewPx = remember(density) { bucketThumbnailPx(with(density) { 154.dp.roundToPx() }) }
    LaunchedEffect(preview, coinTypeface, previewPx) {
        MilestoneThumbnailCache.prewarm(preview, coinTypeface, previewPx)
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
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                letterSpacing = (-0.4).sp,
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
            items(preview, key = { it.id }, contentType = { "milestone_row_item" }) { badge ->
                Column(
                    modifier = Modifier
                        .width(156.dp)
                        .clickable { onSelectBadge(badge) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CachedStaticMedallion(
                        badge = badge,
                        typeface = coinTypeface,
                        targetPx = previewPx,
                        modifier = Modifier.size(154.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = badge.category.cardTitle,
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.SemiBold,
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
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        letterSpacing = (-0.1).sp,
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
    state: ReplayState? = null,
    onPeriodChange: (ReplayPeriod) -> Unit = {},
) {
    val coinTypeface = rememberCoinTypeface()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            val density = LocalDensity.current
            val gridCellPx = remember(maxWidth, density) {
                val cellDp = ((maxWidth - 32.dp - 20.dp) / 3f).coerceAtLeast(80.dp)
                bucketThumbnailPx(with(density) { cellDp.roundToPx() })
            }
            // Pre-rasterize all gallery thumbnails off the main thread for locked 120fps scrolling
            LaunchedEffect(badges, coinTypeface, gridCellPx) {
                MilestoneThumbnailCache.prewarm(badges, coinTypeface, gridCellPx)
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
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
                        fontWeight = FontWeight.Bold,
                        fontSize = 34.sp,
                        letterSpacing = (-0.6).sp,
                        color = Color.White,
                    )
                    Spacer(Modifier.height(2.dp))
                    if (state != null) {
                        MilestonesPeriodDropdown(
                            label = periodSubtitle,
                            state = state,
                            onPeriodChange = onPeriodChange,
                        )
                    } else {
                        Text(
                            text = periodSubtitle,
                            fontFamily = SFProDisplay,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 18.sp,
                            letterSpacing = (-0.2).sp,
                            color = Color(0xFF8E8E93),
                        )
                    }
                }

                Spacer(Modifier.height(22.dp))

                val gridState = rememberLazyGridState()
                val badgeOrderKey = remember(badges) {
                    badges.joinToString(",") { "${it.id}:${it.unlocked}" }
                }
                LaunchedEffect(periodSubtitle, badgeOrderKey) {
                    gridState.scrollToItem(0)
                }

                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(26.dp),
                ) {
                    items(badges, key = { it.id }, contentType = { "milestone_grid_item" }) { badge ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectBadge(badge) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CachedStaticMedallion(
                                badge = badge,
                                typeface = coinTypeface,
                                targetPx = gridCellPx,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f),
                            )
                            Spacer(Modifier.height(9.dp))
                            Text(
                                text = if (badge.unlocked) formatMilestoneDate(badge.reachedDate) else "In Progress",
                                fontFamily = SFProDisplay,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp,
                                letterSpacing = (-0.1).sp,
                                color = Color(0xFF8E8E93),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = badge.category.shortLabel,
                                fontFamily = SFProDisplay,
                                fontWeight = FontWeight.SemiBold,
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
}

@Composable
private fun MilestonesPeriodDropdown(
    label: String,
    state: ReplayState,
    onPeriodChange: (ReplayPeriod) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val monthFmt = remember { DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()) }

    Box {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { expanded = true }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                fontFamily = SFProDisplay,
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
                letterSpacing = (-0.2).sp,
                color = Color(0xFFAEAEB2),
                maxLines = 1,
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Choose Replay period",
                tint = Color(0xFF8E8E93),
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer { rotationZ = if (expanded) 180f else 0f },
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .background(Color(0xFF171620))
                .heightIn(max = 360.dp),
        ) {
            val isAllTime = state.period == ReplayPeriod.ALL_TIME && state.selectedYear == null
            DropdownMenuItem(
                text = {
                    Text(
                        text = "All time",
                        fontFamily = SFProDisplay,
                        fontWeight = if (isAllTime) FontWeight.Bold else FontWeight.Medium,
                        color = Color.White,
                    )
                },
                trailingIcon = if (isAllTime) {
                    {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                } else null,
                onClick = {
                    expanded = false
                    state.onSelectYear(null)
                },
            )

            val isThisWeek = state.period == ReplayPeriod.THIS_WEEK
            DropdownMenuItem(
                text = {
                    Text(
                        text = "This week",
                        fontFamily = SFProDisplay,
                        fontWeight = if (isThisWeek) FontWeight.Bold else FontWeight.Medium,
                        color = Color.White,
                    )
                },
                trailingIcon = if (isThisWeek) {
                    {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                } else null,
                onClick = {
                    expanded = false
                    onPeriodChange(ReplayPeriod.THIS_WEEK)
                },
            )

            if (state.availableYears.isNotEmpty()) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                Text(
                    text = "YEARLY",
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    letterSpacing = 1.0.sp,
                    color = Color.White.copy(alpha = 0.44f),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
                state.availableYears.sortedDescending().forEach { yr ->
                    val isYr = (state.period == ReplayPeriod.ALL_TIME && state.selectedYear == yr) ||
                        (state.period == ReplayPeriod.THIS_YEAR && state.summary?.year == yr)
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = yr.toString(),
                                fontFamily = SFProDisplay,
                                fontWeight = if (isYr) FontWeight.Bold else FontWeight.Medium,
                                color = Color.White,
                            )
                        },
                        trailingIcon = if (isYr) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        } else null,
                        onClick = {
                            expanded = false
                            state.onSelectYear(yr)
                        },
                    )
                }
            }

            if (state.availableMonths.isNotEmpty()) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                Text(
                    text = "MONTHLY",
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    letterSpacing = 1.0.sp,
                    color = Color.White.copy(alpha = 0.44f),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
                state.availableMonths.sortedDescending().forEach { ym ->
                    val isMonth = state.period == ReplayPeriod.THIS_MONTH && state.selectedMonth == ym
                    val monthLabel = monthFmt.format(ym.atDay(1))
                        .replaceFirstChar { it.titlecase(Locale.getDefault()) }
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = monthLabel,
                                fontFamily = SFProDisplay,
                                fontWeight = if (isMonth) FontWeight.Bold else FontWeight.Medium,
                                color = Color.White,
                            )
                        },
                        trailingIcon = if (isMonth) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        } else null,
                        onClick = {
                            expanded = false
                            state.onSelectMonth(ym)
                        },
                    )
                }
            }
        }
    }
}

// ── Interactive True-3D Crystal Inspection & Share Dialog ───────────────────

private class CoinSpinState {
    var yaw by mutableFloatStateOf(COIN_REST_YAW)
    var pitch by mutableFloatStateOf(COIN_REST_PITCH)
    var targetYaw = COIN_REST_YAW
    var targetPitch = COIN_REST_PITCH
    var velYaw = 0f
    var velPitch = 0f
    var dragging = false
    var dragVelX = 0f
    var dragVelY = 0f
    var lastDragNs = 0L
}

@Composable
internal fun MilestoneInspectDialog(
    badge: MilestoneBadge,
    periodSubtitle: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val shareLayer = rememberGraphicsLayer()

    val spin = remember(badge.id) { CoinSpinState() }
    var sharing by remember(badge.id) { mutableStateOf(false) }

    // Smooth, weighty critically-damped spring loop for true 3D spin & return
    LaunchedEffect(badge.id) {
        var prevNs = withFrameNanos { it }
        while (true) {
            val nowNs = withFrameNanos { it }
            val dt = ((nowNs - prevNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            prevNs = nowNs

            val active = spin.dragging ||
                abs(spin.targetYaw - spin.yaw) > 0.02f ||
                abs(spin.targetPitch - spin.pitch) > 0.02f ||
                abs(spin.velYaw) > 0.05f ||
                abs(spin.velPitch) > 0.05f

            if (active) {
                val k = if (spin.dragging) 120f else 18f
                val d = if (spin.dragging) 21f else 7.6f
                spin.velYaw += ((spin.targetYaw - spin.yaw) * k - spin.velYaw * d) * dt
                spin.velPitch += ((spin.targetPitch - spin.pitch) * k - spin.velPitch * d) * dt
                spin.yaw += spin.velYaw * dt
                spin.pitch += spin.velPitch * dt
            }
        }
    }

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
                    // Density-normalized touch sensitivity for weighted, Apple-like 3D rotation
                    Box(
                        modifier = Modifier
                            .size(304.dp)
                            .pointerInput(badge.id) {
                                detectDragGestures(
                                    onDragStart = {
                                        spin.dragging = true
                                        spin.dragVelX = 0f
                                        spin.dragVelY = 0f
                                        spin.lastDragNs = System.nanoTime()
                                        spin.targetYaw = spin.yaw
                                        spin.targetPitch = spin.pitch
                                        spin.velYaw = 0f
                                        spin.velPitch = 0f
                                    },
                                    onDragEnd = {
                                        spin.dragging = false
                                        val flickBoost = (spin.dragVelX * 0.09f).coerceIn(-140f, 140f)
                                        val projectedYaw = spin.yaw + flickBoost
                                        val nearestTurn = round((projectedYaw - COIN_REST_YAW) / 360f) * 360f
                                        spin.targetYaw = nearestTurn + COIN_REST_YAW
                                        spin.targetPitch = COIN_REST_PITCH
                                        spin.velYaw = (spin.dragVelX * 0.22f).coerceIn(-200f, 200f)
                                        spin.velPitch = (spin.dragVelY * 0.18f).coerceIn(-120f, 120f)
                                    },
                                    onDragCancel = {
                                        spin.dragging = false
                                        val nearestTurn = round((spin.yaw - COIN_REST_YAW) / 360f) * 360f
                                        spin.targetYaw = nearestTurn + COIN_REST_YAW
                                        spin.targetPitch = COIN_REST_PITCH
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        val now = System.nanoTime()
                                        val dt = ((now - spin.lastDragNs) / 1_000_000_000f).coerceAtLeast(0.004f)
                                        spin.lastDragNs = now
                                        // Divide by screen density so rotation speed is identical & controlled on HiDPI screens
                                        val dragDpX = dragAmount.x / density
                                        val dragDpY = dragAmount.y / density
                                        val dYaw = dragDpX * 0.30f
                                        val dPitch = -dragDpY * 0.20f
                                        spin.targetYaw += dYaw
                                        spin.targetPitch = (spin.targetPitch + dPitch).coerceIn(-42f, 42f)
                                        spin.dragVelX = spin.dragVelX * 0.65f + (dYaw / dt) * 0.35f
                                        spin.dragVelY = spin.dragVelY * 0.65f + (dPitch / dt) * 0.35f
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        LiquidGlassMedallion(
                            badge = badge,
                            yawProvider = { spin.yaw },
                            pitchProvider = { spin.pitch },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    Spacer(Modifier.height(22.dp))

                    Text(
                        text = badge.category.cardTitle,
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 26.sp,
                        letterSpacing = (-0.45).sp,
                        color = Color.White,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = if (badge.unlocked) {
                            "Reached ${formatMilestoneDate(badge.reachedDate, includeYear = !periodSubtitle.any { it.isDigit() })}"
                        } else {
                            "In Progress"
                        },
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        letterSpacing = (-0.2).sp,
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
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        letterSpacing = (-0.1).sp,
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
    val showYearInDate = remember(periodSubtitle) { periodSubtitle.none { it.isDigit() } }

    Column(
        modifier = modifier
            .background(Color.Black)
            .padding(horizontal = 24.dp),
    ) {
        Spacer(Modifier.height(66.dp))

        // Top bar: "Replay" on the left, Zen mark on the right (matching Apple Music Replay share card)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Replay",
                fontFamily = SFProDisplay,
                fontWeight = FontWeight.SemiBold,
                fontSize = 23.sp,
                letterSpacing = (-0.4).sp,
                color = Color.White,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_logo),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(width = 24.dp, height = 16.dp),
                )
                Text(
                    text = "zen",
                    fontFamily = SFProDisplay,
                    fontWeight = FontWeight.Bold,
                    fontSize = 23.sp,
                    letterSpacing = (-0.6).sp,
                    color = Color.White,
                )
            }
        }

        Spacer(Modifier.height(40.dp))

        // Left-aligned section title + year/period subtitle
        Text(
            text = "Milestones",
            fontFamily = SFProDisplay,
            fontWeight = FontWeight.SemiBold,
            fontSize = 21.sp,
            letterSpacing = (-0.35).sp,
            color = Color.White,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = periodSubtitle,
            fontFamily = SFProDisplay,
            fontWeight = FontWeight.SemiBold,
            fontSize = 21.sp,
            letterSpacing = (-0.35).sp,
            color = Color(0xFF8E8E93),
        )

        Spacer(Modifier.weight(1f))

        // Centerpiece 3D Crystal Medallion + centered Apple Music typography
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LiquidGlassMedallion(
                badge = badge,
                modifier = Modifier.size(312.dp),
            )
            Spacer(Modifier.height(26.dp))
            Text(
                text = badge.category.cardTitle,
                fontFamily = SFProDisplay,
                fontWeight = FontWeight.SemiBold,
                fontSize = 27.sp,
                letterSpacing = (-0.5).sp,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Reached ${formatMilestoneDate(badge.reachedDate, includeYear = showYearInDate)}",
                fontFamily = SFProDisplay,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.5.sp,
                letterSpacing = (-0.2).sp,
                color = Color(0xFF8E8E93),
                textAlign = TextAlign.Center,
            )
        }

        Spacer(Modifier.height(86.dp))
    }
}

// ── Pre-allocated Shaders & Offscreen Thumbnail Cache (Locked 120 FPS) ──────

private fun withAlpha(argb: Int, alpha: Float): Int {
    val a = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
    return (a shl 24) or (argb and 0x00FFFFFF)
}

private fun bucketThumbnailPx(rawPx: Int): Int {
    val clamped = rawPx.coerceIn(144, 432)
    return ((clamped + 15) / 16) * 16
}

@Composable
private fun rememberCoinTypeface(): Typeface {
    val fontResolver = LocalFontFamilyResolver.current
    val resolvedState = remember(fontResolver) {
        runCatching { fontResolver.resolve(SFProDisplay, FontWeight.SemiBold) }.getOrNull()
    }
    return (resolvedState?.value as? Typeface) ?: Typeface.SANS_SERIF
}

/**
 * Immutable shader bundle per [LiquidGlassPalette]. Allocated once per palette instead of
 * allocating ~24 gradients and arrays per medallion per frame.
 */
private class CoinShaders(p: LiquidGlassPalette) {
    val halo = RadialGradient(
        0f, 0f, 430f,
        intArrayOf(withAlpha(p.haloColor, 0.16f), withAlpha(p.haloColor, 0.05f), 0x00000000),
        floatArrayOf(0f, 0.65f, 1f),
        Shader.TileMode.CLAMP,
    )
    val wallBase = LinearGradient(
        -382f, -370f, 378f, 370f,
        p.wallBase,
        floatArrayOf(0.00f, 0.22f, 0.48f, 0.72f, 1.00f),
        Shader.TileMode.CLAMP,
    )
    val wallTopLeft = RadialGradient(
        -182f, -330f, 245f,
        intArrayOf(withAlpha(p.wallTopLeftHi, 0.96f), withAlpha(p.wallTopLeftMid, 0.80f), 0x00000000),
        floatArrayOf(0f, 0.46f, 1f),
        Shader.TileMode.CLAMP,
    )
    val wallMidShadow = RadialGradient(
        -354f, -20f, 150f,
        intArrayOf(withAlpha(p.wallMidShadow, 0.84f), withAlpha(p.wallMidShadow, 0.42f), 0x00000000),
        floatArrayOf(0f, 0.46f, 1f),
        Shader.TileMode.CLAMP,
    )
    val wallBotLeft = RadialGradient(
        -307f, 215f, 190f,
        intArrayOf(withAlpha(p.wallBotLeftCore, 0.96f), withAlpha(p.wallBotLeftMid, 0.82f), 0x00000000),
        floatArrayOf(0f, 0.46f, 1f),
        Shader.TileMode.CLAMP,
    )
    val wallBotAccent = RadialGradient(
        -52f, 370f, 200f,
        intArrayOf(withAlpha(p.wallBotAccent, 0.84f), withAlpha(p.wallBotAccent, 0.40f), 0x00000000),
        floatArrayOf(0f, 0.46f, 1f),
        Shader.TileMode.CLAMP,
    )
    val wallBotRight = RadialGradient(
        283f, 225f, 215f,
        intArrayOf(withAlpha(p.wallBotRightCore, 0.95f), withAlpha(p.wallBotRightMid, 0.82f), 0x00000000),
        floatArrayOf(0f, 0.46f, 1f),
        Shader.TileMode.CLAMP,
    )
    val wallMidRight = RadialGradient(
        353f, -55f, 175f,
        intArrayOf(withAlpha(p.wallMidRightCore, 0.92f), withAlpha(p.wallMidRightMid, 0.68f), 0x00000000),
        floatArrayOf(0f, 0.46f, 1f),
        Shader.TileMode.CLAMP,
    )
    val wallTopRight = RadialGradient(
        223f, -285f, 185f,
        intArrayOf(withAlpha(p.wallTopRightCore, 0.92f), withAlpha(p.wallTopRightMid, 0.64f), 0x00000000),
        floatArrayOf(0f, 0.46f, 1f),
        Shader.TileMode.CLAMP,
    )
    val wallOuterRim = LinearGradient(
        -362f, 320f, 358f, -320f,
        intArrayOf(
            withAlpha(p.wallBotLeftCore, 0.86f),
            withAlpha(p.wallMidRightMid, 0.60f),
            withAlpha(p.wallTopLeftHi, 0.74f),
            withAlpha(p.wallTopRightCore, 0.86f),
        ),
        floatArrayOf(0f, 0.30f, 0.62f, 1f),
        Shader.TileMode.CLAMP,
    )
    val bezelBase = LinearGradient(
        -320f, 320f, 320f, -320f,
        p.bezelBase,
        floatArrayOf(0.00f, 0.22f, 0.48f, 0.74f, 1.00f),
        Shader.TileMode.CLAMP,
    )
    val bezelRightCrescent = LinearGradient(
        350f, 55f, 145f, 330f,
        p.bezelRightCrescent,
        floatArrayOf(0.00f, 0.18f, 0.52f, 0.82f, 1.00f),
        Shader.TileMode.CLAMP,
    )
    val bezelRightMid = LinearGradient(
        325f, -165f, 355f, 70f,
        p.bezelRightMid,
        floatArrayOf(0.00f, 0.30f, 0.65f, 1.00f),
        Shader.TileMode.CLAMP,
    )
    val bezelPocket = RadialGradient(
        298f, -180f, 44f,
        intArrayOf(withAlpha(p.bezelPocketDark, 0.92f), 0x00000000),
        floatArrayOf(0.35f, 1f),
        Shader.TileMode.CLAMP,
    )
    val bezelTopRightSpec = LinearGradient(
        110f, -345f, 335f, -165f,
        intArrayOf(
            withAlpha(p.wallTopRightMid, 0f),
            withAlpha(p.wallTopRightCore, 0.96f),
            0xFAFFFFFF.toInt(),
            withAlpha(p.wallTopRightMid, 0f),
        ),
        floatArrayOf(0f, 0.38f, 0.65f, 1f),
        Shader.TileMode.CLAMP,
    )
    val faceTopSheen = RadialGradient(
        -115f, -235f, 365f,
        intArrayOf(withAlpha(p.faceTopSheen, 0.96f), withAlpha(p.faceTopSheenMid, 0.72f), 0x0004020B),
        floatArrayOf(0f, 0.48f, 1f),
        Shader.TileMode.CLAMP,
    )
    val faceBotSheen = RadialGradient(
        -125f, 230f, 320f,
        intArrayOf(withAlpha(p.faceBotSheen, 0.95f), withAlpha(p.faceBotSheen, 0.55f), 0x0005020C),
        floatArrayOf(0f, 0.55f, 1f),
        Shader.TileMode.CLAMP,
    )
    val faceRightBleed = RadialGradient(
        290f, 155f, 205f,
        intArrayOf(withAlpha(p.faceRightBleed, 0.52f), withAlpha(p.faceRightBleedMid, 0.42f), 0x0004020B),
        floatArrayOf(0f, 0.40f, 1f),
        Shader.TileMode.CLAMP,
    )
    val faceVignette = RadialGradient(
        0f, 0f, 334f,
        intArrayOf(0x00020312, 0x00020312, 0x99020312.toInt()),
        floatArrayOf(0f, 0.84f, 1f),
        Shader.TileMode.CLAMP,
    )
    val starAmbient = RadialGradient(
        0f, 0f, 250f,
        intArrayOf(withAlpha(p.starAmbient, 0.34f), withAlpha(p.starAmbient, 0.14f), 0x00180438),
        floatArrayOf(0f, 0.52f, 1f),
        Shader.TileMode.CLAMP,
    )
    val motifStroke = LinearGradient(
        -240f, -260f, 240f, 260f,
        p.motifStroke,
        floatArrayOf(0.00f, 0.32f, 0.64f, 1.00f),
        Shader.TileMode.CLAMP,
    )
    val motifHi = LinearGradient(
        -220f, -210f, 210f, 210f,
        p.motifHi,
        floatArrayOf(0.00f, 0.45f, 0.78f, 1.00f),
        Shader.TileMode.CLAMP,
    )
    val numFill = LinearGradient(
        -150f, -45f, 150f, 45f,
        p.numFill,
        floatArrayOf(0.00f, 0.36f, 0.64f, 0.86f, 1.00f),
        Shader.TileMode.CLAMP,
    )
    val numRim = LinearGradient(
        -135f, -70f, 135f, 65f,
        p.numRim,
        floatArrayOf(0f, 0.55f, 1f),
        Shader.TileMode.CLAMP,
    )
    val innerRing = LinearGradient(
        -290f, 290f, 290f, -290f,
        p.innerRing,
        floatArrayOf(0.00f, 0.22f, 0.48f, 0.72f, 0.88f, 1.00f),
        Shader.TileMode.CLAMP,
    )
    val botLeftSpec = LinearGradient(
        175f, 335f, -350f, 80f,
        intArrayOf(
            withAlpha(p.bezelBotLeftGlow, 0f),
            0xFAFFF4FF.toInt(),
            0xFAFFEAFF.toInt(),
            withAlpha(p.bezelBotLeftGlow, 0.80f),
            0x007442EA,
        ),
        floatArrayOf(0f, 0.18f, 0.58f, 0.84f, 1f),
        Shader.TileMode.CLAMP,
    )
    val flareLine = LinearGradient(
        -135f, 0f, 135f, 0f,
        intArrayOf(
            0x00000000,
            withAlpha(p.flareMid, 0.48f),
            withAlpha(p.flareCore, 0.94f),
            withAlpha(p.flareMid, 0.42f),
            0x00000000,
        ),
        floatArrayOf(0f, 0.28f, 0.50f, 0.74f, 1f),
        Shader.TileMode.CLAMP,
    )
    val flareCore = RadialGradient(
        -3f, 0f, 22f,
        intArrayOf(withAlpha(p.flareCore, 0.52f), 0x00000000),
        floatArrayOf(0f, 1f),
        Shader.TileMode.CLAMP,
    )
}

private class CoinDrawScratch {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    val wallPath = Path()
    val outerArcPath = Path()
    val ringClipPath = Path().apply {
        fillType = Path.FillType.EVEN_ODD
        addCircle(0f, 0f, 374.5f, Path.Direction.CW)
        addCircle(0f, 0f, 332f, Path.Direction.CW)
    }
    val faceClipPath = Path().apply {
        addCircle(0f, 0f, 334f, Path.Direction.CW)
    }
    val capMatrix = Matrix()
    val matrixVals = FloatArray(9)
}

private object MilestoneThumbnailCache {
    private val cache = LruCache<String, ImageBitmap>(48)

    fun key(badge: MilestoneBadge, px: Int): String = "${badge.id}:${badge.unlocked}:$px"

    fun get(badge: MilestoneBadge, px: Int): ImageBitmap? = synchronized(cache) {
        cache.get(key(badge, px))
    }

    fun getOrRender(
        badge: MilestoneBadge,
        typeface: Typeface,
        px: Int,
        scratch: CoinDrawScratch = CoinDrawScratch(),
    ): ImageBitmap {
        val k = key(badge, px)
        synchronized(cache) { cache.get(k) }?.let { return it }

        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val shaders = CoinShaders(badge.activePalette)
        val backDateText = if (badge.unlocked) {
            formatMilestoneDate(badge.reachedDate).uppercase(Locale.getDefault())
        } else {
            "IN PROGRESS"
        }
        drawCrystalCoin(
            native = canvas,
            width = px.toFloat(),
            height = px.toFloat(),
            badge = badge,
            backDateText = backDateText,
            coinTypeface = typeface,
            shaders = shaders,
            scratch = scratch,
            yawDeg = COIN_REST_YAW,
            pitchDeg = COIN_REST_PITCH,
        )
        val img = bmp.asImageBitmap()
        synchronized(cache) { cache.put(k, img) }
        return img
    }

    suspend fun prewarm(
        badges: List<MilestoneBadge>,
        typeface: Typeface,
        px: Int,
    ) = withContext(Dispatchers.Default) {
        val scratch = CoinDrawScratch()
        val shadersByPalette = HashMap<LiquidGlassPalette, CoinShaders>()
        for (badge in badges) {
            val k = key(badge, px)
            val exists = synchronized(cache) { cache.get(k) != null }
            if (exists) continue
            val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            val shaders = shadersByPalette.getOrPut(badge.activePalette) { CoinShaders(badge.activePalette) }
            val backDateText = if (badge.unlocked) {
                formatMilestoneDate(badge.reachedDate).uppercase(Locale.getDefault())
            } else {
                "IN PROGRESS"
            }
            drawCrystalCoin(
                native = canvas,
                width = px.toFloat(),
                height = px.toFloat(),
                badge = badge,
                backDateText = backDateText,
                coinTypeface = typeface,
                shaders = shaders,
                scratch = scratch,
                yawDeg = COIN_REST_YAW,
                pitchDeg = COIN_REST_PITCH,
            )
            val img = bmp.asImageBitmap()
            synchronized(cache) { cache.put(k, img) }
        }
    }
}

@Composable
private fun CachedStaticMedallion(
    badge: MilestoneBadge,
    typeface: Typeface,
    targetPx: Int,
    modifier: Modifier = Modifier,
) {
    val cacheKey = remember(badge.id, badge.unlocked, targetPx) {
        MilestoneThumbnailCache.key(badge, targetPx)
    }
    var bitmap by remember(cacheKey) {
        mutableStateOf(MilestoneThumbnailCache.get(badge, targetPx))
    }
    LaunchedEffect(cacheKey, typeface) {
        if (bitmap == null) {
            bitmap = withContext(Dispatchers.Default) {
                MilestoneThumbnailCache.getOrRender(badge, typeface, targetPx)
            }
        }
    }
    val ready = bitmap
    if (ready != null) {
        Image(
            bitmap = ready,
            contentDescription = badge.fullTitle,
            contentScale = ContentScale.Fit,
            modifier = modifier,
        )
    } else {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .fillMaxSize(0.84f)
                    .clip(CircleShape)
                    .background(Color(0xFF0B0B10)),
            )
        }
    }
}

// ── True 3D Analytical Crystal Coin Renderer (Zero Stretching, Full 360°) ──

@Composable
internal fun LiquidGlassMedallion(
    badge: MilestoneBadge,
    modifier: Modifier = Modifier,
    yawDeg: Float = COIN_REST_YAW,
    pitchDeg: Float = COIN_REST_PITCH,
) {
    LiquidGlassMedallion(
        badge = badge,
        yawProvider = { yawDeg },
        pitchProvider = { pitchDeg },
        modifier = modifier,
    )
}

@Composable
internal fun LiquidGlassMedallion(
    badge: MilestoneBadge,
    yawProvider: () -> Float,
    pitchProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val palette = badge.activePalette
    val backDateText = remember(badge.reachedDate, badge.unlocked) {
        if (badge.unlocked) formatMilestoneDate(badge.reachedDate).uppercase(Locale.getDefault())
        else "IN PROGRESS"
    }
    val coinTypeface = rememberCoinTypeface()
    val shaders = remember(palette) { CoinShaders(palette) }
    val scratch = remember { CoinDrawScratch() }

    Canvas(modifier = modifier) {
        drawCrystalCoin(
            native = drawContext.canvas.nativeCanvas,
            width = size.width,
            height = size.height,
            badge = badge,
            backDateText = backDateText,
            coinTypeface = coinTypeface,
            shaders = shaders,
            scratch = scratch,
            yawDeg = yawProvider(),
            pitchDeg = pitchProvider(),
        )
    }
}

private fun drawCrystalCoin(
    native: android.graphics.Canvas,
    width: Float,
    height: Float,
    badge: MilestoneBadge,
    backDateText: String,
    coinTypeface: Typeface,
    shaders: CoinShaders,
    scratch: CoinDrawScratch,
    yawDeg: Float,
    pitchDeg: Float,
) {
    val dim = if (width < height) width else height
    if (dim <= 1f) return

    val palette = badge.activePalette
    val label = badge.valueText
    val paint = scratch.paint
    val textPaint = scratch.textPaint
    val wallPath = scratch.wallPath
    val outerArcPath = scratch.outerArcPath
    val ringClipPath = scratch.ringClipPath
    val faceClipPath = scratch.faceClipPath
    val capMatrix = scratch.capMatrix
    val matrixVals = scratch.matrixVals

    val scale = dim / 860f

    native.save()
    native.translate(width * 0.5f, height * 0.5f)
    native.scale(scale, scale)

    // Exact 3x3 rotation matrix M = Rx(pitch) * Ry(yaw)
    val yRad = yawDeg * (PI / 180.0)
    val pRad = pitchDeg * (PI / 180.0)
    val cy = cos(yRad).toFloat()
    val sy = sin(yRad).toFloat()
    val cp = cos(pRad).toFloat()
    val sp = sin(pRad).toFloat()

    val m00 = cy
    val m01 = 0f
    val m02 = sy
    val m10 = sp * sy
    val m11 = cp
    val m12 = -sp * cy
    val m20 = -cp * sy
    val m21 = sp
    val m22 = cp * cy

    val rOuter = 374f
    val halfH = 82f
    val cfx = m02 * halfH
    val cfy = m12 * halfH
    val cbx = -cfx
    val cby = -cfy
    val frontVisible = m22 >= 0f

    // 0. Subtle ambient OLED halo behind coin
    paint.reset()
    paint.isAntiAlias = true
    paint.style = Paint.Style.FILL
    paint.shader = shaders.halo
    native.drawCircle(0f, 0f, 430f, paint)

    // 1. ANALYTICAL 3D EXTRUDED CYLINDRICAL SIDE WALL
    val mag = hypot(m20.toDouble(), m21.toDouble()).toFloat()
    if (mag >= 0.004f) {
        val phiMid = atan2(m21.toDouble(), m20.toDouble())
        val phi1 = phiMid - PI * 0.5
        val phi2 = phiMid + PI * 0.5
        val nearX = if (frontVisible) cfx else cbx
        val nearY = if (frontVisible) cfy else cby
        val farX = if (frontVisible) cbx else cfx
        val farY = if (frontVisible) cby else cfy

        val segments = 32
        wallPath.reset()
        outerArcPath.reset()
        var midOuterX = 0f
        var midOuterY = 0f
        var midInnerX = 0f
        var midInnerY = 0f

        for (i in 0..segments) {
            val phi = phi1 + (phi2 - phi1) * (i.toDouble() / segments.toDouble())
            val lx = (rOuter * cos(phi)).toFloat()
            val ly = (rOuter * sin(phi)).toFloat()
            val px = m00 * lx + m01 * ly
            val py = m10 * lx + m11 * ly
            val ox = farX + px
            val oy = farY + py
            if (i == 0) {
                wallPath.moveTo(ox, oy)
                outerArcPath.moveTo(ox, oy)
            } else {
                wallPath.lineTo(ox, oy)
                outerArcPath.lineTo(ox, oy)
            }
            if (i == segments / 2) {
                midOuterX = ox
                midOuterY = oy
                midInnerX = nearX + px
                midInnerY = nearY + py
            }
        }
        for (i in segments downTo 0) {
            val phi = phi1 + (phi2 - phi1) * (i.toDouble() / segments.toDouble())
            val lx = (rOuter * cos(phi)).toFloat()
            val ly = (rOuter * sin(phi)).toFloat()
            val px = m00 * lx + m01 * ly
            val py = m10 * lx + m11 * ly
            wallPath.lineTo(nearX + px, nearY + py)
        }
        wallPath.close()

        native.save()
        native.clipPath(wallPath)

        paint.shader = shaders.wallBase
        native.drawRect(-460f, -460f, 460f, 460f, paint)

        paint.shader = shaders.wallTopLeft
        native.drawCircle(-182f, -330f, 245f, paint)
        paint.shader = shaders.wallMidShadow
        native.drawCircle(-354f, -20f, 150f, paint)
        paint.shader = shaders.wallBotLeft
        native.drawCircle(-307f, 215f, 190f, paint)
        paint.shader = shaders.wallBotAccent
        native.drawCircle(-52f, 370f, 200f, paint)
        paint.shader = shaders.wallBotRight
        native.drawCircle(283f, 225f, 215f, paint)
        paint.shader = shaders.wallMidRight
        native.drawCircle(353f, -55f, 175f, paint)
        paint.shader = shaders.wallTopRight
        native.drawCircle(223f, -285f, 185f, paint)

        if (hypot((midInnerX - midOuterX).toDouble(), (midInnerY - midOuterY).toDouble()) > 1.0) {
            paint.shader = LinearGradient(
                midOuterX, midOuterY, midInnerX, midInnerY,
                WALL_DEPTH_COLORS,
                WALL_DEPTH_STOPS,
                Shader.TileMode.CLAMP,
            )
            native.drawRect(-460f, -460f, 460f, 460f, paint)
        }
        native.restore()

        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = 5.5f
        paint.shader = shaders.wallOuterRim
        native.drawPath(outerArcPath, paint)
    }

    // 2. PROJECT FRONT OR BACK CIRCULAR CAP VIA EXACT 3D AFFINE MATRIX
    if (frontVisible) {
        matrixVals[0] = m00; matrixVals[1] = m01; matrixVals[2] = cfx
        matrixVals[3] = m10; matrixVals[4] = m11; matrixVals[5] = cfy
        matrixVals[6] = 0f;  matrixVals[7] = 0f;  matrixVals[8] = 1f
        capMatrix.setValues(matrixVals)

        native.save()
        native.concat(capMatrix)

        val normYawDelta = ((((yawDeg - COIN_REST_YAW) + 180f) % 360f) + 360f) % 360f - 180f
        val lightRot = normYawDelta * 0.48f - (pitchDeg - COIN_REST_PITCH) * 0.42f

        // 2A. Base refractive bezel disc
        paint.style = Paint.Style.FILL
        paint.shader = shaders.bezelBase
        native.drawCircle(0f, 0f, 374.5f, paint)

        // 2B. Hollow curved crystal bezel ring
        native.save()
        native.clipPath(ringClipPath)

        paint.style = Paint.Style.STROKE
        paint.shader = null
        paint.color = withAlpha(palette.bezelChannelDark, 0.72f)
        paint.strokeWidth = 46f
        native.drawCircle(0f, 0f, 353f, paint)

        native.save()
        native.rotate(lightRot)
        paint.strokeCap = Paint.Cap.ROUND

        paint.color = withAlpha(palette.bezelLeftCore, 0.88f)
        paint.strokeWidth = 36f
        native.drawArc(-353f, -353f, 353f, 353f, 143f, 74f, false, paint)

        paint.color = withAlpha(palette.bezelTopArc, 0.86f)
        paint.strokeWidth = 34f
        native.drawArc(-353f, -353f, 353f, 353f, -123f, 61f, false, paint)

        paint.shader = shaders.bezelRightCrescent
        paint.strokeWidth = 46f
        native.drawArc(-353f, -353f, 353f, 353f, 8f, 60f, false, paint)

        paint.shader = null
        paint.color = withAlpha(palette.bezelRightRibbon, 0.90f)
        paint.strokeWidth = 10f
        native.drawArc(-346f, -346f, 346f, 346f, 14f, 49f, false, paint)

        paint.color = withAlpha(palette.bezelPocketDark, 0.64f)
        paint.strokeWidth = 8f
        native.drawArc(-362f, -362f, 362f, 362f, 5f, 61f, false, paint)

        paint.shader = shaders.bezelRightMid
        paint.strokeWidth = 36f
        native.drawArc(-353f, -353f, 353f, 353f, -28f, 39f, false, paint)

        paint.shader = null
        paint.color = withAlpha(palette.bezelRightMidRibbon, 0.78f)
        paint.strokeWidth = 8f
        native.drawArc(-348f, -348f, 348f, 348f, -20f, 25f, false, paint)

        paint.style = Paint.Style.FILL
        paint.shader = shaders.bezelPocket
        native.drawCircle(298f, -180f, 44f, paint)

        paint.style = Paint.Style.STROKE
        paint.shader = shaders.bezelTopRightSpec
        paint.strokeWidth = 26f
        native.drawArc(-354f, -354f, 354f, 354f, -67f, 38f, false, paint)

        paint.shader = null
        paint.color = withAlpha(palette.bezelBotLeftGlow, 0.62f)
        paint.strokeWidth = 26f
        native.drawArc(-353f, -353f, 353f, 353f, 71f, 94f, false, paint)

        native.restore()
        native.restore()

        // 2C. DEEP OBSIDIAN GLASS FACE
        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.color = 0xFF04020A.toInt()
        native.drawCircle(0f, 0f, 334f, paint)

        native.save()
        native.clipPath(faceClipPath)

        paint.shader = shaders.faceTopSheen
        native.drawCircle(0f, 0f, 334f, paint)

        paint.shader = shaders.faceBotSheen
        native.drawCircle(0f, 0f, 334f, paint)

        paint.shader = shaders.faceRightBleed
        native.drawCircle(0f, 0f, 334f, paint)

        paint.shader = shaders.faceVignette
        native.drawCircle(0f, 0f, 334f, paint)

        paint.shader = shaders.starAmbient
        native.drawCircle(0f, 0f, 334f, paint)

        // 2D. EMBEDDED 3D NEON MOTIF & SCULPTED NUMERALS
        val parX = -sy * 24f
        val parY = sp * 24f
        native.save()
        native.translate(parX, parY)

        val motifScale = 2.08f
        val baseStroke = when (badge.motif) {
            MilestoneMotif.STAR4 -> 7.4f
            MilestoneMotif.DIAL_48, MilestoneMotif.DIAL_ALT_48, MilestoneMotif.DIAL_ALT_56,
            MilestoneMotif.DIAL_DOUBLE, MilestoneMotif.DIAL_TRIPLE, MilestoneMotif.BURST16,
            -> 5.2f
            MilestoneMotif.WAVES4, MilestoneMotif.WAVES5, MilestoneMotif.RINGS3,
            MilestoneMotif.RINGS4, MilestoneMotif.BURST10, MilestoneMotif.BURST12,
            -> 6.2f
            else -> 7.0f
        }

        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        paint.shader = null

        val bloomMul = if (badge.unlocked) 1f else 0.45f
        paint.color = withAlpha(palette.motifBloomWide, 0.11f * bloomMul)
        paint.strokeWidth = baseStroke * 4.6f
        drawMilestoneMotif(native, badge.motif, 0f, 0f, motifScale, paint)

        paint.color = withAlpha(palette.motifBloomWide, 0.20f * bloomMul)
        paint.strokeWidth = baseStroke * 3.0f
        drawMilestoneMotif(native, badge.motif, 0f, 0f, motifScale, paint)

        paint.color = withAlpha(palette.motifBloomTight, 0.36f * bloomMul)
        paint.strokeWidth = baseStroke * 1.85f
        drawMilestoneMotif(native, badge.motif, 0f, 0f, motifScale, paint)

        native.save()
        native.translate(-3.5f, 3f)
        paint.color = withAlpha(palette.motifDepthEdge, 0.84f)
        paint.strokeWidth = baseStroke * 1.24f
        drawMilestoneMotif(native, badge.motif, 0f, 0f, motifScale, paint)
        native.restore()

        paint.shader = shaders.motifStroke
        paint.strokeWidth = baseStroke
        drawMilestoneMotif(native, badge.motif, 0f, 0f, motifScale, paint)

        native.save()
        native.translate(1.2f, -1.2f)
        paint.shader = shaders.motifHi
        paint.strokeWidth = baseStroke * 0.34f
        drawMilestoneMotif(native, badge.motif, 0f, 0f, motifScale, paint)
        native.restore()

        // Sculpted SF Pro Display Numerals
        textPaint.typeface = coinTypeface
        textPaint.letterSpacing = -0.02f
        var fontSize = when {
            label.length >= 7 -> 96f
            label.length >= 6 -> 110f
            label.length >= 5 -> 128f
            label.length >= 4 -> 148f
            else -> 168f
        }
        textPaint.textSize = fontSize
        val measuredW = textPaint.measureText(label)
        if (measuredW > 410f) {
            fontSize *= (410f / measuredW)
            textPaint.textSize = fontSize
        }
        val fm = textPaint.fontMetrics
        val baselineY = -(fm.ascent + fm.descent) * 0.5f

        textPaint.shader = null
        textPaint.style = Paint.Style.STROKE
        textPaint.strokeJoin = Paint.Join.ROUND
        textPaint.color = withAlpha(palette.numGlowWide, 0.14f * bloomMul)
        textPaint.strokeWidth = 26f
        native.drawText(label, 0f, baselineY, textPaint)

        textPaint.color = withAlpha(palette.numGlowTight, 0.28f * bloomMul)
        textPaint.strokeWidth = 11f
        native.drawText(label, 0f, baselineY, textPaint)

        textPaint.style = Paint.Style.FILL
        textPaint.shader = shaders.numFill
        native.drawText(label, 0f, baselineY, textPaint)

        textPaint.style = Paint.Style.STROKE
        textPaint.strokeWidth = 1.8f
        textPaint.shader = shaders.numRim
        native.drawText(label, 0f, baselineY, textPaint)

        native.restore()
        native.restore()

        // 2E. CRISP DOUBLE GLASS BEVEL SPECULAR RINGS
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.shader = shaders.innerRing
        paint.alpha = 115
        paint.strokeWidth = 6.2f
        native.drawCircle(0f, 0f, 334f, paint)
        paint.alpha = 230
        paint.strokeWidth = 2.6f
        native.drawCircle(0f, 0f, 334f, paint)
        paint.alpha = 255

        native.save()
        native.rotate(lightRot)

        paint.shader = null
        paint.color = withAlpha(palette.bezelBotLeftGlow, 0.42f)
        paint.strokeWidth = 11f
        native.drawArc(-371f, -371f, 371f, 371f, 63f, 101f, false, paint)

        paint.shader = shaders.botLeftSpec
        paint.strokeWidth = 4.8f
        native.drawArc(-371f, -371f, 371f, 371f, 64f, 97f, false, paint)

        paint.shader = null
        paint.color = 0xF5FFFFFF.toInt()
        paint.strokeWidth = 2.6f
        native.drawArc(-371f, -371f, 371f, 371f, 67f, 66f, false, paint)

        paint.color = 0xEBFFFFFF.toInt()
        paint.strokeWidth = 4.5f
        native.drawArc(-371f, -371f, 371f, 371f, -66f, 33f, false, paint)

        paint.color = withAlpha(palette.wallMidRightCore, 0.88f)
        paint.strokeWidth = 5.0f
        native.drawArc(-371f, -371f, 371f, 371f, -16f, 24f, false, paint)

        paint.color = withAlpha(palette.bezelRightRibbon, 0.84f)
        paint.strokeWidth = 4.5f
        native.drawArc(-371f, -371f, 371f, 371f, 23f, 39f, false, paint)

        paint.color = withAlpha(palette.innerRing[1], 0.72f)
        paint.strokeWidth = 4.0f
        native.drawArc(-371f, -371f, 371f, 371f, 162f, 29f, false, paint)

        native.restore()
        native.restore()

        // 3. UNCLIPPED UPPER-LEFT ANAMORPHIC LENS FLARE (tracks upper-left bezel in 3D!)
        val flareAlpha = (((m22 - 0.35f) / 0.50f).coerceIn(0f, 1f)) * (if (badge.unlocked) 0.92f else 0.45f)
        if (flareAlpha > 0.01f) {
            val fx = cfx + m00 * (-268f) + m01 * (-206f)
            val fy = cfy + m10 * (-268f) + m11 * (-206f)
            native.save()
            native.translate(fx, fy)
            paint.style = Paint.Style.FILL
            paint.shader = shaders.flareLine
            paint.alpha = (flareAlpha * 255f).roundToInt().coerceIn(0, 255)
            native.drawOval(-135f, -11f, 135f, 11f, paint)
            native.drawOval(-110f, -3.2f, 110f, 3.2f, paint)
            paint.shader = shaders.flareCore
            native.drawCircle(-3f, 0f, 22f, paint)
            paint.alpha = 255
            native.restore()
        }
    } else {
        // BACK FACE CAP (revealed cleanly past 90°; mirrored X so text reads right-side-up)
        matrixVals[0] = -m00; matrixVals[1] = m01; matrixVals[2] = cbx
        matrixVals[3] = -m10; matrixVals[4] = m11; matrixVals[5] = cby
        matrixVals[6] = 0f;   matrixVals[7] = 0f;  matrixVals[8] = 1f
        capMatrix.setValues(matrixVals)

        native.save()
        native.concat(capMatrix)

        paint.style = Paint.Style.FILL
        paint.shader = shaders.bezelBase
        native.drawCircle(0f, 0f, 374.5f, paint)

        native.save()
        native.clipPath(ringClipPath)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.shader = null
        paint.color = withAlpha(palette.bezelChannelDark, 0.74f)
        paint.strokeWidth = 46f
        native.drawCircle(0f, 0f, 353f, paint)

        paint.color = withAlpha(palette.bezelTopArc, 0.78f)
        paint.strokeWidth = 32f
        native.drawArc(-353f, -353f, 353f, 353f, -142f, 84f, false, paint)

        paint.shader = shaders.bezelRightCrescent
        paint.strokeWidth = 42f
        native.drawArc(-353f, -353f, 353f, 353f, 14f, 52f, false, paint)

        paint.shader = null
        paint.color = withAlpha(palette.bezelBotLeftGlow, 0.72f)
        paint.strokeWidth = 28f
        native.drawArc(-353f, -353f, 353f, 353f, 110f, 56f, false, paint)
        native.restore()

        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.color = 0xFF04020A.toInt()
        native.drawCircle(0f, 0f, 334f, paint)

        native.save()
        native.clipPath(faceClipPath)
        paint.shader = shaders.faceTopSheen
        paint.alpha = 225
        native.drawCircle(0f, 0f, 334f, paint)
        paint.shader = shaders.faceBotSheen
        paint.alpha = 230
        native.drawCircle(0f, 0f, 334f, paint)
        paint.alpha = 255

        native.save()
        native.translate(sy * 20f, sp * 20f)
        paint.style = Paint.Style.STROKE
        paint.shader = null
        paint.color = withAlpha(palette.backInk, 0.30f)
        paint.strokeWidth = 4.2f
        drawMilestoneMotif(native, badge.motif, 0f, 0f, 1.32f, paint)

        textPaint.shader = null
        textPaint.style = Paint.Style.FILL
        textPaint.typeface = coinTypeface
        textPaint.letterSpacing = 0.28f
        textPaint.textSize = 44f
        textPaint.color = withAlpha(palette.backInk, 0.56f)
        val fmZen = textPaint.fontMetrics
        native.drawText("ZEN", 0f, -(fmZen.ascent + fmZen.descent) * 0.5f, textPaint)

        textPaint.letterSpacing = 0.14f
        textPaint.textSize = 24f
        textPaint.color = withAlpha(palette.backInk, 0.42f)
        native.drawText(backDateText, 0f, 218f, textPaint)
        native.restore()

        native.restore()

        paint.style = Paint.Style.STROKE
        paint.shader = shaders.innerRing
        paint.alpha = 215
        paint.strokeWidth = 2.6f
        native.drawCircle(0f, 0f, 334f, paint)
        paint.alpha = 165
        paint.strokeWidth = 3.5f
        native.drawCircle(0f, 0f, 372f, paint)
        paint.alpha = 255

        native.restore()
    }

    native.restore()
}

private val WALL_DEPTH_COLORS = intArrayOf(0x57FFFFFF, 0x100B0824, 0x6206041C, 0x38B48CFF, 0x5CFFFFFF)
private val WALL_DEPTH_STOPS = floatArrayOf(0.00f, 0.16f, 0.52f, 0.86f, 1.00f)

private fun drawMilestoneMotif(
    canvas: android.graphics.Canvas,
    motif: MilestoneMotif,
    cx: Float,
    cy: Float,
    s: Float,
    paint: Paint,
) {
    when (motif) {
        MilestoneMotif.STAR4 -> drawAppleStar4(canvas, cx, cy, 128f * s, paint)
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

private fun drawAppleStar4(
    canvas: android.graphics.Canvas,
    cx: Float,
    cy: Float,
    r: Float,
    paint: Paint,
) {
    // Exact sharp concave 4-point star silhouette from milestone-badge-v3 (ctrl = 38/266, 48/266)
    val qx = r * (38f / 266f)
    val qy = r * (48f / 266f)
    val path = Path().apply {
        moveTo(cx, cy - r)
        quadTo(cx + qx, cy - qy, cx + r, cy)
        quadTo(cx + qx, cy + qy, cx, cy + r)
        quadTo(cx - qx, cy + qy, cx - r, cy)
        quadTo(cx - qx, cy - qy, cx, cy - r)
        close()
    }
    canvas.drawPath(path, paint)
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
