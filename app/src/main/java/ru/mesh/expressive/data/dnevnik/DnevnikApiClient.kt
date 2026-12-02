package ru.mesh.expressive.data.dnevnik

import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.lang.reflect.Type
import java.util.concurrent.TimeUnit

/** Ошибки клиента Дневник.ру. */
sealed class DnevnikApiError(message: String, cause: Throwable? = null) : Exception(message, cause) {
    object Unauthorized : DnevnikApiError("HTTP 401")
    object Forbidden : DnevnikApiError("HTTP 403")
    data class Server(val code: Int) : DnevnikApiError("HTTP $code")
    data class Http(val code: Int) : DnevnikApiError("HTTP $code")
    data class Network(val reason: IOException) : DnevnikApiError("Network error", reason)
    object EmptyBody : DnevnikApiError("Empty response body")
    data class Parse(val reason: Throwable) : DnevnikApiError("Malformed response", reason)
}

/** Контракт клиента: позволяет подменять сеть в unit-тестах. */
interface DnevnikApi {
    suspend fun <T> get(path: String, type: Type): Result<T>
}

/**
 * HTTP-клиент `api.dnevnik.ru/v2`.
 *
 * Токен добавляет [DnevnikAuthInterceptor], cookie хранит
 * [DnevnikCookieJar]. При 401 токен очищается, наружу возвращается
 * [DnevnikApiError.Unauthorized]. Тело ответа не логируется: только
 * статус и имена ключей JSON верхнего уровня.
 */
class DnevnikApiClient(
    private val session: DnevnikSessionStore,
    private val gson: Gson = Gson(),
    client: OkHttpClient? = null,
    private val logger: (Int, String?) -> Unit = { status, body -> DnevnikLog.log(status, body) }
) : DnevnikApi {

    private val httpClient: OkHttpClient = (client ?: OkHttpClient.Builder()
        .cookieJar(DnevnikCookieJar(session))
        .build())
        .newBuilder()
        .addInterceptor(DnevnikAuthInterceptor { session.dnevnikAccessToken })
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .build()

    override suspend fun <T> get(path: String, type: Type): Result<T> = withContext(Dispatchers.IO) {
        val url = when {
            path.startsWith("http://") || path.startsWith("https://") -> path
            path.startsWith("v1/") -> "https://api.dnevnik.ru/" + path.trimStart('/')
            else -> DnevnikConstants.BASE_URL.trimEnd('/') + "/" + path.trimStart('/')
        }
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", DnevnikConstants.USER_AGENT)
            .get()
            .build()

        try {
            httpClient.newCall(request).execute().use { response ->
                val code = response.code
                val body = runCatching { response.body?.string() }.getOrNull()

                when {
                    code == 401 -> {
                        session.dnevnikAccessToken = null
                        Result.failure(DnevnikApiError.Unauthorized)
                    }

                    code == 403 -> {
                        logger(code, body)
                        Result.failure(DnevnikApiError.Forbidden)
                    }

                    code in 500..599 -> {
                        logger(code, body)
                        Result.failure(DnevnikApiError.Server(code))
                    }

                    !response.isSuccessful -> {
                        logger(code, body)
                        Result.failure(DnevnikApiError.Http(code))
                    }

                    body.isNullOrBlank() -> Result.failure(DnevnikApiError.EmptyBody)

                    else -> {
                        logger(code, body)
                        val parsed = runCatching { gson.fromJson<T>(body, type) }
                            .getOrElse { return@use Result.failure(DnevnikApiError.Parse(it)) }
                        if (parsed == null) {
                            Result.failure(DnevnikApiError.EmptyBody)
                        } else {
                            Result.success(parsed)
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Result.failure(DnevnikApiError.Network(e))
        } catch (e: Exception) {
            Result.failure(DnevnikApiError.Parse(e))
        }
    }
}
