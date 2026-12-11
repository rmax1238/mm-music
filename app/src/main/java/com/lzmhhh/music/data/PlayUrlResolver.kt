package com.lzmhhh.music.data

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONObject

/**
 * 播放地址解析 —— 主链：脚本 resolvePlayUrlForSong（§3.7）；
 * 替补：lzmhhh POST /api/music/url。
 * 试听拦截：空地址 / 含 trial/preview 关键字的地址一律视为失败，继续下一候选。
 * TTL：默认 25 分钟，网易/酷狗 12 分钟、酷我 15 分钟、QQ 念心 12 分钟。
 */
object PlayUrlResolver {
    private data class Cached(val url: String, val at: Long, val ttlMs: Long)
    private val cache = mutableMapOf<String, Cached>()

    private fun ttlFor(source: MusicSource, viaLzm: Boolean): Long = when {
        viaLzm -> 25 * 60_000L
        source == MusicSource.NETEASE || source == MusicSource.KUGOU -> 12 * 60_000L
        source == MusicSource.KUWO -> 15 * 60_000L
        source == MusicSource.QQ -> 12 * 60_000L
        else -> 25 * 60_000L
    }

    private fun isTrialUrl(url: String): Boolean {
        val u = url.lowercase()
        return u.contains("trial") || u.contains("preview") || u.contains("onlyplay") ||
            u.contains("tsmusic") || u.contains("trylisten")
    }

    private fun accept(url: String?): String? {
        if (url.isNullOrBlank()) return null
        val u = url.trim()
        if (isTrialUrl(u)) return null
        return normalizeCover(u)
    }

    suspend fun resolve(song: UnifiedSong, quality: Quality = Quality.HIGH): String? {
        val now = System.currentTimeMillis()
        cache[song.canonicalId]?.let { c ->
            if (now - c.at < c.ttlMs) return c.url
        }
        // 主链：脚本解析
        val direct = resolveDirect(song, quality)
        if (direct != null) {
            cache[song.canonicalId] = Cached(direct, now, ttlFor(song.source, viaLzm = false))
            return direct
        }
        // 替补：lzmhhh /url
        val lzm = runCatching { LzmApi.playUrl(song) }.getOrNull()?.let { accept(it) }
        if (lzm != null) {
            cache[song.canonicalId] = Cached(lzm, now, ttlFor(song.source, viaLzm = true))
            return lzm
        }
        // 最后：跨源 QQ 匹配
        val viaQq = fallbackViaQq(song, quality)
        if (viaQq != null) {
            cache[song.canonicalId] = Cached(viaQq, now, ttlFor(song.source, viaLzm = false))
            return viaQq
        }
        return null
    }

    private suspend fun resolveDirect(song: UnifiedSong, quality: Quality): String? = when (song.source) {
        MusicSource.QQ -> qqPlayUrl(song, quality)
        MusicSource.NETEASE -> neteasePlayUrl(song, quality)
        MusicSource.KUWO -> kuwoPlayUrl(song)
        MusicSource.KUGOU -> kugouPlayUrl(song, quality)
        MusicSource.MIGU -> miguPlayUrl(song, quality)
        MusicSource.BILIBILI -> biliPlayUrl(song)
        MusicSource.XIMALAYA -> null
    }

    /** 念心（无密钥公开端点）：type=json 取元数据，type=mp3 才是音频流（禁止用请求库拉 body） */
    private fun nianxin(kind: String, id: String, quality: Quality): String? {
        val raw = Http.get(
            "https://mcp.nianxinxz.com/share/ceshi/$kind.php?id=${Http.encode(id)}&level=${quality.nianxinLevel}&type=json",
            timeoutSec = 10,
        ) ?: return null
        val json = Http.parseJson(raw)
        val url = when {
            json != null -> json.optString("url").ifBlank { json.optJSONObject("data")?.optString("url") ?: "" }
            else -> raw.trim()
        }
        return accept(url)
    }

    private suspend fun qqPlayUrl(song: UnifiedSong, quality: Quality): String? = coroutineScope {
        // 念心 tx 与官方 vkey 并行竞速
        val nianxinJob = async { nianxin("tx", song.nativeId, quality) }
        val vkeyJob = async { qqVkey(song) }
        val nianxinUrl = runCatching { nianxinJob.await() }.getOrNull()
        if (nianxinUrl != null) {
            vkeyJob.cancel()
            return@coroutineScope nianxinUrl
        }
        runCatching { vkeyJob.await() }.getOrNull()
    }

