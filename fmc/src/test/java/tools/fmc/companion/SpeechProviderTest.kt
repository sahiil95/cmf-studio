package tools.fmc.companion

import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import tools.fmc.companion.wire.SpeechStreams
import kotlin.test.*

class SpeechProviderTest {
    @Test fun matchesInstalledLanguage() {
        val locale = Locale.forLanguageTag("en-IN")
        assertEquals("en-IN", speechLocale(locale, listOf("en-US", "en_IN")))
        assertEquals("en-US", speechLocale(locale, listOf("en-US")))
        assertEquals("en-IN", speechLocale(locale, listOf("fr-FR")))
        assertEquals("en-IN", speechLocale(locale, emptyList()))
    }

    @Test fun requiresConsentAndConfigurationInEitherOrder() {
        val local = SpeechProvider("local") { "" }
        val remote = SpeechProvider("remote") { "" }
        for (priority in TranscribePriority.entries) {
            assertEquals(listOf(local), speechProviders(priority, false, local, remote))
            assertEquals(listOf(local), speechProviders(priority, true, local, null))
        }
        assertEquals(listOf(local, remote), speechProviders(TranscribePriority.SYSTEM_FIRST, true, local, remote))
        assertEquals(listOf(remote, local), speechProviders(TranscribePriority.HOSTED_FIRST, true, local, remote))
    }

    @Test fun cancellationAndReplacementStopOnlyTheMatchingOperation() = runBlocking {
        withTimeout(2000) {
            val streams = SpeechStreams()
            val op = streams.start("a", 1)
            val running = CompletableDeferred<Unit>()
            val first = launch(start = CoroutineStart.LAZY) {
                running.complete(Unit)
                awaitCancellation()
            }
            streams.attach("a", op, first)
            running.await()
            val next = streams.start("a", 2)
            first.join()
            assertTrue(first.isCancelled)
            val second = launch(start = CoroutineStart.LAZY) { awaitCancellation() }
            streams.attach("a", next, second)
            streams.cancel("a", op)
            assertTrue(second.isActive)
            streams.cancel("a", next)
            second.join()
            assertTrue(second.isCancelled)
            val late = launch(start = CoroutineStart.LAZY) { fail("stale operation started") }
            streams.attach("a", next, late)
            assertTrue(late.isCancelled)
        }
    }

    @Test fun destinationChangesInvalidateTheRecording() {
        val config = SpeechEndpoint("https://example.org/a", "speech", "a")
        assertTrue(config.matches(SpeechEndpoint(config.url, config.model, config.token)))
        assertFalse(config.matches(SpeechEndpoint("https://example.org/b", "speech", "a")))
        assertFalse(config.matches(SpeechEndpoint(config.url, "speech", "b")))
        assertFalse(config.matches(null))
    }

    @Test fun validatesConfiguration() {
        fun valid(url: String, model: String = "speech", token: String = "test") =
            SpeechEndpoint(url, model, token).valid()
        val url = "https://example.org/transcriptions"
        assertTrue(valid(url))
        assertFalse(valid("http://example.org"))
        assertFalse(valid("https://user@example.org"))
        assertFalse(valid("$url?secret=1"))
        assertFalse(valid("$url#fragment"))
        assertFalse(valid(url, ""))
        assertFalse(valid(url, "test\r\n"))
        assertFalse(valid(url, token = ""))
    }
}
