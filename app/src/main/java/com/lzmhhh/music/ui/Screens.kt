package com.lzmhhh.music.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lzmhhh.music.data.Chart
import com.lzmhhh.music.data.MusicSource
import com.lzmhhh.music.data.Singer
import com.lzmhhh.music.data.UnifiedPlaylist

val SEARCH_SOURCES = listOf(
    MusicSource.QQ, MusicSource.KUWO, MusicSource.NETEASE,
    MusicSource.KUGOU, MusicSource.MIGU, MusicSource.BILIBILI,
)

/** 顶部氛围光：当前强调色的低透明度渐变，铺在首页/搜索页顶部，打破纯黑平铺（仍是深色主题） */
@Composable
fun ScreenTopGlow(accent: Color) {
    Box(
        Modifier.fillMaxWidth().height(240.dp)
            .background(
                Brush.verticalGradient(
                    listOf(accent.copy(alpha = 0.16f), accent.copy(alpha = 0.05f), Color.Transparent),
                ),
            ),
    )
}

/** 首页：今日推荐 3 卡 + 推荐歌单 + 官方榜单 */
@Composable
fun HomeScreen(vm: MusicViewModel) {
    Box(Modifier.fillMaxSize().background(AppTheme.Bg0)) {
        ScreenTopGlow(vm.accent)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
        item {
            SectionHeader(vm.dailyTitle)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    DailyCard(
                        title = "每日推荐",
                        sub = "为你精选 · ${vm.dailySongs.size} 首",
                        accent = vm.accent,
                        onClick = { if (vm.dailySongs.isNotEmpty()) vm.playSong(vm.dailySongs[0], vm.dailySongs) },
                    )
                }
                item {
                    val daily30 = vm.dailySongs.take(30)
                    DailyCard(
                        title = "Daily 30",
                        sub = "每天 30 首",
                        accent = Color(0xFF00A9FF),
                        onClick = { if (daily30.isNotEmpty()) vm.playSong(daily30[0], daily30) },
                    )
                }
                item {
                    DailyCard(
                        title = "刷歌",
                        sub = "Songs Hunt · 一路刷下去",
                        accent = Color(0xFFFF9F0A),
                        onClick = {
                            val shuffled = vm.dailySongs.shuffled()
                            if (shuffled.isNotEmpty()) vm.playSong(shuffled[0], shuffled)
                        },
                    )
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(6.dp, 18.dp).clip(RoundedCornerShape(3.dp)).background(vm.accent))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "推荐歌单 · ${vm.homePlSource.label}",
                    color = AppTheme.Text0, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f).clickable { vm.cycleHomePlaylistSource() },
                )
                IconButton(onClick = { vm.refreshHomePlaylists() }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Filled.Refresh, contentDescription = "换一批", tint = AppTheme.Text2, modifier = Modifier.size(18.dp))
                }
                Text(
                    text = "查看全部 ›",
                    color = AppTheme.Text2, fontSize = 13.sp,
                    modifier = Modifier.clickable { vm.tab = Tab.PLAYLISTS },
                )
            }
            if (vm.recPlaylists.isEmpty()) {
                if (vm.homeLoading) LoadingRow() else EmptyState("推荐歌单为空", "网络可能不可用，下拉刷新试试")
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(vm.recPlaylists) { pl ->
                        PlaylistCard(pl, vm.accent) { vm.openPlaylist(pl) }
                    }
                }
            }
        }
        item {
            SectionHeader("官方榜单")
            if (vm.homeCharts.isEmpty()) {
                if (vm.homeLoading) LoadingRow() else EmptyState("榜单加载失败", "请检查网络后重试")
            } else {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    vm.homeCharts.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                            row.forEach { chart ->
                                ChartCard(chart, vm.accent, Modifier.weight(1f)) { vm.openChart(chart) }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
    }
    }
}

