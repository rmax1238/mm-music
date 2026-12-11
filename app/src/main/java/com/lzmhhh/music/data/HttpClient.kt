package com.lzmhhh.music.data

import okhttp3.Dispatcher
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * 统一 HTTP 入口（脚本 ADAPTER_request / index.tsx fm.req 的 Android 等价实现）。
 * 治理规则见 INTEGRATION_SPEC §6：并发上限 8、死接口短路、连续失败熔断。
 */
object Http {
    private const val MOBILE_UA =
        "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1"
    private const val ANDROID_UA =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

    /** 已死后端：直接秒回空，不发网络（脚本 shim + 桥双层短路） */
    private val deadHosts = setOf("musicapi.haitangw.net", "zrcdy.dpdns.org")

    private data class FailState(var count: Int, var lastFailAt: Long)
    private val failures = ConcurrentHashMap<String, FailState>()

    private fun refererFor(host: String): String? = when {
        host.contains("qq.com") || host.contains("y.qq.com") -> "https://y.qq.com/"
        host.contains("163.com") -> "https://music.163.com/"
        host.contains("kuwo.cn") -> "https://www.kuwo.cn/"
        host.contains("kugou.com") -> "https://www.kugou.com/"
        host.contains("migu.cn") -> "https://music.migu.cn/"
        host.contains("bilibili.com") -> "https://www.bilibili.com/"
        else -> null
    }

    private fun isTripped(host: String): Boolean {
        val s = failures[host] ?: return false
        return s.count >= 5 && System.currentTimeMillis() - s.lastFailAt < 60_000
    }

    private fun recordSuccess(host: String) {
        failures.remove(host)
    }

    private fun recordFailure(host: String) {
        val now = System.currentTimeMillis()
        failures.compute(host) { _, old ->
            if (old == null) FailState(1, now) else FailState(old.count + 1, now)
        }
    }

    val client: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(Dispatcher().apply { maxRequests = 8; maxRequestsPerHost = 4 })
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(16, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val req = chain.request()
            val host = req.url.host
            if (deadHosts.any { host == it || host.endsWith(".$it") } || isTripped(host)) {
                return@addInterceptor Response.Builder()
                    .request(req)
                    .protocol(okhttp3.Protocol.HTTP_1_1)
                    .code(200).message("OK")
                    .body("".toResponseBody())
                    .build()
            }
            val builder = req.newBuilder()
                .header("User-Agent", if (host.contains("kugou.com")) ANDROID_UA else MOBILE_UA)
            refererFor(host)?.let { builder.header("Referer", it) }
            try {
                val resp = chain.proceed(builder.build())
                if (resp.isSuccessful) recordSuccess(host) else if (resp.code >= 500) recordFailure(host)
                resp
            } catch (e: IOException) {
                recordFailure(host)
                throw e
            }
        }
        .build()

    private fun String.toResponseBody() =
        okhttp3.ResponseBody.create("text/plain".toMediaType(), this)

    /** GET，失败返回 null（不抛错，上层按空处理，与脚本 jsonp_safeParse 失败返 "" 一致） */
    fun get(url: String, headers: Map<String, String> = emptyMap(), timeoutSec: Long = 16): String? {
        return try {
            val builder = Request.Builder().url(url)
            headers.forEach { (k, v) -> builder.header(k, v) }
            client.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                if (body.length > 3_000_000) null else body
            }
        } catch (_: Exception) {
            null
        }
    }

    /** POST form（lzmhhh 统一传输：application/x-www-form-urlencoded） */
    fun postForm(url: String, params: Map<String, String>, timeoutSec: Long = 15): String? {
        return try {
            val form = FormBody.Builder()
            params.forEach { (k, v) -> form.add(k, v) }
            val req = Request.Builder().url(url)
                .post(form.build())
                .header("Content-Type", "application/x-www-form-urlencoded")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                if (body.length > 3_000_000) null else body
            }
        } catch (_: Exception) {
            null
        }
    }

    /** POST JSON（QQ musicu 等） */
    fun postJson(url: String, json: JSONObject, headers: Map<String, String> = emptyMap()): String? {
        return try {
            val body = json.toString().toRequestBody("application/json".toMediaType())
            val builder = Request.Builder().url(url).post(body)
            headers.forEach { (k, v) -> builder.header(k, v) }
            client.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val b = resp.body?.string() ?: return null
                if (b.length > 3_000_000) null else b
            }
        } catch (_: Exception) {
            null
        }
    }

    /** 剥 JSONP 回调壳：取首个 { 到末个 }（脚本 jsonp_safeParse） */
    fun stripJsonp(raw: String): String {
        val t = raw.trim()
        if (t.startsWith("{") || t.startsWith("[")) return t
        val start = t.indexOf('{')
        val end = t.lastIndexOf('}')
        return if (start >= 0 && end > start) t.substring(start, end + 1) else t
    }

    fun parseJson(raw: String?): JSONObject? {
        if (raw.isNullOrBlank()) return null
        return try {
            JSONObject(stripJsonp(raw))
        } catch (_: Exception) {
            null
        }
    }

    fun encode(s: String): String = URLEncoder.encode(s, "UTF-8")
}
