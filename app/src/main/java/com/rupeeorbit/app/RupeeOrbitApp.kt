package com.rupeeorbit.app

import android.app.Application
import com.rupeeorbit.app.reminders.NotificationHelper

class RupeeOrbitApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)
    }
}
