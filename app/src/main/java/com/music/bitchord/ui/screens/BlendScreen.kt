package com.music.bitchord.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import kotlin.math.max
import kotlin.math.roundToInt

private enum class BlendTrackFilter { ALL, SHARED, A, B }

@Composable
private fun BlendPlaylistCover(
    artworkUrls: List<String>,
    modifier: Modifier = Modifier,
) {
    val distinctUrls = remember(artworkUrls) { artworkUrls.distinct().take(4) }
    Surface(
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 10.dp,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = modifier,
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
    return if (hrs > 0) "$hrs hr $mins min" else "${max(1, mins)} min"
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
    var showCreatePanel by rememberSaveable { mutableStateOf(true) }
    var initializedPanel by rememberSaveable { mutableStateOf(false) }
    var selectedBlendId by rememberSaveable { mutableStateOf<String?>(null) }
    var activeFilter by remember { mutableStateOf(BlendTrackFilter.ALL) }
    var inviteUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var joinInput by rememberSaveable { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(blends.size) {
        if (!initializedPanel && blends.isNotEmpty()) {
            showCreatePanel = false
            initializedPanel = true
        }
    }

    val activeBlend: SavedBlend? = remember(blends, selectedBlendId) {
        blends.firstOrNull { it.id == selectedBlendId } ?: blends.firstOrNull()
    }

    LaunchedEffect(activeBlend?.id) {
        activeFilter = BlendTrackFilter.ALL
    }

    val filteredTracks: List<BlendedTrack> = remember(activeBlend, activeFilter) {
        val list = activeBlend?.tracks.orEmpty()
        when (activeFilter) {
            BlendTrackFilter.ALL -> list
            BlendTrackFilter.SHARED -> list.filter { it.owner == BlendOwner.BOTH }
            BlendTrackFilter.A -> list.filter { it.owner == BlendOwner.A }
            BlendTrackFilter.B -> list.filter { it.owner == BlendOwner.B }
        }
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
                            selectedBlendId = joined.id
                            showCreatePanel = false
                            statusMessage =
                                "Blended with ${joined.profileA.name} (${joined.matchPercent}% Taste Match)! Synced automatically."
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
                        selectedBlendId = merged.id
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
                    selectedBlendId = mixed.id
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
                    selectedBlendId = resolved.id
                    showCreatePanel = false
                    statusMessage = "${resolved.profileB.name} joined your Blend (${resolved.matchPercent}% Taste Match)!"
                }
            }
            delay(3_500L)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 6.dp,
            bottom = contentPadding.calculateBottomPadding() + 28.dp,
            start = 16.dp,
            end = 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Top Playlist Selector + New / Join Toggle
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (showCreatePanel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.clickable { showCreatePanel = !showCreatePanel },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Icon(
                            if (showCreatePanel) Icons.Rounded.Close else Icons.Rounded.Add,
                            contentDescription = null,
                            tint = if (showCreatePanel) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = if (showCreatePanel) "Close" else "New / Join",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (showCreatePanel) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }

                blends.forEach { b ->
                    val selected = b.id == activeBlend?.id
                    Surface(
                        shape = CircleShape,
                        color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.clickable { selectedBlendId = b.id },
                    ) {
                        Text(
                            text = "${b.title} · ${b.matchPercent}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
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
                    color = if (isError) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = errorMessage ?: statusMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isError) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = {
                                statusMessage = null
                                errorMessage = null
                            },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // Pending Blends Waiting for Friend to Join
        items(items = pendingBlends, key = { "pending_${it.code}" }) { pending ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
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
                        tint = MaterialTheme.colorScheme.onSurface,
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
                            )
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
                            ) {
                                Text(
                                    text = pending.code,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                        Text(
                            text = "Your playlist appears automatically once they open your link.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { copyToClipboard("Zen Blend Link", pending.shareUrl) }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Link", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { BlendEngine.removePending(context, pending.code) }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss", modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        // Collapsible Create / Join Drawer
        if (showCreatePanel) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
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
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { showServerField = !showServerField }) {
                                Icon(Icons.Rounded.Settings, contentDescription = "Sync Server Settings")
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
                                placeholder = { Text("https://zen-listen-together.onrender.com") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Button(
                                onClick = {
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
                                                    "Blend room ${pending.code} created! Your playlist will appear automatically once they join."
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
                                enabled = !busy,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (busy) "Creating…" else "Create & Share Invite")
                            }

                            if (inviteUrl != null) {
                                FilledTonalButton(
                                    onClick = { copyToClipboard("Zen Blend Invite", inviteUrl!!) },
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(18.dp))
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                        OutlinedTextField(
                            value = joinInput,
                            onValueChange = { joinInput = it },
                            label = { Text("Enter 6-letter code or paste Blend link") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        FilledTonalButton(
                            onClick = {
                                val parsed = BlendEngine.parseInput(joinInput)
                                if (parsed == null) {
                                    errorMessage = "Invalid Blend code or link."
                                } else {
                                    joinInput = ""
                                    scope.launch { processParsedInput(parsed) }
                                }
                            },
                            enabled = !busy && joinInput.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.People, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Join Blend")
                        }
                    }
                }
            }
        }

        // Apple Music / Zen Playlist Hero Header & Tracklist
        if (activeBlend != null) {
            val coverUrls = activeBlend.tracks.map { it.resolvedArtworkUrl }
            val durText = formatPlaylistDuration(activeBlend.tracks)
            val metaLine = buildList {
                add("${activeBlend.tracks.size} songs")
                if (durText != null) add(durText)
            }.joinToString(" · ")
            val sharedCount = activeBlend.tracks.count { it.owner == BlendOwner.BOTH }
            val aCount = activeBlend.tracks.count { it.owner == BlendOwner.A }
            val bCount = activeBlend.tracks.count { it.owner == BlendOwner.B }

            item {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 4.dp),
                ) {
                    BlendPlaylistCover(
                        artworkUrls = coverUrls,
                        modifier = Modifier.size(216.dp),
                    )

                    Spacer(Modifier.height(16.dp))

                    Text(
                        text = activeBlend.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )

                    Spacer(Modifier.height(4.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Zen Blend Playlist · ${activeBlend.matchPercent}% Taste Match",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Spacer(Modifier.height(2.dp))

                    Text(
                        text = if (activeBlend.sharedArtists.isNotEmpty()) {
                            "$metaLine · Both listen to ${activeBlend.sharedArtists.take(3).joinToString(", ")}"
                        } else {
                            metaLine
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )

                    Spacer(Modifier.height(16.dp))

                    // Primary Play + Shuffle Buttons
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Button(
                            onClick = {
                                val list = if (filteredTracks.isNotEmpty()) filteredTracks else activeBlend.tracks
                                val songs = list.map { it.toSong() }
                                if (songs.isNotEmpty()) {
                                    onPlaySongs(songs, 0, activeBlend.title)
                                }
                            },
                            enabled = activeBlend.tracks.isNotEmpty(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(46.dp),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Play", fontWeight = FontWeight.SemiBold)
                        }

                        FilledTonalButton(
                            onClick = {
                                val list = if (filteredTracks.isNotEmpty()) filteredTracks else activeBlend.tracks
                                val songs = list.map { it.toSong() }.shuffled()
                                if (songs.isNotEmpty()) {
                                    onPlaySongs(songs, 0, activeBlend.title)
                                }
                            },
                            enabled = activeBlend.tracks.isNotEmpty(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(46.dp),
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Shuffle", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    // Secondary Playlist Actions (Share, Refresh, Delete)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalButton(
                            onClick = {
                                val shareUrl = activeBlend.roomCode?.let { BlendEngine.buildRoomUrl(it) }
                                    ?: BlendEngine.buildWebUrl(
                                        BlendPayloadV1(
                                            v = 1,
                                            kind = "merged",
                                            blendId = activeBlend.id,
                                            a = activeBlend.profileA,
                                            b = activeBlend.profileB,
                                        )
                                    )
                                shareText(
                                    "Zen Blend: ${activeBlend.title}",
                                    "Open our ${activeBlend.matchPercent}% Taste Match Blend playlist on Zen: $shareUrl",
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share", style = MaterialTheme.typography.labelMedium)
                        }

                        IconButton(
                            onClick = {
                                scope.launch {
                                    busy = true
                                    try {
                                        val me = BlendEngine.buildMyProfile(context, displayName)
                                        if (me.tracks.isNotEmpty()) {
                                            val synced = activeBlend.roomCode?.let {
                                                BlendEngine.refreshRoomOnServer(context, it, me)
                                            }
                                            if (synced != null) {
                                                statusMessage = "Synced & refreshed (${synced.matchPercent}% Taste Match)."
                                            } else {
                                                val isA = activeBlend.profileA.id == me.id
                                                val refreshed = BlendEngine.mixProfiles(
                                                    a = if (isA) me else activeBlend.profileA,
                                                    b = if (isA) activeBlend.profileB else me,
                                                    blendId = activeBlend.id,
                                                    roomCode = activeBlend.roomCode,
                                                )
                                                BlendEngine.upsertBlend(context, refreshed)
                                                statusMessage = "Refreshed (${refreshed.matchPercent}% Taste Match)."
                                            }
                                        }
                                    } finally {
                                        busy = false
                                    }
                                }
                            },
                            enabled = !busy,
                        ) {
                            if (busy) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh Blend")
                            }
                        }

                        IconButton(
                            onClick = {
                                BlendEngine.deleteBlend(context, activeBlend.id)
                                if (selectedBlendId == activeBlend.id) selectedBlendId = null
                            },
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete Blend")
                        }
                    }
                }
            }

            // Contributor Filter Chips
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val chips = buildList {
                        add(BlendTrackFilter.ALL to "All (${activeBlend.tracks.size})")
                        if (sharedCount > 0) add(BlendTrackFilter.SHARED to "Shared ($sharedCount)")
                        add(BlendTrackFilter.A to "${activeBlend.profileA.name} ($aCount)")
                        add(BlendTrackFilter.B to "${activeBlend.profileB.name} ($bCount)")
                    }
                    chips.forEach { (filterKey, label) ->
                        val selected = activeFilter == filterKey
                        Surface(
                            shape = CircleShape,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.clickable { activeFilter = filterKey },
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            // Playlist Track Rows with Song Covers
            itemsIndexed(
                items = filteredTracks,
                key = { idx, item -> "${item.seed.videoId}_$idx" },
            ) { idx, item ->
                val badge = when (item.owner) {
                    BlendOwner.BOTH -> "Both"
                    BlendOwner.A -> activeBlend.profileA.name
                    BlendOwner.B -> activeBlend.profileB.name
                }
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                val songs = filteredTracks.map { it.toSong() }
                                onPlaySongs(songs, idx, activeBlend.title)
                            }
                            .padding(vertical = 8.dp, horizontal = 4.dp),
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
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = item.seed.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (item.owner == BlendOwner.BOTH) {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                            )
                        }
                    }
                    if (idx < filteredTracks.lastIndex) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                            modifier = Modifier.padding(start = 64.dp),
                        )
                    }
                }
            }
        } else if (pendingBlends.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Icon(
                            Icons.Rounded.People,
                            contentDescription = null,
                            modifier = Modifier.size(32.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "No Blend playlists yet",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Tap Create & Share Invite above — your playlist will appear here automatically once a friend opens your link.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}