@Composable
fun DailyCard(title: String, sub: String, accent: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(200.dp, 120.dp)
            .clip(RoundedCornerShape(AppTheme.RadiusL.dp))
            .background(AppTheme.Bg2)
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        // 黑胶装饰
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(72.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.6f)),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(24.dp).clip(CircleShape).background(accent))
        }
        Column(Modifier.align(Alignment.BottomStart)) {
            Text(title, color = AppTheme.Text0, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(sub, color = AppTheme.Text2, fontSize = 12.sp)
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(36.dp)
                .clip(CircleShape)
                .background(accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = "播放", tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
fun ChartCard(chart: Chart, accent: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(AppTheme.RadiusM.dp))
            .background(AppTheme.Bg2)
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        Text(chart.name, color = AppTheme.Text0, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(chart.source.label, color = AppTheme.Text2, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier.size(28.dp).clip(CircleShape).background(accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = "播放", tint = Color.White, modifier = Modifier.size(16.dp))
        }
    }
}

/** 排行榜页 */
@Composable
fun ChartsScreen(vm: MusicViewModel) {
    if (vm.chartList.isEmpty()) {
        Column(Modifier.fillMaxSize().background(AppTheme.Bg0), horizontalAlignment = Alignment.CenterHorizontally) {
            EmptyState("榜单加载失败", "请检查网络后重试")
            Button(
                onClick = { vm.loadCharts() },
                colors = ButtonDefaults.buttonColors(containerColor = vm.accent),
                shape = RoundedCornerShape(999.dp),
            ) { Text("重试", color = Color.White) }
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize().background(AppTheme.Bg0)) {
        itemsIndexed(vm.chartList) { i, chart ->
            Row(
                modifier = Modifier.fillMaxWidth().clickable { vm.openChart(chart) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "%02d".format(i + 1),
                    color = if (i < 3) vm.accent else AppTheme.Text2,
                    fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(36.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(chart.name, color = AppTheme.Text0, fontSize = 15.sp)
                    Text(chart.source.label, color = AppTheme.Text2, fontSize = 12.sp)
                }
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = AppTheme.Text2)
            }
        }
    }
}

@Composable
fun ChartDetailScreen(vm: MusicViewModel, chart: Chart) {
    val songs = vm.chartDetail?.second.orEmpty()
    Column(Modifier.fillMaxSize().background(AppTheme.Bg0)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.chartDetail = null }) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "返回", tint = AppTheme.Text0)
            }
            Text(chart.name, color = AppTheme.Text0, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (songs.isNotEmpty()) {
                Button(
                    onClick = { vm.playSong(songs[0], songs) },
                    colors = ButtonDefaults.buttonColors(containerColor = vm.accent),
                    shape = RoundedCornerShape(999.dp),
                ) { Text("全部播放", color = Color.White) }
            }
        }
        if (vm.chartDetailLoading) {
            LoadingRow()
        } else if (songs.isEmpty()) {
            EmptyState("榜单暂无歌曲", "该榜单接口可能暂时不可用")
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                itemsIndexed(songs) { i, song ->
                    SongRow(
                        song, index = i + 1,
                        isCurrent = vm.currentSong?.canonicalId == song.canonicalId,
                        isFavorite = vm.isFavorite(song),
                        accent = vm.accent,
                        onClick = { vm.playSong(song, songs) },
                        onToggleFavorite = { vm.toggleFavorite(it) },
                    )
                }
            }
        }
    }
}

/** 歌单广场 */
@Composable
fun PlaylistsScreen(vm: MusicViewModel) {
    Column(Modifier.fillMaxSize().background(AppTheme.Bg0)) {
        SourceTabRow(
            listOf(MusicSource.QQ, MusicSource.NETEASE, MusicSource.KUWO),
            vm.homePlSource, vm.accent,
            onSelect = { vm.homePlSource = it; vm.loadSquare(reset = true) },
        )
        if (vm.squarePlaylists.isEmpty()) {
            if (vm.squareLoading) LoadingRow() else EmptyState("歌单广场为空", "点右上角换源试试")
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(vm.squarePlaylists) { pl ->
                    PlaylistCard(pl, vm.accent) { vm.openPlaylist(pl) }
                }
            }
            OutlinedButton(
                onClick = { vm.loadSquare() },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                shape = RoundedCornerShape(999.dp),
            ) {
                Text(if (vm.squareLoading) "加载中…" else "加载更多", color = AppTheme.Text1)
            }
        }
    }
}

