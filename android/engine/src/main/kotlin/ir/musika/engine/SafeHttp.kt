package ir.musika.engine

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.IOException
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class NetworkScope(
    val pageHosts: Set<String>,
    val mediaHosts: Set<String>,
    /** Test-only carve-out: plain HTTP to this scope's own approved hosts
     *  (MockWebServer binds to a hostname that is not always 127.0.0.1). */
    val allowLoopbackHttp: Boolean = false,
) {
    val allHosts: Set<String> get() = pageHosts + mediaHosts
    private fun loopback(u: HttpUrl) = allowLoopbackHttp && u.scheme == "http" &&
        allHosts.any { h -> u.host == h || u.host.endsWith(".$h") }
    fun requireAllowed(raw: String, media: Boolean = false): HttpUrl {
        val u = raw.toHttpUrl()
        require(loopback(u) || (u.scheme == "https" && u.port == 443)) { "HTTPS on port 443 required" }
        require(u.username.isEmpty() && u.password.isEmpty()) { "URL credentials forbidden" }
        // Media CDNs live on sibling subdomains (dl5.example.ir …); anything
        // under an approved domain is allowed, nothing outside it.
        val allowed = if (media) allHosts else pageHosts
        require(allowed.any { h -> u.host == h || u.host.endsWith(".$h") }) { "Unapproved host: ${u.host}" }
        require(loopback(u) || (!u.host.endsWith(".local") && u.host != "localhost"))
        return u
    }
}

/** All resolved addresses are checked, including addresses used after DNS changes. */
object PublicDns : Dns {
    override fun lookup(hostname: String): List<InetAddress> = Dns.SYSTEM.lookup(hostname).also { addresses ->
        require(addresses.isNotEmpty() && addresses.none(::isPrivateOrReserved)) { "Non-public address blocked" }
    }
    fun isPrivateOrReserved(a: InetAddress): Boolean {
        if (a.isAnyLocalAddress || a.isLoopbackAddress || a.isLinkLocalAddress || a.isSiteLocalAddress || a.isMulticastAddress) return true
        val x = a.address.map { it.toInt() and 255 }
        if (x.size == 16) return (x[0] and 0xFE) == 0xFC
        return x[0] == 0 || x[0] >= 224 || (x[0] == 100 && x[1] in 64..127) ||
            (x[0] == 198 && x[1] in 18..19) || (x[0] == 192 && x[1] == 0 && x[2] == 0)
    }
}

class MemoryCookies : CookieJar {
    private val cookies = mutableListOf<Cookie>()
    @Synchronized override fun saveFromResponse(url: HttpUrl, incoming: List<Cookie>) {
        incoming.forEach { c -> cookies.removeAll { it.name == c.name && it.domain == c.domain && it.path == c.path }; cookies.add(c) }
    }
    @Synchronized override fun loadForRequest(url: HttpUrl): List<Cookie> {
        cookies.removeAll { it.expiresAt <= System.currentTimeMillis() }
        return cookies.filter { it.matches(url) }
    }
}

data class HttpPayload(
    val finalUrl: String, val status: Int, val headers: Headers, val bytes: ByteArray,
    val requestHeaders: Map<String, String> = emptyMap(),
) {
    fun text(): String = bytes.toString(Charsets.UTF_8)
}

class SafeHttp(val scope: NetworkScope, retainCookies: Boolean = true) {
    val client: OkHttpClient = OkHttpClient.Builder()
        // Test scopes resolve through the system resolver so MockWebServer's
        // loopback address is reachable; production keeps the hardened DNS.
        .dns(if (scope.allowLoopbackHttp) Dns.SYSTEM else PublicDns)
        .cookieJar(if (retainCookies) MemoryCookies() else CookieJar.NO_COOKIES)
        .followRedirects(false).followSslRedirects(false)
        .connectTimeout(6, TimeUnit.SECONDS).readTimeout(9, TimeUnit.SECONDS)
        .callTimeout(13, TimeUnit.SECONDS)
        .addInterceptor { chain -> scope.requireAllowed(chain.request().url.toString(), media = true); chain.proceed(chain.request()) }
        .build()

