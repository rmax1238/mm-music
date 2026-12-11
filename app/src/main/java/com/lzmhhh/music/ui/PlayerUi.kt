package com.lzmhhh.music.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lzmhhh.music.data.PlayMode
import com.lzmhhh.music.data.formatDuration

/** 底部播放条：封面 + 标题/歌手 + 实时歌词行 + 播放/队列 */
@Composable
fun MiniPlayer(vm: MusicViewModel) {
    val song = vm.currentSong ?: return
    val lyricText = vm.lyrics.getOrNull(vm.lyricIndex)?.text
    Column(
        Modifier
            .fillMaxWidth()
            .background(AppTheme.Bg2)
            .clickable { vm.fullPlayerOpen = true },
    ) {
        LinearProgressIndicator(
            progress = if (vm.durationMs > 0) (vm.positionMs.toFloat() / vm.durationMs).coerceIn(0f, 1f) else 0f,
            modifier = Modifier.fillMaxWidth().height(2.dp),
            color = vm.accent,
            trackColor = AppTheme.Line,
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverImage(song.coverUrl, 44, 8)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(song.title, color = AppTheme.Text0, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    lyricText ?: song.subtitle,
                    color = if (lyricText != null) vm.accent else AppTheme.Text2,
                    fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (vm.resolvingUrl) {
                Text("加载中…", color = AppTheme.Text2, fontSize = 12.sp)
            } else {
                IconButton(onClick = { vm.togglePlay() }, modifier = Modifier.size(44.dp)) {
                    Icon(
                        imageVector = if (vm.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = "播放/暂停",
                        tint = AppTheme.Text0,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            IconButton(onClick = { vm.queueOpen = true }, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Filled.QueueMusic, contentDescription = "播放列表", tint = AppTheme.Text2)
            }
        }
    }
}

/** 全屏播放器：封面（黑胶旋转）+ 歌词滚动跟随 + 控制区 */
@Composable
fun FullPlayer(vm: MusicViewModel) {
    val song = vm.currentSong ?: return
    Dialog(
        onDismissRequest = { vm.fullPlayerOpen = false },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(AppTheme.Bg0)
                .padding(top = 48.dp, bottom = 24.dp),
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { vm.fullPlayerOpen = false }) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "收起", tint = AppTheme.Text0, modifier = Modifier.size(28.dp))
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(song.title, color = AppTheme.Text0, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song.artistText, color = AppTheme.Text2, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.size(48.dp))
                }
                Spacer(Modifier.height(16.dp))
                // 黑胶封面：播放时旋转
                val rotation = if (vm.isPlaying) {
                    val t = rememberInfiniteTransition(label = "vinyl")
                    t.animateFloat(0f, 360f, infiniteRepeatable(tween(20000, easing = LinearEasing)), label = "rot").value
                } else {
                    0f
                }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(280.dp)
                            .rotate(rotation)
                            .clip(CircleShape)
                            .background(Color.Black),
                        contentAlignment = Alignment.Center,
                    ) {
                        CoverImage(song.coverUrl, 280, 140)
                        Box(Modifier.size(72.dp).clip(CircleShape).background(AppTheme.Bg0))
                        Box(Modifier.size(20.dp).clip(CircleShape).background(vm.accent))
                    }
                }
                Spacer(Modifier.height(16.dp))
                // 歌词
                val listState = rememberLazyListState()
                LaunchedEffect(vm.lyricIndex) {
                    if (vm.lyricIndex >= 0) {
                        runCatching { listState.animateScrollToItem((vm.lyricIndex - 2).coerceAtLeast(0)) }
                    }
                }
                if (vm.lyrics.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("暂无歌词", color = AppTheme.Text2, fontSize = 14.sp)
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        itemsIndexed(vm.lyrics) { i, line ->
                            val active = i == vm.lyricIndex
                            Text(
                                text = line.text,
                                color = if (active) vm.accent else AppTheme.Text2,
                                fontSize = if (active) 17.sp else 15.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp)
                                    .clickable { vm.seekTo(line.startMs) },
                            )
                        }
                    }
                }
                // 进度
                var dragPos by remember { mutableStateOf<Float?>(null) }
                val progress = dragPos ?: if (vm.durationMs > 0) vm.positionMs.toFloat() / vm.durationMs else 0f
                Slider(
                    value = progress,
                    onValueChange = { dragPos = it },
                    onValueChangeFinished = {
                        dragPos?.let { vm.seekTo((it * vm.durationMs).toLong()) }
                        dragPos = null
                    },
                    colors = SliderDefaults.colors(thumbColor = vm.accent, activeTrackColor = vm.accent, inactiveTrackColor = AppTheme.Line),
                )
                Row(Modifier.fillMaxWidth()) {
                    Text(formatDuration(vm.positionMs.toInt() / 1000), color = AppTheme.Text2, fontSize = 12.sp)
                    Spacer(Modifier.weight(1f))
                    Text(formatDuration(vm.durationMs.toInt() / 1000), color = AppTheme.Text2, fontSize = 12.sp)
                }
                // 控制
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly,
                ) {
                    IconButton(onClick = { vm.prev() }, modifier = Modifier.size(52.dp)) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "上一曲", tint = AppTheme.Text0, modifier = Modifier.size(32.dp).rotate(180f))
                    }
                    Box(
                        modifier = Modifier.size(68.dp).clip(CircleShape).background(vm.accent)
                            .clickable { vm.togglePlay() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (vm.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = "播放/暂停",
                            tint = Color.White, modifier = Modifier.size(36.dp),
                        )
                    }
                    IconButton(onClick = { vm.next() }, modifier = Modifier.size(52.dp)) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = "下一曲", tint = AppTheme.Text0, modifier = Modifier.size(32.dp))
                    }
                }
                // 快捷行：收藏 / 倍速 / 音质 / 模式 / 列表
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val fav = vm.isFavorite(song)
                    IconButton(onClick = { vm.toggleFavorite(song) }) {
                        Icon(
                            imageVector = if (fav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = "收藏",
                            tint = if (fav) vm.accent else AppTheme.Text1,
                        )
                    }
                    QuickButton("${vm.speed}×") { vm.cycleSpeed() }
                    QuickButton(vm.quality.label) { vm.cycleQuality() }
                    IconButton(onClick = { vm.cyclePlayMode() }) {
                        Icon(
                            imageVector = when (vm.playMode) {
                                PlayMode.ORDER -> Icons.Filled.Repeat
                                PlayMode.SHUFFLE -> Icons.Filled.Shuffle
                                PlayMode.SINGLE -> Icons.Filled.RepeatOne
                            },
                            contentDescription = "播放模式",
                            tint = AppTheme.Text1,
                        )
                    }
                    IconButton(onClick = { vm.queueOpen = true }) {
                        Icon(Icons.Filled.QueueMusic, contentDescription = "播放列表", tint = AppTheme.Text1)
                    }
                }
            }
        }
    }
}

@Composable
fun QuickButton(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(AppTheme.Glass)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(text, color = AppTheme.Text1, fontSize = 12.sp)
    }
}

/** 队列底弹层 */
@Composable
fun QueueSheet(vm: MusicViewModel) {
    Dialog(
        onDismissRequest = { vm.queueOpen = false },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .height(480.dp)
                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                    .background(AppTheme.Bg1)
                    .padding(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("播放队列 (${vm.queue.size})", color = AppTheme.Text0, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(vm.playMode.label, color = AppTheme.Text2, fontSize = 13.sp, modifier = Modifier.clickable { vm.cyclePlayMode() })
                    IconButton(onClick = { vm.queueOpen = false }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "关闭", tint = AppTheme.Text1)
                    }
                }
                LazyColumn(Modifier.fillMaxSize()) {
                    itemsIndexed(vm.queue) { i, song ->
                        SongRow(
                            song, index = i + 1,
                            isCurrent = i == vm.queueIndex,
                            accent = vm.accent,
                            onClick = { vm.playAt(i) },
                        )
                    }
                }
            }
        }
    }
}
