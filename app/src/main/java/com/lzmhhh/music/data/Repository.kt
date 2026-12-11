package com.lzmhhh.music.data

import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * 仓储层 —— 主/备路由（用户 2026-12-11 纠正后）：
 * 搜索/榜单/歌单/播放/封面/歌词全部先走脚本直连主链，失败或空结果再走 lzmhhh 替补。
 * 治理（§6）：in-flight 去重 2.5s、并发由 OkHttp Dispatcher（8/4）控制、熔断在 Http 层。
 */
object MusicRepository {
    private data class Inflight(val at: Long, val deferred: Deferred<Any?>)
    private val inflight = mutableMapOf<String, Inflight>()

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T> dedupe(key: String, block: suspend () -> T): T = coroutineScope {
        val now = System.currentTimeMillis()
        val existing: Deferred<Any?>? = synchronized(inflight) {
            val old = inflight[key]
            if (old != null && now - old.at < 2_500) old.deferred else null
        }
        if (existing != null) return@coroutineScope existing.await() as T
        val d = async { block() as Any? }
        synchronized(inflight) { inflight[key] = Inflight(now, d) }
        d.invokeOnCompletion {
            synchronized(inflight) { if (inflight[key]?.deferred == d) inflight.remove(key) }
        }
        d.await() as T
    }

    // ---------- 搜索 ----------
    suspend fun search(keyword: String, source: MusicSource, page: Int = 1): SearchResult {
        val kw = keyword.trim()
        if (kw.isEmpty()) return SearchResult(emptyList(), source = source)
        return dedupe("search:${source.name}:$kw:$page") {
            // 主：脚本直连
            val direct = runCatching { DirectApi.search(kw, source, page) }.getOrNull().orEmpty()
            if (direct.isNotEmpty()) {
                return@dedupe SearchResult(direct, total = direct.size, source = source)
            }
            // 替补：lzmhhh（仅 QQ/网易/酷狗）
            if (source.lzmType != null) {
                val lzm = runCatching { LzmApi.search(kw, source, page) }.getOrNull().orEmpty()
                if (lzm.isNotEmpty()) {
                    return@dedupe SearchResult(lzm, total = lzm.size, source = source)
                }
            }
            // 最后：跨源 QQ 匹配
            if (source != MusicSource.QQ) {
                val viaQq = runCatching { DirectApi.qqSearch(kw, 1, 20) }.getOrNull().orEmpty()
                if (viaQq.isNotEmpty()) return@dedupe SearchResult(viaQq, total = viaQq.size, source = MusicSource.QQ)
            }
            SearchResult(emptyList(), source = source)
        }
    }

    suspend fun hotSearch(source: MusicSource): List<String> =
        runCatching { DirectApi.hotSearch(source) }.getOrNull().orEmpty()

    // ---------- 首页 ----------
    /** 每日推荐：直连榜单/新歌拼（QQ 私享需登录，v1 不做）；失败用 lzmhhh 热歌榜兜底 */
    suspend fun dailySongs(): List<UnifiedSong> = dedupe("daily") {
        val qqTop = runCatching { DirectApi.qqToplistDetail("26") }.getOrNull().orEmpty() // QQ 热歌榜 topId 26
        if (qqTop.isNotEmpty()) return@dedupe qqTop.shuffled().take(30)
        val lzm = runCatching { LzmApi.playlistDetail("3778678", MusicSource.NETEASE)?.songs }.getOrNull().orEmpty()
        if (lzm.isNotEmpty()) return@dedupe lzm.shuffled().take(30)
        runCatching { DirectApi.neteaseSearch("热门", 1, 30) }.getOrNull().orEmpty()
    }

    /** 推荐歌单：主链按源（QQ/网易/酷我循环），失败用 lzmhhh catplaylists 兜底 */
    suspend fun recommendedPlaylists(source: MusicSource, page: Int = 0): List<UnifiedPlaylist> {
        return dedupe("recpl:${source.name}:$page") {
            val direct = runCatching {
                when (source) {
                    MusicSource.QQ -> DirectApi.qqPlaylists(sin = page * 20)
                    MusicSource.KUWO -> DirectApi.kuwoPlaylists(page)
                    MusicSource.NETEASE -> DirectApi.neteasePlaylists(offset = page * 20)
                    else -> DirectApi.neteasePlaylists(offset = page * 20)
                }
            }.getOrNull().orEmpty()
            if (direct.isNotEmpty()) return@dedupe direct
            runCatching { LzmApi.neteasePlaylists(offset = page * 20) }.getOrNull().orEmpty()
        }
    }

