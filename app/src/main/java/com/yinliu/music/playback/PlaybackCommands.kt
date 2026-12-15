package com.yinliu.music.playback

import android.os.Bundle
import androidx.media3.session.SessionCommand

object PlaybackCommands {
    const val ACTION_SYNC_QUEUE = "com.yinliu.music.action.SYNC_QUEUE"
    const val ACTION_REFRESH_METADATA = "com.yinliu.music.action.REFRESH_METADATA"
    const val EXTRA_PLAYLIST_ID = "playlistId"
    const val EXTRA_ANCHOR_ID = "anchorId"
    const val EXTRA_START_ID = "startId"
    const val EXTRA_AUTOPLAY = "autoPlay"
    val SYNC_QUEUE = SessionCommand(ACTION_SYNC_QUEUE, Bundle.EMPTY)
    val REFRESH_METADATA = SessionCommand(ACTION_REFRESH_METADATA, Bundle.EMPTY)
}
