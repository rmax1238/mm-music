package com.lzmhhh.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lzmhhh.music.data.MusicSource
import com.lzmhhh.music.data.UnifiedPlaylist
import com.lzmhhh.music.data.UnifiedSong
import com.lzmhhh.music.data.formatDuration

@Composable
fun CoverImage(url: String?, size: Int, radius: Int = 12, modifier: Modifier = Modifier) {
    AsyncImage(
        model = url,
        contentDescription = null,
        modifier = modifier
            .size(size.dp)
            .clip(RoundedCornerShape(radius.dp))
            .background(AppTheme.Bg2),
        contentScale = ContentScale.Crop,
        placeholder = ColorPainter(AppTheme.Bg2),
        error = ColorPainter(AppTheme.Bg2),
    )
}

@Composable
fun SongRow(
    song: UnifiedSong,
    index: Int? = null,
    isCurrent: Boolean = false,
    isFavorite: Boolean = false,
    accent: Color = AppTheme.Accents[0],
    onClick: () -> Unit = {},
    onToggleFavorite: ((UnifiedSong) -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (index != null) {
            Text(
                text = index.toString(),
                color = if (isCurrent) accent else AppTheme.Text2,
                fontSize = 15.sp,
                modifier = Modifier.width(28.dp),
            )
        }
        CoverImage(song.coverUrl, 48, 8)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = song.title,
                color = if (isCurrent) accent else AppTheme.Text0,
                fontSize = 15.sp,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.subtitle,
                color = AppTheme.Text2,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (song.durationSec > 0) {
            Text(text = formatDuration(song.durationSec), color = AppTheme.Text2, fontSize = 12.sp)
            Spacer(Modifier.width(8.dp))
        }
        if (onToggleFavorite != null) {
            IconButton(onClick = { onToggleFavorite(song) }, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = "收藏",
                    tint = if (isFavorite) accent else AppTheme.Text2,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
fun PlaylistCard(pl: UnifiedPlaylist, accent: Color, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(150.dp)
            .clickable(onClick = onClick),
    ) {
        Box {
            AsyncImage(
                model = pl.coverUrl,
                contentDescription = null,
                modifier = Modifier
                    .size(150.dp)
                    .clip(RoundedCornerShape(AppTheme.RadiusM.dp))
                    .background(AppTheme.Bg2),
                contentScale = ContentScale.Crop,
                placeholder = ColorPainter(AppTheme.Bg2),
                error = ColorPainter(AppTheme.Bg2),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(accent)
                    .clickable(onClick = onClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = "播放", tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = pl.title,
            color = AppTheme.Text0,
            fontSize = 13.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (pl.creatorName != null || pl.playCount != null) {
            Text(
                text = listOfNotNull(
                    pl.creatorName,
                    pl.playCount?.let { if (it >= 10000) "%.1f万播放".format(it / 10000.0) else "$it 播放" },
                ).joinToString(" · "),
                color = AppTheme.Text2,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun SectionHeader(title: String, actionText: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(6.dp, 18.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(AppTheme.Accents[0]),
        )
        Spacer(Modifier.width(8.dp))
        Text(text = title, color = AppTheme.Text0, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (actionText != null) {
            Text(
                text = actionText,
                color = AppTheme.Text2,
                fontSize = 13.sp,
                modifier = Modifier.clickable { onAction?.invoke() },
            )
        }
    }
}

@Composable
fun SourceTabRow(
    sources: List<MusicSource>,
    selected: MusicSource,
    accent: Color,
    onSelect: (MusicSource) -> Unit,
) {
    Row(modifier = Modifier.padding(horizontal = 12.dp)) {
        sources.forEach { s ->
            val sel = s == selected
            Box(
                modifier = Modifier
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (sel) accent else AppTheme.Glass)
                    .clickable { onSelect(s) }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = s.label,
                    color = if (sel) Color.White else AppTheme.Text1,
                    fontSize = 13.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

@Composable
fun EmptyState(text: String, sub: String = "换个关键词试试") {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = text, color = AppTheme.Text1, fontSize = 15.sp)
        Spacer(Modifier.height(6.dp))
        Text(text = sub, color = AppTheme.Text2, fontSize = 13.sp)
    }
}

@Composable
fun LoadingRow() {
    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = AppTheme.Accents[0], modifier = Modifier.size(28.dp))
    }
}
