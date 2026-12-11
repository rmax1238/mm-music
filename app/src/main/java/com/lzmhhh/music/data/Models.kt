package com.lzmhhh.music.data

import org.json.JSONArray
import org.json.JSONObject

/** 音源。顺序与脚本 sourceTabs 一致：QQ / 酷我 / 网易 / 酷狗 / 咪咕 / B站 */
enum class MusicSource(val label: String, val accentHex: Long) {
    QQ("QQ", 0xFF31C27C),
    KUWO("酷我", 0xFFFFB000),
    NETEASE("网易", 0xFFEC4141),
    KUGOU("酷狗", 0xFF00A9FF),
    MIGU("咪咕", 0xFFED2177),
    BILIBILI("B站", 0xFFFB7299),
    XIMALAYA("喜马拉雅", 0xFFF86442);

    /** lzmhhh 替补接口的 type 参数；酷我/咪咕/B站/喜马拉雅无 lzmhhh 覆盖 */
    val lzmType: String?
        get() = when (this) {
            QQ -> "qq"
            NETEASE -> "wy"
            KUGOU -> "kg"
            else -> null
        }
}

enum class Quality(val label: String) {
    STANDARD("HQ"), HIGH("SQ"), LOSSLESS("ZQ");

    /** 念心/墨澜 level 映射 */
    val nianxinLevel: String
        get() = when (this) {
            STANDARD -> "standard"
            HIGH -> "exhigh"
            LOSSLESS -> "lossless"
        }
}

enum class PlayMode(val label: String) { ORDER("顺序"), SHUFFLE("随机"), SINGLE("单曲循环") }

data class UnifiedSong(
    val canonicalId: String,
    val source: MusicSource,
    val nativeId: String,
    val title: String,
    val artists: List<String>,
    val album: String = "",
    val albumId: String? = null,
    val coverUrl: String? = null,
    val durationSec: Int = 0,
    val isVip: Boolean = false,
    val lzmPicId: String? = null,
    val lzmUrlId: String? = null,
    val lzmLyricId: String? = null,
    val lzmSign: String? = null,
    val mediaMid: String? = null,
    val hash: String? = null,
    val rid: String? = null,
    val bvid: String? = null,
    val aid: Long? = null,
    val cid: Long? = null,
    val miguSongId: String? = null,
) {
    val artistText: String get() = artists.joinToString(" / ")
    val subtitle: String get() = listOf(artistText, album).filter { it.isNotBlank() }.joinToString(" — ")

    fun toJson(): JSONObject = JSONObject().apply {
        put("canonicalId", canonicalId)
        put("source", source.name)
        put("nativeId", nativeId)
        put("title", title)
        put("artists", JSONArray(artists))
        put("album", album)
        put("albumId", albumId)
        put("coverUrl", coverUrl)
        put("durationSec", durationSec)
        put("isVip", isVip)
        put("lzmPicId", lzmPicId)
        put("lzmUrlId", lzmUrlId)
        put("lzmLyricId", lzmLyricId)
        put("lzmSign", lzmSign)
        put("mediaMid", mediaMid)
        put("hash", hash)
        put("rid", rid)
        put("bvid", bvid)
        put("aid", aid)
        put("cid", cid)
        put("miguSongId", miguSongId)
    }

    companion object {
        fun fromJson(o: JSONObject): UnifiedSong? = try {
            val source = MusicSource.valueOf(o.optString("source", "QQ"))
            val artists = mutableListOf<String>()
            val arr = o.optJSONArray("artists")
            if (arr != null) for (i in 0 until arr.length()) artists.add(arr.optString(i))
            UnifiedSong(
                canonicalId = o.optString("canonicalId"),
                source = source,
                nativeId = o.optString("nativeId"),
                title = o.optString("title"),
                artists = artists,
                album = o.optString("album"),
                albumId = o.optString("albumId").ifBlankOrNull(),
                coverUrl = o.optString("coverUrl").ifBlankOrNull(),
                durationSec = o.optInt("durationSec"),
                isVip = o.optBoolean("isVip"),
                lzmPicId = o.optString("lzmPicId").ifBlankOrNull(),
                lzmUrlId = o.optString("lzmUrlId").ifBlankOrNull(),
                lzmLyricId = o.optString("lzmLyricId").ifBlankOrNull(),
                lzmSign = o.optString("lzmSign").ifBlankOrNull(),
                mediaMid = o.optString("mediaMid").ifBlankOrNull(),
                hash = o.optString("hash").ifBlankOrNull(),
                rid = o.optString("rid").ifBlankOrNull(),
                bvid = o.optString("bvid").ifBlankOrNull(),
                aid = if (o.has("aid")) o.optLong("aid") else null,
                cid = if (o.has("cid")) o.optLong("cid") else null,
                miguSongId = o.optString("miguSongId").ifBlankOrNull(),
            )
        } catch (_: Exception) {
            null
        }
    }
}

