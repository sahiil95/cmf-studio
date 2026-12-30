package tools.fmc.companion.wire

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** A watch for INFO only: `stub` is the reply to slot 0xFE (null = stock, never answers). */
class FakeWatch : Requester {
    var stub: ByteArray? = null
    val used = mutableMapOf<Int, ByteArray>()

    override suspend fun call(c2: Int, payload: ByteArray, timeoutMs: Long): ByteArray {
        assertEquals(Cmd.INFO, c2, "read only")
        val slot = payload.u8(0)
        if (slot == STUB_SLOT) return stub ?: throw WireError.Timeout("no reply to 90A0")
        return bytes(0) + (used[slot] ?: ByteArray(0))
    }
}

class LoaderTest {
    @Test fun stockFirmwareIsNull() = runBlocking { assertNull(readLoader(FakeWatch())) }

    @Test fun stubOneHasNoVersion() = runBlocking {
        val w = FakeWatch().apply { stub = bytes(1) }
        assertEquals(Stub(1, null), readLoader(w)?.stub)
    }

    @Test fun readsStubLoaderAndSlots() = runBlocking {
        val w = FakeWatch().apply { stub = bytes(0, 5, 0, 0, 0, 3) }
        w.used[2] = Vectors.header
        w.used[LOADER_SLOT] = Vectors.header.also { it[6] = 1 }
        val s = readLoader(w)!!
        assertEquals(Stub(5, 3), s.stub)
        assertEquals(1, s.loader?.kind)
        assertEquals(mapOf(2 to Vectors.pkgHeader), s.apps)
    }

    @Test fun stubEightReadsSixteenSlots() = runBlocking {
        val w = FakeWatch().apply { stub = bytes(0, 8, 0, 0, 0, 4) }
        w.used[15] = Vectors.header
        assertEquals(mapOf(15 to Vectors.pkgHeader), readLoader(w)!!.apps)
        w.stub = bytes(0, 7, 0, 0, 0, 4)
        assertEquals(emptyMap(), readLoader(w)!!.apps, "stub 7: slot 15 isn't read")
    }

    @Test fun garbledStubReplyThrows() = runBlocking {
        val w = FakeWatch().apply { stub = bytes(0, 5) }
        assertEquals(WireError.Refused(0), assertFailsWith<WireError.Refused> { readLoader(w) })
        Unit
    }

    @Test fun watch3ProStubAddsItsModel() {
        assertEquals(Stub(10, 3, MODEL_WP3), parseStubReply(bytes(0, 10, 0, 0, 0, 3, 2)))
        assertEquals(Stub(10, 3, MODEL_WP2), parseStubReply(bytes(0, 10, 0, 0, 0, 3)))
        assertNull(parseStubReply(bytes(0, 10, 0, 0, 0, 3, 9)))
    }

    @Test fun aMountedVolumeMeansTheFirmwaresOwnLoader() = runBlocking {
        val w = FakeWatch().apply { stub = bytes(0, 52, 0, 0, 0, 4) }
        for ((state, own) in listOf(0 to false, 1 to false, 2 to true, 4 to false)) {
            w.used[VOLUME_SLOT] = bytes(state)
            assertEquals(own, readLoader(w)?.ownLoader)
        }
    }

    private fun h(version: Long, crc: Long) = PackageHeader(1, "loader", version, crc)

    @Test fun loaderUpdateByVersionThenBuild() {
        val store = h(9, 1)
        val ordered = h(9, 2)
        fun update(on: PackageHeader?, own: Boolean) =
            LoaderState(Stub(52, 4), on, emptyMap(), ownLoader = own).loaderUpdate(store, ordered)
        for (own in listOf(false, true)) {
            assertEquals(true, update(null, own))
            assertEquals(true, update(h(8, 3), own))
            assertEquals(false, update(h(10, 3), own), "an older one is no update")
            assertEquals(false, update(store, own) || update(ordered, own))
        }
        assertEquals(true, update(h(9, 3), false), "another build of the same version")
        assertEquals(false, update(h(9, 3), true), "the firmware's own build")
    }

    @Test fun orderLostToTheFirmwaresLoader() {
        fun lost(on: Long, ordered: Long) =
            LoaderState(Stub(52, 4), h(9, on), emptyMap()).orderLost(h(9, 1), h(9, ordered))
        assertEquals(true, lost(1, 2))
        assertEquals(false, lost(2, 2), "it has the order")
        assertEquals(false, lost(1, 1), "no order on the phone")
        assertEquals(false, lost(3, 2), "another build stays")
    }
}
