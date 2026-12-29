package com.yinliu.music

import android.app.Application
import com.yinliu.music.ai.MetadataPostProcessor
import com.yinliu.music.extension.DownloadedAudioMetadataBridge
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class YinLiuApp : Application() {
    @Inject lateinit var metadataPostProcessor: MetadataPostProcessor

    override fun onCreate() {
        super.onCreate()
        DownloadedAudioMetadataBridge.processor = metadataPostProcessor
    }
}