/** 歌单详情 */
@Composable
fun PlaylistDetailScreen(vm: MusicViewModel, pl: UnifiedPlaylist) {
    Column(Modifier.fillMaxSize().background(AppTheme.Bg0)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.detailPlaylist = null }) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "返回", tint = AppTheme.Text0)
            }
            CoverImage(pl.coverUrl, 72, 12)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(pl.title, color = AppTheme.Text0, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                Text(
                    (pl.creatorName ?: pl.source.label) + (pl.trackCount?.let { " · $it 首" } ?: ""),
                    color = AppTheme.Text2, fontSize = 12.sp,
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = { vm.playAllFromPlaylist() },
                colors = ButtonDefaults.buttonColors(containerColor = vm.accent),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.weight(1f),
            ) { Text("全部播放", color = Color.White) }
            OutlinedButton(
                onClick = { vm.shufflePlayFromPlaylist() },
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Filled.Shuffle, contentDescription = null, tint = AppTheme.Text1, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("随机播放", color = AppTheme.Text1)
            }
        }
        Spacer(Modifier.height(12.dp))
        if (pl.songs.isEmpty()) {
            LoadingRow()
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                itemsIndexed(pl.songs) { i, song ->
                    SongRow(
                        song, index = i + 1,
                        isCurrent = vm.currentSong?.canonicalId == song.canonicalId,
                        isFavorite = vm.isFavorite(song),
                        accent = vm.accent,
                        onClick = { vm.playSong(song, pl.songs) },
                        onToggleFavorite = { vm.toggleFavorite(it) },
                    )
                }
            }
        }
    }
}

/** 歌手页 */
@Composable
fun SingersScreen(vm: MusicViewModel) {
    val areas = listOf(200 to "内地", 2 to "港台", 5 to "欧美", 4 to "日本", 3 to "韩国")
    Column(Modifier.fillMaxSize().background(AppTheme.Bg0)) {
        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
            items(areas) { (code, label) ->
                val sel = vm.singerArea == code
                Box(
                    modifier = Modifier.padding(horizontal = 4.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (sel) vm.accent else AppTheme.Glass)
                        .clickable { vm.loadSingers(code) }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(label, color = if (sel) Color.White else AppTheme.Text1, fontSize = 13.sp)
                }
            }
        }
        if (vm.singers.isEmpty()) {
            LoadingRow()
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(vm.singers) { s ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { vm.openSinger(s) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverImage(s.picUrl, 52, 26)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.name, color = AppTheme.Text0, fontSize = 15.sp)
                            Text("${s.songCount} 首歌曲", color = AppTheme.Text2, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SingerDetailScreen(vm: MusicViewModel, singer: Singer) {
    val songs = vm.singerSongs
    Column(Modifier.fillMaxSize().background(AppTheme.Bg0)) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.detailSinger = null }) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "返回", tint = AppTheme.Text0)
            }
            CoverImage(singer.picUrl, 72, 36)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(singer.name, color = AppTheme.Text0, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("热门歌曲", color = AppTheme.Text2, fontSize = 12.sp)
            }
            if (songs.isNotEmpty()) {
                Button(
                    onClick = { vm.playSong(songs[0], songs) },
                    colors = ButtonDefaults.buttonColors(containerColor = vm.accent),
                    shape = RoundedCornerShape(999.dp),
                ) { Text("播放", color = Color.White) }
            }
        }
        if (songs.isEmpty()) {
            LoadingRow()
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                itemsIndexed(songs) { i, song ->
                    SongRow(
                        song, index = i + 1,
                        isCurrent = vm.currentSong?.canonicalId == song.canonicalId,
                        accent = vm.accent,
                        onClick = { vm.playSong(song, songs) },
                        onToggleFavorite = { vm.toggleFavorite(it) },
                    )
                }
            }
        }
    }
}

