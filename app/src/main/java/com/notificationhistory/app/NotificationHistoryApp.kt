package com.notificationhistory.app

import android.app.Application
import com.notificationhistory.app.data.retention.RetentionWorker
import com.notificationhistory.app.di.AppContainer

class NotificationHistoryApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        RetentionWorker.schedulePeriodic(this)
    }
}
