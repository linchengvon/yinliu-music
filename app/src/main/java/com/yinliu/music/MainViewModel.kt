package com.yinliu.music

import android.app.Application
import android.content.ComponentName
import android.content.IntentSender
import android.net.Uri
import android.os.Bundle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.yinliu.music.data.MusicRepository
import com.yinliu.music.data.AnalysisReportEntity
import com.yinliu.music.data.MonthlyNoteEntity
import com.yinliu.music.data.YearlyNoteEntity
import com.yinliu.music.data.PlaybackHistoryEntity
import com.yinliu.music.data.PlaylistSummary
import com.yinliu.music.data.QueueRow
import com.yinliu.music.data.SongEntity
import com.yinliu.music.ai.AiConfig
import com.yinliu.music.ai.AiConfigRules
import com.yinliu.music.ai.EncryptedAiConfigStore
import com.yinliu.music.ai.OpenAiCompatibleSummaryClient
import com.yinliu.music.ai.SummaryPeriod
import com.yinliu.music.ai.SummaryPromptBuilder
import com.yinliu.music.ai.SummaryResult
import com.yinliu.music.ai.PromptTemplateDefaults
import com.yinliu.music.ai.PromptTemplateRules
import com.yinliu.music.ai.PromptTemplateStore
import com.yinliu.music.domain.AnalysisRange
import com.yinliu.music.domain.ListeningStats
import com.yinliu.music.domain.ListeningStatsCalculator
import com.yinliu.music.domain.ListeningJournal
import com.yinliu.music.domain.MonthKey
import com.yinliu.music.extension.AudioLibraryEvents
import com.yinliu.music.extension.MusicExtension
import com.yinliu.music.playback.PlaybackCommands
import com.yinliu.music.playback.PlaybackService
import com.yinliu.music.ui.theme.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

data class PlayerUi(
    val connected: Boolean = false,
    val isPlaying: Boolean = false,
    val playWhenReady: Boolean = false,
    val isBuffering: Boolean = false,
    val currentItemId: Long? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPercent: Int = 0,
    val repeatMode: Int = Player.REPEAT_MODE_ALL,
    val shuffleEnabled: Boolean = false
)

data class PendingTagEdit(val uri: String, val title: String, val artist: String, val album: String)

