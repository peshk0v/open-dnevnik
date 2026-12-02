package ru.mesh.expressive.data.dnevnik

import com.google.gson.Gson
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import ru.mesh.expressive.data.local.SessionManager

/**
 * CookieJar Дневник.ру в памяти с сохранением в [SessionManager].
 *
 * Значения cookie никогда не логируются. Сохранение выполняется в
 * EncryptedSharedPreferences через SessionManager.
 */
class DnevnikCookieJar(
    private val sessionManager: SessionManager? = null
) : CookieJar {

    private val gson = Gson()
    private val lock = Any()

    /** Ключ — domain|path|name, чтобы одинаковые имена на разных путях не терялись. */
    private val store = LinkedHashMap<String, Cookie>()

    init {
        restore()
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        synchronized(lock) {
            cookies.forEach { cookie ->
                store[keyOf(cookie)] = cookie
            }
        }
        persist()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        return synchronized(lock) {
            store.values.filter { cookie ->
                cookie.expiresAt >= now && cookie.matches(url)
            }
        }
    }

    /**
     * Переносит cookie из WebView [android.webkit.CookieManager.getCookie] в jar.
     * Формат строки: `name=value; name2=value2`.
     */
    fun importCookieHeader(url: String?, header: String?) {
        if (url.isNullOrBlank() || header.isNullOrBlank()) return

        val host = url.toHttpUrlOrNull()?.host ?: return
        val imported = header.split(';').mapNotNull { part ->
            val pair = part.trim()
            val separator = pair.indexOf('=')
            if (separator <= 0) return@mapNotNull null
            val name = pair.substring(0, separator).trim()
            val value = pair.substring(separator + 1).trim()
            if (name.isBlank()) return@mapNotNull null
            runCatching {
                Cookie.Builder()
                    .name(name)
                    .value(value)
                    .hostOnlyDomain(host)
                    .path("/")
                    .build()
            }.getOrNull()
        }

        if (imported.isEmpty()) return
        synchronized(lock) {
            imported.forEach { cookie -> store[keyOf(cookie)] = cookie }
        }
        persist()
    }

    fun snapshot(): Map<String, String> {
        val now = System.currentTimeMillis()
        return synchronized(lock) {
            store.values
                .filter { it.expiresAt >= now }
                .associate { it.name to it.value }
        }
    }

    fun persist() {
        val manager = sessionManager ?: return
        val cookies = synchronized(lock) { store.values.toList() }
        val stored = cookies.map { cookie ->
            StoredCookie(
                domain = cookie.domain,
                path = cookie.path,
                name = cookie.name,
                value = cookie.value,
                expiresAt = cookie.expiresAt,
                persistent = cookie.persistent,
                secure = cookie.secure,
                httpOnly = cookie.httpOnly,
                hostOnly = cookie.hostOnly
            )
        }
        manager.dnevnikCookies = if (stored.isEmpty()) null else gson.toJson(stored)
    }

    fun clear() {
        synchronized(lock) { store.clear() }
        sessionManager?.dnevnikCookies = null
    }

    private fun restore() {
        val raw = sessionManager?.dnevnikCookies
        if (raw.isNullOrBlank()) return

        val stored = runCatching {
            val type = object : com.google.gson.reflect.TypeToken<List<StoredCookie>>() {}.type
            gson.fromJson<List<StoredCookie>>(raw, type)
        }.getOrNull().orEmpty()

        if (stored.isEmpty()) return

        synchronized(lock) {
            stored.forEach { item ->
                runCatching { item.toCookie() }.getOrNull()?.let { cookie ->
                    store[keyOf(cookie)] = cookie
                }
            }
        }
    }

    private fun keyOf(cookie: Cookie): String =
        "${cookie.domain}|${cookie.path}|${cookie.name}"

    internal data class StoredCookie(
        val domain: String,
        val path: String,
        val name: String,
        val value: String,
        val expiresAt: Long,
        val persistent: Boolean,
        val secure: Boolean,
        val httpOnly: Boolean,
        val hostOnly: Boolean
    ) {
        fun toCookie(): Cookie {
            val builder = Cookie.Builder()
                .name(name)
                .value(value)
                .path(path)
            if (hostOnly) builder.hostOnlyDomain(domain) else builder.domain(domain)
            if (persistent) builder.expiresAt(expiresAt)
            if (secure) builder.secure()
            if (httpOnly) builder.httpOnly()
            return builder.build()
        }
    }
}
