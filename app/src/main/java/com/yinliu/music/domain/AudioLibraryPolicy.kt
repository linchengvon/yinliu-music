package com.yinliu.music.domain

/**
 * 本地曲库的识别边界。它只决定哪些已发现音频可以进入曲库/歌单/播放队列；
 * 不移动、不改写、不删除设备上的任何文件，也不擦除历史与报告。
 */
enum class AudioFilterMode(val label: String) {
    /** 保留全部音频，再屏蔽指定单曲或整个文件夹。 */
    EXCLUDE("排除屏蔽"),

    /** 只保留明确勾选的文件夹。 */
    WHITELIST("文件夹白名单")
}

data class AudioLibraryPolicy(
    val mode: AudioFilterMode = AudioFilterMode.EXCLUDE,
    val blockedSongUris: Set<String> = emptySet(),
    val blockedFolders: Set<String> = emptySet(),
    val allowedFolders: Set<String> = emptySet()
) {
    /**
     * 两种模式互斥：排除模式使用屏蔽名单，白名单模式只看勾选的文件夹。
     * 切换模式不会丢掉另一份名单，切回去可继续使用。
     */
    fun allowsFolder(folderKey: String): Boolean = when (mode) {
        AudioFilterMode.EXCLUDE -> folderKey !in blockedFolders
        AudioFilterMode.WHITELIST -> folderKey in allowedFolders
    }

    fun allowsSong(uri: String, folderKey: String): Boolean = when (mode) {
        AudioFilterMode.EXCLUDE -> uri !in blockedSongUris && folderKey !in blockedFolders
        AudioFilterMode.WHITELIST -> folderKey in allowedFolders
    }

    fun allows(song: com.yinliu.music.data.SongEntity): Boolean = allowsSong(song.uri, audioFolderKey(song.source, song.folder))

    fun normalized(): AudioLibraryPolicy = copy(
        blockedSongUris = blockedSongUris.map { it.trim() }.filter { it.isNotEmpty() }.toSet(),
        blockedFolders = blockedFolders.map { it.trim() }.filter { it.isNotEmpty() }.toSet(),
        allowedFolders = allowedFolders.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    )

    val isDefault: Boolean
        get() = mode == AudioFilterMode.EXCLUDE && blockedSongUris.isEmpty() && blockedFolders.isEmpty()
}

/**
 * 文件夹身份由「发现来源 + 文件夹名」构成。当前扫描缓存只保存文件夹叶名，
 * 因此不同存储上同名文件夹不会被误当成同一规则；同一来源内同名叶目录共用一条规则。
 */
const val AUDIO_FOLDER_KEY_SEPARATOR = "|"

fun audioFolderKey(source: String, folder: String): String =
    source.trim().ifEmpty { "Unknown" } + AUDIO_FOLDER_KEY_SEPARATOR + folder.trim().ifEmpty { "未分类" }

fun audioFolderName(folderKey: String): String =
    folderKey.substringAfter(AUDIO_FOLDER_KEY_SEPARATOR, missingDelimiterValue = folderKey).ifBlank { "未分类" }

fun audioSourceLabel(source: String): String = when (source) {
    "MediaStore" -> "系统媒体库"
    "ExternalFiles" -> "应用音乐目录"
    "Document" -> "文件夹导入"
    else -> source.ifBlank { "其他来源" }
}

/** 扫描结果同时报告可见与已屏蔽数量，不会把隐藏音频说成“不存在”。 */
data class LibraryScanOutcome(val visible: Int, val hidden: Int)

data class AudioFilterUpdate(
    val policy: AudioLibraryPolicy,
    val newlyHiddenCount: Int,
    val removedQueueItemIds: Set<Long> = emptySet()
)
