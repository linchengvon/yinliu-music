package com.yinliu.music.data

import android.content.Context
import com.yinliu.music.domain.AudioFilterMode
import com.yinliu.music.domain.AudioLibraryPolicy

/** 只在本机保存筛选规则；不包含音频路径、密钥或任何联网配置。 */
class AudioFilterStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): AudioLibraryPolicy {
        val mode = runCatching { AudioFilterMode.valueOf(prefs.getString(KEY_MODE, null) ?: AudioFilterMode.EXCLUDE.name) }
            .getOrDefault(AudioFilterMode.EXCLUDE)
        return AudioLibraryPolicy(
            mode = mode,
            blockedSongUris = prefs.getStringSet(KEY_BLOCKED_SONGS, emptySet()).orEmpty(),
            blockedFolders = prefs.getStringSet(KEY_BLOCKED_FOLDERS, emptySet()).orEmpty(),
            allowedFolders = prefs.getStringSet(KEY_ALLOWED_FOLDERS, emptySet()).orEmpty()
        ).normalized()
    }

    /** 使用同步提交，返回 true 才把新规则视为已经落盘。 */
    fun save(policy: AudioLibraryPolicy): Boolean {
        val clean = policy.normalized()
        return prefs.edit()
            .putString(KEY_MODE, clean.mode.name)
            .putStringSet(KEY_BLOCKED_SONGS, clean.blockedSongUris)
            .putStringSet(KEY_BLOCKED_FOLDERS, clean.blockedFolders)
            .putStringSet(KEY_ALLOWED_FOLDERS, clean.allowedFolders)
            .commit()
    }

    private companion object {
        const val PREFS_NAME = "yinliu_audio_filter_v1"
        const val KEY_MODE = "mode"
        const val KEY_BLOCKED_SONGS = "blocked_song_uris"
        const val KEY_BLOCKED_FOLDERS = "blocked_folders"
        const val KEY_ALLOWED_FOLDERS = "allowed_folders"
    }
}
