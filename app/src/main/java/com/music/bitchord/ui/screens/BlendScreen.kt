package com.music.bitchord.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.data.blend.BlendEngine
import com.music.bitchord.data.blend.BlendOwner
import com.music.bitchord.data.blend.BlendPayloadV1
import com.music.bitchord.data.blend.BlendedTrack
import com.music.bitchord.data.blend.ParsedBlendInput
import com.music.bitchord.data.blend.SavedBlend
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.components.CoverPlaceholder
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

private enum class BlendTrackFilter { ALL, SHARED, A, B }

private enum class BlendSortOrder(val label: String) {
    DEFAULT("Default order"),
    REVERSED("Reversed order"),
    TITLE_ASC("Alphabetical (A–Z)"),
    ARTIST_ASC("Artist (A–Z)"),
}

private fun sortBlendedTracks(
    tracks: List<BlendedTrack>,
    order: BlendSortOrder,
): List<BlendedTrack> = when (order) {
    BlendSortOrder.DEFAULT -> tracks
    BlendSortOrder.REVERSED -> tracks.reversed()
    BlendSortOrder.TITLE_ASC -> tracks.sortedBy { it.seed.title.lowercase(Locale.ROOT) }
    BlendSortOrder.ARTIST_ASC -> tracks.sortedWith(
        compareBy<BlendedTrack>(
            { it.seed.artist.split(',', '&', '•').firstOrNull()?.trim().orEmpty().lowercase(Locale.ROOT) },
            {
                val art = it.seed.artworkUrl?.trim().orEmpty()
                if (art.isNotBlank() && !art.contains("ytimg.com")) art else ""
            },
            { it.seed.title.lowercase(Locale.ROOT) },
        )
    )
}