private fun String.ifBlankOrNull(): String? = if (isBlank()) null else this

data class UnifiedPlaylist(
    val canonicalId: String,
    val source: MusicSource,
    val title: String,
    val coverUrl: String? = null,
    val creatorName: String? = null,
    val trackCount: Int? = null,
    val playCount: Long? = null,
    val songs: List<UnifiedSong> = emptyList(),
    /** 直连歌单详情用：QQ disstid / 网易数字 id / 酷我 pid 等 */
    val nativeId: String = "",
)

data class Singer(
    val name: String,
    val mid: String? = null,
    val picUrl: String? = null,
    val songCount: Int = 0,
    val source: MusicSource = MusicSource.QQ,
)

data class Album(val id: String, val name: String, val coverUrl: String? = null, val source: MusicSource = MusicSource.QQ)

data class LyricLine(val startMs: Long, val text: String, val translation: String? = null)

data class SearchResult(
    val songs: List<UnifiedSong>,
    val singers: List<Singer> = emptyList(),
    val albums: List<Album> = emptyList(),
    val playlists: List<UnifiedPlaylist> = emptyList(),
    val total: Int = 0,
    val source: MusicSource,
)

data class Chart(val id: String, val name: String, val coverUrl: String? = null, val source: MusicSource = MusicSource.NETEASE)

/** lzmhhh 官方榜单（替补来源），来自 /api/admin/settings 快照 */
val LZM_OFFICIAL_CHARTS: List<Chart> = listOf(
    "3778678" to "热歌榜", "19723756" to "飙升榜", "3779629" to "新歌榜",
    "2884035" to "原创榜", "71384707" to "古典榜", "5059661515" to "民谣榜",
    "5059633707" to "摇滚榜", "5059642708" to "国风榜", "1978921795" to "电音榜",
    "6886768100" to "DJ 榜", "991319590" to "说唱榜", "13372522766" to "潮流风向榜",
    "2809513713" to "欧美热歌榜", "2809577409" to "欧美新歌榜", "12225155968" to "欧美 R&B 榜",
    "71385702" to "ACG 榜", "3001835560" to "ACG 动画榜", "3001795926" to "ACG 游戏榜",
    "3001890046" to "ACG VOCALOID 榜", "9651277674" to "AI 歌曲榜",
).map { (id, name) -> Chart(id, name, source = MusicSource.NETEASE) }

fun formatDuration(sec: Int): String {
    if (sec <= 0) return "--:--"
    return "%d:%02d".format(sec / 60, sec % 60)
}

fun stripHtml(s: String): String = s.replace(Regex("<[^>]*>"), "").replace("&amp;", "&")
    .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").trim()

fun splitArtists(s: String): List<String> =
    s.split("/", "、", "&", ",", "，").map { it.trim() }.filter { it.isNotEmpty() }

fun normalizeCover(url: String?): String? {
    if (url.isNullOrBlank()) return null
    var u = url.trim()
    if (u.startsWith("//")) u = "https:$u"
    if (u.startsWith("http://")) u = "https://" + u.removePrefix("http://")
    return u
}

fun secFromMsOrSec(v: Long): Int = when {
    v <= 0 -> 0
    v > 10000 -> (v / 1000).toInt()
    else -> v.toInt()
}
