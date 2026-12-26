package app.glimmer.downloader.ui

import android.net.Uri
import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.glimmer.downloader.AppController
import app.glimmer.downloader.HistoryItem
import app.glimmer.downloader.R
import app.glimmer.downloader.ui.theme.Glimmer
import java.util.Date

/** 文件库（MIT 自写）：下载好的文件都在这里，可收藏、打开、分享、删除。 */
@Composable
fun FilesScreen() {
    val P = Glimmer
    var favOnly by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { AppController.reloadHistory() }
    val all = AppController.history
    val shown = if (favOnly) all.filter { it.fav } else all

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.tab_files), fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = P.text, modifier = Modifier.weight(1f))
            FilterChip(
                selected = favOnly,
                onClick = { favOnly = !favOnly },
                label = { Text(stringResource(R.string.files_fav)) },
                leadingIcon = { Icon(Icons.Rounded.Star, null, modifier = Modifier.size(16.dp)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = P.tintAccent, selectedLabelColor = P.accent, selectedLeadingIconColor = P.accent,
                    labelColor = P.text2, containerColor = P.surface,
                ),
            )
        }
        if (shown.isEmpty()) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 30.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Rounded.Folder, null, tint = P.text4, modifier = Modifier.size(46.dp))
                Spacer(Modifier.height(12.dp))
                Text(stringResource(if (favOnly) R.string.files_empty_fav else R.string.files_empty_title), fontSize = 17.sp, color = P.text2, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.files_empty_sub), fontSize = 13.sp, color = P.text3, textAlign = TextAlign.Center, lineHeight = 19.sp)
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(shown, key = { it.id }) { item -> HistoryCard(item) }
            }
        }
    }
}

@Composable
private fun HistoryCard(item: HistoryItem) {
    val P = Glimmer
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    val isAudio = remember(item.uri) {
        runCatching { ctx.contentResolver.getType(Uri.parse(item.uri)).orEmpty().startsWith("audio/") }.getOrDefault(false)
    }
    Surface(shape = RoundedCornerShape(20.dp), color = P.surface, border = BorderStroke(1.dp, P.border)) {
        Row(
            Modifier.fillMaxWidth().clickable { AppController.openUri(ctx, item.uri) }.padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(P.subtle), contentAlignment = Alignment.Center) {
                Icon(if (isAudio) Icons.Rounded.MusicNote else Icons.Rounded.Movie, null, tint = P.text2, modifier = Modifier.size(21.dp))
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(item.title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = P.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PlatformTag(item.platform)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        listOfNotNull(
                            item.quality.takeIf { it.isNotBlank() },
                            fmtSize(item.size).takeIf { it.isNotEmpty() },
                            fmtAgo(item.ts),
                        ).joinToString(" · "),
                        fontSize = 12.sp, color = P.text3, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            RoundIconBtn(
                Icons.Rounded.Star, { AppController.toggleFav(item) }, size = 38.dp, iconSize = 19.dp,
                tint = if (item.fav) P.brand else P.text4,
                desc = stringResource(if (item.fav) R.string.files_unfav else R.string.files_fav),
            )
            Box {
                RoundIconBtn(Icons.Rounded.MoreVert, { menu = true }, size = 38.dp, iconSize = 19.dp, tint = P.text3)
                DropdownMenu(menu, { menu = false }, containerColor = P.surface, shape = RoundedCornerShape(14.dp)) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.files_action_open), color = P.text, fontSize = 15.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Movie, null, tint = P.text2, modifier = Modifier.size(19.dp)) },
                        onClick = { menu = false; AppController.openUri(ctx, item.uri) },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.files_action_share), color = P.text, fontSize = 15.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Share, null, tint = P.text2, modifier = Modifier.size(19.dp)) },
                        onClick = { menu = false; AppController.shareUri(ctx, item.uri) },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.files_action_delete), color = P.err, fontSize = 15.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = P.err, modifier = Modifier.size(19.dp)) },
                        onClick = { menu = false; askDelete = true },
                    )
                }
            }
        }
    }
    if (askDelete) {
        AlertDialog(
            onDismissRequest = { askDelete = false },
            containerColor = P.surface, shape = RoundedCornerShape(22.dp),
            title = { Text(stringResource(R.string.files_delete_title), color = P.text, fontSize = 18.sp) },
            text = { Text(stringResource(R.string.files_delete_text), color = P.text2, fontSize = 14.sp, lineHeight = 21.sp) },
            confirmButton = {
                TextButton(onClick = { askDelete = false; AppController.deleteHistory(item) }) {
                    Text(stringResource(R.string.files_action_delete), color = P.err)
                }
            },
            dismissButton = { TextButton(onClick = { askDelete = false }) { Text(stringResource(R.string.common_cancel), color = P.text2) } },
        )
    }
}

/** 多久以前（本地化：刚刚 / N 分钟前 / N 小时前 / 昨天 / 日期） */
@Composable
private fun fmtAgo(ts: Long): String {
    val ctx = LocalContext.current
    val now = System.currentTimeMillis()
    val diff = (now - ts).coerceAtLeast(0L)
    return when {
        diff < 60_000L -> stringResource(R.string.time_just_now)
        diff < 3600_000L -> stringResource(R.string.time_minutes_ago, (diff / 60_000L).toInt())
        diff < 24 * 3600_000L -> stringResource(R.string.time_hours_ago, (diff / 3600_000L).toInt())
        DateUtils.isToday(ts + 86400_000L) -> stringResource(R.string.time_yesterday)
        else -> android.text.format.DateFormat.getDateFormat(ctx).format(Date(ts))
    }
}
