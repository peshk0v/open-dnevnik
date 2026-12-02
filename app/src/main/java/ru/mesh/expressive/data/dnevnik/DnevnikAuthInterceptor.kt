package ru.mesh.expressive.data.dnevnik

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Добавляет к запросам Дневник.ру `Access-Token` и `Accept: application/json`.
 *
 * При 401 ответ просто возвращается вызывающему коду: ретраев нет, чтобы не
 * зациклиться на протухшем токене.
 */
class DnevnikAuthInterceptor(
    private val tokenProvider: () -> String?
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val token = tokenProvider()?.trim().orEmpty()

        val request = chain.request().newBuilder()
            .header("Accept", "application/json")
            .apply {
                if (token.isNotBlank()) {
                    header(DnevnikConstants.ACCESS_TOKEN_HEADER, token)
                }
            }
            .build()

        return chain.proceed(request)
    }
}