@Composable
private fun BlendPlaylistCover(
    artworkUrls: List<String>,
    cornerRadius: Dp = 16.dp,
    modifier: Modifier = Modifier,
) {
    val distinctUrls = remember(artworkUrls) { artworkUrls.distinct().take(4) }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        when {
            distinctUrls.size >= 4 -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        CoverTile(distinctUrls[0], Modifier.weight(1f).fillMaxHeight())
                        CoverTile(distinctUrls[1], Modifier.weight(1f).fillMaxHeight())
                    }
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        CoverTile(distinctUrls[2], Modifier.weight(1f).fillMaxHeight())
                        CoverTile(distinctUrls[3], Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
            distinctUrls.isNotEmpty() -> {
                CoverTile(distinctUrls[0], Modifier.fillMaxSize())
            }
            else -> {
                CoverPlaceholder(icon = Icons.Rounded.People, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun CoverTile(url: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier) {
        CoverPlaceholder(icon = Icons.Rounded.MusicNote, modifier = Modifier.fillMaxSize())
        AsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private fun formatPlaylistDuration(tracks: List<BlendedTrack>): String? {
    val totalSec = tracks.sumOf { it.seed.durationSec ?: 0 }
    if (totalSec <= 0) return null
    val totalMin = (totalSec / 60.0).roundToInt()
    val hrs = totalMin / 60
    val mins = totalMin % 60
    return if (hrs > 0) "${hrs}h ${mins}m" else "${max(1, mins)}m"
}

private fun formatTrackDuration(sec: Int?): String? {
    if (sec == null || sec <= 0) return null
    val m = sec / 60
    val s = sec % 60
    return "%d:%02d".format(Locale.US, m, s)
}

@Composable
fun BlendScreen(
    incomingPayload: ParsedBlendInput?,
    onPayloadHandled: () -> Unit,
    onPlaySongs: (songs: List<Song>, startIndex: Int, title: String) -> Unit,
    contentPadding: PaddingValues = PaddingValues(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        BlendEngine.ensureLoaded(context)
    }

    val blends by BlendEngine.blends.collectAsStateWithLifecycle()
    val pendingBlends by BlendEngine.pendingBlends.collectAsStateWithLifecycle()
    var displayName by rememberSaveable { mutableStateOf(BlendEngine.getDisplayName(context)) }
    var serverUrl by rememberSaveable { mutableStateOf(BlendEngine.getServerUrl(context)) }
    var showServerField by rememberSaveable { mutableStateOf(false) }
    var showCreatePanel by rememberSaveable { mutableStateOf(false) }
    var openedBlendId by rememberSaveable { mutableStateOf<String?>(null) }
    var activeFilter by remember { mutableStateOf(BlendTrackFilter.ALL) }
    var sortOrder by remember { mutableStateOf(BlendSortOrder.DEFAULT) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var inviteUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var joinInput by rememberSaveable { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    val openedBlend: SavedBlend? = remember(blends, openedBlendId) {
        openedBlendId?.let { id -> blends.firstOrNull { it.id == id } }
    }

    BackHandler(enabled = openedBlend != null) {
        openedBlendId = null
    }

    LaunchedEffect(openedBlend?.id) {
        activeFilter = BlendTrackFilter.ALL
        sortOrder = BlendSortOrder.DEFAULT
        sortMenuOpen = false
    }

    val filteredTracks: List<BlendedTrack> = remember(openedBlend, activeFilter, sortOrder) {
        val list = openedBlend?.tracks.orEmpty()
        val filtered = when (activeFilter) {
            BlendTrackFilter.ALL -> list
            BlendTrackFilter.SHARED -> list.filter { it.owner == BlendOwner.BOTH }
            BlendTrackFilter.A -> list.filter { it.owner == BlendOwner.A }
            BlendTrackFilter.B -> list.filter { it.owner == BlendOwner.B }
        }
        sortBlendedTracks(filtered, sortOrder)
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
    }

    fun shareText(subject: String, text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(send, "Share Zen Blend"))
    }

    suspend fun processParsedInput(parsed: ParsedBlendInput) {
        busy = true
        errorMessage = null
        try {
            when (parsed) {
                is ParsedBlendInput.Room -> {
                    val me = BlendEngine.buildMyProfile(context, displayName)
                    if (me.tracks.isEmpty()) {
                        errorMessage = "Play a few songs first so Zen has listening stats to blend."
                        return
                    }
                    BlendEngine.joinRoomOnServer(context, parsed.code, me)
                        .onSuccess { joined ->
                            openedBlendId = joined.id
                            showCreatePanel = false
                            statusMessage =
                                "Blended with ${joined.profileA.name} (${joined.matchPercent}% Taste Match)!"
                        }
                        .onFailure { err ->
                            errorMessage = err.message ?: "Could not join Blend room."
                        }
                }
                is ParsedBlendInput.Payload -> {
                    val payload = parsed.payload
                    if (payload.kind == "merged" && payload.b != null) {
                        val merged = BlendEngine.mixProfiles(payload.a, payload.b, payload.blendId)
                        BlendEngine.upsertBlend(context, merged)
                        openedBlendId = merged.id
                        showCreatePanel = false
                        statusMessage = "Synced ${merged.title} (${merged.matchPercent}% Taste Match)."
                        return
                    }
                    val me = BlendEngine.buildMyProfile(context, displayName)
                    if (me.tracks.isEmpty()) {
                        errorMessage = "Play a few songs first so Zen has listening stats to blend."
                        return
                    }
                    val mixed = BlendEngine.mixProfiles(payload.a, me, payload.blendId)
                    BlendEngine.upsertBlend(context, mixed)
                    openedBlendId = mixed.id
                    showCreatePanel = false
                    statusMessage = "Blended with ${payload.a.name} (${mixed.matchPercent}% Taste Match)!"
                }
            }
        } finally {
            busy = false
        }
    }

    LaunchedEffect(incomingPayload) {
        val parsed = incomingPayload ?: return@LaunchedEffect
        processParsedInput(parsed)
        onPayloadHandled()
    }

    LaunchedEffect(pendingBlends) {
        if (pendingBlends.isEmpty()) return@LaunchedEffect
        while (isActive) {
            for (pending in pendingBlends) {
                val resolved = BlendEngine.pollRoomOnServer(context, pending.code)
                if (resolved != null) {
                    openedBlendId = resolved.id
                    showCreatePanel = false
                    statusMessage = "${resolved.profileB.name} joined your Blend (${resolved.matchPercent}% Taste Match)!"
                }
            }
            delay(3_500L)
        }
    }

    val primaryText = MaterialTheme.colorScheme.onBackground
    val secondaryText = MaterialTheme.colorScheme.onSurfaceVariant
    val pillBg = Color.White.copy(alpha = 0.12f)
    val cardBg = Color.White.copy(alpha = 0.08f)
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = primaryText,
        unfocusedTextColor = primaryText,
        focusedBorderColor = primaryText.copy(alpha = 0.6f),
        unfocusedBorderColor = primaryText.copy(alpha = 0.22f),
        focusedLabelColor = primaryText.copy(alpha = 0.85f),
        unfocusedLabelColor = secondaryText,
        cursorColor = primaryText,
    )

    CompositionLocalProvider(LocalContentColor provides primaryText) {
        if (openedBlend != null) {
            // ── Opened Blend Playlist Detail View (Native App Style) ──────────
            val coverUrls = openedBlend.tracks.map { it.resolvedArtworkUrl }
            val durText = formatPlaylistDuration(openedBlend.tracks)
            val metaLine = buildList {
                add("Playlist")
                add("${openedBlend.tracks.size} Tracks")
                if (durText != null) add(durText)
            }.joinToString(" · ")
            val sharedCount = openedBlend.tracks.count { it.owner == BlendOwner.BOTH }
            val aCount = openedBlend.tracks.count { it.owner == BlendOwner.A }
            val bCount = openedBlend.tracks.count { it.owner == BlendOwner.B }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = contentPadding.calculateTopPadding() + 8.dp,
                    bottom = contentPadding.calculateBottomPadding() + 28.dp,
                    start = 16.dp,
                    end = 16.dp,
                ),
            ) {
                // Top Row: Back to All Blends + Native Action Pill (Refresh · Share · Delete)
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = pillBg,
                            modifier = Modifier.clickable { openedBlendId = null },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "All Blends",
                                    tint = primaryText,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "All Blends",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = primaryText,
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = pillBg,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            ) {
                                Box {
                                    IconButton(
                                        onClick = { sortMenuOpen = true },
                                        modifier = Modifier.size(40.dp),
                                    ) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.Sort,
                                            contentDescription = "Sort Playlist",
                                            tint = primaryText,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = sortMenuOpen,
                                        onDismissRequest = { sortMenuOpen = false },
                                        modifier = Modifier.background(Color(0xFF1C1C1E)),
                                    ) {
                                        BlendSortOrder.entries.forEach { option ->
                                            val selected = option == sortOrder
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = option.label,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                        color = primaryText,
                                                    )
                                                },
                                                trailingIcon = if (selected) {
                                                    {
                                                        Icon(
                                                            Icons.Rounded.Check,
                                                            contentDescription = null,
                                                            tint = primaryText,
                                                            modifier = Modifier.size(18.dp),
                                                        )
                                                    }
                                                } else {
                                                    null
                                                },
                                                onClick = {
                                                    sortOrder = option
                                                    sortMenuOpen = false
                                                },
                                            )
                                        }
                                    }
                                }

                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            busy = true
                                            try {
                                                val me = BlendEngine.buildMyProfile(context, displayName)
                                                if (me.tracks.isNotEmpty()) {
                                                    val synced = openedBlend.roomCode?.let {
                                                        BlendEngine.refreshRoomOnServer(context, it, me)
                                                    }
                                                    if (synced != null) {
                                                        statusMessage = "Synced & refreshed (${synced.matchPercent}% match)."
                                                    } else {
                                                        val isA = openedBlend.profileA.id == me.id
                                                        val refreshed = BlendEngine.mixProfiles(
                                                            a = if (isA) me else openedBlend.profileA,
                                                            b = if (isA) openedBlend.profileB else me,
                                                            blendId = openedBlend.id,
                                                            roomCode = openedBlend.roomCode,
                                                        )
                                                        BlendEngine.upsertBlend(context, refreshed)
                                                        statusMessage = "Refreshed (${refreshed.matchPercent}% match)."
                                                    }
                                                }
                                            } finally {
                                                busy = false
                                            }
                                        }
                                    },
                                    enabled = !busy,
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    if (busy) {
                                        CircularProgressIndicator(
                                            color = primaryText,
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                        )
                                    } else {
                                        Icon(
                                            Icons.Rounded.Refresh,
                                            contentDescription = "Refresh Blend",
                                            tint = primaryText,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = {
                                        BlendEngine.deleteBlend(context, openedBlend.id)
                                        openedBlendId = null
                                    },
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Delete Blend",
                                        tint = primaryText,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Centered Hero Artwork + Title + Native [Shuffle] [Play] [Share] Buttons
                item {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 18.dp),
                    ) {
                        BlendPlaylistCover(
                            artworkUrls = coverUrls,
                            cornerRadius = 16.dp,
                            modifier = Modifier.size(244.dp),
                        )

                        Spacer(Modifier.height(18.dp))

                        Text(
                            text = openedBlend.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = primaryText,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )

                        Spacer(Modifier.height(4.dp))

                        Text(
                            text = "${openedBlend.matchPercent}% Taste Match" +
                                if (openedBlend.sharedArtists.isNotEmpty()) {
                                    " · ${openedBlend.sharedArtists.take(2).joinToString(", ")}"
                                } else {
                                    ""
                                },
                            style = MaterialTheme.typography.bodyLarge,
                            color = primaryText.copy(alpha = 0.85f),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )

                        Spacer(Modifier.height(3.dp))

                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = secondaryText,
                            textAlign = TextAlign.Center,
                        )

                        Spacer(Modifier.height(20.dp))

                        // Exact App Playlist Action Row: Circle Shuffle · White Pill Play · Circle Share
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = pillBg,
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = openedBlend.tracks.isNotEmpty()) {
                                        val list = if (filteredTracks.isNotEmpty()) filteredTracks else openedBlend.tracks
                                        val songs = list.map { it.toSong() }.shuffled()
                                        if (songs.isNotEmpty()) onPlaySongs(songs, 0, openedBlend.title)
                                    },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.Shuffle,
                                        contentDescription = "Shuffle",
                                        tint = primaryText,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }

                            Surface(
                                shape = CircleShape,
                                color = Color.White,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = openedBlend.tracks.isNotEmpty()) {
                                        val list = if (filteredTracks.isNotEmpty()) filteredTracks else openedBlend.tracks
                                        val songs = list.map { it.toSong() }
                                        if (songs.isNotEmpty()) onPlaySongs(songs, 0, openedBlend.title)
                                    },
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    Icon(
                                        Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.Black,
                                        modifier = Modifier.size(22.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Play",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.Black,
                                    )
                                }
                            }

                            Surface(
                                shape = CircleShape,
                                color = pillBg,
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        val shareUrl = openedBlend.roomCode?.let { BlendEngine.buildRoomUrl(it) }
                                            ?: BlendEngine.buildWebUrl(
                                                BlendPayloadV1(
                                                    v = 1,
                                                    kind = "merged",
                                                    blendId = openedBlend.id,
                                                    a = openedBlend.profileA,
                                                    b = openedBlend.profileB,
                                                )
                                            )
                                        shareText(
                                            "Zen Blend: ${openedBlend.title}",
                                            "Open our ${openedBlend.matchPercent}% Taste Match Blend playlist on Zen: $shareUrl",
                                        )
                                    },
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.Share,
                                        contentDescription = "Share Blend",
                                        tint = primaryText,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }

                        if (statusMessage != null) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = statusMessage!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = secondaryText,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }

                // Contributor Filter Pills
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val chips = buildList {
                            add(BlendTrackFilter.ALL to "All (${openedBlend.tracks.size})")
                            if (sharedCount > 0) add(BlendTrackFilter.SHARED to "Shared ($sharedCount)")
                            add(BlendTrackFilter.A to "${openedBlend.profileA.name} ($aCount)")
                            add(BlendTrackFilter.B to "${openedBlend.profileB.name} ($bCount)")
                        }
                        chips.forEach { (filterKey, label) ->
                            val selected = activeFilter == filterKey
                            Surface(
                                shape = CircleShape,
                                color = if (selected) Color.White else pillBg,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { activeFilter = filterKey },
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) Color.Black else primaryText,
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                }

                // Native Playlist Track Rows
                itemsIndexed(
                    items = filteredTracks,
                    key = { idx, item -> "${item.seed.videoId}_$idx" },
                ) { idx, item ->
                    val badge = when (item.owner) {
                        BlendOwner.BOTH -> "Both"
                        BlendOwner.A -> openedBlend.profileA.name
                        BlendOwner.B -> openedBlend.profileB.name
                    }
                    val trackDur = formatTrackDuration(item.seed.durationSec)
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val songs = filteredTracks.map { it.toSong() }
                                    onPlaySongs(songs, idx, openedBlend.title)
                                }
                                .padding(vertical = 9.dp, horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                            ) {
                                CoverPlaceholder(
                                    icon = Icons.Rounded.MusicNote,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                AsyncImage(
                                    model = item.resolvedArtworkUrl,
                                    contentDescription = item.seed.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.seed.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(1.dp))
                                Text(
                                    text = item.seed.artist,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                if (trackDur != null) {
                                    Text(
                                        text = trackDur,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = secondaryText,
                                    )
                                }
                                Text(
                                    text = badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (item.owner == BlendOwner.BOTH) primaryText else secondaryText,
                                    maxLines = 1,
                                )
                            }
                        }
                        if (idx < filteredTracks.lastIndex) {
                            HorizontalDivider(
                                color = Color.White.copy(alpha = 0.08f),
                                modifier = Modifier.padding(start = 62.dp),
                            )
                        }
                    }
                }
            }
        } else {
            // ── Vertical "Down to Down" Blend Playlists List ──────────────────
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = contentPadding.calculateTopPadding() + 8.dp,
                    bottom = contentPadding.calculateBottomPadding() + 28.dp,
                    start = 16.dp,
                    end = 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Blend",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = primaryText,
                            )
                            Text(
                                text = "Shared playlists synced across Android & Web",
                                style = MaterialTheme.typography.bodySmall,
                                color = secondaryText,
                            )
                        }

                        Surface(
                            shape = CircleShape,
                            color = if (showCreatePanel) pillBg else Color.White,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { showCreatePanel = !showCreatePanel },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            ) {
                                Icon(
                                    if (showCreatePanel) Icons.Rounded.Close else Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = if (showCreatePanel) primaryText else Color.Black,
                                    modifier = Modifier.size(17.dp),
                                )
                                Text(
                                    text = if (showCreatePanel) "Close" else "New / Join",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (showCreatePanel) primaryText else Color.Black,
                                )
                            }
                        }
                    }
                }

                // Status / Error Banner
                if (statusMessage != null || errorMessage != null) {
                    item {
                        val isError = errorMessage != null
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isError) MaterialTheme.colorScheme.errorContainer else cardBg,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = errorMessage ?: statusMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isError) MaterialTheme.colorScheme.onErrorContainer else primaryText,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = {
                                        statusMessage = null
                                        errorMessage = null
                                    },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Dismiss",
                                        tint = primaryText,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Create / Join Panel (open automatically if no blends exist yet)
                if (showCreatePanel || (blends.isEmpty() && pendingBlends.isEmpty())) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = cardBg,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    OutlinedTextField(
                                        value = displayName,
                                        onValueChange = {
                                            displayName = it
                                            BlendEngine.setDisplayName(context, it)
                                        },
                                        label = { Text("Your Display Name") },
                                        singleLine = true,
                                        colors = fieldColors,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f),
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = pillBg,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .clickable { showServerField = !showServerField },
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Rounded.Settings,
                                                contentDescription = "Sync Server Settings",
                                                tint = primaryText,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                }

                                if (showServerField) {
                                    OutlinedTextField(
                                        value = serverUrl,
                                        onValueChange = {
                                            serverUrl = it
                                            BlendEngine.setServerUrl(context, it)
                                        },
                                        label = { Text("Sync Server URL") },
                                        placeholder = { Text("https://zen-listen-together.onrender.com", color = secondaryText) },
                                        singleLine = true,
                                        colors = fieldColors,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (busy) Color.White.copy(alpha = 0.5f) else Color.White,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(46.dp)
                                            .clip(CircleShape)
                                            .clickable(enabled = !busy) {
                                                scope.launch {
                                                    busy = true
                                                    errorMessage = null
                                                    statusMessage = null
                                                    try {
                                                        val me = BlendEngine.buildMyProfile(context, displayName)
                                                        if (me.tracks.isEmpty()) {
                                                            errorMessage = "Play a few songs first to build your taste snapshot."
                                                            return@launch
                                                        }
                                                        val pending = BlendEngine.createRoomOnServer(context, me)
                                                        if (pending != null) {
                                                            inviteUrl = pending.shareUrl
                                                            statusMessage =
                                                                "Blend room ${pending.code} created! Appears here automatically once they join."
                                                            shareText(
                                                                "Join ${me.name}'s Zen Blend",
                                                                "Blend our music taste on Zen (code ${pending.code}): ${pending.shareUrl}",
                                                            )
                                                        } else {
                                                            val fallbackUrl = BlendEngine.buildWebUrl(
                                                                BlendPayloadV1(
                                                                    v = 1,
                                                                    kind = "invite",
                                                                    blendId = "blend_${System.currentTimeMillis()}",
                                                                    a = me,
                                                                )
                                                            )
                                                            inviteUrl = fallbackUrl
                                                            statusMessage = "Offline invite link created."
                                                            shareText("Join ${me.name}'s Zen Blend", fallbackUrl)
                                                        }
                                                    } finally {
                                                        busy = false
                                                    }
                                                }
                                            },
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center,
                                            modifier = Modifier.fillMaxSize(),
                                        ) {
                                            Icon(
                                                Icons.Rounded.PersonAdd,
                                                contentDescription = null,
                                                tint = Color.Black,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = if (busy) "Creating…" else "Create & Share Invite",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color.Black,
                                            )
                                        }
                                    }

                                    if (inviteUrl != null) {
                                        Surface(
                                            shape = CircleShape,
                                            color = pillBg,
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(CircleShape)
                                                .clickable { copyToClipboard("Zen Blend Invite", inviteUrl!!) },
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    Icons.Rounded.ContentCopy,
                                                    contentDescription = "Copy Link",
                                                    tint = primaryText,
                                                    modifier = Modifier.size(19.dp),
                                                )
                                            }
                                        }
                                    }
                                }

                                HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

                                OutlinedTextField(
                                    value = joinInput,
                                    onValueChange = { joinInput = it },
                                    label = { Text("6-letter code or Blend link") },
                                    singleLine = true,
                                    colors = fieldColors,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                )

                                Surface(
                                    shape = CircleShape,
                                    color = if (!busy && joinInput.isNotBlank()) pillBg else Color.White.copy(alpha = 0.05f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp)
                                        .clip(CircleShape)
                                        .clickable(enabled = !busy && joinInput.isNotBlank()) {
                                            val parsed = BlendEngine.parseInput(joinInput)
                                            if (parsed == null) {
                                                errorMessage = "Invalid Blend code or link."
                                            } else {
                                                joinInput = ""
                                                scope.launch { processParsedInput(parsed) }
                                            }
                                        },
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.fillMaxSize(),
                                    ) {
                                        Icon(
                                            Icons.Rounded.People,
                                            contentDescription = null,
                                            tint = if (!busy && joinInput.isNotBlank()) primaryText else secondaryText,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Join Blend",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (!busy && joinInput.isNotBlank()) primaryText else secondaryText,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Pending Invites Waiting for Friend
                items(items = pendingBlends, key = { "pending_${it.code}" }) { pending ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = cardBg,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = primaryText,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "Waiting for friend…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = primaryText,
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = pillBg,
                                    ) {
                                        Text(
                                            text = pending.code,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontFamily = FontFamily.Monospace,
                                            color = primaryText,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = "Updates automatically once they open your link.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = secondaryText,
                                )
                            }
                            IconButton(onClick = { copyToClipboard("Zen Blend Link", pending.shareUrl) }) {
                                Icon(
                                    Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy Link",
                                    tint = primaryText,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(onClick = { BlendEngine.removePending(context, pending.code) }) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Dismiss",
                                    tint = secondaryText,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                // Vertical Down-to-Down Saved Blend Playlists
                if (blends.isNotEmpty()) {
                    item {
                        Text(
                            text = "Your Blends",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = primaryText,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }

                    itemsIndexed(
                        items = blends,
                        key = { _, b -> b.id },
                    ) { idx, blend ->
                        val coverUrls = blend.tracks.map { it.resolvedArtworkUrl }
                        val dur = formatPlaylistDuration(blend.tracks)
                        val subLine = buildList {
                            add("${blend.matchPercent}% Taste Match")
                            add("${blend.tracks.size} tracks")
                            if (dur != null) add(dur)
                        }.joinToString(" · ")

                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { openedBlendId = blend.id }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                BlendPlaylistCover(
                                    artworkUrls = coverUrls,
                                    cornerRadius = 10.dp,
                                    modifier = Modifier.size(62.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = blend.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = primaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = secondaryText,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = subLine,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = secondaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (blend.sharedArtists.isNotEmpty()) {
                                        Text(
                                            text = "Both listen to ${blend.sharedArtists.take(2).joinToString(", ")}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = secondaryText.copy(alpha = 0.8f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Icon(
                                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "Open Playlist",
                                    tint = secondaryText,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            if (idx < blends.lastIndex) {
                                HorizontalDivider(
                                    color = Color.White.copy(alpha = 0.08f),
                                    modifier = Modifier.padding(start = 78.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
