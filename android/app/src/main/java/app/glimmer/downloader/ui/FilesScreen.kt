package app.glimmer.downloader.ui

import android.net.Uri
import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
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

/** 文件库（MIT 自写）：下载好的文件都在这里，可搜索、按类型/收藏筛选、收藏、打开、分享、导出、重命名、删除。 */
@Composable
fun FilesScreen() {
    val P = Glimmer
    var filter by rememberSaveable { mutableStateOf("all") } // all / video / audio / fav
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { AppController.reloadHistory() }
    val all = AppController.history
    val q = query.trim()
    val shown = all.filter { it ->
        val okType = when (filter) {
            "video" -> it.kind == "video"
            "audio" -> it.kind == "audio"
            "fav" -> it.fav
            else -> true
        }
        val okQuery = q.isEmpty() ||
            it.title.contains(q, ignoreCase = true) ||
            it.platform.contains(q, ignoreCase = true) ||
            it.quality.contains(q, ignoreCase = true)
        okType && okQuery
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.tab_files), fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = P.text, modifier = Modifier.weight(1f))
            if (all.isNotEmpty()) {
                Text(stringResource(R.string.files_count, shown.size), fontSize = 12.sp, color = P.text3)
            }
        }
        // 搜索框（按标题 / 平台 / 清晰度即时过滤）
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp).clip(RoundedCornerShape(16.dp))
                .background(P.surface).border(1.dp, P.border, RoundedCornerShape(16.dp))
                .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, tint = P.text3, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                textStyle = TextStyle(fontSize = 14.sp, color = P.text),
                cursorBrush = SolidColor(P.accent),
                modifier = Modifier.weight(1f).padding(vertical = 10.dp),
                decorationBox = { inner ->
                    Box {
                        if (query.isEmpty()) Text(stringResource(R.string.files_search_hint), fontSize = 14.sp, color = P.text4)
                        inner()
                    }
                },
            )
            if (query.isNotEmpty()) {
                RoundIconBtn(Icons.Rounded.Close, { query = "" }, size = 30.dp, iconSize = 15.dp, tint = P.text3)
            } else {
                Spacer(Modifier.width(8.dp))
            }
        }
        // 类型 / 收藏筛选
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, top = 9.dp, bottom = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                "all" to R.string.files_filter_all,
                "video" to R.string.files_filter_video,
                "audio" to R.string.files_filter_audio,
                "fav" to R.string.files_fav,
            ).forEach { (key, res) ->
                val on = filter == key
                Row(
                    Modifier.clip(RoundedCornerShape(999.dp))
                        .background(if (on) P.tintAccent else P.surface)
                        .border(1.dp, if (on) P.accent else P.border, RoundedCornerShape(999.dp))
                        .clickable { filter = key }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (key == "fav") {
                        Icon(Icons.Rounded.Star, null, tint = if (on) P.accent else P.text3, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        stringResource(res), fontSize = 13.sp,
                        color = if (on) P.accent else P.text2,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
        when {
            all.isEmpty() -> {
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 30.dp),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Rounded.Folder, null, tint = P.text4, modifier = Modifier.size(46.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.files_empty_title), fontSize = 17.sp, color = P.text2, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.files_empty_sub), fontSize = 13.sp, color = P.text3, textAlign = TextAlign.Center, lineHeight = 19.sp)
                }
            }
            shown.isEmpty() -> {
                val favOnly = filter == "fav" && q.isEmpty()
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 30.dp),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(if (favOnly) Icons.Rounded.Star else Icons.Rounded.Search, null, tint = P.text4, modifier = Modifier.size(42.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(if (favOnly) R.string.files_empty_fav else R.string.files_empty_filter),
                        fontSize = 17.sp, color = P.text2, fontWeight = FontWeight.Medium,
                    )
                    if (!favOnly) {
                        Spacer(Modifier.height(6.dp))
                        Text(stringResource(R.string.files_empty_filter_sub), fontSize = 13.sp, color = P.text3, textAlign = TextAlign.Center, lineHeight = 19.sp)
                    }
                }
            }
            else -> {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(shown, key = { it.id }) { item -> HistoryCard(item) }
                }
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
    var askRename by remember { mutableStateOf(false) }
    val isAudio = remember(item.kind, item.uri) {
        item.kind == "audio" || (item.kind.isBlank() && runCatching {
            ctx.contentResolver.getType(Uri.parse(item.uri)).orEmpty().startsWith("audio/")
        }.getOrDefault(false))
    }
    Surface(shape = RoundedCornerShape(20.dp), color = P.surface, border = BorderStroke(1.dp, P.border)) {
        Row(
            Modifier.fillMaxWidth().clickable { AppController.openHistory(item) }.padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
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
                        onClick = { menu = false; AppController.openHistory(item) },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.files_action_open_with), color = P.text, fontSize = 15.sp) },
                        leadingIcon = { Icon(Icons.Rounded.OpenInNew, null, tint = P.text2, modifier = Modifier.size(19.dp)) },
                        onClick = { menu = false; AppController.openUri(ctx, item.uri) },
                    )
                    if (!isAudio) DropdownMenuItem(
                        text = { Text(stringResource(R.string.files_action_export_frames), color = P.text, fontSize = 15.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Movie, null, tint = P.text2, modifier = Modifier.size(19.dp)) },
                        onClick = { menu = false; AppController.exportKeyframes(item) },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.files_action_export_audio), color = P.text, fontSize = 15.sp) },
                        leadingIcon = { Icon(Icons.Rounded.MusicNote, null, tint = P.text2, modifier = Modifier.size(19.dp)) },
                        onClick = { menu = false; AppController.exportAudio(item) },
                    )
                    if (item.url.isNotBlank()) DropdownMenuItem(
                        text = { Text(stringResource(R.string.files_action_reparse), color = P.text, fontSize = 15.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Refresh, null, tint = P.text2, modifier = Modifier.size(19.dp)) },
                        onClick = { menu = false; AppController.reparse(item) },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.files_action_rename), color = P.text, fontSize = 15.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = P.text2, modifier = Modifier.size(19.dp)) },
                        onClick = { menu = false; askRename = true },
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
    if (askRename) {
        var name by remember { mutableStateOf(item.title) }
        AlertDialog(
            onDismissRequest = { askRename = false },
            containerColor = P.surface, shape = RoundedCornerShape(22.dp),
            title = { Text(stringResource(R.string.files_rename_title), color = P.text, fontSize = 18.sp) },
            text = {
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(80) }, singleLine = true,
                    placeholder = { Text(stringResource(R.string.files_rename_hint), color = P.text4) },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    askRename = false
                    val n = name.trim()
                    if (n.isNotEmpty() && n != item.title) AppController.renameHistory(item, n)
                }) { Text(stringResource(R.string.common_save), color = P.accent) }
            },
            dismissButton = { TextButton(onClick = { askRename = false }) { Text(stringResource(R.string.common_cancel), color = P.text2) } },
        )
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
