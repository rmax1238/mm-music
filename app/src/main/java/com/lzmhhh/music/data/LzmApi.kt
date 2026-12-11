package com.lzmhhh.music.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 明明音乐 lzmhhh —— 替补接口（用户 2026-12-11 纠正：脚本主链失败/空结果时才调）。
 * Base: https://music.lzmhhh.com/api/music ，POST form，无鉴权，成功 {"code":1,"data":...}。
 * 启动时拉 GET /api/admin/settings 取 musicApiBase（站方可改），失败用内置默认。
 * 详见 ~/workspace/apk/mingming-music/API_RESEARCH.md。
 */
object LzmApi {
    const val HOST = "https://music.lzmhhh.com"
    private var baseOverride: String? = null

    val base: String get() = baseOverride ?: "$HOST/api/music"

    /** 启动拉配置：musicApiBase 可能是相对路径 /api/music */
    fun fetchSettings(): JSONObject? {
        val raw = Http.get("$HOST/api/admin/settings", timeoutSec = 10) ?: return null
        val json = Http.parseJson(raw) ?: return null
        val b = json.optString("musicApiBase")
        if (b.isNotBlank()) {
            baseOverride = if (b.startsWith("http")) b.trimEnd('/') else "$HOST${b.trimEnd('/')}"
        }
        return json
    }

    private fun lzmType(source: MusicSource): String? = source.lzmType

    fun search(keyword: String, source: MusicSource, page: Int = 1, limit: Int = 20): List<UnifiedSong> {
        val type = lzmType(source) ?: return emptyList()
        val raw = Http.postForm(
            "$base/search",
            mapOf("name" to keyword, "type" to type, "page" to page.toString(), "limit" to limit.toString(), "format" to "1"),
        ) ?: return emptyList()
        val json = Http.parseJson(raw) ?: return emptyList()
        if (json.optInt("code") != 1) return emptyList()
        val data = json.opt("data") ?: return emptyList()
        val arr: JSONArray = when (data) {
            is JSONArray -> data
            is JSONObject -> data.optJSONArray("list") ?: data.optJSONArray("songs") ?: return emptyList()
            else -> return emptyList()
        }
        val out = mutableListOf<UnifiedSong>()
        for (i in 0 until arr.length()) {
            parseSong(arr.optJSONObject(i) ?: continue, source)?.let { out.add(it) }
        }
        return out
    }

    fun parseSong(o: JSONObject, source: MusicSource): UnifiedSong? {
        val id = o.optString("id").ifBlank { o.optString("songid") }.ifBlank { return null }
        val name = stripHtml(o.optString("name").ifBlank { o.optString("songname") }).ifBlank { return null }
        val artists = mutableListOf<String>()
        val artistArr = o.optJSONArray("artist")
        if (artistArr != null) {
            for (i in 0 until artistArr.length()) {
                val a = artistArr.opt(i)
                when (a) {
                    is JSONObject -> a.optString("name").takeIf { it.isNotBlank() }?.let { artists.add(it) }
                    is String -> artists.addAll(splitArtists(a))
                    else -> Unit
                }
            }
        } else {
            artists.addAll(splitArtists(o.optString("artist").ifBlank { o.optString("singer") }))
        }
        val album = when (val al = o.opt("album")) {
            is JSONObject -> al.optString("name")
            is String -> al
            else -> ""
        }
        val cover = normalizeCover(
            o.optString("cover").ifBlank { o.optString("picUrl") }.ifBlank {
                (o.optJSONObject("al")?.optString("picUrl") ?: "")
            },
        )
        return UnifiedSong(
            canonicalId = when (source) {
                MusicSource.NETEASE -> "ne_$id"
                MusicSource.QQ -> "qq_$id"
                MusicSource.KUGOU -> "kg_$id"
                else -> "${source.name.lowercase()}_$id"
            },
            source = source,
            nativeId = id,
            title = name,
            artists = artists,
            album = album,
            coverUrl = cover,
            durationSec = secFromMsOrSec(o.optLong("duration").let { if (it == 0L) o.optLong("dt") else it }),
            isVip = o.optInt("fee") in listOf(1, 4, 8),
            lzmPicId = o.optString("pic_id").ifBlankOrNull(),
            lzmUrlId = o.optString("url_id").ifBlankOrNull(),
            lzmLyricId = o.optString("lyric_id").ifBlankOrNull(),
            lzmSign = o.optString("sign").ifBlankOrNull(),
            hash = if (source == MusicSource.KUGOU) id else null,
        )
    }

    private fun String.ifBlankOrNull(): String? = if (isBlank()) null else this

