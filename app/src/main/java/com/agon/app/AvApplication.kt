package com.agon.app

import android.app.Application
import com.agon.app.data.DownloadEngine
import com.agon.app.service.DownloadService

class AvApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DownloadService.createChannels(this)
        DownloadEngine.init(this)
    }
}