    // ---------- 排行榜 ----------
    suspend fun charts(source: MusicSource): List<Chart> {
        return dedupe("charts:${source.name}") {
            val direct = runCatching {
                when (source) {
                    MusicSource.QQ -> DirectApi.qqToplists()
                    MusicSource.KUWO -> DirectApi.kuwoBangMenu()
                    MusicSource.NETEASE -> DirectApi.neteaseToplist()
                    else -> DirectApi.qqToplists()
                }
            }.getOrNull().orEmpty()
            if (direct.isNotEmpty()) return@dedupe direct
            // 替补：lzmhhh 20 个网易榜单
            LZM_OFFICIAL_CHARTS
        }
    }

    suspend fun chartSongs(chart: Chart): List<UnifiedSong> {
        return dedupe("chart:${chart.source.name}:${chart.id}") {
            val direct = runCatching {
                when (chart.source) {
                    MusicSource.QQ -> DirectApi.qqToplistDetail(chart.id)
                    MusicSource.KUWO -> DirectApi.kuwoBangList(chart.id)
                    MusicSource.NETEASE -> DirectApi.neteasePlaylistDetail(
                        UnifiedPlaylist(
                            canonicalId = "ne_pl_${chart.id}", source = MusicSource.NETEASE,
                            title = chart.name, nativeId = chart.id,
                        ),
                    )?.songs.orEmpty()
                    else -> emptyList()
                }
            }.getOrNull().orEmpty()
            if (direct.isNotEmpty()) return@dedupe direct
            // 替补：lzmhhh list（榜单 id 均为网易）
            runCatching { LzmApi.playlistDetail(chart.id, MusicSource.NETEASE)?.songs }.getOrNull().orEmpty()
        }
    }

    // ---------- 歌单详情 ----------
    suspend fun playlistDetail(pl: UnifiedPlaylist): UnifiedPlaylist? {
        return dedupe("pldetail:${pl.canonicalId}") {
            val direct = runCatching { DirectApi.playlistDetail(pl) }.getOrNull()
            if (direct != null && direct.songs.isNotEmpty()) return@dedupe direct
            val lzm = runCatching { LzmApi.playlistDetail(pl.nativeId, pl.source) }.getOrNull()
            if (lzm != null && lzm.songs.isNotEmpty()) return@dedupe lzm.copy(title = pl.title, coverUrl = pl.coverUrl ?: lzm.coverUrl)
            direct ?: lzm
        }
    }

    // ---------- 歌手 ----------
    suspend fun singers(area: Int = 200, page: Int = 1): List<Singer> =
        runCatching { DirectApi.qqSingers(area, page) }.getOrNull().orEmpty()

    suspend fun singerSongs(singer: Singer): List<UnifiedSong> =
        runCatching { DirectApi.singerSongs(singer) }.getOrNull().orEmpty()

    // ---------- 歌词 ----------
    suspend fun lyrics(song: UnifiedSong): List<LyricLine> {
        // 主：直连；替补：lzmhhh lrc；再替补：word-lyric
        val direct = runCatching { DirectApi.lyric(song) }.getOrNull()
        val parsed = direct?.let { LyricParser.parse(it.first) }
        if (!parsed.isNullOrEmpty()) return parsed
        val lzm = runCatching { LzmApi.lyric(song) }.getOrNull()
        val parsedLzm = lzm?.let { LyricParser.parse(it.first) }
        if (!parsedLzm.isNullOrEmpty()) return parsedLzm
        val word = runCatching { LzmApi.wordLyric(song) }.getOrNull()
        return word?.let { LyricParser.parse(it.first) }.orEmpty()
    }

    // ---------- 封面 ----------
    suspend fun cover(song: UnifiedSong): String? {
        song.coverUrl?.let { return it }
        return runCatching { LzmApi.cover(song) }.getOrNull()
    }

    // ---------- 播放地址 ----------
    suspend fun playUrl(song: UnifiedSong, quality: Quality = Quality.HIGH): String? =
        PlayUrlResolver.resolve(song, quality)

    fun fetchSettings() {
        runCatching { LzmApi.fetchSettings() }
    }
}