    /** 歌单/榜单详情。返回歌单（songs 可能为空，调用方按需再拉） */
    fun playlistDetail(id: String, source: MusicSource): UnifiedPlaylist? {
        val type = lzmType(source) ?: return null
        val raw = Http.postForm("$base/list", mapOf("id" to id, "type" to type)) ?: return null
        val json = Http.parseJson(raw) ?: return null
        if (json.optInt("code") != 1) return null
        val data = json.optJSONObject("data") ?: return null
        val songs = mutableListOf<UnifiedSong>()
        // 网易 playlist.tracks
        data.optJSONObject("playlist")?.optJSONArray("tracks")?.let { arr ->
            for (i in 0 until arr.length()) {
                parseNeteaseTrack(arr.optJSONObject(i) ?: continue)?.let { songs.add(it) }
            }
        }
        // QQ cdlist[0].songlist
        if (songs.isEmpty()) {
            data.optJSONArray("cdlist")?.optJSONObject(0)?.optJSONArray("songlist")?.let { arr ->
                for (i in 0 until arr.length()) {
                    parseQqTrack(arr.optJSONObject(i) ?: continue)?.let { songs.add(it) }
                }
            }
        }
        // 酷狗 info
        if (songs.isEmpty()) {
            data.optJSONArray("info")?.let { arr ->
                for (i in 0 until arr.length()) {
                    parseKugouTrack(arr.optJSONObject(i) ?: continue)?.let { songs.add(it) }
                }
            }
        }
        // data 本身就是数组
        if (songs.isEmpty()) {
            data.optJSONArray("list")?.let { arr ->
                for (i in 0 until arr.length()) {
                    parseSong(arr.optJSONObject(i) ?: continue, source)?.let { songs.add(it) }
                }
            }
        }
        val cover = normalizeCover(
            data.optJSONArray("albumCover")?.optString(0)
                ?: data.optJSONObject("playlist")?.optString("coverImgUrl"),
        )
        val title = data.optJSONObject("playlist")?.optString("name")
            ?: data.optString("name").ifBlank { "歌单 $id" }
        return UnifiedPlaylist(
            canonicalId = "lzm_$id", source = source, title = title,
            coverUrl = cover, songs = songs, nativeId = id,
            trackCount = songs.size.takeIf { it > 0 },
        )
    }

