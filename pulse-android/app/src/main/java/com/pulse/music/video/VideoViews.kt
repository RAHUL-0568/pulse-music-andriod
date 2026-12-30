package com.pulse.music.video

import android.view.LayoutInflater
import android.widget.Toast
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import com.pulse.music.R
import com.pulse.music.domain.Song
import kotlinx.coroutines.launch

/** The picture only, filling the space (edges are cut off): the normal player buttons control it. */
@Composable
fun VideoBox(player: Player, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { context -> LayoutInflater.from(context).inflate(R.layout.video_fill, null) as PlayerView },
        update = { it.player = player },
        onRelease = { it.player = null }
    )
}

/** One button: download (audio, or audio + video), or once saved remove the download. */
@Composable
fun DownloadButton(
    song: Song?,
    videoAllowed: suspend () -> Boolean,
    download: (Song, Boolean) -> Unit,
    remove: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var askKind by remember { mutableStateOf<Song?>(null) }
    val context = LocalContext.current
    val pending by Downloads.pending.collectAsState()
    val changes by Downloads.changes.collectAsState()
    var askRemove by remember { mutableStateOf<Song?>(null) }
    val saved = remember(song?.id, changes) { song != null && Downloads.songFile(context, song.id) != null }

    if (song == null || song.id.startsWith("local_")) return
    IconButton(
        modifier = modifier,
        onClick = {
            when {
                song.id in pending -> Toast.makeText(context, "Still downloading", Toast.LENGTH_SHORT).show()
                saved -> askRemove = song
                // saving data: the song only, nothing to ask
                else -> scope.launch { if (videoAllowed()) askKind = song else download(song, false) }
            }
        }
    ) {
        if (song.id in pending) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
        else Icon(
            if (saved) Icons.Default.DownloadDone else Icons.Default.Download,
            contentDescription = if (saved) "Remove download" else "Download",
            tint = Color.White
        )
    }

    askKind?.let { wanted ->
        AlertDialog(
            onDismissRequest = { askKind = null },
            title = { Text("Download") },
            text = { Text(wanted.title) },
            confirmButton = { TextButton(onClick = { download(wanted, true); askKind = null }) { Text("Audio + video") } },
            dismissButton = { TextButton(onClick = { download(wanted, false); askKind = null }) { Text("Audio only") } }
        )
    }

    val chosen = askRemove ?: return
    AlertDialog(
        onDismissRequest = { askRemove = null },
        title = { Text("Remove download?") },
        text = { Text(chosen.title) },
        confirmButton = { TextButton(onClick = { remove(chosen); askRemove = null }) { Text("Remove") } },
        dismissButton = { TextButton(onClick = { askRemove = null }) { Text("Cancel") } }
    )
}
