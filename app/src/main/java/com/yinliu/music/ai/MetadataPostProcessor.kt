package com.yinliu.music.ai

import android.content.Context
import com.yinliu.music.data.MetadataRepository
import com.yinliu.music.data.TagCandidateEntity
import com.yinliu.music.extension.DownloadedAudioMetadata
import com.yinliu.music.extension.DownloadedMetadataOutcome
import com.yinliu.music.extension.DownloadedMetadataProcessor
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Full-app binding behind the neutral downloaded-audio hook. Only called by a private extension. */
@Singleton
class MetadataPostProcessor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: MetadataRepository
    ) : DownloadedMetadataProcessor {
    private val store = EncryptedAiConfigStore(context)

    override suspend fun process(metadata: DownloadedAudioMetadata): DownloadedMetadataOutcome {
        val config = runCatching { store.load() }.getOrNull() ?: return DownloadedMetadataOutcome.Ignored
        val searchEnabled = context.getSharedPreferences("yinliu_ai_search", Context.MODE_PRIVATE)
            .getBoolean("enabled", false)
        val source = MetadataSourceInfo(
            fileName = metadata.displayName,
            title = metadata.sourceTitle,
            artist = metadata.creator,
            album = metadata.sourceTitle,
            sourceTitle = metadata.sourceTitle,
            sourceCreator = metadata.creator,
            sourceDescription = metadata.description.take(1200),
            partTitle = metadata.partTitle.orEmpty()
        )
        val origin = TagCandidateEntity.ORIGIN_DOWNLOAD
        // 未经用户逐项确认时只允许补全缺失字段；已有歌名/歌手/专辑绝不自动覆盖。
        val search = if (searchEnabled) {
            lookupMetadata(source) {
                repository.getAllSongs().map { song ->
                    MetadataLibraryEntry(
                        uri = song.uri, title = song.title, artist = song.artist, album = song.album,
                        fileName = song.uri.substringAfterLast('/')
                    )
                }
            }
        } else null
        val system = MetadataProtocol.buildSystemPrompt(allowOverwrite = false, searchEnabled = searchEnabled)
        val user = MetadataProtocol.buildUserPrompt(source, allowOverwrite = false, searchEnabled = searchEnabled, search = search)
        val result = OpenAiCompatibleSummaryClient().summarize(config, system, user)
        val raw = when (result) {
            is SummaryResult.Error -> {
                val message = MetadataProtocol.cleanForStorage(result.message, 300)
                repository.recordFailed(source, metadata.localUri, origin, message)
                return DownloadedMetadataOutcome.ProcessingFailed(message)
            }
            is SummaryResult.Success -> result.content
        }
        val proposal = MetadataProtocol.parseResponse(raw, search).getOrElse {
            val message = MetadataProtocol.cleanForStorage(it.message ?: "AI 响应无法解析", 300)
            repository.recordFailed(source, metadata.localUri, origin, message)
            return DownloadedMetadataOutcome.ProcessingFailed("AI 标签结果无效：$message")
        }
        val id = repository.saveProposal(source, metadata.localUri, origin, metadata.treeUri, proposal)
        if (proposal.autoEligible) {
            val applied = repository.applyCandidate(id, allowOverwrite = false)
            if (applied.applied) {
                return DownloadedMetadataOutcome.AutoApplied(id, proposal.title, proposal.artist, proposal.album)
            }
        }
        return DownloadedMetadataOutcome.PendingConfirmation(id, proposal.confidence, proposal.inferenceOnly)
    }
}
