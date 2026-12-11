package com.lzmhhh.music.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lzmhhh.music.data.Chart
import com.lzmhhh.music.data.LocalStore
import com.lzmhhh.music.data.LyricLine
import com.lzmhhh.music.data.LyricParser
import com.lzmhhh.music.data.MusicRepository
import com.lzmhhh.music.data.MusicSource
import com.lzmhhh.music.data.PlayMode
import com.lzmhhh.music.data.Quality
import com.lzmhhh.music.data.Singer
import com.lzmhhh.music.data.UnifiedPlaylist
import com.lzmhhh.music.data.UnifiedSong
import com.lzmhhh.music.player.PlayerManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Tab(val label: String) {
    HOME("推荐"), CHARTS("排行榜"), PLAYLISTS("歌单"), SINGERS("歌手"), MINE("我的")
}

class MusicViewModel(app: Application) : AndroidViewModel(app) {
    val store = LocalStore(app)

    var source by mutableStateOf(store.defaultSource)
        private set
    var accentIndex by mutableStateOf(store.accentIndex)
        private set
    val accent get() = AppTheme.Accents[accentIndex % AppTheme.Accents.size]

    var tab by mutableStateOf(Tab.HOME)
    var searchOpen by mutableStateOf(false)
    var fullPlayerOpen by mutableStateOf(false)
    var queueOpen by mutableStateOf(false)
    var detailPlaylist by mutableStateOf<UnifiedPlaylist?>(null)
    var detailSinger by mutableStateOf<Singer?>(null)
    var toast by mutableStateOf<String?>(null)

    // 首页
    var dailySongs by mutableStateOf<List<UnifiedSong>>(emptyList())
    var dailyTitle by mutableStateOf("每日推荐")
    var recPlaylists by mutableStateOf<List<UnifiedPlaylist>>(emptyList())
    var homePlSource by mutableStateOf(MusicSource.QQ)
    var homeCharts by mutableStateOf<List<Chart>>(emptyList())
    var homeLoading by mutableStateOf(false)

    // 搜索
    var query by mutableStateOf("")
    var searchResults by mutableStateOf<List<UnifiedSong>>(emptyList())
    var searchLoading by mutableStateOf(false)
    var searchSource by mutableStateOf(store.defaultSource)
    var hotWords by mutableStateOf<List<String>>(emptyList())

    // 排行榜 / 歌单广场 / 歌手
    var chartList by mutableStateOf<List<Chart>>(emptyList())
    var chartDetail by mutableStateOf<Pair<Chart, List<UnifiedSong>>?>(null)
    var chartDetailLoading by mutableStateOf(false)
    var squarePlaylists by mutableStateOf<List<UnifiedPlaylist>>(emptyList())
    var squarePage by mutableStateOf(0)
    var squareLoading by mutableStateOf(false)
    var singers by mutableStateOf<List<Singer>>(emptyList())
    var singerArea by mutableStateOf(200)
    var singerSongs by mutableStateOf<List<UnifiedSong>>(emptyList())

    // 我的
    var favorites by mutableStateOf<List<UnifiedSong>>(emptyList())
    var history by mutableStateOf<List<UnifiedSong>>(emptyList())

    // 播放器
    var queue by mutableStateOf<List<UnifiedSong>>(emptyList())
    var queueIndex by mutableStateOf(-1)
    val currentSong: UnifiedSong? get() = queue.getOrNull(queueIndex)
    var isPlaying by mutableStateOf(false)
    var positionMs by mutableStateOf(0L)
    var durationMs by mutableStateOf(0L)
    var lyrics by mutableStateOf<List<LyricLine>>(emptyList())
    var lyricIndex by mutableStateOf(-1)
    var resolvingUrl by mutableStateOf(false)
    var playMode by mutableStateOf(store.playMode)
    var quality by mutableStateOf(store.quality)
    var speed by mutableStateOf(store.speed)

    private var positionJob: Job? = null
    private var errorSkipOnce = false

    private val playerListener = object : PlayerManager.PlayerListener {
        override fun onPlayingChanged(isPlaying: Boolean) {
            this@MusicViewModel.isPlaying = isPlaying
            if (isPlaying) startPositionPolling() else positionJob?.cancel()
        }

        override fun onPositionChanged(positionMs: Long, durationMs: Long) {}

        override fun onEnded() {
            next(auto = true)
        }

        override fun onError(message: String) {
            toast = "播放失败：$message，已自动跳过"
            if (!errorSkipOnce) {
                errorSkipOnce = true
                next(auto = true)
            }
        }
    }

    init {
        PlayerManager.ensure(app)
        PlayerManager.addListener(playerListener)
        PlayerManager.setVolume(store.volume)
        PlayerManager.setSpeed(store.speed)
        refreshMine()
        viewModelScope.launch(Dispatchers.IO) { MusicRepository.fetchSettings() }
        loadHome()
        loadHotWords()
    }

    override fun onCleared() {
        PlayerManager.removeListener(playerListener)
        positionJob?.cancel()
        super.onCleared()
    }

    fun cycleAccent() {
        accentIndex = (accentIndex + 1) % AppTheme.Accents.size
        store.accentIndex = accentIndex
    }

