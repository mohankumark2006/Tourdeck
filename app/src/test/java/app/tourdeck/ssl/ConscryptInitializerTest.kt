package app.tourdeck.ssl

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class ConscryptInitializerTest {

    // getProviderName() hands this name to SSLContext.getInstance, so the two must agree.
    @Test
    fun theProviderBuiltDirectlyCarriesTheNameTheTlsSessionAsksFor() {
        assertEquals("Conscrypt", ConscryptInitializer.newProvider().name)
    }

    @Test
    fun onlyAndroid8And9NeedTheAppsOwnTls13() {
        assertEquals(listOf(26, 27, 28), (26..36).filter { ConscryptInitializer.isNeededForTls13(it) })
    }

    // The route server closes the connection on anything older. Skipped on a computer Conscrypt has no native part for.
    @Test
    fun theAppsOwnConnectionsOfferTls13() {
        assumeTrue(runCatching { ConscryptInitializer.newProvider() }.isSuccess)
        assertTrue("TLS_AES_128_GCM_SHA256" in ConscryptInitializer.newTls13Factory().supportedCipherSuites)
    }
}
