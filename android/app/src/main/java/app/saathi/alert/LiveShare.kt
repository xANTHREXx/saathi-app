package app.saathi.alert

import app.saathi.BuildConfig
import app.saathi.core.Fix
import app.saathi.data.TestDevice
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/** The live-location page contacts open from the SMS. Needs data; everything else works without it. */
object LiveShare {
    private val http = OkHttpClient.Builder().callTimeout(4, TimeUnit.SECONDS).addInterceptor(TestDevice.interceptor).build()
    private val jsonType = "application/json".toMediaType()
    var token: String? = null
        private set

    /** Returns the page URL, or null when offline or the server is unreachable. */
    fun create(name: String, plate: String?): String? = runCatching {
        val body = """{"name":${q(name)},"plate":${plate?.let { q(it) } ?: "null"}}"""
        http.newCall(Request.Builder().url("${BuildConfig.API_URL}/live").post(body.toRequestBody(jsonType)).build())
            .execute().use { r ->
                if (!r.isSuccessful) return null
                val o = Json.parseToJsonElement(r.body!!.string()).jsonObject
                token = o["token"]!!.jsonPrimitive.content
                o["url"]!!.jsonPrimitive.content
            }
    }.getOrNull()

    /**
     * Sends her newest location. Returns who has tapped "I'm on it" on the live page, in order, or null when the
     * server couldn't be reached (or is an older one that doesn't say).
     */
    fun push(fix: Fix, events: List<String>): List<String>? {
        val t = token ?: return null
        return runCatching {
            val ev = events.joinToString(",") { q(it) }
            val body = """{"lat":${fix.lat},"lng":${fix.lng},"t":${fix.t},"events":[$ev]}"""
            http.newCall(Request.Builder().url("${BuildConfig.API_URL}/live/$t").post(body.toRequestBody(jsonType)).build())
                .execute().use { r ->
                    if (!r.isSuccessful) return null
                    ackNames(r.body!!.string())
                }
        }.getOrNull()
    }

    /** The names in a push reply's `acks`; null when there is no such list. */
    internal fun ackNames(reply: String): List<String>? = runCatching {
        Json.parseToJsonElement(reply).jsonObject["acks"]?.jsonArray?.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.content }
    }.getOrNull()

    fun stop() { token = null }

    private fun q(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}
