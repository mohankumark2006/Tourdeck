package app.tourdeck.os

import android.app.Application
import android.app.Activity
import android.content.Intent
import org.robolectric.RuntimeEnvironment
import app.tourdeck.os.Http.readUpTo
import java.io.IOException
import java.io.StringReader
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

/** What leaves the phone, what comes in, and what the log keeps. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 33])
class PrivacyTest {
    private val app = RuntimeEnvironment.getApplication()
    private val normal = MapServices.fetch
    @After fun back() { MapServices.fetch = normal }

    @Test fun anEndlessAnswerIsCutOff() {
        assertEquals("abc", StringReader("abc").readUpTo(3))
        assertThrows(IOException::class.java) { StringReader("abcd").readUpTo(3) }
        assertThrows(IOException::class.java) { StringReader("x".repeat(20_000)).readUpTo(10_000) }
    }

    @Test fun rubbishFromAServerIsAPlainError() = runBlocking {
        for (rubbish in listOf("", "<html>", "[", "{\"features\":7}", "null")) {
            MapServices.fetch = { MapServices.Answer(200, rubbish) }
            val problem = runCatching { MapServices.search("fuel", null) }.exceptionOrNull()
            assertEquals(rubbish, MapProblem.BadAnswer, (problem as? MapException)?.problem)
        }
    }

    @Test fun aSearchSendsOnlyARoundedPlaceAndNoTricks() = runBlocking {
        val sent = mutableListOf<String>()
        MapServices.fetch = { sent += it; MapServices.Answer(200, "{\"features\":[]}") }
        MapServices.search("x&lat=1#../@evil.example/ ?", Point(12.345678, 77.654321))
        assertTrue(sent.single().startsWith("https://photon.komoot.io/api/?"))
        assertTrue("&lat=12.35&lon=77.65&" in sent.single())
        assertFalse("evil.example/" in sent.single())
        assertFalse("12.3456" in sent.single())
    }

    @Test fun aStrangePageRequestOpensNothing() {
        for (page in listOf("", "../x", "SelfAuto", "selfauto", "x".repeat(10_000))) {
            assertFalse(page.take(10), Destination.pageOf(page) == Destination.SelfAuto)
        }
        assertNull(Intent("anything").getStringExtra("page")?.let(Destination::pageOf))
    }

    @Test fun directionsAndCallersNeverReachTheLog() {
        ShadowLog.clear()
        assertEquals("Caller", Caller("0123456789", "Mia").toString())
        assertFalse("0123456789" in CallNow(CallState.Incoming, Caller("0123456789", "Mia")).toString())
        val source = java.io.File("src/main/java").walk().filter { it.extension == "kt" }.flatMap { it.readLines() }
            .filter { Regex("\\bLog\\.[a-z]+\\(").containsMatchIn(it) }.toList()
        assertEquals("every log line of the dashboard was checked for private data", 2, source.size)
        assertTrue(source.none { Regex("lat|lng|name}.*phone|caller|number|text\\)").containsMatchIn(it) })
    }

    @Test fun anAnswerAboutAPermissionIsRemembered() {
        val asked = "android.permission.READ_CONTACTS"
        assertFalse(Access.wasAnswered(app, asked))
        Access.onAnswer(app, emptyMap())
        assertFalse("an interrupted question is no answer", Access.wasAnswered(app, asked))
        Access.onAnswer(app, mapOf(asked to false))
        assertTrue(Access.wasAnswered(app, asked))
        assertTrue(Access.onlyInSettings(org.robolectric.Robolectric.buildActivity(Activity::class.java).get(), asked))
    }
}
