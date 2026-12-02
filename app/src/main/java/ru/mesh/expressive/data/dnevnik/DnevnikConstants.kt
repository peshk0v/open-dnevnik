package ru.mesh.expressive.data.dnevnik

/**
 * Адреса и заголовки Дневник.ру.
 *
 * Пароль и токен здесь не хранятся: только публичные параметры OAuth-клиента.
 */
object DnevnikConstants {
    const val BASE_URL = "https://api.dnevnik.ru/v2/"
    const val LOGIN_URL = "https://login.dnevnik.ru/login/"
    const val OAUTH_RETURN_URL =
        "https://login.dnevnik.ru/oauth2?response_type=token" +
            "&client_id=b8006d75-70a9-4291-885c-13d8511bb2ae" +
            "&scope=CommonInfo,EducationalInfo"
    const val ESIA_LOGIN_URL = "https://login.dnevnik.ru/login/esia/volgograd"

    const val USERS_ME_URL = BASE_URL + "users/me"

    const val ACCESS_TOKEN_HEADER = "Access-Token"

    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

    /** Домены, с которых забираем cookie после входа через ЕСИА. */
    val COOKIE_URLS = listOf(
        "https://login.dnevnik.ru",
        "https://api.dnevnik.ru",
        "https://dnevnik.ru"
    )
}
