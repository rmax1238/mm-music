package com.lzmhhh.music.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 脚本内置数据源直连 —— 主接口（用户 2026-12-11 纠正）。
 * 端点/参数全部来自 page.html 内联 JS（INTEGRATION_SPEC §3），无密钥、无登录。
 * 失败返回空列表/null，上层再走 lzmhhh 替补。
 */
object DirectApi {
    // ---------- 通用 ----------
    private fun qqMusicu(module: String, method: String, param: JSONObject, timeoutSec: Long = 16): JSONObject? {
        val body = JSONObject().apply {
            put("comm", JSONObject().apply { put("ct", 24); put("cv", 0) })
            put("req_0", JSONObject().apply {
                put("module", module)
                put("method", method)
                put("param", param)
            })
        }
        val raw = Http.postJson("https://u.y.qq.com/cgi-bin/musicu.fcg?_=${System.currentTimeMillis()}", body) ?: return null
        return Http.parseJson(raw)?.optJSONObject("req_0")?.optJSONObject("data")
    }

    // ---------- 搜索（主） ----------
    fun search(keyword: String, source: MusicSource, page: Int = 1, limit: Int = 20): List<UnifiedSong> {
        return when (source) {
            MusicSource.QQ -> qqSearch(keyword, page, limit)
            MusicSource.KUWO -> kuwoSearch(keyword, page, limit)
            MusicSource.NETEASE -> neteaseSearch(keyword, page, limit)
            MusicSource.KUGOU -> kugouSearch(keyword, page, limit)
            MusicSource.MIGU -> miguSearch(keyword, page, limit)
            MusicSource.BILIBILI -> biliSearch(keyword, page, limit)
            MusicSource.XIMALAYA -> emptyList()
        }
    }

    /** QQ musicu 搜索专用：comm 按 Mobile/Desktop 区分，且 req 与 req_1 必须同体（脚本 searchPlaylists 的 postSearch）。 */
    private fun qqMusicuSearch(method: String, mobileComm: Boolean, param: JSONObject): JSONObject? {
        val comm = JSONObject().apply {
            if (mobileComm) {
                put("ct", 11); put("cv", 10030020); put("g_tk", 5381); put("uin", "0")
                put("format", "json"); put("platform", "h5"); put("needNewCode", 1)
            } else {
                put("ct", 24); put("cv", 0); put("g_tk", 5381); put("uin", "0")
                put("format", "json"); put("platform", "yqq.json")
            }
        }
        val req = JSONObject().apply {
            put("module", "music.search.SearchCgiService")
            put("method", method)
            put("param", param)
        }
        val body = JSONObject().apply {
            put("comm", comm)
            put("req", req)
            put("req_1", req)
        }
        val raw = Http.postJson("https://u.y.qq.com/cgi-bin/musicu.fcg?_=${System.currentTimeMillis()}", body) ?: return null
        return Http.parseJson(raw)
    }

    /** 从 musicu 响应里挖 song.list：req_0 / req_1 / 裸 data 几种形态都试。 */
    private fun digMusicuSongList(root: JSONObject?): JSONArray? {
        if (root == null) return null
        val candidates = listOf(
            root.optJSONObject("req_0")?.optJSONObject("data"),
            root.optJSONObject("req_1")?.optJSONObject("data"),
            root.optJSONObject("data"),
            root,
        )
        for (d in candidates) {
            if (d == null) continue
            d.optJSONObject("song")?.optJSONArray("list")?.let { if (it.length() > 0) return it }
            d.optJSONObject("body")?.optJSONObject("song")?.optJSONArray("list")?.let { if (it.length() > 0) return it }
        }
        return null
    }

