package com.aalish.tessera

import android.app.Application
import com.aalish.tessera.core.provider.LiveEvents
import com.aalish.tessera.core.work.Jobs

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        LiveEvents.register(this)
        runCatching { Jobs.ensure(this) }
    }
}
