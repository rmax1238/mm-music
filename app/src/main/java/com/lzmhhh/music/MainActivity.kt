package com.lzmhhh.music

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Leaderboard
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lzmhhh.music.ui.AppTheme
import com.lzmhhh.music.ui.ChartDetailScreen
import com.lzmhhh.music.ui.ChartsScreen
import com.lzmhhh.music.ui.FullPlayer
import com.lzmhhh.music.ui.HomeScreen
import com.lzmhhh.music.ui.MineScreen
import com.lzmhhh.music.ui.MiniPlayer
import com.lzmhhh.music.ui.MusicViewModel
import com.lzmhhh.music.ui.PlaylistDetailScreen
import com.lzmhhh.music.ui.PlaylistsScreen
import com.lzmhhh.music.ui.QueueSheet
import com.lzmhhh.music.ui.SearchScreen
import com.lzmhhh.music.ui.SingerDetailScreen
import com.lzmhhh.music.ui.SingersScreen
import com.lzmhhh.music.ui.Tab
import kotlinx.coroutines.delay

/**
 * 明明音乐 v1.1.0 — 原生 UI（Compose），不再使用 WebView。
 * 数据：脚本内置直连为主，lzmhhh 为替补（见 data/MusicRepository）。
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val vm: MusicViewModel = viewModel()
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = vm.accent,
                    background = AppTheme.Bg0,
                    surface = AppTheme.Bg1,
                    onBackground = AppTheme.Text0,
                    onSurface = AppTheme.Text0,
                ),
            ) {
                MainScreen(vm)
            }
        }
    }
}

@Composable
fun MainScreen(vm: MusicViewModel) {
    // 首次进入各 tab 时懒加载数据
    LaunchedEffect(vm.tab) {
        when (vm.tab) {
            Tab.SINGERS -> if (vm.singers.isEmpty()) vm.loadSingers()
            Tab.PLAYLISTS -> if (vm.squarePlaylists.isEmpty()) vm.loadSquare(reset = true)
            Tab.CHARTS -> if (vm.chartList.isEmpty()) vm.loadCharts()
            else -> Unit
        }
    }
    // Toast 自动消失
    val toast = vm.toast
    LaunchedEffect(toast) {
        if (toast != null) {
            delay(2500)
            vm.clearToast()
        }
    }

    Box(Modifier.fillMaxSize().background(AppTheme.Bg0)) {
        Column(Modifier.fillMaxSize()) {
            // 搜索页自带搜索框、详情页自带返回栏，顶栏在这些页面会重复出现并挤占空间，故隐藏
            if (!vm.searchOpen && vm.detailPlaylist == null && vm.detailSinger == null && vm.chartDetail == null) {
                TopBar(vm)
            }
            Box(Modifier.weight(1f)) {
                when {
                    vm.searchOpen -> SearchScreen(vm)
                    vm.detailPlaylist != null -> PlaylistDetailScreen(vm, vm.detailPlaylist!!)
                    vm.detailSinger != null -> SingerDetailScreen(vm, vm.detailSinger!!)
                    vm.chartDetail != null -> ChartDetailScreen(vm, vm.chartDetail!!.first)
                    else -> when (vm.tab) {
                        Tab.HOME -> HomeScreen(vm)
                        Tab.CHARTS -> ChartsScreen(vm)
                        Tab.PLAYLISTS -> PlaylistsScreen(vm)
                        Tab.SINGERS -> SingersScreen(vm)
                        Tab.MINE -> MineScreen(vm)
                    }
                }
            }
            if (vm.currentSong != null) MiniPlayer(vm)
            BottomNav(vm)
        }
        // Toast 浮层
        if (toast != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 140.dp, start = 32.dp, end = 32.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xCC2C2C2E))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Text(toast, color = AppTheme.Text0, fontSize = 13.sp)
            }
        }
        if (vm.fullPlayerOpen) FullPlayer(vm)
        if (vm.queueOpen) QueueSheet(vm)
    }
}

/** 顶栏：品牌 logo + 单行标题 + 搜索框 + 游客头像（总高约 56dp）。
 * 旧版在标题下放了副标题 "千万正版曲库 · 无损音质 · 畅听无限"，窄屏上会折成 3 行，
 * 把顶栏撑得巨大还把搜索框挤扁 —— 已删掉副标题，标题强制单行省略。 */
@Composable
fun TopBar(vm: MusicViewModel) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(vm.accent)
                .clickable { vm.cycleAccent() },
            contentAlignment = Alignment.Center,
        ) {
            Text("明", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(10.dp))
        Text(
            "明明音乐", color = AppTheme.Text0, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(999.dp))
                .background(AppTheme.Glass)
                .clickable { vm.searchOpen = true }
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Search, contentDescription = null, tint = AppTheme.Text2, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "歌曲、歌手、歌单", color = AppTheme.Text2, fontSize = 13.sp,
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(AppTheme.Bg2)
                .clickable { vm.showToast("游客模式，暂不支持 QQ 登录") },
            contentAlignment = Alignment.Center,
        ) {
            Text("游", color = AppTheme.Text0, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** 底部导航：推荐 / 排行榜 / 歌单 / 歌手 / 我的 */
@Composable
fun BottomNav(vm: MusicViewModel) {
    val items: List<Triple<Tab, ImageVector, String>> = listOf(
        Triple(Tab.HOME, Icons.Filled.Home, "推荐"),
        Triple(Tab.CHARTS, Icons.Filled.Leaderboard, "排行榜"),
        Triple(Tab.PLAYLISTS, Icons.Filled.QueueMusic, "歌单"),
        Triple(Tab.SINGERS, Icons.Filled.Person, "歌手"),
        Triple(Tab.MINE, Icons.Filled.AccountCircle, "我的"),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppTheme.Bg1)
            .navigationBarsPadding()
            .padding(vertical = 6.dp),
    ) {
        items.forEach { (tab, icon, label) ->
            val selected = vm.tab == tab && !vm.searchOpen && vm.detailPlaylist == null &&
                vm.detailSinger == null && vm.chartDetail == null
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable {
                        vm.tab = tab
                        vm.searchOpen = false
                        vm.detailPlaylist = null
                        vm.detailSinger = null
                        vm.chartDetail = null
                    }
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    icon, contentDescription = label,
                    tint = if (selected) vm.accent else AppTheme.Text2,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    label,
                    color = if (selected) vm.accent else AppTheme.Text2,
                    fontSize = 11.sp,
                )
            }
        }
    }
}