sealed interface UiEvent {
    data class Message(val text: String) : UiEvent
    data class LaunchWritePermission(val sender: IntentSender) : UiEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MainViewModel @Inject constructor(
    application: Application,
    private val repository: MusicRepository,
    extensionBindings: Set<@JvmSuppressWildcards MusicExtension>,
    @Suppress("UNUSED_PARAMETER") savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {
    private val app = application
    val extensions: List<MusicExtension> = extensionBindings.sortedBy { it.id }

    val songs: StateFlow<List<SongEntity>> = repository.songs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val history: StateFlow<List<PlaybackHistoryEntity>> = repository.history.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    /** 队列弹层“历史播放”Tab 使用的完整账本（只读）；history 仍供历史页的窗口列表使用。 */
    val allHistory: StateFlow<List<PlaybackHistoryEntity>> = repository.allHistory.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val playlists: StateFlow<List<PlaylistSummary>> = repository.playlistSummaries.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    /** 日/月/年统计读取全量历史，不经过历史列表的近 300 条展示窗口。 */
    val stats: StateFlow<ListeningStats> = combine(
        repository.allHistory,
        kotlinx.coroutines.flow.flow {
            while (true) {
                emit(System.currentTimeMillis())
                delay(60_000)
            }
        }
    ) { history, now -> ListeningStatsCalculator.calculate(history, now) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ListeningStatsCalculator.calculate(emptyList(), System.currentTimeMillis()))
    /** 月记/年记来自独立持久聚合表，不读取 300 条历史窗口或 60 秒临时 snapshot。 */
    val monthlyNotes: StateFlow<List<MonthlyNoteEntity>> =
        repository.monthlyNotes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val yearlyNotes: StateFlow<List<YearlyNoteEntity>> =
        repository.yearlyNotes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val analysisReports: StateFlow<List<AnalysisReportEntity>> =
        repository.analysisReports.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val activePlaylistId: StateFlow<Long?> = repository.activePlaylistId
    val queue: StateFlow<List<QueueRow>> = repository.activePlaylistId.flatMapLatest { id ->
        if (id == null) flowOf(emptyList()) else repository.observeQueue(id)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _player = MutableStateFlow(PlayerUi())
    val player: StateFlow<PlayerUi> = _player.asStateFlow()
    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()
    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()
    private val _editingTags = MutableStateFlow(false)
    val editingTags: StateFlow<Boolean> = _editingTags.asStateFlow()
    private val uiPrefs = app.getSharedPreferences("yinliu_appearance", android.content.Context.MODE_PRIVATE)
    private val _themeMode = MutableStateFlow(
        ThemeMode.fromStored(uiPrefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name))
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    // ---------- 可选 AI 总结：只在用户保存配置、或主动点击生成时访问 Keystore / 网络 ----------
    private val aiStore = EncryptedAiConfigStore(app)
    private val _aiConfig = MutableStateFlow<AiConfig?>(null)
    val aiConfig: StateFlow<AiConfig?> = _aiConfig.asStateFlow()
    private val _aiLoaded = MutableStateFlow(false)
    val aiLoaded: StateFlow<Boolean> = _aiLoaded.asStateFlow()
    private val _aiGenerating = MutableStateFlow(false)
    val aiGenerating: StateFlow<Boolean> = _aiGenerating.asStateFlow()
    private val _aiSummary = MutableStateFlow<String?>(null)
    val aiSummary: StateFlow<String?> = _aiSummary.asStateFlow()
    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    // ---------- 本地分析报告：独立于旧“灵感总结”，避免任一请求污染/覆盖另一方 ----------
    private val templateStore = PromptTemplateStore(app)
    private val storedTemplate = templateStore.load()
    private val _promptTemplate = MutableStateFlow(storedTemplate.template)
    val promptTemplate: StateFlow<String> = _promptTemplate.asStateFlow()
    private val _promptTemplateIsCustom = MutableStateFlow(storedTemplate.isCustom)
    val promptTemplateIsCustom: StateFlow<Boolean> = _promptTemplateIsCustom.asStateFlow()
    private val _reportGenerating = MutableStateFlow(false)
    val reportGenerating: StateFlow<Boolean> = _reportGenerating.asStateFlow()
    private val _reportError = MutableStateFlow<String?>(null)
    val reportError: StateFlow<String?> = _reportError.asStateFlow()
    private val _lastGeneratedReportId = MutableStateFlow<Long?>(null)
    val lastGeneratedReportId: StateFlow<Long?> = _lastGeneratedReportId.asStateFlow()

    private var controller: MediaController? = null
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var pendingTagEdit: PendingTagEdit? = null

    private val playerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = refreshPlayer(player)
        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            message("播放出错：${error.errorCodeName}")
        }
    }

    fun queueFor(playlistId: Long) = repository.observeQueue(playlistId)

    init {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { runCatching { aiStore.load() }.getOrNull() }
            _aiConfig.value = saved
            _aiLoaded.value = true
        }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { repository.ensurePresetPlaylists() }
                .onFailure { message("初始化预设歌单失败：${it.message}") }
        }
        connectController()
        viewModelScope.launch {
            while (isActive) {
                controller?.let { refreshPlayer(it) }
                delay(300)
            }
        }
        // 可选扩展只通过中立事件通知；公开构建没有任何发送者。
        viewModelScope.launch {
            AudioLibraryEvents.imports.collect { treeUri ->
                while (_scanning.value) delay(100)
                if (treeUri == null) scanDevice() else importTree(treeUri)
            }
        }
    }

    private fun connectController() {
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        controllerFuture = future
        future.addListener({
            runCatching { future.get() }.onSuccess { c ->
                controller = c
                c.addListener(playerListener)
                refreshPlayer(c)
            }.onFailure { message("播放器连接失败：${it.message}") }
        }, androidx.core.content.ContextCompat.getMainExecutor(app))
    }

    private fun refreshPlayer(source: Player? = controller) {
        if (source == null) return
        val duration = source.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        val id = source.currentMediaItem?.mediaId?.toLongOrNull()
        val next = PlayerUi(
            connected = true,
            isPlaying = source.isPlaying,
            playWhenReady = source.playWhenReady,
            isBuffering = source.playbackState == Player.STATE_BUFFERING,
            currentItemId = id,
            positionMs = source.currentPosition.coerceAtLeast(0),
            durationMs = duration,
            bufferedPercent = source.bufferedPercentage.coerceIn(0, 100),
            repeatMode = source.repeatMode,
            shuffleEnabled = source.shuffleModeEnabled
        )
        if (_player.value != next) _player.value = next
    }

    private fun message(text: String) {
        _events.tryEmit(UiEvent.Message(text))
    }

    private fun sendSync(
        c: MediaController,
        playlistId: Long,
        anchorId: Long? = null,
        startId: Long? = null,
        autoPlay: Boolean? = null
    ) {
        val extras = Bundle().apply {
            putLong(PlaybackCommands.EXTRA_PLAYLIST_ID, playlistId)
            if (anchorId != null) putLong(PlaybackCommands.EXTRA_ANCHOR_ID, anchorId)
            if (startId != null) putLong(PlaybackCommands.EXTRA_START_ID, startId)
            if (autoPlay != null) putBoolean(PlaybackCommands.EXTRA_AUTOPLAY, autoPlay)
        }
        c.sendCustomCommand(PlaybackCommands.SYNC_QUEUE, extras)
    }

    // ---------- 播放控制 ----------
    fun playOccurrence(playlistId: Long, queueItemId: Long) {
        val c = controller
        if (c == null) { message("播放器正在启动，请稍后再试"); return }
        sendSync(c, playlistId, startId = queueItemId)
    }

    fun playFromLibrary(songUri: String) {
        viewModelScope.launch {
            val pair = runCatching { withContext(Dispatchers.IO) { repository.ensureLibraryPlaylist(songUri) } }.getOrNull()
            val c = controller
            if (pair == null || c == null) { message("歌曲已不在曲库，请重新扫描"); return@launch }
            sendSync(c, pair.first, startId = pair.second)
        }
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else {
            if (c.playbackState == Player.STATE_ENDED) c.seekTo(0, 0)
            c.play()
        }
    }

    // seekToNext/Previous 会尊重随机与循环模式；seekToNextMediaItem 按时间线线性移动，会绕过随机。
    fun next() { controller?.seekToNext() }

    fun previous() {
        val c = controller ?: return
        if (c.currentPosition > 3_000) c.seekTo(0) else c.seekToPrevious()
    }

    fun seekToFraction(fraction: Float) {
        val c = controller ?: return
        val duration = c.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: return
        c.seekTo((duration * fraction.coerceIn(0f, 1f)).toLong().coerceAtLeast(0))
        refreshPlayer(c)
    }

    fun cycleRepeatMode() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_OFF
            else -> Player.REPEAT_MODE_ALL
        }
    }

    fun toggleShuffle() {
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
    }

    fun setShuffle(enabled: Boolean) {
        controller?.shuffleModeEnabled = enabled
    }

    fun setRepeatMode(mode: Int) {
        val c = controller ?: return
        if (mode == Player.REPEAT_MODE_ALL || mode == Player.REPEAT_MODE_ONE || mode == Player.REPEAT_MODE_OFF) {
            c.repeatMode = mode
        }
    }

    /** 外观偏好只写本机 SharedPreferences，不参与联网或曲库同步。 */
    fun setThemeMode(mode: ThemeMode) {
        if (_themeMode.value == mode) return
        uiPrefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _themeMode.value = mode
    }

    // ---------- AI 配置与主动总结 ----------

    /** 校验后在本机 Keystore 加密保存；UI 只能看到“已配置”和脱敏地址，不回显 Key。 */
    fun saveAiConfig(baseUrl: String, apiKey: String, model: String, extraBodyJson: String) {
        val candidate = AiConfig(baseUrl = baseUrl, apiKey = apiKey, model = model, extraBodyJson = extraBodyJson)
        val invalid = AiConfigRules.validate(candidate)
        if (invalid != null) { message(invalid); return }
        val normalized = AiConfigRules.normalize(candidate) ?: run { message("AI 配置格式不正确"); return }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { aiStore.save(normalized) }.getOrDefault(false) }
            if (ok) {
                _aiConfig.value = normalized
                _aiSummary.value = null
                _aiError.value = null
                message("AI 接口配置已加密保存到本机")
            } else message("配置保存失败：系统安全存储暂时不可用")
        }
    }

    fun clearAiConfig() {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { aiStore.clear() }.getOrDefault(false) }
            if (ok) {
                _aiConfig.value = null
                _aiSummary.value = null
                _aiError.value = null
                message("已清除本机的 AI 配置")
            } else message("清除 AI 配置失败")
        }
    }

    fun clearAiOutput() {
        _aiSummary.value = null
        _aiError.value = null
    }

    // ---------- 区间听歌分析报告与本地提示词模板 ----------

    fun clearReportError() {
        _reportError.value = null
    }

    fun consumeGeneratedReportId() {
        _lastGeneratedReportId.value = null
    }

    /** 仅保存模板文本，绝不上传；commit 成功后才更新 UI 状态，重启读取同一份本机模板。 */
    fun savePromptTemplate(raw: String): Boolean {
        val invalid = PromptTemplateRules.validate(raw)
        if (invalid != null) {
            message(invalid)
            return false
        }
        val normalized = PromptTemplateRules.normalize(raw)
        if (normalized == PromptTemplateDefaults.DEFAULT_TEMPLATE) {
            return restoreDefaultPromptTemplate().also { if (it) message("内容与内置默认一致，已保留默认模板") }
        }
        if (!templateStore.saveCustom(normalized)) {
            message("模板保存失败：本机存储暂时不可用")
            return false
        }
        _promptTemplate.value = normalized
        _promptTemplateIsCustom.value = true
        message("自定义提示词模板已保存到本机，后续分析默认使用")
        return true
    }

    fun restoreDefaultPromptTemplate(): Boolean {
        val ok = templateStore.restoreDefault()
        if (!ok) {
            message("恢复默认失败：本机存储暂时不可用")
            return false
        }
        _promptTemplate.value = PromptTemplateDefaults.DEFAULT_TEMPLATE
        _promptTemplateIsCustom.value = false
        message("已恢复内置默认提示词模板")
        return true
    }

    /**
     * 唯一的新报告联网入口：未配置/无数据不发请求；只发送所选区间的本地聚合与渲染后的模板。
     * 仅当接口成功返回非空正文且 Room 写入成功，才产生永久报告。失败不覆盖任何旧报告。
     */
    fun generateAnalysisReport(range: AnalysisRange) {
        if (_reportGenerating.value) return
        _reportError.value = null
        val config = _aiConfig.value
        if (!_aiLoaded.value) {
            _reportError.value = "正在读取本机 AI 配置，请稍后再试；本次没有发出请求。"
            return
        }
        if (config == null) {
            _reportError.value = "尚未保存 AI 接口配置。请先到设置完成配置；本次没有发出请求，也没有生成报告。"
            message("尚未配置 AI 接口，未生成报告")
            return
        }
        _reportGenerating.value = true
        viewModelScope.launch {
            try {
                val zone = java.time.ZoneId.systemDefault()
                val snapshot = runCatching {
                    withContext(Dispatchers.IO) {
                        val history = repository.getAllHistory()
                        ListeningJournal.aggregate(history, range, zone)
                    }
                }.getOrElse { error ->
                    _reportError.value = "读取本机播放历史失败，未发送请求：${error.message ?: "存储异常"}"
                    return@launch
                }
                if (snapshot.totalPlays == 0) {
                    _reportError.value = "${range.label}内暂无播放记录，未发送请求，也没有生成空报告。请换一个区间或先去听几首歌。"
                    return@launch
                }
                val rendered = runCatching {
                    PromptTemplateRules.render(_promptTemplate.value, snapshot)
                }.getOrElse { error ->
                    _reportError.value = "渲染提示词失败，未发送请求：${error.message ?: "模板异常"}"
                    return@launch
                }
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        OpenAiCompatibleSummaryClient().summarize(config, rendered.systemPrompt, rendered.userPrompt)
                    }
                }.getOrElse { error ->
                    SummaryResult.Error(com.yinliu.music.ai.SummaryErrorCode.NETWORK, "生成失败：${error.message ?: "发生未知错误"}")
                }
                when (result) {
                    is SummaryResult.Error -> {
                        _reportError.value = "${result.message}\n本次未保存任何报告，已有报告和统计保持不变。"
                        message("报告生成失败，未保存空报告")
                    }
                    is SummaryResult.Success -> {
                        val clean = result.content.trim()
                        if (clean.isEmpty()) {
                            _reportError.value = "AI 返回了空内容，未保存空报告。已有报告和统计保持不变。"
                            message("AI 返回空内容，未生成报告")
                        } else if (clean.length > PromptTemplateDefaults.MAX_REPORT_CHARS) {
                            _reportError.value = "AI 返回内容过长，未保存。已有报告和统计保持不变。"
                            message("报告内容异常，未保存")
                        } else {
                            val stored = runCatching {
                                withContext(Dispatchers.IO) {
                                    repository.insertAnalysisReport(
                                        AnalysisReportEntity(
                                            generatedAt = System.currentTimeMillis(),
                                            startYear = range.start.year, startMonth = range.start.month,
                                            endYear = range.end.year, endMonth = range.end.month,
                                            intervalLabel = range.label, statsJson = snapshot.toJson(),
                                            summary = snapshot.summaryText(), content = clean,
                                            modelName = config.model,
                                            templateVersion = rendered.templateVersion
                                        )
                                    )
                                }
                            }
                            val id = stored.getOrNull()
                            if (id != null && id > 0) {
                                _lastGeneratedReportId.value = id
                                message("分析报告已永久保存到本机")
                            } else {
                                _reportError.value = "AI 已返回，但本机保存失败，未新增报告。已有报告和统计保持不变。"
                                message("报告保存失败，未新增记录")
                            }
                        }
                    }
                }
            } finally {
                _reportGenerating.value = false
            }
        }
    }

    /** 删除前由 UI 二次确认；仅按主键删一份，旧报告/原始历史/聚合与模板均不受影响。 */
    fun deleteAnalysisReport(reportId: Long, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            val deleted = runCatching {
                withContext(Dispatchers.IO) { repository.deleteAnalysisReport(reportId) }
            }.getOrNull()
            if (deleted == 1) {
                if (_lastGeneratedReportId.value == reportId) _lastGeneratedReportId.value = null
                onDeleted()
                message("已删除选中的分析报告，其他报告与听歌统计保持不变")
            } else {
                message("删除报告失败，原有报告未改动")
            }
        }
    }

    private fun localSummaryFacts(period: SummaryPeriod): String {
        val snapshot = stats.value
        val today = LocalDate.now()
        return when (period) {
            SummaryPeriod.TODAY -> "统计周期：今日（$today），按设备本地时区统计。今日实际播放次数：${snapshot.todayCount} 次。"
            SummaryPeriod.MONTH -> "统计周期：本月（${YearMonth.from(today)}），按设备本地时区统计。本月实际播放次数：${snapshot.monthCount} 次。"
            SummaryPeriod.YEAR -> "统计周期：本年（${today.year} 年），按设备本地时区统计。本年实际播放次数：${snapshot.yearCount} 次。"
        }
    }

    /** 唯一主动联网入口：未配置不发请求；同一时刻只允许一个请求；失败仅更新提示，不影响播放。 */
    fun generateSummary(period: SummaryPeriod) {
        if (_aiGenerating.value) return
        val config = _aiConfig.value
        if (config == null) {
            _aiSummary.value = null
            _aiError.value = "请先填写并保存 AI 接口配置。当前没有发出任何网络请求。"
            return
        }
        _aiGenerating.value = true
        _aiSummary.value = null
        _aiError.value = null
        viewModelScope.launch {
            val result = runCatching {
                val prompts = SummaryPromptBuilder.build(period, localSummaryFacts(period))
                withContext(Dispatchers.IO) {
                    OpenAiCompatibleSummaryClient().summarize(config, prompts.systemPrompt, prompts.userPrompt)
                }
            }.getOrElse { error ->
                SummaryResult.Error(com.yinliu.music.ai.SummaryErrorCode.NETWORK, "生成失败：${error.message ?: "发生未知错误"}")
            }
            when (result) {
                is SummaryResult.Success -> _aiSummary.value = result.content
                is SummaryResult.Error -> _aiError.value = result.message
            }
            _aiGenerating.value = false
        }
    }

    // ---------- 队列 ----------
    fun removeOccurrence(playlistId: Long, queueItemId: Long) {
        viewModelScope.launch {
            val c = controller
            val active = repository.activePlaylistId.value == playlistId
            val currentId = c?.currentMediaItem?.mediaId?.toLongOrNull()
            val wasPlaying = c?.playWhenReady == true && c.playbackState != Player.STATE_ENDED
            val before = withContext(Dispatchers.IO) { repository.getQueue(playlistId) }
            val oldIndex = before.indexOfFirst { it.id == queueItemId }
            val removed = withContext(Dispatchers.IO) { runCatching { repository.removeOccurrence(queueItemId) } }
            if (removed.isFailure) { message("移除失败：${removed.exceptionOrNull()?.message}"); return@launch }
            if (!active || c == null) return@launch
            val after = withContext(Dispatchers.IO) { repository.getQueue(playlistId) }
            when {
                currentId == null -> if (after.isNotEmpty()) sendSync(c, playlistId, anchorId = after.first().id, autoPlay = false)
                currentId != queueItemId -> sendSync(c, playlistId, anchorId = currentId, autoPlay = null)
                else -> {
                    val next = after.getOrNull(oldIndex.coerceAtLeast(0))
                        ?: if (c.repeatMode == Player.REPEAT_MODE_ALL && after.isNotEmpty()) after.first() else null
                    if (next != null) sendSync(c, playlistId, anchorId = next.id, autoPlay = wasPlaying)
                    else {
                        val fallback = after.getOrNull((oldIndex - 1).coerceAtLeast(0))
                        sendSync(c, playlistId, anchorId = fallback?.id ?: 0L, autoPlay = false)
                    }
                }
            }
            message(if (currentId == queueItemId) "已从队列移除当前歌曲" else "已从队列移除")
        }
    }

    fun duplicateOccurrence(queueItemId: Long) {
        viewModelScope.launch {
            val pid = withContext(Dispatchers.IO) { repository.getQueueItem(queueItemId)?.playlistId }
            val newId = withContext(Dispatchers.IO) { runCatching { repository.insertCopyBelow(queueItemId) }.getOrNull() }
            if (pid == null || newId == null) { message("插入副本失败"); return@launch }
            val c = controller
            if (c != null && repository.activePlaylistId.value == pid) {
                val currentId = c.currentMediaItem?.mediaId?.toLongOrNull()
                sendSync(c, pid, anchorId = currentId ?: newId, autoPlay = null)
            }
            message("已在下一行插入同一首歌的副本")
        }
    }

    fun duplicateOccurrence(row: QueueRow) = duplicateOccurrence(row.id)

    fun copyOccurrenceToEnd(queueItemId: Long) {
        viewModelScope.launch {
            val pid = withContext(Dispatchers.IO) { repository.getQueueItem(queueItemId)?.playlistId }
            val newId = withContext(Dispatchers.IO) { runCatching { repository.copyToEnd(queueItemId) }.getOrNull() }
            if (pid == null || newId == null) { message("复制到末尾失败"); return@launch }
            val c = controller
            if (c != null && repository.activePlaylistId.value == pid) {
                val currentId = c.currentMediaItem?.mediaId?.toLongOrNull()
                sendSync(c, pid, anchorId = currentId ?: newId, autoPlay = null)
            }
            message("已复制一份到队列末尾")
        }
    }

    fun copyOccurrenceToEnd(row: QueueRow) = copyOccurrenceToEnd(row.id)

    fun reorderQueue(playlistId: Long, orderedIds: List<Long>) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { repository.reorderQueue(playlistId, orderedIds) }.getOrDefault(false) }
            if (!ok) { message("队列已变化，请重新拖动排序"); return@launch }
            val c = controller
            if (c != null && repository.activePlaylistId.value == playlistId) {
                val currentId = c.currentMediaItem?.mediaId?.toLongOrNull()
                if (currentId != null) sendSync(c, playlistId, anchorId = currentId, autoPlay = null)
            }
        }
    }

    fun reorderQueue(orderedIds: List<Long>) {
        val playlistId = repository.activePlaylistId.value ?: return
        reorderQueue(playlistId, orderedIds)
    }

    fun removeOccurrence(row: QueueRow) = removeOccurrence(row.item.playlistId, row.id)

    /** 清空“当前正在使用的那个歌单队列”；历史听歌次数是独立账本，不会被删除。 */
    fun clearQueue() {
        viewModelScope.launch {
            val playlistId = repository.activePlaylistId.value
            if (playlistId == null) { message("当前没有活动队列"); return@launch }
            val result = withContext(Dispatchers.IO) { runCatching { repository.clearQueue(playlistId) } }
            if (result.isFailure) { message("清空队列失败：${result.exceptionOrNull()?.message}"); return@launch }
            controller?.let { c ->
                c.stop()
                c.clearMediaItems()
                refreshPlayer(c)
            }
            message("当前队列已清空，历史记录和本地歌曲仍保留")
        }
    }

    fun addToPlaylist(playlistId: Long, songUri: String) {
        viewModelScope.launch {
            val newId = withContext(Dispatchers.IO) { runCatching { repository.addOccurrence(playlistId, songUri) } }
            if (newId.isFailure) { message("添加失败：${newId.exceptionOrNull()?.message}"); return@launch }
            val c = controller
            if (c != null && repository.activePlaylistId.value == playlistId) {
                val currentId = c.currentMediaItem?.mediaId?.toLongOrNull()
                sendSync(c, playlistId, anchorId = currentId ?: newId.getOrThrow(), autoPlay = null)
            }
            message("已加入歌单，同一首歌可以重复添加")
        }
    }

    // ---------- 歌单 ----------
    fun createPlaylist(name: String) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { repository.createPlaylist(name) } }
                .onSuccess { message("歌单「${name.trim().take(40)}」已创建") }
                .onFailure { message(it.message ?: "创建歌单失败") }
        }
    }

    fun renamePlaylist(id: Long, name: String) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { repository.renamePlaylist(id, name) } }
                .onSuccess { message("歌单已重命名") }
                .onFailure { message(it.message ?: "重命名失败") }
        }
    }

    fun deletePlaylist(id: Long) {
        viewModelScope.launch {
            val wasActive = repository.activePlaylistId.value == id
            val result = withContext(Dispatchers.IO) { runCatching { repository.deletePlaylist(id) } }
            if (result.isFailure) { message("删除歌单失败：${result.exceptionOrNull()?.message}"); return@launch }
            if (wasActive) {
                controller?.let { c ->
                    c.stop()
                    c.clearMediaItems()
                    refreshPlayer(c)
                }
                message("歌单已删除，当前播放已停止")
            } else message("歌单已删除，正在播放的歌曲不受影响")
        }
    }

    // ---------- 历史回放 ----------
    fun replayHistory(entry: PlaybackHistoryEntity) {
        viewModelScope.launch {
            val c = controller
            if (c == null) { message("播放器正在启动，请稍后再试"); return@launch }
            val item = withContext(Dispatchers.IO) { entry.queueItemId?.let { repository.getQueueItem(it) } }
            val playlist = item?.let { withContext(Dispatchers.IO) { repository.getPlaylist(it.playlistId) } }
            if (item != null && playlist != null) {
                sendSync(c, playlist.id, startId = item.id)
                return@launch
            }
            val exists = withContext(Dispatchers.IO) { repository.getSong(entry.songUri) != null }
            if (!exists) { message("歌曲已不在本地曲库，历史快照仍为你保留"); return@launch }
            val pid = withContext(Dispatchers.IO) {
                val existing = repository.getAllPlaylists().firstOrNull { it.name == "历史回放" }?.id
                val id = existing ?: repository.createPlaylist("历史回放")
                id to repository.addOccurrence(id, entry.songUri)
            }
            sendSync(c, pid.first, startId = pid.second)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { repository.clearHistory() } }
                .onSuccess { message("播放历史已清空") }
                .onFailure { message("清空历史失败：${it.message}") }
        }
    }

    // ---------- 扫描导入 ----------
    fun scanDevice() {
        if (_scanning.value) return
        viewModelScope.launch {
            _scanning.value = true
            runCatching { withContext(Dispatchers.IO) { repository.scanDevice() } }
                .onSuccess { message("扫描完成：发现 ${it.size} 首本地音频") }
                .onFailure { message("扫描失败：${it.message}") }
            _scanning.value = false
        }
    }

    fun importTree(treeUri: Uri) {
        if (_scanning.value) return
        viewModelScope.launch {
            _scanning.value = true
            runCatching { withContext(Dispatchers.IO) { repository.scanTree(treeUri) } }
                .onSuccess { message("文件夹导入完成：新增或更新 ${it.size} 首音频") }
                .onFailure { message("导入失败：${it.message}") }
            _scanning.value = false
        }
    }

    // ---------- MP3 标签编辑 ----------
    fun requestTagEdit(uri: String, title: String, artist: String, album: String) {
        if (_editingTags.value) return
        if (title.isBlank()) { message("标题不能为空"); return }
        val pending = PendingTagEdit(uri, title.trim(), artist.trim(), album.trim())
        pendingTagEdit = pending
        viewModelScope.launch {
            val sender = runCatching {
                withContext(Dispatchers.IO) { repository.requestWritePermission(app, Uri.parse(uri)) }
            }.getOrNull()
            if (sender != null) _events.emit(UiEvent.LaunchWritePermission(sender)) else commitTagEdit(pending)
        }
    }

    fun onWritePermissionResult(granted: Boolean) {
        val pending = pendingTagEdit ?: return
        if (!granted) { pendingTagEdit = null; message("未授予写入权限，标签保持不变"); return }
        commitTagEdit(pending)
    }

    private fun commitTagEdit(pending: PendingTagEdit) {
        if (_editingTags.value) return
        viewModelScope.launch {
            _editingTags.value = true
            runCatching {
                withContext(Dispatchers.IO) { repository.editTags(pending.uri, pending.title, pending.artist, pending.album) }
            }.onSuccess { outcome ->
                // Media3 只有在 Timeline 更新时才重新发布会话元数据；Room 改名本身不会通知播放器。
                controller?.sendCustomCommand(PlaybackCommands.REFRESH_METADATA, Bundle.EMPTY)
                message(
                    if (outcome.mediaStoreSynced) "标签已写回 MP3，并刷新媒体库与曲库"
                    else "MP3 文件与曲库已更新；系统媒体库索引稍后完成"
                )
            }.onFailure { message("${it.message ?: "标签写入失败"}；曲库保留原标签") }
            _editingTags.value = false
            pendingTagEdit = null
        }
    }

    override fun onCleared() {
        controller?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        super.onCleared()
    }

    private companion object {
        const val KEY_THEME_MODE = "theme_mode"
    }
}