/** 我的：本地收藏 + 播放历史 + 设置（游客态，不做 QQ 登录） */
@Composable
fun MineScreen(vm: MusicViewModel) {
    LazyColumn(Modifier.fillMaxSize().background(AppTheme.Bg0)) {
        item {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(64.dp).clip(CircleShape).background(AppTheme.Bg2),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("游", color = AppTheme.Text0, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("游客", color = AppTheme.Text0, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("本地收藏与历史保存在本机 · 暂不支持 QQ 登录", color = AppTheme.Text2, fontSize = 12.sp)
                }
            }
            SectionHeader("我的收藏 (${vm.favorites.size})")
        }
        if (vm.favorites.isEmpty()) {
            item { EmptyState("还没有收藏", "点歌曲右边的 ♥ 收藏喜欢的歌") }
        } else {
            itemsIndexed(vm.favorites) { i, song ->
                SongRow(
                    song, index = i + 1,
                    isCurrent = vm.currentSong?.canonicalId == song.canonicalId,
                    isFavorite = true,
                    accent = vm.accent,
                    onClick = { vm.playSong(song, vm.favorites) },
                    onToggleFavorite = { vm.toggleFavorite(it) },
                )
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("播放历史 (${vm.history.size})", color = AppTheme.Text0, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (vm.history.isNotEmpty()) {
                    Text("清空", color = AppTheme.Text2, fontSize = 13.sp, modifier = Modifier.clickable {
                        vm.store.clearHistory()
                        vm.refreshMine()
                    })
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        itemsIndexed(vm.history.take(20)) { i, song ->
            SongRow(
                song, index = i + 1,
                isCurrent = vm.currentSong?.canonicalId == song.canonicalId,
                accent = vm.accent,
                onClick = { vm.playSong(song, vm.history) },
            )
        }
        item {
            SectionHeader("设置")
            SettingsRow("音质", vm.quality.label) { vm.cycleQuality() }
            SettingsRow("倍速", "${vm.speed}×") { vm.cycleSpeed() }
            SettingsRow("播放模式", vm.playMode.label) { vm.cyclePlayMode() }
            SettingsRow("强调色", AppTheme.AccentNames[vm.accentIndex % AppTheme.AccentNames.size]) { vm.cycleAccent() }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun SettingsRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = AppTheme.Text0, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text(value, color = AppTheme.Text2, fontSize = 14.sp)
    }
}

/** 搜索页：6 源 tabs + 热搜 + 分组结果 */
@Composable
fun SearchScreen(vm: MusicViewModel) {
    var text by remember { mutableStateOf(vm.query) }
    Box(Modifier.fillMaxSize().background(AppTheme.Bg0)) {
        ScreenTopGlow(vm.accent)
        Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.searchOpen = false }) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "返回", tint = AppTheme.Text0)
            }
            TextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("歌曲、歌手、歌单", color = AppTheme.Text2) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { vm.search(text) }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = AppTheme.Glass,
                    unfocusedContainerColor = AppTheme.Glass,
                    focusedTextColor = AppTheme.Text0,
                    unfocusedTextColor = AppTheme.Text0,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    cursorColor = vm.accent,
                ),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.weight(1f),
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = AppTheme.Text2) },
            )
        }
        SourceTabRow(SEARCH_SOURCES, vm.searchSource, vm.accent) { vm.selectSearchSource(it) }
        if (vm.searchResults.isEmpty() && !vm.searchLoading) {
            Text("热门搜索", color = AppTheme.Text0, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp, 8.dp))
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
                items(vm.hotWords) { w ->
                    Box(
                        modifier = Modifier.padding(horizontal = 4.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(AppTheme.Glass)
                            .clickable { text = w; vm.search(w) }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    ) {
                        Text(w, color = AppTheme.Text1, fontSize = 13.sp)
                    }
                }
            }
            if (vm.query.isNotBlank()) EmptyState("「${vm.searchSource.label}」未找到结果", "换个关键词试试")
        }
        if (vm.searchLoading) LoadingRow()
        LazyColumn(Modifier.fillMaxSize()) {
            itemsIndexed(vm.searchResults) { i, song ->
                SongRow(
                    song, index = i + 1,
                    isCurrent = vm.currentSong?.canonicalId == song.canonicalId,
                    isFavorite = vm.isFavorite(song),
                    accent = vm.accent,
                    onClick = { vm.playSong(song, vm.searchResults) },
                    onToggleFavorite = { vm.toggleFavorite(it) },
                )
            }
        }
        }
    }
}
