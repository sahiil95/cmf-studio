package tools.fmc.companion

import android.app.Activity
import android.app.Application
import android.content.Context
import androidx.annotation.StringRes

/** Holds the app's Context and host integration hooks for strings, intents, and unified BLE coordination. */
class CompanionApp : Application() {
    override fun onCreate() {
        super.onCreate()
        initFmcContext(this)
    }
}

fun initFmcContext(context: Context) {
    appContext = context.applicationContext
}

/** Overridden by the unified CMF Studio host app so notifications and OAuth redirects return to it. */
@Volatile
var hostActivityClass: Class<out Activity> = MainActivity::class.java

/** Optional hook supplying the paired watch MAC address from CMF Studio Direct mode. */
@Volatile
var preferredWatchAddressProvider: (() -> String?)? = null

/** Optional guard returning true while Direct mode runs an exclusive BLE transfer (e.g. watchface upload). */
@Volatile
var exclusiveTransferActiveProvider: (() -> Boolean)? = null

/** Snapshot of installed watch faces read by CMF Studio Direct mode. */
data class DirectWatchfaces(
    val faceIds: List<Long>,
    val allIds: List<Long>,
    val activeIndex: Int,
    val headerHex: String,
    val watchName: String?,
)

/** Optional hook supplying the paired stock auth key from CMF Studio Direct mode. */
@Volatile
var stockAuthKeyProvider: (() -> ByteArray?)? = null

/** Optional hook supplying already-read installed watch faces from CMF Studio Direct mode. */
@Volatile
var directWatchfacesProvider: (() -> DirectWatchfaces?)? = null

/** Optional hook supplying the connected watch's advertised name from CMF Studio Direct mode. */
@Volatile
var directWatchNameProvider: (() -> String?)? = null

/** When embedded inside CMF Studio, standalone FMC Companion self-updates are suppressed. */
@Volatile
var embeddedInStudio: Boolean = false

lateinit var appContext: Context
    private set

fun str(@StringRes id: Int, vararg args: Any): String = appContext.getString(id, *args)
