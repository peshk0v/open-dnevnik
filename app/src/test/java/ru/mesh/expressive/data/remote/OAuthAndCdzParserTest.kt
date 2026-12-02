package ru.mesh.expressive.data.remote

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OAuthAndCdzParserTest {

    @Test
    fun `mos oauth url matches real bundle parameters without encoded plus scopes`() {
        val url = OAuthManager.buildMosOAuthUrlString(
            isCollege = false,
            clientId = "test-client",
            state = "state-123",
            codeChallenge = "challenge-xyz"
        )
        assertTrue(url.startsWith("${OAuthManager.AUTH_ENDPOINT}?"))
        assertTrue(url.contains("scope=${OAuthManager.SCOPES}"))
        assertFalse(url.contains("%20"))
        assertFalse(url.contains("%2B"))
        assertTrue(url.contains("access_type=offline"))
        assertTrue(url.contains("response_type=code"))
        assertTrue(url.contains("prompt=login"))
        assertTrue(url.contains("code_challenge=challenge-xyz"))
        assertTrue(url.contains("code_challenge_method=S256"))
    }

    @Test
    fun `aupd error mapper handles documented codes and E1107`() {
        val snils = OAuthManager.mapAupdErrorMessage(499, """{"error":"E1105"}""")
        assertTrue(snils.contains("E1105"))
        assertTrue(snils.contains("СНИЛС"))

        val notFound = OAuthManager.mapAupdErrorMessage(499, """{"error":"E1112"}""")
        assertTrue(notFound.contains("E1112"))

        val e1107 = OAuthManager.mapAupdErrorMessage(499, """{"error":"E1107"}""")
        assertTrue(e1107.contains("E1107"))
        assertTrue(e1107.contains("499"))
        assertTrue(e1107.contains("встроенном окне"))
    }

}
