package com.music.bitchord.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.blend.BlendEngine
import com.music.bitchord.data.blend.BlendOwner
import com.music.bitchord.data.blend.BlendPayloadV1
import com.music.bitchord.data.blend.ParsedBlendInput
import com.music.bitchord.data.blend.SavedBlend
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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
    var selectedBlendId by rememberSaveable { mutableStateOf<String?>(null) }
    var inviteUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var joinInput by rememberSaveable { mutableStateOf("") }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    val activeBlend: SavedBlend? = remember(blends, selectedBlendId) {
        blends.firstOrNull { it.id == selectedBlendId } ?: blends.firstOrNull()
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

    // Automatically poll pending rooms so the creator's phone updates the moment someone joins
    LaunchedEffect(pendingBlends) {
        if (pendingBlends.isEmpty()) return@LaunchedEffect
        while (isActive) {
            for (pending in pendingBlends) {
                val resolved = BlendEngine.pollRoomOnServer(context, pending.code)
                if (resolved != null) {
                    selectedBlendId = resolved.id
                    statusMessage = "${resolved.profileB.name} joined your Blend (${resolved.matchPercent}% Taste Match)!"
                }
            }
            delay(3_500L)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
            start = 16.dp,
            end = 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = "Combine your music taste with a friend across Android and Web into a shared playlist that syncs automatically.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Create / Invite / Join Card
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
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = {
                            displayName = it
                            BlendEngine.setDisplayName(context, it)
                        },
                        label = { Text("Your Display Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )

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
                                                "Blend room ${pending.code} created! Your playlist will appear here automatically once your friend joins."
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

                    if (statusMessage != null) {
                        Text(
                            text = statusMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (errorMessage != null) {
                        Text(
                            text = errorMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }

        // Pending Blends Waiting for Friend to Join
        items(items = pendingBlends, key = { "pending_${it.code}" }) { pending ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp),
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
                            text = "Updates automatically once they open your link.",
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

        // Saved Blends Selector Row
        if (blends.size > 1) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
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
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }

        // Active Blend Header & Tracks
        if (activeBlend != null) {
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.width(68.dp).height(44.dp)) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                        .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
                                ) {
                                    Text(
                                        text = activeBlend.profileA.name.take(1).uppercase(),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .offset(x = 24.dp)
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f))
                                        .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
                                ) {
                                    Text(
                                        text = activeBlend.profileB.name.take(1).uppercase(),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeBlend.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${activeBlend.matchPercent}% Taste Match",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                if (activeBlend.sharedArtists.isNotEmpty()) {
                                    Text(
                                        text = "Both listen to ${activeBlend.sharedArtists.take(3).joinToString(", ")}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                onClick = {
                                    val songs = activeBlend.tracks.map { it.toSong() }
                                    if (songs.isNotEmpty()) {
                                        onPlaySongs(songs, 0, "Blend • ${activeBlend.title}")
                                    }
                                },
                                enabled = activeBlend.tracks.isNotEmpty(),
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Play")
                            }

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
                                        "Open our ${activeBlend.matchPercent}% Taste Match Blend on Zen: $shareUrl",
                                    )
                                },
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Share")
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
            }

            itemsIndexed(
                items = activeBlend.tracks,
                key = { idx, item -> "${item.seed.videoId}_$idx" },
            ) { idx, item ->
                val badge = when (item.owner) {
                    BlendOwner.BOTH -> "${activeBlend.profileA.name} & ${activeBlend.profileB.name}"
                    BlendOwner.A -> activeBlend.profileA.name
                    BlendOwner.B -> activeBlend.profileB.name
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val songs = activeBlend.tracks.map { it.toSong() }
                            onPlaySongs(songs, idx, "Blend • ${activeBlend.title}")
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        ) {
                            Icon(
                                Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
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
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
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
                            text = "No Blends yet",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Tap Create & Share Invite above — your playlist will appear here automatically once a friend opens your link.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
