package com.yinliu.music.extension

/**
 * Neutral post-download hook. The public build ships no implementation and never calls it.
 * Implementations receive only the metadata needed for tag identification; audio bytes stay local.
 */
data class DownloadedAudioMetadata(
    val localUri: String,
    val displayName: String,
    val sourceId: String,
    val sourceTitle: String,
    val creator: String,
    val description: String,
    val partTitle: String? = null,
    val treeUri: String? = null
) {
    override fun toString(): String =
        "DownloadedAudioMetadata(localUri=[LOCAL], displayName=$displayName, sourceId=$sourceId)"
}

sealed interface DownloadedMetadataOutcome {
    data object Ignored : DownloadedMetadataOutcome
    data class ProcessingFailed(val message: String) : DownloadedMetadataOutcome
    data class PendingConfirmation(
        val candidateId: Long,
        val confidence: Double,
        val inferenceOnly: Boolean,
        val title: String = "",
        val artist: String = "",
        val album: String = ""
    ) : DownloadedMetadataOutcome
    data class AutoApplied(val candidateId: Long, val title: String, val artist: String, val album: String) : DownloadedMetadataOutcome
}

/** Read-only artist guess for the download preview. Never a directive to write tags or save a proposal. */
sealed interface DownloadedArtistPreview {
    data object Unavailable : DownloadedArtistPreview
    data class Ready(
        val artist: String,
        val confidence: Double,
        val inferenceOnly: Boolean,
        val evidence: String = ""
    ) : DownloadedArtistPreview
    data class Failed(val message: String) : DownloadedArtistPreview
}

fun interface DownloadedMetadataProcessor {
    suspend fun process(metadata: DownloadedAudioMetadata): DownloadedMetadataOutcome

    /**
     * Optional side-effect-free preview used before downloading. Public builds have no binding.
     * Full builds may reuse their metadata inference but must not persist a candidate here.
     */
    suspend fun previewArtist(metadata: DownloadedAudioMetadata): DownloadedArtistPreview =
        DownloadedArtistPreview.Unavailable
}

/** Runtime binding supplied by the full app; no private implementation lives in this public API module. */
object DownloadedAudioMetadataBridge {
    @Volatile
    var processor: DownloadedMetadataProcessor? = null

    suspend fun process(metadata: DownloadedAudioMetadata): DownloadedMetadataOutcome =
        processor?.process(metadata) ?: DownloadedMetadataOutcome.Ignored

    suspend fun previewArtist(metadata: DownloadedAudioMetadata): DownloadedArtistPreview =
        processor?.previewArtist(metadata) ?: DownloadedArtistPreview.Unavailable
}

/**
 * Generic writer contract used by a format extension to rewrite a just-downloaded local file.
 * Only the extension's own writer knows its container format and SAF permissions.
 */
fun interface DownloadedAudioTagWriter {
    suspend fun rewrite(uri: String, title: String, artist: String, album: String): Boolean
}

object DownloadedAudioTagWriters {
    @Volatile
    private var current: DownloadedAudioTagWriter? = null

    fun register(writer: DownloadedAudioTagWriter) {
        current = writer
    }

    fun currentOrNull(): DownloadedAudioTagWriter? = current
}
