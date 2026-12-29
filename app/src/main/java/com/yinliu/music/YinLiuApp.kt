package com.yinliu.music

import android.app.Application
import com.yinliu.music.extension.DownloadedAudioMetadataBridge
import com.yinliu.music.extension.DownloadedMetadataProcessor
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class YinLiuApp : Application() {
    @Inject lateinit var metadataProcessors: Set<@JvmSuppressWildcards DownloadedMetadataProcessor>

    override fun onCreate() {
        super.onCreate()
        DownloadedAudioMetadataBridge.processor = metadataProcessors.firstOrNull()
    }
}
