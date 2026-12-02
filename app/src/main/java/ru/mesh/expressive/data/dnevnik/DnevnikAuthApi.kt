package ru.mesh.expressive.data.dnevnik

import android.util.Log
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.jsoup.Jsoup
import ru.mesh.expressive.data.local.SessionManager
import java.io.IOException
import java.net.URLDecoder
import java.util.concurrent.TimeUnit

enum class DnevnikAuthErrorType {
    INVALID_CREDENTIALS,
    CAPTCHA_REQUIRED,
    TOO_MANY_ATTEMPTS,
    MAINTENANCE,
    NETWORK,
    UNKNOWN
}

sealed class DnevnikAuthResult {
    data class Success(
        val token: String,
        val expiresIn: Long?,
        val cookies: Map<String, String>
    ) : DnevnikAuthResult()

    data class Error(
        val type: DnevnikAuthErrorType,
        val message: String
    ) : DnevnikAuthResult()
}

/** Ответ `GET /v2/users/me` — только поля, которые нужны приложению. */
data class DnevnikUser(
    @SerializedName("userId") val userId: Long? = null,
    @SerializedName("personId") val personId: Long? = null,
    @SerializedName("schoolId") val schoolId: Long? = null,
    @SerializedName("firstName") val firstName: String? = null,
    @SerializedName("lastName") val lastName: String? = null,
    @SerializedName("middleName") val middleName: String? = null,
    @SerializedName("email") val email: String? = null,
    @SerializedName("userType") val userType: String? = null
) {
    val displayName: String
        get() = listOfNotNull(lastName, firstName, middleName)
            .filter { it.isNotBlank() }
            .joinToString(" ")
}

/**
 * Авторизация Дневник.ру по логину/паролю.
 *
 * Пароль передаётся только в теле POST-запроса и никогда не попадает в лог.
 * Токен сохраняется в [SessionManager] (EncryptedSharedPreferences).
 */
class DnevnikAuthApi(
    private val sessionManager: SessionManager? = null,
    private val loginUrl: String = DnevnikConstants.LOGIN_URL,
    private val oauthReturnUrl: String = DnevnikConstants.OAUTH_RETURN_URL,
    private val logger: (String) -> Unit = { message -> Log.d(TAG, message) },
    client: OkHttpClient? = null,
    val cookieJar: DnevnikCookieJar = DnevnikCookieJar(sessionManager)
) {

    private val gson = Gson()

    private val client: OkHttpClient = client ?: OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .cookieJar(cookieJar)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .build()

    /**
     * Выполняет вход и возвращает токен либо типизированную ошибку.
     * Сетевые исключения заворачиваются в [DnevnikAuthResult.Error].
     */
    suspend fun login(login: String, password: String): DnevnikAuthResult =
        withContext(Dispatchers.IO) {
            logger("Дневник.ру: попытка входа")

            if (login.isBlank() || password.isBlank()) {
                return@withContext DnevnikAuthResult.Error(
                    DnevnikAuthErrorType.INVALID_CREDENTIALS,
                    "Введите логин и пароль"
                )
            }

            val form = FormBody.Builder()
                .add("login", login.trim())
                .add("password", password)
                .add("ReturnUrl", oauthReturnUrl)
                .add("FingerprintId", "")
                .build()

            val request = Request.Builder()
                .url(loginUrl)
                .header("Accept", "text/html,application/xhtml+xml")
                .header("User-Agent", DnevnikConstants.USER_AGENT)
                .post(form)
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    val html = runCatching { response.body?.string() }.getOrNull()
                    val tokenUrl = findTokenUrl(response)
                    val token = tokenUrl
                        ?.let { DnevnikAuthParser.extractAccessToken(it) }
                        ?: DnevnikAuthParser.extractAccessTokenFromHtml(html)

                    if (!token.isNullOrBlank()) {
                        val expiresIn = tokenUrl
                            ?.let { DnevnikAuthParser.extractExpiresIn(it) }
                        saveSession(token, expiresIn)
                        logger("Дневник.ру: вход выполнен")
                        return@withContext DnevnikAuthResult.Success(
                            token = token,
                            expiresIn = expiresIn,
                            cookies = cookieJar.snapshot()
                        )
                    }

                    val error = DnevnikAuthParser.parseErrorHtml(html, response.code)
                    logger("Дневник.ру: вход не выполнен (${error.type})")
                    error
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                logger("Дневник.ру: сетевая ошибка")
                DnevnikAuthResult.Error(
                    DnevnikAuthErrorType.NETWORK,
                    "Не удалось связаться с Дневник.ру. Проверьте подключение."
                )
            }
        }

    /**
     * `GET /v2/users/me`. При успехе кэширует id пользователя, персоны и школы
     * в [SessionManager]. Ошибки возвращаются в [Result], без исключений наружу.
     */
    suspend fun fetchCurrentUser(
        token: String? = sessionManager?.dnevnikAccessToken
    ): Result<DnevnikUser> = withContext(Dispatchers.IO) {
        val accessToken = token?.trim().orEmpty()
        if (accessToken.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Нет токена Дневник.ру")
            )
        }

        try {
            val authClient = client.newBuilder()
                .addInterceptor(DnevnikAuthInterceptor { accessToken })
                .build()

            val request = Request.Builder()
                .url(DnevnikConstants.USERS_ME_URL)
                .get()
                .build()

            authClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException("HTTP ${response.code}")
                    )
                }

                val body = response.body?.string().orEmpty()
                val user = gson.fromJson(body, DnevnikUser::class.java)
                    ?: return@withContext Result.failure(
                        IOException("Пустой ответ users/me")
                    )

                cacheIdentity(user)
                Result.success(user)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun findTokenUrl(response: Response): String? {
        var current: Response? = response
        while (current != null) {
            val url = current.request.url.toString()
            if (DnevnikAuthParser.extractAccessToken(url) != null) return url
            current = current.priorResponse
        }
        return null
    }

    private fun saveSession(token: String, expiresIn: Long?) {
        val manager = sessionManager ?: return
        manager.dnevnikAccessToken = token
        manager.dnevnikTokenExpiresAt = if (expiresIn != null && expiresIn > 0) {
            System.currentTimeMillis() + expiresIn * 1000L
        } else {
            0L
        }
        cookieJar.persist()
    }

    private fun cacheIdentity(user: DnevnikUser) {
        val manager = sessionManager ?: return
        user.userId?.let { manager.dnevnikUserId = it }
        user.personId?.let { manager.dnevnikPersonId = it }
        user.schoolId?.let { manager.dnevnikSchoolId = it }
        user.displayName
            .takeIf { it.isNotBlank() }
            ?.let { manager.dnevnikUserName = it }
    }

    companion object {
        private const val TAG = "DnevnikAuth"
    }
}

