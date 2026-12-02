package ru.mesh.expressive.data.dnevnik

import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DnevnikAuthParserTest {

    @Test
    fun `extracts access token and expiry from redirect fragment`() {
        val url = "https://login.dnevnik.ru/oauth2?response_type=token" +
            "&client_id=test#access_token=eyJ.abc.def&expires_in=3600&token_type=bearer"

        assertEquals("eyJ.abc.def", DnevnikAuthParser.extractAccessToken(url))
        assertEquals(3600L, DnevnikAuthParser.extractExpiresIn(url))
    }

    @Test
    fun `finds token in query when there is no fragment`() {
        val url = "https://login.dnevnik.ru/oauth2?access_token=query.token&expires_in=60"

        assertEquals("query.token", DnevnikAuthParser.extractAccessToken(url))
        assertEquals(60L, DnevnikAuthParser.extractExpiresIn(url))
    }

    @Test
    fun `keeps plus signs and decodes percent escapes`() {
        val url = "https://login.dnevnik.ru/oauth2#access_token=a%2Bb%2Bc%3D&expires_in=600"
        assertEquals("a+b+c=", DnevnikAuthParser.extractAccessToken(url))

        val literalPlus = "https://login.dnevnik.ru/oauth2#access_token=abc+def"
        assertEquals("abc+def", DnevnikAuthParser.extractAccessToken(literalPlus))
    }

    @Test
    fun `returns null for urls without token`() {
        assertNull(
            DnevnikAuthParser.extractAccessToken(
                "https://login.dnevnik.ru/oauth2?response_type=token&client_id=test"
            )
        )
        assertNull(DnevnikAuthParser.extractAccessToken(null))
        assertNull(DnevnikAuthParser.extractExpiresIn(""))
    }

    @Test
    fun `extracts token from html js redirect`() {
        val html = "<script>window.location='https://login.dnevnik.ru/oauth2" +
            "#access_token=html.token&amp;expires_in=10';</script>"

        assertEquals("html.token", DnevnikAuthParser.extractAccessTokenFromHtml(html))
        assertNull(DnevnikAuthParser.extractAccessTokenFromHtml("<html>no token</html>"))
    }

    @Test
    fun `detects invalid credentials page`() {
        val error = DnevnikAuthParser.parseErrorHtml(
            "<html><body><div class='error'>Неверный логин или пароль</div></body></html>"
        )

        assertEquals(DnevnikAuthErrorType.INVALID_CREDENTIALS, error.type)
    }

    @Test
    fun `detects captcha input fields`() {
        val html = """
            <form method="post">
              <input type="text" name="Captcha.Input" />
              <input type="hidden" name="Captcha.Id" value="42" />
            </form>
        """.trimIndent()

        assertEquals(
            DnevnikAuthErrorType.CAPTCHA_REQUIRED,
            DnevnikAuthParser.parseErrorHtml(html).type
        )
    }

    @Test
    fun `detects exceeded attempts`() {
        val error = DnevnikAuthParser.parseErrorHtml(
            "<script>var reason = 'exceededAttempts';</script>"
        )

        assertEquals(DnevnikAuthErrorType.TOO_MANY_ATTEMPTS, error.type)
    }

    @Test
    fun `detects technical maintenance`() {
        val error = DnevnikAuthParser.parseErrorHtml(
            "<html><body>На сервере ведутся технические работы</body></html>"
        )

        assertEquals(DnevnikAuthErrorType.MAINTENANCE, error.type)
    }

    @Test
    fun `falls back to unknown error`() {
        val error = DnevnikAuthParser.parseErrorHtml(
            "<html><body>Страница входа</body></html>"
        )

        assertEquals(DnevnikAuthErrorType.UNKNOWN, error.type)
        assertNotNull(error.message)
    }
}

class DnevnikAuthLogTest {

    @Test
    fun `successful login never logs password or token`() = runBlocking {
        val logs = mutableListOf<String>()
        val password = "P@ssw0rd-very-secret"
        val token = "access-token-value-123"

        val api = DnevnikAuthApi(
            sessionManager = null,
            logger = { logs += it },
            client = fakeClient(token = token)
        )

        val result = api.login("student", password)

        assertTrue("Ожидался успех, получено $result", result is DnevnikAuthResult.Success)
        result as DnevnikAuthResult.Success
        assertEquals(token, result.token)
        assertEquals(3600L, result.expiresIn ?: -1L)
        assertFalse(logs.any { it.contains(password) })
        assertFalse(logs.any { it.contains(token) })
    }

    @Test
    fun `failed login never logs password`() = runBlocking {
        val logs = mutableListOf<String>()
        val password = "another-secret"

        val api = DnevnikAuthApi(
            sessionManager = null,
            logger = { logs += it },
            client = fakeClient(
                token = null,
                body = "<html><body>Неверный логин или пароль</body></html>"
            )
        )

        val result = api.login("student", password)

        assertTrue("Ожидалась ошибка, получено $result", result is DnevnikAuthResult.Error)
        result as DnevnikAuthResult.Error
        assertEquals(DnevnikAuthErrorType.INVALID_CREDENTIALS, result.type)
        assertFalse(logs.any { it.contains(password) })
    }

    private fun fakeClient(
        token: String?,
        body: String = "<html><body>ok</body></html>",
        code: Int = 200
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val original = chain.request()
            val finalUrl = original.url.newBuilder()
                .fragment(token?.let { "access_token=$it&expires_in=3600" })
                .build()

            Response.Builder()
                .request(original.newBuilder().url(finalUrl).build())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("OK")
                .body(body.toResponseBody("text/html".toMediaType()))
                .build()
        }
        .build()
}