    fun parseNeteaseTrack(o: JSONObject): UnifiedSong? {
        val id = o.optString("id").ifBlank { return null }
        val name = stripHtml(o.optString("name")).ifBlank { return null }
        val artists = mutableListOf<String>()
        o.optJSONArray("ar")?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }?.let { artists.add(it) }
        }
        if (artists.isEmpty()) artists.addAll(splitArtists(o.optString("artists")))
        val al = o.optJSONObject("al")
        return UnifiedSong(
            canonicalId = "ne_$id", source = MusicSource.NETEASE, nativeId = id, title = name,
            artists = artists, album = al?.optString("name") ?: "",
            coverUrl = normalizeCover(al?.optString("picUrl")),
            durationSec = secFromMsOrSec(o.optLong("dt")),
            isVip = o.optJSONObject("privilege")?.optInt("fee") in listOf(1, 4, 8),
        )
    }

    fun parseQqTrack(o: JSONObject): UnifiedSong? {
        val mid = o.optString("songmid").ifBlank { o.optString("mid") }.ifBlank { return null }
        val name = stripHtml(o.optString("songname").ifBlank { o.optString("name") }).ifBlank { return null }
        val artists = mutableListOf<String>()
        o.optJSONArray("singer")?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }?.let { artists.add(it) }
        }
        if (artists.isEmpty()) artists.addAll(splitArtists(o.optString("singer")))
        val album = o.optJSONObject("album")?.optString("name") ?: o.optString("albumname")
        return UnifiedSong(
            canonicalId = "qq_$mid", source = MusicSource.QQ, nativeId = mid, title = name,
            artists = artists, album = album,
            coverUrl = normalizeCover("https://y.gtimg.cn/music/photo_new/T001R300x300M000${o.optJSONObject("album")?.optString("mid") ?: mid}.jpg"),
            durationSec = o.optInt("interval"),
            mediaMid = o.optString("media_mid").ifBlankOrNull(),
        )
    }

    fun parseKugouTrack(o: JSONObject): UnifiedSong? {
        val hash = o.optString("hash").ifBlank { o.optString("FileHash") }.ifBlank { return null }
        val name = stripHtml(o.optString("songname").ifBlank { o.optString("name") }).ifBlank { return null }
        return UnifiedSong(
            canonicalId = "kg_$hash", source = MusicSource.KUGOU, nativeId = hash, title = name,
            artists = splitArtists(o.optString("singername").ifBlank { o.optString("artist") }),
            album = o.optString("album_name"),
            coverUrl = normalizeCover(o.optString("img").replace("{size}", "240")),
            durationSec = o.optInt("duration"),
            hash = hash,
        )
    }

    /** 播放地址（替补）。返回直连或经 /api/music-stream 代理后的地址 */
    fun playUrl(song: UnifiedSong): String? {
        val type = lzmType(song.source) ?: return null
        val params = mutableMapOf("id" to song.nativeId, "type" to type)
        song.lzmSign?.let { params["sign"] = it }
        val raw = Http.postForm("$base/url", params) ?: return null
        val json = Http.parseJson(raw)
        val url = when {
            json != null && json.optInt("code") == 1 -> {
                val d = json.opt("data")
                when (d) {
                    is JSONObject -> d.optString("url")
                    is String -> d
                    else -> json.optString("url")
                }
            }
            json == null -> raw.trim().trim('"')
            else -> return null
        }.trim()
        if (url.isBlank()) return null
        return applyStreamProxy(url)
    }

    fun cover(song: UnifiedSong): String? {
        val type = lzmType(song.source) ?: return null
        val pic = song.lzmPicId ?: return null
        val raw = Http.postForm("$base/pic", mapOf("pic" to pic, "type" to type)) ?: return null
        val json = Http.parseJson(raw)
        val url = when {
            json != null && json.optInt("code") == 1 -> {
                val d = json.opt("data")
                when (d) {
                    is JSONObject -> d.optString("url")
                    is String -> d
                    else -> ""
                }
            }
            else -> ""
        }
        return normalizeCover(url.ifBlank { return null })
    }

    /** 行级歌词（替补）。返回原始 LRC 文本 */
    fun lyric(song: UnifiedSong): Pair<String, String?>? {
        val type = lzmType(song.source) ?: return null
        val params = mutableMapOf("id" to song.nativeId, "type" to type, "song" to song.title)
        song.lzmSign?.let { params["sign"] = it }
        val raw = Http.postForm("$base/lrc?t=1", params) ?: return null
        val json = Http.parseJson(raw)
        if (json != null) {
            if (json.optInt("code") != 1 && json.has("code")) return null
            val d = json.opt("data")
            if (d is JSONObject) {
                val lyric = d.optString("lyric")
                if (lyric.isNotBlank()) return lyric to d.optString("tlyric").ifBlankOrNull()
            }
            if (d is String && d.isNotBlank()) return d to null
            val lyric = json.optString("lyric")
            if (lyric.isNotBlank()) return lyric to json.optString("tlyric").ifBlankOrNull()
            return null
        }
        return if (raw.isNotBlank()) raw to null else null
    }

    /** 逐字歌词（替补） */
    fun wordLyric(song: UnifiedSong): Pair<String, String?>? {
        val url = "$HOST/api/word-lyric?id=${Http.encode(song.nativeId)}" +
            "&source=${song.source.name.lowercase()}" +
            "&name=${Http.encode(song.title)}" +
            "&artist=${Http.encode(song.artistText)}" +
            "&album=${Http.encode(song.album)}" +
            (if (song.source == MusicSource.KUGOU) "&hash=${Http.encode(song.nativeId)}" else "")
        val raw = Http.get(url) ?: return null
        val json = Http.parseJson(raw) ?: return null
        if (json.optInt("code") != 1) return null
        val d = json.optJSONObject("data") ?: return null
        val lyric = d.optString("lyric")
        return if (lyric.isNotBlank()) lyric to d.optString("tlyric").ifBlankOrNull() else null
    }

    /** 网易歌单广场（替补） */
    fun neteasePlaylists(cat: String = "全部", offset: Int = 0, limit: Int = 20): List<UnifiedPlaylist> {
        val raw = Http.get(
            "$HOST/api/netease/catplaylists?cat=${Http.encode(cat)}&offset=$offset&limit=$limit&order=hot",
        ) ?: return emptyList()
        val json = Http.parseJson(raw) ?: return emptyList()
        if (json.optInt("code") != 200) return emptyList()
        val out = mutableListOf<UnifiedPlaylist>()
        json.optJSONArray("playlists")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(
                    UnifiedPlaylist(
                        canonicalId = "ne_pl_${o.optLong("id")}",
                        source = MusicSource.NETEASE,
                        title = o.optString("name"),
                        coverUrl = normalizeCover(o.optString("coverImgUrl")),
                        creatorName = o.optJSONObject("creator")?.optString("nickname"),
                        trackCount = o.optInt("trackCount").takeIf { it > 0 },
                        playCount = o.optLong("playCount"),
                        nativeId = o.optLong("id").toString(),
                    ),
                )
            }
        }
        return out
    }

    private val streamWhitelist = listOf(
        "music.126.net", "126.net", "netease.com",
        "qqmusic.qq.com", "tc.qq.com", "fsandroid.kugou.com",
    )

    /** lzmhhh 播放代理规则：白名单直连，其余 http/非白名单走 /api/music-stream */
    fun applyStreamProxy(url: String): String {
        var u = url.trim()
        if (u.startsWith("//")) u = "https:$u"
        return try {
            val host = java.net.URI(u).host ?: return u
            val whitelisted = streamWhitelist.any { host == it || host.endsWith(".$it") }
            if (!whitelisted || u.startsWith("http://")) {
                "$HOST/api/music-stream?url=${Http.encode(u)}"
            } else {
                u
            }
        } catch (_: Exception) {
            u
        }
    }
}