    /** QQ 歌曲行解析：同时兼容 client_search_cp（new_json=1：mid/name/file.media_mid）与 musicu（songmid/songname/media_mid）。 */
    private fun parseQqSongList(list: JSONArray): List<UnifiedSong> {
        val out = mutableListOf<UnifiedSong>()
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val mid = o.optString("mid").ifBlank { o.optString("songmid") }
            if (mid.isBlank()) continue
            val title = o.optString("name").ifBlank { o.optString("songname").ifBlank { o.optString("title") } }
            val artists = mutableListOf<String>()
            o.optJSONArray("singer")?.let { arr ->
                for (j in 0 until arr.length()) arr.optJSONObject(j)?.optString("name")?.takeIf { it.isNotBlank() }?.let { artists.add(it) }
            }
            val albumObj = o.optJSONObject("album")
            val albumMid = albumObj?.optString("mid") ?: ""
            val fileObj = o.optJSONObject("file")
            val mediaMid = fileObj?.optString("media_mid").orEmpty()
                .ifBlank { fileObj?.optString("strMediaMid").orEmpty() }
                .ifBlank { o.optString("media_mid") }.ifBlankOrNull()
            out.add(
                UnifiedSong(
                    canonicalId = "qq_$mid", source = MusicSource.QQ, nativeId = mid,
                    title = stripHtml(title), artists = artists,
                    album = albumObj?.optString("name") ?: "",
                    coverUrl = normalizeCover("https://y.gtimg.cn/music/photo_new/T001R300x300M000${albumMid}.jpg"),
                    durationSec = o.optInt("interval"),
                    mediaMid = mediaMid,
                ),
            )
        }
        return out
    }

    fun qqSearch(keyword: String, page: Int, limit: Int): List<UnifiedSong> {
        // 1) 主：client_search_cp（脚本 API._searchByType，实测 200 返回 “明明就” 5 条）
        //    注意：new_json=1 时字段是 mid/name/file.media_mid，不是 songmid/songname。
        val cpUrl = "https://c.y.qq.com/soso/fcgi-bin/client_search_cp?w=${Http.encode(keyword)}" +
            "&format=json&p=$page&n=$limit&new_json=1&cr=1&g_tk=5381&aggr=1&catZhida=1&t=0"
        val cpJson = Http.parseJson(Http.get(cpUrl))
        val cpList = cpJson?.optJSONObject("data")?.optJSONObject("song")?.optJSONArray("list")
        if (cpList != null && cpList.length() > 0) {
            val out = parseQqSongList(cpList)
            if (out.isNotEmpty()) return out
        }
        // 2) 备：musicu SearchCgiService（脚本 searchPlaylists 的 postSearch 链）
        val searchId = System.currentTimeMillis().toString() + (Math.random() * 1_000_000).toInt().toString()
        val param = JSONObject().apply {
            put("grp", 1); put("num_per_page", limit); put("page_num", page)
            put("query", keyword); put("search_type", 3); put("highlight", 0)
            put("nqc_flag", 0); put("searchid", searchId)
        }
        for ((method, mobile) in listOf(
            "DoSearchForQQMusicMobile" to true,
            "DoSearchForQQMusicDesktop" to false,
            "DoSearchForQQMusicMobile" to false,
        )) {
            val list = digMusicuSongList(qqMusicuSearch(method, mobile, param))
            if (list != null && list.length() > 0) {
                val out = parseQqSongList(list)
                if (out.isNotEmpty()) return out
            }
        }
        return emptyList()
    }

    fun kuwoSearch(keyword: String, page: Int, limit: Int): List<UnifiedSong> {
        val url = "https://search.kuwo.cn/r.s?all=${Http.encode(keyword)}&ft=music&rn=$limit&pn=${page - 1}" +
            "&rformat=json&encoding=utf8&mobi=1&vipver=1"
        val json = Http.parseJson(Http.get(url)) ?: return emptyList()
        val list = json.optJSONArray("abslist") ?: return emptyList()
        val out = mutableListOf<UnifiedSong>()
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val rid = o.optString("MUSICRID").removePrefix("MUSIC_")
            if (rid.isBlank()) continue
            out.add(
                UnifiedSong(
                    canonicalId = "kw_$rid", source = MusicSource.KUWO, nativeId = rid,
                    title = stripHtml(o.optString("SONGNAME")), artists = splitArtists(o.optString("ARTIST")),
                    album = o.optString("ALBUM"),
                    durationSec = o.optString("DURATION").toIntOrNull() ?: 0,
                    rid = rid,
                ),
            )
        }
        return out
    }

    fun neteaseSearch(keyword: String, page: Int, limit: Int): List<UnifiedSong> {
        val url = "https://music.163.com/api/search/get?s=${Http.encode(keyword)}&type=1&limit=$limit&offset=${(page - 1) * limit}"
        val json = Http.parseJson(Http.get(url)) ?: return emptyList()
        val list = json.optJSONObject("result")?.optJSONArray("songs") ?: return emptyList()
        val out = mutableListOf<UnifiedSong>()
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val id = o.optString("id")
            if (id.isBlank()) continue
            val artists = mutableListOf<String>()
            o.optJSONArray("artists")?.let { arr ->
                for (j in 0 until arr.length()) arr.optJSONObject(j)?.optString("name")?.takeIf { it.isNotBlank() }?.let { artists.add(it) }
            }
            val al = o.optJSONObject("album")
            out.add(
                UnifiedSong(
                    canonicalId = "ne_$id", source = MusicSource.NETEASE, nativeId = id,
                    title = stripHtml(o.optString("name")), artists = artists,
                    album = al?.optString("name") ?: "",
                    coverUrl = normalizeCover(al?.optString("picUrl")),
                    durationSec = secFromMsOrSec(o.optLong("duration")),
                    isVip = o.optInt("fee") in listOf(1, 4, 8),
                ),
            )
        }
        return out
    }

    /** 酷狗歌曲行解析：兼容 mobilecdn/msearch（小写 hash/songname）与 song_search_v2（大写 FileHash/SongName）。 */
    private fun parseKugouSongList(list: JSONArray): List<UnifiedSong> {
        val out = mutableListOf<UnifiedSong>()
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val hash = o.optString("FileHash").ifBlank { o.optString("filehash") }
                .ifBlank { o.optString("HQFileHash") }.ifBlank { o.optString("hash") }
                .ifBlank { o.optString("Hash") }
            val name = o.optString("SongName").ifBlank { o.optString("songname") }
                .ifBlank { o.optString("songName") }.ifBlank { o.optString("name") }
            if (hash.isBlank() || name.isBlank()) continue
            val singer = o.optString("SingerName").ifBlank { o.optString("singername") }
                .ifBlank { o.optString("singerName") }.ifBlank { o.optString("choricSinger") }
                .ifBlank { o.optString("singer") }
            val album = o.optString("AlbumName").ifBlank { o.optString("album_name") }
                .ifBlank { o.optString("albumName") }
            val dur = secFromMsOrSec(o.optLong("Duration").takeIf { it != 0L } ?: o.optLong("duration").takeIf { it != 0L } ?: o.optLong("timeLength"))
            val transCover = o.optJSONObject("trans_param")?.optString("union_cover").orEmpty()
            val img = o.optString("img").ifBlank { o.optString("Image") }
                .ifBlank { o.optString("album_img") }.ifBlank { transCover }
            val isVip = o.optInt("IsVip") == 1 || o.optInt("isvip") == 1 || o.optInt("vip") == 1 ||
                o.optInt("pay_type") > 0 || o.optInt("PayType") > 0 ||
                (o.optInt("Privilege") > 0 && o.optInt("Privilege") != 8)
            out.add(
                UnifiedSong(
                    canonicalId = "kg_$hash", source = MusicSource.KUGOU, nativeId = hash,
                    title = stripHtml(name), artists = splitArtists(singer),
                    album = stripHtml(album),
                    coverUrl = normalizeCover(img.replace("{size}", "240")),
                    durationSec = dur,
                    isVip = isVip,
                    hash = hash,
                ),
            )
        }
        return out
    }

    /** 酷狗列表挖取：(data.info || data.lists || data.list) || lists || info || list（脚本 pickList）。 */
    private fun pickKugouList(json: JSONObject?): JSONArray? {
        if (json == null) return null
        val data = json.optJSONObject("data")
        if (data != null) {
            for (key in listOf("info", "lists", "list")) {
                val arr = data.optJSONArray(key)
                if (arr != null && arr.length() > 0) return arr
            }
        }
        for (key in listOf("lists", "info", "list")) {
            val arr = json.optJSONArray(key)
            if (arr != null && arr.length() > 0) return arr
        }
        return null
    }

    fun kugouSearch(keyword: String, page: Int, limit: Int): List<UnifiedSong> {
        val kw = Http.encode(keyword)
        // 顺序：(a) mobilecdn showtype=1（实测本机 HTTP 000 已死，拦截器会快速失败）→
        // (b) song_search_v2（实测 200，“明明就” total 480）→
        // (c) msearch（实测 200）→ (d) mobileservice（实测 200）
        val urls = listOf(
            "https://mobilecdn.kugou.com/api/v3/search/song?format=json&keyword=$kw&page=$page&pagesize=$limit&showtype=1",
            "https://songsearch.kugou.com/song_search_v2?keyword=$kw&page=$page&pagesize=$limit&userid=-1&clientver=&platform=WebFilter&filter=2&iscorrection=1&privilege_filter=0",
            "https://msearch.kugou.com/api/v3/search/song?format=json&keyword=$kw&page=$page&pagesize=$limit&showtype=1",
            "https://mobileservice.kugou.com/api/v3/search/song?format=json&keyword=$kw&page=$page&pagesize=$limit&showtype=1",
        )
        for (url in urls) {
            val list = pickKugouList(Http.parseJson(Http.get(url)))
            if (list != null && list.length() > 0) {
                val out = parseKugouSongList(list)
                if (out.isNotEmpty()) return out
            }
        }
        return emptyList()
    }

    fun miguSearch(keyword: String, page: Int, limit: Int): List<UnifiedSong> {
        val switch = Http.encode("""{"song":1,"album":0,"singer":1,"tagSong":0,"mvSong":0,"songlist":1,"bestShow":1}""")
        val url = "https://pd.musicapp.migu.cn/MIGUM3.0/v1.0/content/search_all.do?text=${Http.encode(keyword)}" +
            "&pageNo=$page&pageSize=$limit&searchSwitch=$switch"
        val json = Http.parseJson(Http.get(url)) ?: return emptyList()
        val list = json.optJSONObject("songResultData")?.optJSONArray("result") ?: return emptyList()
        val out = mutableListOf<UnifiedSong>()
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val id = o.optString("songId").ifBlank { o.optString("id") }
            if (id.isBlank()) continue
            val artists = mutableListOf<String>()
            o.optJSONArray("singers")?.let { arr ->
                for (j in 0 until arr.length()) arr.optJSONObject(j)?.optString("name")?.takeIf { it.isNotBlank() }?.let { artists.add(it) }
            }
            if (artists.isEmpty()) artists.addAll(splitArtists(o.optString("singerName")))
            out.add(
                UnifiedSong(
                    canonicalId = "mg_$id", source = MusicSource.MIGU, nativeId = id,
                    title = stripHtml(o.optString("songName")), artists = artists,
                    album = o.optString("albumName"),
                    coverUrl = normalizeCover(o.optString("imgItems")?.let { picMigu(it) }),
                    durationSec = o.optInt("duration"),
                    miguSongId = id,
                ),
            )
        }
        return out
    }

    private fun picMigu(imgItems: String): String? {
        return try {
            val arr = JSONArray(imgItems)
            var best: String? = null
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val img = o.optString("img")
                if (img.isNotBlank()) best = img
                if (o.optString("imgSizeType") == "03") break
            }
            best
        } catch (_: Exception) {
            null
        }
    }

    fun biliSearch(keyword: String, page: Int, limit: Int): List<UnifiedSong> {
        val url = "https://api.bilibili.com/x/web-interface/search/type?keyword=${Http.encode(keyword)}" +
            "&search_type=video&page=$page&page_size=$limit"
        val json = Http.parseJson(Http.get(url)) ?: return emptyList()
        val list = json.optJSONObject("data")?.optJSONArray("result") ?: return emptyList()
        val out = mutableListOf<UnifiedSong>()
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val bvid = o.optString("bvid")
            if (bvid.isBlank()) continue
            val dur = o.optString("duration") // "m:ss"
            val sec = dur.split(":").let { parts ->
                if (parts.size == 2) (parts[0].toIntOrNull() ?: 0) * 60 + (parts[1].toIntOrNull() ?: 0) else 0
            }
            out.add(
                UnifiedSong(
                    canonicalId = "bl_$bvid", source = MusicSource.BILIBILI, nativeId = bvid,
                    title = stripHtml(o.optString("title")), artists = listOf(stripHtml(o.optString("author"))),
                    album = "",
                    coverUrl = normalizeCover(o.optString("pic")),
                    durationSec = sec,
                    bvid = bvid, aid = o.optLong("aid").takeIf { it > 0 },
                ),
            )
        }
        return out
    }

    // ---------- 热搜（主） ----------
    fun hotSearch(source: MusicSource): List<String> {
        val words: List<String> = when (source) {
            MusicSource.QQ -> Http.parseJson(
                Http.get("https://c.y.qq.com/splcloud/fcgi-bin/gethotkey.fcg?format=json&g_tk=5381&uin=0&inCharset=utf-8&outCharset=utf-8&notice=0&platform=h5&needNewCode=1"),
            )?.optJSONObject("data")?.optJSONArray("hotkey")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("k")?.takeIf { s -> s.isNotBlank() } }
            } ?: emptyList()
            MusicSource.NETEASE -> Http.parseJson(
                Http.get("https://music.163.com/api/search/hot"),
            )?.optJSONObject("result")?.optJSONArray("hots")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("first")?.takeIf { s -> s.isNotBlank() } }
            } ?: emptyList()
            MusicSource.KUGOU -> Http.parseJson(
                Http.get("https://mobileservice.kugou.com/api/v3/search/hot?format=json&plat=0&count=30"),
            )?.optJSONObject("data")?.optJSONArray("info")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("keyword")?.takeIf { s -> s.isNotBlank() } }
            } ?: emptyList()
            MusicSource.BILIBILI -> Http.parseJson(
                Http.get("https://s.search.bilibili.com/main/hotword"),
            )?.optJSONArray("list")?.let { arr ->
                (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("keyword")?.takeIf { s -> s.isNotBlank() } }
            } ?: emptyList()
            else -> emptyList()
        }
        return words.ifEmpty { HOT_FALLBACK[source] ?: emptyList() }
    }

    val HOT_FALLBACK: Map<MusicSource, List<String>> = mapOf(
        MusicSource.QQ to listOf("周杰伦", "林俊杰", "邓紫棋", "薛之谦", "陈奕迅", "李荣浩", "毛不易", "周深", "王菲", "张学友", "刘德华", "五月天", "蔡依林", "孙燕姿", "陶喆"),
        MusicSource.KUWO to listOf("周杰伦", "林俊杰", "邓紫棋", "薛之谦", "陈奕迅", "李荣浩", "汪苏泷", "许嵩", "凤凰传奇", "刀郎", "张杰", "华晨宇"),
        MusicSource.NETEASE to listOf("周杰伦", "林俊杰", "邓紫棋", "薛之谦", "陈奕迅", "李荣浩", "毛不易", "周深", "许嵩", "汪苏泷", "陈粒", "赵雷"),
        MusicSource.KUGOU to listOf("周杰伦", "林俊杰", "邓紫棋", "薛之谦", "陈奕迅", "李荣浩", "凤凰传奇", "刀郎", "张杰", "华晨宇", "王力宏", "潘玮柏"),
        MusicSource.MIGU to listOf("周杰伦", "林俊杰", "邓紫棋", "薛之谦", "陈奕迅", "李荣浩", "周深", "张杰", "华晨宇", "王力宏"),
        MusicSource.BILIBILI to listOf("周杰伦", "原神", "崩坏", "洛天依", "初音未来", "鬼畜", "翻唱", "钢琴", "纯音乐", "动漫"),
    )

    // ---------- 排行榜（主：直连；替补在 Repository 里调 lzmhhh） ----------
    fun qqToplists(): List<Chart> {
        val data = qqMusicu("musicToplist.ToplistInfoServer", "GetAll", JSONObject()) ?: return emptyList()
        val out = mutableListOf<Chart>()
        data.optJSONArray("group")?.let { groups ->
            for (g in 0 until groups.length()) {
                groups.optJSONObject(g)?.optJSONArray("toplist")?.let { list ->
                    for (i in 0 until list.length()) {
                        val o = list.optJSONObject(i) ?: continue
                        out.add(Chart(id = o.optString("topId"), name = o.optString("title"), source = MusicSource.QQ))
                    }
                }
            }
        }
        return out
    }

    fun qqToplistDetail(topId: String): List<UnifiedSong> {
        val param = JSONObject().apply {
            put("topId", topId.toIntOrNull() ?: 0); put("offset", 0); put("num", 100); put("period", "")
        }
        val data = qqMusicu("musicToplist.ToplistInfoServer", "GetDetail", param) ?: return emptyList()
        val list = data.optJSONArray("songInfoList") ?: return emptyList()
        val out = mutableListOf<UnifiedSong>()
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val mid = o.optString("mid")
            if (mid.isBlank()) continue
            val artists = mutableListOf<String>()
            o.optJSONArray("singer")?.let { arr ->
                for (j in 0 until arr.length()) arr.optJSONObject(j)?.optString("name")?.takeIf { it.isNotBlank() }?.let { artists.add(it) }
            }
            out.add(
                UnifiedSong(
                    canonicalId = "qq_$mid", source = MusicSource.QQ, nativeId = mid,
                    title = stripHtml(o.optString("name")), artists = artists,
                    album = o.optJSONObject("album")?.optString("name") ?: "",
                    coverUrl = normalizeCover("https://y.gtimg.cn/music/photo_new/T001R300x300M000${o.optJSONObject("album")?.optString("mid") ?: ""}.jpg"),
                    durationSec = o.optInt("interval"),
                ),
            )
        }
        return out
    }

    fun kuwoBangMenu(): List<Chart> {
        val json = Http.parseJson(Http.get("https://wapi.kuwo.cn/api/www/bang/bang/bangMenu?httpsStatus=1")) ?: return emptyList()
        val out = mutableListOf<Chart>()
        json.optJSONArray("data")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(Chart(id = o.optString("id"), name = o.optString("name"), source = MusicSource.KUWO))
            }
        }
        return out
    }

    fun kuwoBangList(bangId: String): List<UnifiedSong> {
        val json = Http.parseJson(
            Http.get("https://wapi.kuwo.cn/api/www/bang/bang/musicList?bangId=$bangId&pn=0&rn=100"),
        ) ?: return emptyList()
        val list = json.optJSONObject("data")?.optJSONArray("musicList") ?: return emptyList()
        val out = mutableListOf<UnifiedSong>()
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val rid = o.optString("rid")
            if (rid.isBlank()) continue
            out.add(
                UnifiedSong(
                    canonicalId = "kw_$rid", source = MusicSource.KUWO, nativeId = rid,
                    title = stripHtml(o.optString("name")), artists = splitArtists(o.optString("artist")),
                    album = o.optString("album"),
                    durationSec = o.optInt("duration"),
                    rid = rid,
                ),
            )
        }
        return out
    }

    fun neteaseToplist(): List<Chart> {
        val json = Http.parseJson(Http.get("https://music.163.com/api/toplist")) ?: return emptyList()
        val out = mutableListOf<Chart>()
        json.optJSONArray("list")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(Chart(id = o.optString("id"), name = o.optString("name"), source = MusicSource.NETEASE))
            }
        }
        return out
    }

    // ---------- 歌单广场（主：直连） ----------
    fun qqPlaylists(categoryId: Long = 10000000, sortId: Int = 3, sin: Int = 0): List<UnifiedPlaylist> {
        if (sin > 19) return emptyList() // §6：深分页熔断，本地秒回空
        val url = "https://c.y.qq.com/splcloud/fcgi-bin/fcg_get_diss_by_tag.fcg?picmid=1&rnd=${System.currentTimeMillis()}" +
            "&g_tk=5381&loginUin=0&hostUin=0&format=json&inCharset=utf8&outCharset=utf-8&notice=0&platform=yqq.json&needNewCode=0" +
            "&categoryId=$categoryId&sortId=$sortId&sin=$sin&ein=${sin + 19}"
        val json = Http.parseJson(Http.get(url)) ?: return emptyList()
        val list = json.optJSONObject("data")?.optJSONArray("list") ?: return emptyList()
        val out = mutableListOf<UnifiedPlaylist>()
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val id = o.optString("dissid")
            if (id.isBlank()) continue
            out.add(
                UnifiedPlaylist(
                    canonicalId = "qq_pl_$id", source = MusicSource.QQ, title = o.optString("dissname"),
                    coverUrl = normalizeCover(o.optString("imgurl")),
                    creatorName = o.optJSONObject("creator")?.optString("name"),
                    trackCount = o.optInt("song_count").takeIf { it > 0 },
                    nativeId = id,
                ),
            )
        }
        return out
    }

    fun kuwoPlaylists(page: Int = 0): List<UnifiedPlaylist> {
        val json = Http.parseJson(
            Http.get("https://wapi.kuwo.cn/api/www/classify/playlist/getRcmPlayList?pn=$page&rn=20&httpsStatus=1"),
        ) ?: return emptyList()
        val list = json.optJSONObject("data")?.optJSONArray("data") ?: return emptyList()
        val out = mutableListOf<UnifiedPlaylist>()
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val id = o.optString("id")
            if (id.isBlank()) continue
            out.add(
                UnifiedPlaylist(
                    canonicalId = "kw_pl_$id", source = MusicSource.KUWO, title = o.optString("name"),
                    coverUrl = normalizeCover(o.optString("img")),
                    creatorName = o.optString("uname"),
                    trackCount = o.optInt("total").takeIf { it > 0 },
                    nativeId = id,
                ),
            )
        }
        return out
    }

    fun neteasePlaylists(cat: String = "全部", offset: Int = 0, limit: Int = 20): List<UnifiedPlaylist> {
        val json = Http.parseJson(
            Http.get("https://music.163.com/api/playlist/list?cat=${Http.encode(cat)}&order=hot&limit=$limit&offset=$offset"),
        ) ?: return emptyList()
        val list = json.optJSONArray("playlists") ?: return emptyList()
        val out = mutableListOf<UnifiedPlaylist>()
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val id = o.optString("id")
            if (id.isBlank()) continue
            out.add(
                UnifiedPlaylist(
                    canonicalId = "ne_pl_$id", source = MusicSource.NETEASE, title = o.optString("name"),
                    coverUrl = normalizeCover(o.optString("coverImgUrl")),
                    creatorName = o.optJSONObject("creator")?.optString("nickname"),
                    trackCount = o.optInt("trackCount").takeIf { it > 0 },
                    playCount = o.optLong("playCount"),
                    nativeId = id,
                ),
            )
        }
        return out
    }

    // ---------- 歌单详情（主：直连） ----------
    fun playlistDetail(pl: UnifiedPlaylist): UnifiedPlaylist? {
        return when (pl.source) {
            MusicSource.QQ -> qqPlaylistDetail(pl)
            MusicSource.KUWO -> kuwoPlaylistDetail(pl)
            MusicSource.NETEASE -> neteasePlaylistDetail(pl)
            MusicSource.KUGOU -> kugouSpecialDetail(pl)
            else -> null
        }
    }

    private fun qqPlaylistDetail(pl: UnifiedPlaylist): UnifiedPlaylist? {
        val param = JSONObject().apply {
            put("disstid", pl.nativeId.toLongOrNull() ?: return null)
            put("song_begin", 0); put("song_num", 100)
        }
        val data = qqMusicu("music.srfDissInfo.aiDissInfo", "uniform_get_Dissinfo", param) ?: return null
        val cd = data.optJSONObject("cdlist") ?: data.optJSONObject("info") ?: return null
        val list = cd.optJSONArray("songlist") ?: return null
        val songs = mutableListOf<UnifiedSong>()
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val mid = o.optString("songmid")
            if (mid.isBlank()) continue
            val artists = mutableListOf<String>()
            o.optJSONArray("singer")?.let { arr ->
                for (j in 0 until arr.length()) arr.optJSONObject(j)?.optString("name")?.takeIf { it.isNotBlank() }?.let { artists.add(it) }
            }
            songs.add(
                UnifiedSong(
                    canonicalId = "qq_$mid", source = MusicSource.QQ, nativeId = mid,
                    title = stripHtml(o.optString("songname")), artists = artists,
                    album = o.optJSONObject("album")?.optString("name") ?: "",
                    coverUrl = normalizeCover("https://y.gtimg.cn/music/photo_new/T001R300x300M000${o.optJSONObject("album")?.optString("mid") ?: ""}.jpg"),
                    durationSec = o.optInt("interval"),
                    mediaMid = o.optString("media_mid").ifBlankOrNull(),
                ),
            )
        }
        return pl.copy(songs = songs)
    }

    private fun kuwoPlaylistDetail(pl: UnifiedPlaylist): UnifiedPlaylist? {
        val json = Http.parseJson(
            Http.get("https://wapi.kuwo.cn/api/www/playlist/playListInfo?pid=${pl.nativeId}&pn=0&rn=100&httpsStatus=1"),
        ) ?: return null
        val list = json.optJSONObject("data")?.optJSONArray("musicList") ?: return null
        val songs = mutableListOf<UnifiedSong>()
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val rid = o.optString("rid")
            if (rid.isBlank()) continue
            songs.add(
                UnifiedSong(
                    canonicalId = "kw_$rid", source = MusicSource.KUWO, nativeId = rid,
                    title = stripHtml(o.optString("name")), artists = splitArtists(o.optString("artist")),
                    album = o.optString("album"),
                    durationSec = o.optInt("duration"),
                    rid = rid,
                ),
            )
        }
        return pl.copy(songs = songs)
    }

    fun neteasePlaylistDetail(pl: UnifiedPlaylist): UnifiedPlaylist? {
        val json = Http.parseJson(Http.get("https://music.163.com/api/v6/playlist/detail?id=${pl.nativeId}")) ?: return null
        val playlist = json.optJSONObject("playlist") ?: return null
        val list = playlist.optJSONArray("tracks") ?: return null
        val songs = mutableListOf<UnifiedSong>()
        for (i in 0 until list.length()) {
            LzmApi.parseNeteaseTrack(list.optJSONObject(i) ?: continue)?.let { songs.add(it) }
        }
        return pl.copy(songs = songs)
    }

    private fun kugouSpecialDetail(pl: UnifiedPlaylist): UnifiedPlaylist? {
        val json = Http.parseJson(
            Http.get("https://mobileservice.kugou.com/api/v3/special/song?plat=0&specialid=${pl.nativeId}&page=1&pagesize=100"),
        ) ?: return null
        val list = json.optJSONObject("data")?.optJSONArray("info") ?: return null
        val songs = mutableListOf<UnifiedSong>()
        for (i in 0 until list.length()) {
            LzmApi.parseKugouTrack(list.optJSONObject(i) ?: continue)?.let { songs.add(it) }
        }
        return pl.copy(songs = songs)
    }

    // ---------- 歌手（主：直连） ----------
    fun qqSingers(area: Int = 200, page: Int = 1): List<Singer> {
        val param = JSONObject().apply {
            put("area", area); put("sex", 0); put("genre", 0); put("index", -100)
            put("sin", (page - 1) * 80); put("cur_page", page)
        }
        val data = qqMusicu("Music.SingerListServer", "get_singer_list", param) ?: return emptyList()
        val list = data.optJSONArray("singerlist") ?: return emptyList()
        val out = mutableListOf<Singer>()
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            out.add(
                Singer(
                    name = o.optString("singer_name"),
                    mid = o.optString("singer_mid"),
                    picUrl = normalizeCover(o.optString("singer_pic")),
                    songCount = o.optInt("song_num"),
                    source = MusicSource.QQ,
                ),
            )
        }
        return out
    }

    fun singerSongs(singer: Singer): List<UnifiedSong> {
        if (singer.mid.isNullOrBlank()) return qqSearch(singer.name, 1, 20)
        val param = JSONObject().apply {
            put("singerMid", singer.mid); put("begin", 0); put("num", 50); put("order", 1)
        }
        val data = qqMusicu("musichall.song_list_server", "GetSingerSongList", param)
        val list = data?.optJSONArray("songList") ?: return qqSearch(singer.name, 1, 20)
        val out = mutableListOf<UnifiedSong>()
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val info = o.optJSONObject("songInfo") ?: o
            val mid = info.optString("mid")
            if (mid.isBlank()) continue
            out.add(
                UnifiedSong(
                    canonicalId = "qq_$mid", source = MusicSource.QQ, nativeId = mid,
                    title = stripHtml(info.optString("name")), artists = listOf(singer.name),
                    album = info.optJSONObject("album")?.optString("name") ?: "",
                    durationSec = info.optInt("interval"),
                ),
            )
        }
        return out.ifEmpty { qqSearch(singer.name, 1, 20) }
    }

    // ---------- 歌词（主：直连） ----------
    fun lyric(song: UnifiedSong): Pair<String, String?>? {
        return when (song.source) {
            MusicSource.QQ -> qqLyric(song)
            MusicSource.KUWO -> kuwoLyric(song)
            MusicSource.NETEASE -> neteaseLyric(song)
            MusicSource.KUGOU -> kugouLyric(song)
            else -> null
        }
    }

    private fun qqLyric(song: UnifiedSong): Pair<String, String?>? {
        val raw = Http.get(
            "https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg?songmid=${song.nativeId}" +
                "&pcachetime=${System.currentTimeMillis()}&g_tk=5381&loginUin=0&hostUin=0&format=json&inCharset=utf8&outCharset=utf-8&notice=0&platform=yqq.json&needNewCode=0&nobase64=1",
        ) ?: return null
        val json = Http.parseJson(raw) ?: return null
        val lyric = json.optString("lyric")
        if (lyric.isBlank()) return null
        val decoded = LyricParser.maybeBase64(lyric)
        return decoded to json.optString("trans").ifBlankOrNull()
    }

    private fun kuwoLyric(song: UnifiedSong): Pair<String, String?>? {
        val rid = song.rid ?: song.nativeId
        Http.parseJson(Http.get("https://kuwo.cn/openapi/v1/www/lyric/getlyric?musicId=$rid"))?.let { json ->
            val lines = LyricParser.fromKuwoLrclist(json.optJSONArray("data")?.optJSONObject(0)?.optJSONArray("lrclist"))
            if (lines.isNotEmpty()) return lines to null
        }
        val raw = Http.get("https://mobi.kuwo.cn/mobi.s?f=web&type=lyric_txt&rid=MUSIC_$rid")
        if (!raw.isNullOrBlank() && raw.contains("[")) return raw to null
        return null
    }

    private fun neteaseLyric(song: UnifiedSong): Pair<String, String?>? {
        for (path in listOf("api/song/lyric?os=pc&id=${song.nativeId}&lv=-1&kv=-1&tv=-1", "api/song/lyric?id=${song.nativeId}")) {
            val json = Http.parseJson(Http.get("https://music.163.com/$path")) ?: continue
            val lyric = json.optJSONObject("lrc")?.optString("lyric") ?: ""
            if (lyric.isNotBlank()) {
                return lyric to json.optJSONObject("tlyric")?.optString("lyric")?.ifBlankOrNull()
            }
        }
        return null
    }

    private fun kugouLyric(song: UnifiedSong): Pair<String, String?>? {
        val hash = song.hash ?: song.nativeId
        val search = Http.parseJson(
            Http.get("https://lyrics.kugou.com/search?ver=1&man=yes&client=pc&hash=$hash"),
        ) ?: return null
        val cand = search.optJSONArray("candidates")?.optJSONObject(0) ?: return null
        val dl = Http.parseJson(
            Http.get(
                "https://lyrics.kugou.com/download?ver=1&client=pc&id=${cand.optString("id")}" +
                    "&accesskey=${cand.optString("accesskey")}&fmt=lrc&charset=utf8",
            ),
        ) ?: return null
        val content = dl.optString("content")
        if (content.isBlank()) return null
        return LyricParser.maybeBase64(content) to null
    }

    private fun String.ifBlankOrNull(): String? = if (isBlank()) null else this
}