/**
 * Разбор ответов Дневник.ру: OAuth-fragment и HTML-страницы ошибок.
 * Вынесен отдельно, чтобы покрывать unit-тестами без Android и сети.
 */
object DnevnikAuthParser {

    fun extractAccessToken(url: String?): String? =
        findParam(url, "access_token")

    fun extractExpiresIn(url: String?): Long? =
        findParam(url, "expires_in")?.toLongOrNull()

    /** Запасной путь: токен может быть зашит в JS-редирект на HTML-странице. */
    fun extractAccessTokenFromHtml(html: String?): String? {
        if (html.isNullOrBlank()) return null
        val normalized = html.replace("&amp;", "&")
        val match = Regex("access_token=([^&\"'\\s<>]+)").find(normalized)
            ?: return null
        return percentDecode(match.groupValues[1]).takeIf { it.isNotBlank() }
    }

    fun parseErrorHtml(
        html: String?,
        httpCode: Int = 200
    ): DnevnikAuthResult.Error {
        val body = html.orEmpty()
        val document = runCatching { Jsoup.parse(body) }.getOrNull()
        val text = document?.text().orEmpty().lowercase()
        val raw = body.lowercase()

        val exceededAttempts = raw.contains("exceededattempts") ||
            text.contains("превышено количество попыток") ||
            text.contains("слишком много попыток") ||
            httpCode == 429
        if (exceededAttempts) {
            return DnevnikAuthResult.Error(
                DnevnikAuthErrorType.TOO_MANY_ATTEMPTS,
                "Превышено количество попыток входа. Попробуйте позже."
            )
        }

        val captchaRequired =
            document?.selectFirst("input[name='Captcha.Input']") != null ||
                document?.selectFirst("input[name='Captcha.Id']") != null ||
                raw.contains("captcha.input") ||
                raw.contains("captcha.id") ||
                text.contains("введите код с картинки") ||
                text.contains("капча")
        if (captchaRequired) {
            return DnevnikAuthResult.Error(
                DnevnikAuthErrorType.CAPTCHA_REQUIRED,
                "Требуется ввод капчи. Войдите через сайт Дневник.ру или через ЕСИА."
            )
        }

        val maintenance = httpCode >= 500 ||
            text.contains("технические работы") ||
            raw.contains("technical works") ||
            text.contains("сервис временно недоступен")
        if (maintenance) {
            return DnevnikAuthResult.Error(
                DnevnikAuthErrorType.MAINTENANCE,
                "На сервере Дневник.ру ведутся технические работы. Попробуйте позже."
            )
        }

        val invalidCredentials = text.contains("неверный логин") ||
            text.contains("неверный пароль") ||
            text.contains("неправильный логин") ||
            text.contains("неправильный пароль") ||
            text.contains("логин или пароль") ||
            raw.contains("invalid login") ||
            raw.contains("invalid password") ||
            raw.contains("wrong password")
        if (invalidCredentials) {
            return DnevnikAuthResult.Error(
                DnevnikAuthErrorType.INVALID_CREDENTIALS,
                "Неверный логин или пароль."
            )
        }

        return DnevnikAuthResult.Error(
            DnevnikAuthErrorType.UNKNOWN,
            "Не удалось войти. Проверьте логин и пароль или попробуйте через ЕСИА."
        )
    }

    private fun findParam(url: String?, name: String): String? {
        if (url.isNullOrBlank()) return null
        val normalized = url.replace("&amp;", "&")

        val candidates = ArrayList<String>(2)
        val hashIndex = normalized.indexOf('#')
        if (hashIndex >= 0) {
            candidates += normalized.substring(hashIndex + 1)
        }
        val queryIndex = normalized.indexOf('?')
        if (queryIndex >= 0) {
            val end = if (hashIndex > queryIndex) hashIndex else normalized.length
            candidates += normalized.substring(queryIndex + 1, end)
        }

        for (rawParams in candidates) {
            val value = parseParams(rawParams)[name]
            if (!value.isNullOrBlank()) return value
        }
        return null
    }

    private fun parseParams(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        return raw.split('&')
            .mapNotNull { pair ->
                val separator = pair.indexOf('=')
                if (separator <= 0) return@mapNotNull null
                percentDecode(pair.substring(0, separator)) to
                    percentDecode(pair.substring(separator + 1))
            }
            .toMap()
    }

    /** Percent-decoding без превращения «+» в пробел (токены его содержат). */
    private fun percentDecode(value: String): String {
        if (!value.contains('%')) return value
        return runCatching {
            URLDecoder.decode(value.replace("+", "%2B"), "UTF-8")
        }.getOrDefault(value)
    }
}
