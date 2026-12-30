package com.cmfwatch.companion

import android.app.Activity

/** Host integration hooks populated by CMF Studio (:app). */
@Volatile
var watchHostActivityClass: Class<out Activity> = MainActivity::class.java

@Volatile
var embeddedInStudio: Boolean = false

@Volatile
var onExclusiveTransferChanged: ((Boolean) -> Unit)? = null
