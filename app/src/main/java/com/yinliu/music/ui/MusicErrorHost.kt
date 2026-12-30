package com.yinliu.music.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yinliu.music.MainViewModel
import com.yinliu.music.extension.TransientErrorPopup

/**
 * One non-blocking top popup for the app's core pages. Errors fade away on their own instead
 * of remaining as permanent inline cards; success hints and existing reports are untouched.
 */
@Composable
fun MusicErrorHost(vm: MainViewModel) {
    val aiError by vm.aiError.collectAsState()
    val reportError by vm.reportError.collectAsState()
    val metadataError by vm.metadataUi.collectAsState()
    val current = metadataError.error ?: reportError ?: aiError
    val dismiss: () -> Unit = when {
        metadataError.error != null -> vm::clearMetadataError
        reportError != null -> vm::clearReportError
        else -> vm::clearAiError
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        TransientErrorPopup(
            message = current,
            onDismiss = dismiss,
            modifier = Modifier.statusBarsPadding().padding(top = 12.dp)
        )
    }
}
