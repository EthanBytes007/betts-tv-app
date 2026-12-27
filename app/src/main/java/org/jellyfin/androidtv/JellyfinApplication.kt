package org.jellyfin.androidtv

import org.jellyfin.androidtv.betts.BettsChannel
import org.jellyfin.androidtv.betts.BettsLooks
import android.app.Application
import android.content.Context
import org.jellyfin.androidtv.telemetry.TelemetryService

class JellyfinApplication : Application() {
	override fun onCreate() {
		super.onCreate()
		BettsChannel.restore(this)
		BettsLooks.restore(this)
	}

	override fun onTrimMemory(level: Int) {
		super.onTrimMemory(level)
		BettsLooks.forgetPictures()
	}

	override fun attachBaseContext(base: Context?) {
		super.attachBaseContext(base)
		TelemetryService.init(this)
	}
}