    private fun qqVkey(song: UnifiedSong): String? {
        val mid = song.nativeId
        val param = JSONObject().apply {
            put("guid", "10000")
            put("songmid", org.json.JSONArray().put(mid))
            put("songtype", org.json.JSONArray().put(0))
            put("uin", "0")
            put("loginflag", 1)
            put("platform", "20")
        }
        val body = JSONObject().apply {
            put("comm", JSONObject().apply { put("ct", 24); put("cv", 0) })
            put("req_0", JSONObject().apply {
                put("module", "vkey.GetVkeyServer")
                put("method", "CgiGetVkey")
                put("param", param)
            })
        }
        val raw = Http.postJson("https://u.y.qq.com/cgi-bin/musicu.fcg?_=${System.currentTimeMillis()}", body) ?: return null
        val data = Http.parseJson(raw)?.optJSONObject("req_0")?.optJSONObject("data") ?: return null
        val info = data.optJSONArray("midurlinfo")?.optJSONObject(0) ?: return null
        val purl = info.optString("purl")
        if (purl.isBlank()) return null
        val sip = data.optJSONArray("sip")?.optString(0) ?: "https://dl.stream.qqmusic.qq.com/"
        return accept(sip.trimEnd('/') + "/" + purl.trimStart('/'))
    }

    private fun neteasePlayUrl(song: UnifiedSong, quality: Quality): String? {
        // molan：念心 wy → 屿溪海棠
        nianxin("wy", song.nativeId, quality)?.let { return it }
        val body = JSONObject().apply {
            put("source", "wy")
            put("rid", song.nativeId)
            put("level", quality.nianxinLevel)
        }
        val raw = Http.postJson("https://musicserver.haitangw.cc/v1/music/resolve-url", body) ?: return null
        val json = Http.parseJson(raw)
        val url = json?.optJSONObject("data")?.optString("url") ?: json?.optString("url") ?: ""
        return accept(url)
    }

    private fun kuwoPlayUrl(song: UnifiedSong): String? {
        val rid = song.rid ?: song.nativeId
        val url = "https://mobi.kuwo.cn/mobi.s?f=web&rid=$rid&br=320kmp3&source=jiakong&type=convert_url_with_sign&surl=1"
        val raw = Http.get(url, timeoutSec = 10) ?: return null
        val json = Http.parseJson(raw)
        val u = json?.optJSONObject("data")?.optString("url")
            ?: json?.optJSONObject("data")?.optString("surl")
            ?: json?.optString("url") ?: ""
        if (u.contains("588957081.mp3") || u.contains("/download")) return null
        return accept(u)
    }

    private fun kugouPlayUrl(song: UnifiedSong, quality: Quality): String? {
        val hash = song.hash ?: song.nativeId
        nianxin("kg", hash, quality)?.let { return it }
        val body = JSONObject().apply {
            put("source", "kg")
            put("rid", hash)
            put("level", quality.nianxinLevel)
        }
        val raw = Http.postJson("https://musicserver.haitangw.cc/v1/music/resolve-url", body) ?: return null
        val json = Http.parseJson(raw)
        val url = json?.optJSONObject("data")?.optString("url") ?: json?.optString("url") ?: ""
        return accept(url)
    }

    private fun miguPlayUrl(song: UnifiedSong, quality: Quality): String? {
        val id = song.miguSongId ?: song.nativeId
        // 星海（屿溪）migu
        val raw = Http.get(
            "https://yy.zddyr.top/lx/api/?source=migu&songmid=${Http.encode(id)}&quality=320k",
            timeoutSec = 8,
        )
        val json = Http.parseJson(raw)
        val url = json?.optString("url") ?: json?.optJSONObject("data")?.optString("url") ?: ""
        return accept(url)
    }

    private fun biliPlayUrl(song: UnifiedSong): String? {
        val bvid = song.bvid ?: song.nativeId
        val cid = song.cid ?: run {
            val view = Http.parseJson(Http.get("https://api.bilibili.com/x/web-interface/view?bvid=$bvid"))
            view?.optJSONObject("data")?.optLong("cid")
        } ?: return null
        val json = Http.parseJson(
            Http.get(
                "https://api.bilibili.com/x/player/playurl?bvid=$bvid&cid=$cid&qn=64&fnval=0&fourk=1",
                headers = mapOf("Referer" to "https://www.bilibili.com/video/$bvid"),
            ),
        ) ?: return null
        return accept(json.optJSONObject("data")?.optJSONArray("durl")?.optJSONObject(0)?.optString("url"))
    }

    /** 跨源 QQ 匹配：按歌名+歌手搜 QQ，标题完全一致 +5、包含 +3、歌手 +3，<2 分取首条 */
    private suspend fun fallbackViaQq(song: UnifiedSong, quality: Quality): String? {
        val results = runCatching {
            DirectApi.qqSearch("${song.title} ${song.artists.firstOrNull() ?: ""}", 1, 5)
        }.getOrNull().orEmpty()
        if (results.isEmpty()) return null
        var best: UnifiedSong? = null
        var bestScore = -1
        for (c in results) {
            var score = 0
            if (c.title == song.title) score += 5 else if (c.title.contains(song.title) || song.title.contains(c.title)) score += 3
            if (song.artists.any { a -> c.artists.any { it == a } }) score += 3
            if (score > bestScore) {
                bestScore = score
                best = c
            }
        }
        if (bestScore < 2 || best == null) return null
        return qqPlayUrl(best, quality)
    }
}
