package com.sahiil95.cmfstudio

import android.app.Application
import com.cmfwatch.companion.ble.CmfBleManager
import tools.fmc.companion.initFmcContext

/** Single Application class bootstrapping both :watch and :fmc modules with unified hooks. */
class StudioApp : Application() {
    override fun onCreate() {
        super.onCreate()
        StudioConnectionHub.init(this)

        // Wire :fmc hooks so OAuth redirects, grant notifications, and K-channel BLE share CMF Studio.
        initFmcContext(this)
        tools.fmc.companion.hostActivityClass = StudioMainActivity::class.java
        tools.fmc.companion.embeddedInStudio = true
        tools.fmc.companion.preferredWatchAddressProvider = {
            if (StudioConnectionHub.mode.value == ConnectionMode.DIRECT) {
                runCatching { CmfBleManager.getInstance(this).getSavedDeviceMac() }.getOrNull()
            } else {
                null
            }
        }
        tools.fmc.companion.exclusiveTransferActiveProvider = {
            val busy = runCatching { CmfBleManager.getInstance(this).faceTransferBusy.value }
                .getOrDefault(false)
            StudioConnectionHub.updateExclusiveTransfer(busy)
            StudioConnectionHub.shouldDeferFmcChannel(busy)
        }

        // Wire :watch hooks so widgets, tiles, and alerts open CMF Studio cleanly.
        com.cmfwatch.companion.watchHostActivityClass = StudioMainActivity::class.java
        com.cmfwatch.companion.embeddedInStudio = true
    }
}