    suspend fun get(url: String, maxBytes: Int = 1_048_576, headers: Map<String, String> = emptyMap(), media: Boolean = false): HttpPayload =
        request(url, maxBytes, headers, media, null)

    suspend fun postForm(url: String, fields: Map<String, String>, headers: Map<String, String> = emptyMap()): HttpPayload {
        require(fields.size <= 12 && fields.all { it.key.length <= 80 && it.value.length <= 2048 })
        val body = FormBody.Builder().apply { fields.forEach { (k,v) -> add(k,v) } }.build()
        return request(url, 1_048_576, headers, false, body)
    }

    private suspend fun request(raw: String, maxBytes: Int, headers: Map<String, String>, media: Boolean, body: RequestBody?): HttpPayload {
        require(maxBytes in 1..2_097_152)
        var url = scope.requireAllowed(raw, media)
        var safeHeaders = filterHeaders(headers)
        var currentBody = body
        repeat(5) {
            val request = Request.Builder().url(url).header("User-Agent", USER_AGENT)
                .apply { safeHeaders.forEach { (k,v) -> header(k,v) }; if (currentBody != null) post(currentBody!!) }.build()
            val result = fetchBounded(request, maxBytes)
            if (result.status in setOf(301,302,303,307,308)) {
                val location = result.headers["Location"] ?: throw IOException("Redirect missing location")
                val next = scope.requireAllowed(url.resolve(location)?.toString() ?: throw IOException("Invalid redirect"), media)
                if (next.host != url.host) {
                    // Cookies remain cookie-jar scoped. Do not move POST tokens across origins.
                    require(currentBody == null) { "Cross-origin POST redirect refused" }
                    safeHeaders = safeHeaders.filterKeys { it.lowercase() in setOf("accept", "range", "user-agent") }
                }
                if (result.status == 303 || ((result.status == 301 || result.status == 302) && currentBody != null)) currentBody = null
                url = next
            } else return result
        }
        throw IOException("Too many redirects")
    }

    private suspend fun fetchBounded(request: Request, limit: Int): HttpPayload = suspendCancellableCoroutine { continuation ->
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { if (continuation.isActive) continuation.resumeWithException(e) }
            override fun onResponse(call: Call, response: Response) {
                try {
                    response.use {
                        val source = it.body?.source() ?: throw IOException("Empty body")
                        val out = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        while (out.size() < limit && !call.isCanceled()) {
                            val n = source.read(buffer, 0, minOf(buffer.size, limit - out.size()))
                            if (n == -1) break
                            out.write(buffer, 0, n)
                        }
                        val effectiveHeaders = it.request.headers.names()
                            .filter { name -> name.lowercase() in setOf("accept", "referer", "user-agent", "range", "if-range") }
                            .associateWith { name -> it.request.header(name).orEmpty() }
                        val data = HttpPayload(it.request.url.toString(), it.code, it.headers, out.toByteArray(), effectiveHeaders)
                        if (continuation.isActive) continuation.resume(data)
                    }
                } catch (e: Exception) { if (continuation.isActive) continuation.resumeWithException(e) }
            }
        })
    }
    companion object {
        // Several reviewed sites reject unknown crawlers outright; a plain mobile
        // browser UA keeps the bounded HTML fetches compatible.
        const val USER_AGENT = "Mozilla/5.0 (Linux; Android 12; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

        fun filterHeaders(headers: Map<String, String>): Map<String, String> {
            val allowed = setOf("accept", "referer", "user-agent", "range", "if-range")
            require(headers.keys.all { it.lowercase() in allowed }) { "Arbitrary headers are not allowed" }
            require(headers.values.all { '\r' !in it && '\n' !in it && it.length <= 2048 })
            return headers
        }
    }
}
