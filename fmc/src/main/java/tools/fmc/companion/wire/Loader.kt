package tools.fmc.companion.wire

// What the App Loader keeps on the watch, read only: the stub's release, the loader and the app in each slot
// (fmc_frontend device/lib ble.ts readWp2, wp2.ts; cmf-watch-sdk docs/abi-1.4.md "Stub version").
// Port of ios/WireKit Loader.swift.

/** INFO for this slot answers the stub's release instead of a header (stub 2+). */
const val STUB_SLOT = 0xFE

/**
 * INFO for this slot answers the apps' volume in res_e (stub 37+, cmf-watch-sdk nand2.rs): 2 = mounted. Such a firmware
 * (Ember and Cinder on a Watch Pro 2) carries its own App Loader and puts it over an older one at every boot.
 */
const val VOLUME_SLOT = 0xFA
const val VOLUME_MOUNTED = 2

/** The stub's model byte (StubVersion reply byte 6; a Watch Pro 2 stub sends none). */
const val MODEL_WP2 = 1
const val MODEL_WP3 = 2

/** `version` is 1 for every stub from before the release was readable; `abiMinor` null on stub 1. */
data class Stub(val version: Long, val abiMinor: Int?, val model: Int = MODEL_WP2)

/**
 * `apps`: slot → app. [figos]: the watch runs figOS (INFO 0xFC), which takes figOS apps only: its slots aren't read,
 * and [figosApps] is its `app list` (null until read, or when it didn't answer).
 */
data class LoaderState(val stub: Stub, val loader: PackageHeader?, val apps: Map<Int, PackageHeader>,
                       val figos: Boolean = false, val figosApps: List<FigosApp>? = null,
                       /** figOS's `faces`; null until read, and on a figOS that doesn't know the command. */
                       val figosFaces: List<FigosFace>? = null,
                       /** The firmware brings its own App Loader ([VOLUME_SLOT]). */
                       val ownLoader: Boolean = false,
                       val watchId: String? = null) {
    /** How many app slots this stub has. */
    val slots get() = appSlots(stub.version, stub.model)

    /**
     * The store has a loader for this watch. [store]: its header; [ordered]: the same with the phone's app order in.
     * Never an older version: a firmware with its own newer one would put that back at the next boot. With a loader of
     * its own only a newer version counts, as another build of the same one is no update there.
     */
    fun loaderUpdate(store: PackageHeader, ordered: PackageHeader): Boolean {
        if (loader == null) return true
        if (store.version != loader.version) return store.version > loader.version
        return !ownLoader && loader.crc != store.crc && loader.crc != ordered.crc
    }

    /** The watch has the store's build without the phone's app order: its firmware put its own copy in. */
    fun orderLost(store: PackageHeader, ordered: PackageHeader) = loader?.crc == store.crc && store.crc != ordered.crc
}

/** `status ‖ version:u32le ‖ abi_minor [‖ model]`; an older stub reads 0xFE as a bad slot (`01`). */
fun parseStubReply(r: ByteArray): Stub? {
    if (r.isNotEmpty() && r.u8(0) == Status.BAD_REQUEST.code) return Stub(1, null)
    if ((r.size != 6 && r.size != 7) || r.u8(0) != Status.OK.code) return null
    val model = if (r.size == 7) r.u8(6) else MODEL_WP2
    if (model != MODEL_WP2 && model != MODEL_WP3) return null
    return Stub(r.le32(1), r.u8(5), model)
}

/**
 * null: no stub answered (stock firmware, or a stub without K, anything before fw-wp2.bin of 2026-11-13).
 * INFO only reads headers; it also drops an install the stub had open, and nothing here opens one.
 */
suspend fun readLoader(s: Requester, probeMs: Long = 2500): LoaderState? {
    val reply = try {
        // a stub answers at once; stock stays silent
        s.call(Cmd.INFO, bytes(STUB_SLOT), probeMs)
    } catch (_: WireError.Timeout) {
        return null
    }
    val stub = parseStubReply(reply) ?: throw WireError.Refused(if (reply.isEmpty()) 0xFF else reply.u8(0))
    suspend fun read(slot: Int): PackageHeader? {
        val r = s.call(Cmd.INFO, bytes(slot), 4000)
        return if (r.isNotEmpty() && r.u8(0) == Status.OK.code) parseHeader(r.copyOfRange(1, r.size)) else null
    }
    val figos = parseShellReply(s.call(Cmd.INFO, bytes(SHELL_SLOT), 4000))
    val apps = sortedMapOf<Int, PackageHeader>()
    if (!figos) for (slot in 0 until appSlots(stub.version, stub.model)) read(slot)?.let { apps[slot] = it }
    val own = !figos && s.call(Cmd.INFO, bytes(VOLUME_SLOT), 4000).contentEquals(bytes(Status.OK.code, VOLUME_MOUNTED))
    return LoaderState(stub, read(LOADER_SLOT), apps, figos, ownLoader = own)
}

/** Compare the confirmed row with a fresh read on the connection that will send DELETE. */
fun LoaderState.matchesRemoval(connectedId: String?, current: LoaderState?, slot: Int, name: String): Boolean {
    if (watchId == null || watchId != connectedId || current == null || figos != current.figos) return false
    if (figos) {
        if (slot != FIGOS_SLOT) return false
        val selected = figosApps?.singleOrNull { it.id == name } ?: return false
        val installed = current.figosApps?.singleOrNull { it.id == name } ?: return false
        return selected.version == installed.version && selected.bytes == installed.bytes
    }
    val selected = apps[slot] ?: return false
    return selected.kind == 0 && selected.name == name && selected == current.apps[slot]
}
