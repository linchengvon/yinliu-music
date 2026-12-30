package com.yinliu.music.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.yinliu.music.MainViewModel
import com.yinliu.music.UiEvent
import com.yinliu.music.data.PlaylistSummary
import com.yinliu.music.data.QueueRow
import com.yinliu.music.data.SongEntity
import com.yinliu.music.ui.theme.WoleAtmosphere
import kotlinx.coroutines.launch

@Composable
fun MusicApp(vm: MainViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val songs by vm.songs.collectAsState()
    val playlists by vm.playlists.collectAsState()
    val history by vm.history.collectAsState()
    val player by vm.player.collectAsState()
    val queue by vm.queue.collectAsState()
    val activePlaylistId by vm.activePlaylistId.collectAsState()
    val currentRow: QueueRow? = remember(queue, player.currentItemId) { queue.firstOrNull { it.id == player.currentItemId } }

    val audioPermission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[audioPermission] == true) vm.scanDevice()
        else scope.launch { snackbar.showSnackbar("尚未获得音频读取权限。你仍可用「导入文件夹」选择音乐目录。") }
    }
    val requestScan: () -> Unit = {
        if (ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED) vm.scanDevice()
        else {
            val permissions = mutableListOf(audioPermission)
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                permissions += Manifest.permission.POST_NOTIFICATIONS
            }
            permissionLauncher.launch(permissions.toTypedArray())
        }
    }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }.recoverCatching {
                // Some read-only providers grant read access only; browsing still works.
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            vm.importTree(uri)
        }
    }
    val writeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        vm.onWritePermissionResult(result.resultCode == Activity.RESULT_OK)
    }
    // 启动只恢复已有本地数据；扫描必须由用户点击“刷新媒体库”显式触发，
    // 避免每次启动都遍历 MediaStore。系统扫描不到的内容可用“导入文件夹”手选目录。
    LaunchedEffect(vm) {
        vm.events.collect { event ->
            when (event) {
                is UiEvent.Message -> snackbar.showSnackbar(event.text)
                is UiEvent.LaunchWritePermission -> runCatching {
                    writeLauncher.launch(IntentSenderRequest.Builder(event.sender).build())
                }.onFailure {
                    vm.onWritePermissionResult(false)
                    snackbar.showSnackbar("启动系统写入授权失败：${it.message}")
                }
            }
        }
    }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedPlaylistId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showStats by rememberSaveable { mutableStateOf(false) }
    var showMetadata by rememberSaveable { mutableStateOf(false) }
    var showCreate by remember { mutableStateOf(false) }
    var addSongsToPlaylistId by remember { mutableStateOf<Long?>(null) }
    var addTargetUri by remember { mutableStateOf<String?>(null) }
    var editTargetUri by remember { mutableStateOf<String?>(null) }
    var showClearHistory by remember { mutableStateOf(false) }

    // 播放页、歌单详情是本地的两层页面；系统返回键/手势先逐层收起，而不是直接退出应用。
    BackHandler(enabled = showPlayer || selectedPlaylistId != null || showSettings || showStats || showMetadata) {
        when {
            showPlayer -> showPlayer = false
            selectedPlaylistId != null -> selectedPlaylistId = null
            showMetadata -> showMetadata = false
            showStats -> showStats = false
            showSettings -> showSettings = false
        }
    }

    val fullScreen = showSettings || showStats || showMetadata
    val colors = MaterialTheme.colorScheme
    WoleAtmosphere(
        modifier = Modifier.fillMaxSize(),
        starCount = 34,
        noteCount = 5,
        intensity = if (showPlayer || selectedPlaylistId != null || showSettings || showStats || showMetadata) 0.72f else 0.9f,
    ) {
    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            // 透明容器不会自动推导出内容色；不显式提供时 Material 会回退到黑色文字与图标。
            contentColor = MaterialTheme.colorScheme.onBackground,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                // navigationBarsPadding 只在这里消费一次，让背景一直铺到系统导航栏后方。
                // 否则三键导航栏会露出浅色底，或反过来盖住迷你播放器最后一行信息。
                val bottomBarColor = when {
                    selectedPlaylistId == null && !fullScreen -> colors.surface
                    currentRow != null -> colors.surfaceContainerHigh
                    else -> colors.background
                }
                Column(Modifier.fillMaxWidth().background(bottomBarColor).navigationBarsPadding()) {
                    if (currentRow != null) MiniPlayer(currentRow, player, onOpen = { showPlayer = true }, onToggle = { vm.togglePlayPause() })
                    if (selectedPlaylistId == null && !fullScreen) {
                        NavigationBar(containerColor = colors.surface, contentColor = colors.onSurface, tonalElevation = 0.dp, windowInsets = WindowInsets(0, 0, 0, 0)) {
                            val items = listOf("首页" to Icons.Rounded.Home, "歌单" to Icons.AutoMirrored.Rounded.PlaylistPlay, "曲库" to Icons.Rounded.LibraryMusic, "历史" to Icons.Rounded.History)
                            items.forEachIndexed { index, (label, icon) ->
                                NavigationBarItem(
                                    selected = selectedTab == index,
                                    onClick = { selectedTab = index },
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label, fontSize = 11.sp) },
                                    colors = NavigationBarItemDefaults.colors(selectedIconColor = colors.primary, selectedTextColor = colors.primary, indicatorColor = colors.primary.copy(alpha = 0.15f), unselectedIconColor = colors.onSurfaceVariant, unselectedTextColor = colors.onSurfaceVariant)
                                )
                            }
                        }
                    }
                }
            }
        ) { inner ->
            Box(Modifier.fillMaxSize().padding(inner)) {
                val openPlaylist: (Long) -> Unit = { selectedPlaylistId = it }
                val importFolder: () -> Unit = { folderLauncher.launch(null) }
                if (showSettings) {
                    SettingsScreen(vm, onBack = { showSettings = false }, onOpenStats = { showSettings = false; showStats = true })
                } else if (showMetadata) {
                    MetadataScreen(vm, songs, onBack = { showMetadata = false })
                } else if (showStats) {
                    StatsScreen(vm, onBack = { showStats = false }, onOpenAiSettings = { showStats = false; showSettings = true })
                } else if (selectedPlaylistId != null) {
                    PlaylistDetailScreen(vm, selectedPlaylistId!!, onBack = { selectedPlaylistId = null }, onOpenPlayer = { showPlayer = true })
                } else when (selectedTab) {
                    0 -> HomeScreen(vm, songs, playlists, currentRow, player, vm.extensions, onScan = requestScan, onImport = importFolder, onOpenPlayer = { showPlayer = true }, onOpenPlaylists = { selectedTab = 1 }, onOpenPlaylist = openPlaylist, onCreatePlaylist = { showCreate = true }, onOpenMetadata = { showMetadata = true }, onOpenSettings = { showSettings = true }, onOpenStats = { showStats = true })
                    1 -> PlaylistsScreen(playlists, activePlaylistId, player.currentItemId, onCreate = { showCreate = true }, onOpen = openPlaylist)
                    2 -> LibraryScreen(vm, onScan = requestScan, onImport = importFolder, onAddToPlaylist = { addTargetUri = it.uri }, onEditTags = { editTargetUri = it.uri })
                    3 -> HistoryScreen(vm, onClear = { showClearHistory = true })
                }
            }
        }
        if (showPlayer && currentRow != null) {
            PlayerScreen(
                vm = vm,
                currentRow = currentRow,
                onBack = { showPlayer = false },
                onEditTags = { editTargetUri = it.uri },
                onAddSongs = { addSongsToPlaylistId = currentRow.item.playlistId }
            )
        } else if (showPlayer && currentRow == null) {
            LaunchedEffect(Unit) { showPlayer = false }
        }
        MusicErrorHost(vm)
        vm.extensions.forEach { extension -> extension.AppOverlay() }
    }
    }

    if (showCreate) {
        TextInputDialog(title = "新建歌单", confirmLabel = "创建", onDismiss = { showCreate = false }, onConfirm = { vm.createPlaylist(it); showCreate = false })
    }
    val addSongsPlaylist = playlists.firstOrNull { it.playlist.id == addSongsToPlaylistId }
    if (addSongsPlaylist != null) {
        AddSongsDialog(
            vm = vm,
            playlistId = addSongsPlaylist.playlist.id,
            playlistName = addSongsPlaylist.playlist.name,
            onDismiss = { addSongsToPlaylistId = null }
        )
    }
    val addTarget = songs.firstOrNull { it.uri == addTargetUri }
    if (addTarget != null) {
        AddToPlaylistDialog(song = addTarget, playlists = playlists, onDismiss = { addTargetUri = null }, onPick = { pid -> vm.addToPlaylist(pid, addTarget.uri); addTargetUri = null })
    }
    val editTarget = songs.firstOrNull { it.uri == editTargetUri }
    if (editTarget != null) {
        EditTagsDialog(song = editTarget, onDismiss = { editTargetUri = null }, onSave = { title, artist, album -> vm.requestTagEdit(editTarget.uri, title, artist, album); editTargetUri = null })
    }
    if (showClearHistory) {
        AlertDialog(
            onDismissRequest = { showClearHistory = false },
            title = { Text("清空全部播放历史？") },
            text = { Text("共 ${history.size} 条记录。清空后不可恢复，也不影响歌单与本地 MP3 文件；已生成的分析报告永久保留，统计中的月记与年记会随历史清空。") },
            confirmButton = { TextButton(onClick = { vm.clearHistory(); showClearHistory = false }) { Text("清空", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { showClearHistory = false }) { Text("取消") } }
        )
    }
}

