package com.reaja.app

import android.app.Application
import com.reaja.app.update.UpdateCheckWorker
import com.reaja.app.update.UpdateChecker

class ReajaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        UpdateChecker.ensureChannel(this)
        UpdateCheckWorker.schedule(this)
    }
}
