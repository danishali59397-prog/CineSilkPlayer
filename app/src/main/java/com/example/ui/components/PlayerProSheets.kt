package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.db.SceneBookmarkEntity
import com.example.player.ChapterMarker
import com.example.player.SrtSubtitleParser
import com.example.player.StoryboardFrame
import com.example.player.SubtitleCue
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OnAuroraCyan
import com.example.ui.theme.SilkError
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHigh
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DialogueFinderSheet(
    cues: List<SubtitleCue>,
    onJumpToMs: (Long) -> Unit,
    onLoadSubtitle: () -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val matches = remember(cues, query) {
        if (query.isBlank()) cues.take(40) else SrtSubtitleParser.searchCues(cues, query)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = AuroraCyan)
                Text("Live Dialogue Finder", style = MaterialTheme.typography.headlineMedium)
            }
            if (cues.isEmpty()) {
                Text(
                    "Load an external .SRT or .VTT subtitle file first to search every spoken line and jump instantaneously.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        onLoadSubtitle()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AuroraCyan, contentColor = OnAuroraCyan)
                ) {
                    Text("Load .SRT / .VTT")
                }
            } else {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search quote or word") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(matches) { cue ->
                        Surface(
                            onClick = {
                                onJumpToMs(cue.startMs)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = SurfaceHigh,
                            border = BorderStroke(1.dp, GlassBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = formatTimeMs(cue.startMs),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AuroraCyan
                                )
                                Text(
                                    text = cue.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryboardAndBookmarksSheet(
    frames: List<StoryboardFrame>,
    isGenerating: Boolean,
    bookmarks: List<SceneBookmarkEntity>,
    currentPositionMs: Long,
    onRequestGenerate: () -> Unit,
    onJumpToMs: (Long) -> Unit,
    onAddBookmark: (String) -> Unit,
    onDeleteBookmark: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var noteInput by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        if (frames.isEmpty()) onRequestGenerate()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceElevated
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.GridView, contentDescription = null, tint = AuroraCyan)
                    Text("Storyboard & Bookmarks", style = MaterialTheme.typography.headlineMedium)
                }
            }

            // Pin Scene Bookmark
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        label = { Text("Note at ${formatTimeMs(currentPositionMs)}") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = {
                            onAddBookmark(noteInput)
                            noteInput = ""
                        }
                    ) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = "Pin scene")
                    }
                }
            }

            // Saved Bookmarks
            if (bookmarks.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Bookmarks, contentDescription = null, tint = ChampagneGold, modifier = Modifier.size(18.dp))
                        Text("Pinned Scenes", style = MaterialTheme.typography.titleMedium)
                    }
                }
                items(bookmarks, key = { it.id }) { bm ->
                    Surface(
                        onClick = {
                            onJumpToMs(bm.positionMs)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = SurfaceHigh,
                        border = BorderStroke(1.dp, GlassBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (bm.thumbnailPath.isNotBlank()) {
                                AsyncImage(
                                    model = File(bm.thumbnailPath),
                                    contentDescription = bm.note,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(72.dp)
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(bm.note, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(formatTimeMs(bm.positionMs), style = MaterialTheme.typography.labelMedium, color = ChampagneGold)
                            }
                            IconButton(onClick = { onDeleteBookmark(bm.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete bookmark", tint = SilkError)
                            }
                        }
                    }
                }
            }

            // Storyboard grid
            item {
                Text("Scene Storyboard", style = MaterialTheme.typography.titleMedium)
                if (isGenerating) {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AuroraCyan)
                    }
                } else if (frames.isEmpty()) {
                    Text(
                        "Storyboard thumbnails are generated for local videos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        modifier = Modifier.fillMaxWidth().height(300.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(frames) { frame ->
                            Box(
                                modifier = Modifier
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onJumpToMs(frame.timestampMs)
                                        onDismiss()
                                    }
                            ) {
                                AsyncImage(
                                    model = File(frame.imagePath),
                                    contentDescription = formatTimeMs(frame.timestampMs),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Text(
                                    text = formatTimeMs(frame.timestampMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .background(ObsidianBlack.copy(alpha = 0.78f))
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChaptersBottomSheet(
    chapters: List<ChapterMarker>,
    currentPositionMs: Long,
    onJumpToMs: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.FormatListNumbered, contentDescription = null, tint = ChampagneGold)
                Text("Chapters (${chapters.size})", style = MaterialTheme.typography.headlineMedium)
            }
            chapters.forEachIndexed { idx, ch ->
                val nextStart = chapters.getOrNull(idx + 1)?.startMs ?: Long.MAX_VALUE
                val active = currentPositionMs in ch.startMs until nextStart
                Surface(
                    onClick = {
                        onJumpToMs(ch.startMs)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = if (active) ChampagneGold.copy(alpha = 0.16f) else SurfaceHigh,
                    border = BorderStroke(1.dp, if (active) ChampagneGold else GlassBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = ch.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (active) ChampagneGold else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = formatTimeMs(ch.startMs),
                            style = MaterialTheme.typography.labelMedium,
                            color = AuroraCyan
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClipAndAbRepeatSheet(
    abStartMs: Long?,
    abEndMs: Long?,
    currentPositionMs: Long,
    onSetA: () -> Unit,
    onSetB: () -> Unit,
    onClearLoop: () -> Unit,
    onClipMp4: () -> Unit,
    onExtractM4a: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Repeat, contentDescription = null, tint = AuroraCyan)
                Text("A–B Loop & Lossless Clipper", style = MaterialTheme.typography.headlineMedium)
            }
            Text(
                text = "Current: ${formatTimeMs(currentPositionMs)}  •  A: ${abStartMs?.let { formatTimeMs(it) } ?: "—"}  •  B: ${abEndMs?.let { formatTimeMs(it) } ?: "—"}",
                style = MaterialTheme.typography.labelMedium,
                color = ChampagneGold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilledTonalButton(onClick = onSetA, modifier = Modifier.weight(1f)) { Text("Set A") }
                FilledTonalButton(onClick = onSetB, modifier = Modifier.weight(1f)) { Text("Set B") }
                FilledTonalButton(onClick = onClearLoop, modifier = Modifier.weight(1f)) { Text("Clear") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        onClipMp4()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AuroraCyan, contentColor = OnAuroraCyan),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Clip MP4")
                }
                FilledTonalButton(
                    onClick = {
                        onExtractM4a()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Extract M4A")
                }
            }
            Text(
                "Zero re-encoding via native MediaExtractor + MediaMuxer. Saved to Movies/CineSilk Clips/ and Music/CineSilk/.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(18.dp))
        }
    }
}