    fun selectSource(s: MusicSource) {
        source = s
        store.defaultSource = s
        searchSource = s
        loadHotWords()
    }

    fun showToast(msg: String) {
        toast = msg
    }

    fun clearToast() {
        toast = null
    }

    fun refreshMine() {
        favorites = store.favorites()
        history = store.history()
    }

    fun toggleFavorite(song: UnifiedSong) {
        val added = store.toggleFavorite(song)
        refreshMine()
        toast = if (added) "已收藏" else "已取消收藏"
    }

    fun isFavorite(song: UnifiedSong): Boolean = store.isFavorite(song)

    // ---------- 首页 ----------
    fun loadHome() {
        if (homeLoading) return
        homeLoading = true
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        dailyTitle = when (hour) {
            in 6..9 -> "早上好 · 每日推荐"
            in 10..15 -> "午后时光 · 每日推荐"
            in 16..18 -> "傍晚 · 每日推荐"
            in 19..23 -> "夜晚 · 每日推荐"
            else -> "深夜 · 每日推荐"
        }
        viewModelScope.launch {
            val daily = withContext(Dispatchers.IO) { MusicRepository.dailySongs() }
            dailySongs = daily
            val rec = withContext(Dispatchers.IO) { MusicRepository.recommendedPlaylists(homePlSource) }
            recPlaylists = rec
            val charts = withContext(Dispatchers.IO) { MusicRepository.charts(MusicSource.QQ) }
            homeCharts = charts.take(9)
            chartList = charts
            homeLoading = false
        }
    }

    fun cycleHomePlaylistSource() {
        homePlSource = when (homePlSource) {
            MusicSource.QQ -> MusicSource.NETEASE
            MusicSource.NETEASE -> MusicSource.KUWO
            else -> MusicSource.QQ
        }
        viewModelScope.launch {
            recPlaylists = withContext(Dispatchers.IO) { MusicRepository.recommendedPlaylists(homePlSource) }
        }
    }

    fun refreshHomePlaylists() {
        viewModelScope.launch {
            recPlaylists = withContext(Dispatchers.IO) { MusicRepository.recommendedPlaylists(homePlSource) }
            toast = "已换一批"
        }
    }

    // ---------- 搜索 ----------
    fun loadHotWords() {
        viewModelScope.launch {
            hotWords = withContext(Dispatchers.IO) { MusicRepository.hotSearch(searchSource) }
        }
    }