@Composable
private fun MiniPlayer(row: QueueRow, player: com.yinliu.music.PlayerUi, onOpen: () -> Unit, onToggle: () -> Unit) {
    val fraction = if (player.durationMs > 0) (player.positionMs.toFloat() / player.durationMs).coerceIn(0f, 1f) else 0f
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().background(colors.surfaceContainerHigh).clickable(onClick = onOpen)) {
        Box(Modifier.fillMaxWidth().height(2.dp).background(MaterialTheme.colorScheme.surfaceVariant)) {
            Box(Modifier.fillMaxWidth(fraction).height(2.dp).background(colors.primary))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Artwork(row.song.artworkUri, row.song.uri, 44.dp, corner = 12.dp)
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(row.song.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (player.isPlaying) colors.primary else colors.onSurface)
                Text("${row.song.artist} · 队列第 ${row.occurrence} 项" + if (player.shuffleEnabled) " · 随机" else "", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onToggle, modifier = Modifier.size(46.dp)) {
                Icon(
                    if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (player.isPlaying) "暂停播放" else "继续播放",
                    tint = colors.primary,
                    modifier = Modifier.size(25.dp)
                )
            }
        }
    }
}

@Composable
private fun AddToPlaylistDialog(song: SongEntity, playlists: List<PlaylistSummary>, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加到歌单", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text("「${song.title}」会作为新的出现项追加到末尾，歌单里已有的同一首歌不会被覆盖。", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                if (playlists.isEmpty()) Text("还没有歌单，请先新建一个。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                else Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    playlists.forEach { summary ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onPick(summary.playlist.id) }.padding(horizontal = 8.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(summary.playlist.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(formatPlaylistMeta(summary.count, summary.totalDurationMs), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = "加入 ${summary.playlist.name}", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}

@Composable
private fun EditTagsDialog(song: SongEntity, onDismiss: () -> Unit, onSave: (String, String, String) -> Unit) {
    var title by remember(song.uri) { mutableStateOf(song.title) }
    var artist by remember(song.uri) { mutableStateOf(song.artist) }
    var album by remember(song.uri) { mutableStateOf(song.album) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑 MP3 标签", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("写回原文件：ID3v2.3 标题 / 歌手 / 专辑。先在缓存生成并通过回读校验，再替换原文件；发布失败时恢复原字节并校验，成功后刷新媒体库与曲库。", fontSize = 12.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(title, { title = it }, label = { Text("标题（必填）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(artist, { artist = it }, label = { Text("歌手（留空记为未知歌手）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(album, { album = it }, label = { Text("专辑（留空记为未知专辑）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text("文件夹导入的文档可能在授权目录外；若无法写入，MP3 与原标签保持不变。", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = { if (title.isNotBlank()) onSave(title, artist, album) }, enabled = title.isNotBlank()) { Text("保存到文件") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