    fun search(q: String) {
        query = q
        if (q.isBlank()) {
            searchResults = emptyList()
            return
        }
        searchLoading = true
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { MusicRepository.search(q, searchSource) }
            searchResults = res.songs
            searchLoading = false
            if (res.songs.isEmpty()) toast = "「${searchSource.label}」未找到结果，换个关键词试试"
        }
    }

    fun selectSearchSource(s: MusicSource) {
        searchSource = s
        loadHotWords()
        if (query.isNotBlank()) search(query)
    }

    // ---------- 排行榜 ----------
    fun loadCharts(source: MusicSource = MusicSource.QQ) {
        viewModelScope.launch {
            chartList = withContext(Dispatchers.IO) { MusicRepository.charts(source) }
        }
    }

    fun openChart(chart: Chart) {
        chartDetailLoading = true
        chartDetail = chart to emptyList()
        viewModelScope.launch {
            val songs = withContext(Dispatchers.IO) { MusicRepository.chartSongs(chart) }
            chartDetail = chart to songs
            chartDetailLoading = false
        }
    }

    // ---------- 歌单广场 ----------
    fun loadSquare(reset: Boolean = false) {
        if (reset) {
            squarePage = 0
            squarePlaylists = emptyList()
        }
        squareLoading = true
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) { MusicRepository.recommendedPlaylists(homePlSource, squarePage) }
            squarePlaylists = if (reset) list else squarePlaylists + list
            squarePage += 1
            squareLoading = false
        }
    }

    fun openPlaylist(pl: UnifiedPlaylist) {
        detailPlaylist = pl.copy(songs = emptyList())
        viewModelScope.launch {
            val full = withContext(Dispatchers.IO) { MusicRepository.playlistDetail(pl) }
            if (full != null) detailPlaylist = full
        }
    }

    fun playAllFromPlaylist() {
        val songs = detailPlaylist?.songs.orEmpty()
        if (songs.isNotEmpty()) playSong(songs[0], songs)
    }

    fun shufflePlayFromPlaylist() {
        val songs = detailPlaylist?.songs.orEmpty()
        if (songs.isNotEmpty()) playSong(songs.random(), songs.shuffled())
    }

    // ---------- 歌手 ----------
    fun loadSingers(area: Int = 200) {
        singerArea = area
        viewModelScope.launch {
            singers = withContext(Dispatchers.IO) { MusicRepository.singers(area) }
        }
    }

    fun openSinger(singer: Singer) {
        detailSinger = singer
        singerSongs = emptyList()
        viewModelScope.launch {
            singerSongs = withContext(Dispatchers.IO) { MusicRepository.singerSongs(singer) }
        }
    }

    // ---------- 播放 ----------
    fun playSong(song: UnifiedSong, list: List<UnifiedSong>? = null) {
        val q = list ?: listOf(song)
        val idx = q.indexOfFirst { it.canonicalId == song.canonicalId }.takeIf { it >= 0 } ?: 0
        queue = q
        queueIndex = idx
        errorSkipOnce = false
        startSong(song)
    }

    private fun startSong(song: UnifiedSong) {
        resolvingUrl = true
        lyrics = emptyList()
        lyricIndex = -1
        positionMs = 0
        durationMs = song.durationSec * 1000L
        store.addHistory(song)
        refreshMine()
        viewModelScope.launch {
            val url = withContext(Dispatchers.IO) { MusicRepository.playUrl(song, quality) }
            resolvingUrl = false
            if (url.isNullOrBlank()) {
                toast = "无法播放「${song.title}」，已跳过"
                next(auto = true)
                return@launch
            }
            val headers = if (song.source == MusicSource.BILIBILI) {
                PlayerManager.headersFor(url, "https://www.bilibili.com/video/${song.bvid ?: song.nativeId}")
            } else {
                emptyMap()
            }
            PlayerManager.play(url, headers, speed)
            prefetchNext()
            viewModelScope.launch {
                lyrics = withContext(Dispatchers.IO) { MusicRepository.lyrics(song) }
            }
        }
    }

    /** 预取下 1 首的播放地址（无缝切歌） */
    private fun prefetchNext() {
        val next = nextSong() ?: return
        viewModelScope.launch(Dispatchers.IO) {
            MusicRepository.playUrl(next, quality)
        }
    }

    private fun nextSong(): UnifiedSong? {
        if (queue.isEmpty() || queueIndex < 0) return null
        return when (playMode) {
            PlayMode.SINGLE -> queue.getOrNull(queueIndex)
            PlayMode.SHUFFLE -> queue.filterIndexed { i, _ -> i != queueIndex }.randomOrNull()
            PlayMode.ORDER -> queue.getOrNull(queueIndex + 1)
        }
    }

    fun next(auto: Boolean = false) {
        if (queue.isEmpty()) return
        when (playMode) {
            PlayMode.SINGLE -> {
                if (auto) {
                    // 单曲循环：重播
                    currentSong?.let { startSong(it) }
                } else {
                    val idx = (queueIndex + 1) % queue.size
                    queueIndex = idx
                    queue.getOrNull(idx)?.let { startSong(it) }
                }
            }
            PlayMode.SHUFFLE -> {
                if (queue.size <= 1) {
                    currentSong?.let { startSong(it) }
                    return
                }
                val idx = queue.indices.filter { it != queueIndex }.random()
                queueIndex = idx
                queue.getOrNull(idx)?.let { startSong(it) }
            }
            PlayMode.ORDER -> {
                val idx = queueIndex + 1
                if (idx >= queue.size) {
                    if (auto) {
                        PlayerManager.pause()
                        toast = "队列已播完"
                    }
                    return
                }
                queueIndex = idx
                queue.getOrNull(idx)?.let { startSong(it) }
            }
        }
    }

    fun prev() {
        if (queue.isEmpty()) return
        if (positionMs > 3000) {
            seekTo(0)
            return
        }
        val idx = (queueIndex - 1 + queue.size) % queue.size
        queueIndex = idx
        queue.getOrNull(idx)?.let { startSong(it) }
    }

    fun playAt(index: Int) {
        if (index !in queue.indices) return
        queueIndex = index
        errorSkipOnce = false
        queue.getOrNull(index)?.let { startSong(it) }
    }

    fun togglePlay() {
        PlayerManager.toggle()
    }

    fun seekTo(ms: Long) {
        PlayerManager.seekTo(ms)
        positionMs = ms
    }

    fun cyclePlayMode() {
        playMode = when (playMode) {
            PlayMode.ORDER -> PlayMode.SHUFFLE
            PlayMode.SHUFFLE -> PlayMode.SINGLE
            PlayMode.SINGLE -> PlayMode.ORDER
        }
        store.playMode = playMode
    }

    fun cycleQuality() {
        quality = when (quality) {
            Quality.STANDARD -> Quality.HIGH
            Quality.HIGH -> Quality.LOSSLESS
            Quality.LOSSLESS -> Quality.STANDARD
        }
        store.quality = quality
        toast = "音质已切换为 ${quality.label}，下一首生效"
    }

    fun cycleSpeed() {
        val idx = SPEED_STEPS.indexOf(speed)
        speed = SPEED_STEPS[(idx + 1) % SPEED_STEPS.size]
        store.speed = speed
        PlayerManager.setSpeed(speed)
    }

    fun setVolume(v: Float) {
        store.volume = v
        PlayerManager.setVolume(v)
    }

    private fun startPositionPolling() {
        positionJob?.cancel()
        positionJob = viewModelScope.launch {
            while (true) {
                delay(300)
                positionMs = PlayerManager.positionMs
                val d = PlayerManager.durationMs
                if (d > 0) durationMs = d
                lyricIndex = LyricParser.currentIndex(lyrics, positionMs)
            }
        }
    }
}
