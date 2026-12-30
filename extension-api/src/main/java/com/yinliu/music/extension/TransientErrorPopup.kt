package com.yinliu.music.extension

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Timing rules shared by the app and private extensions; kept pure for JVM tests. */
object TransientErrorTiming {
    const val ENTER_FADE_MS = 220
    const val EXIT_FADE_MS = 550
    const val HOLD_BASE_MS = 3_200L
    const val HOLD_PER_CHAR_MS = 28L
    const val HOLD_MAX_MS = 6_800L

    fun holdMillis(message: String): Long {
        val chars = message.trim().length.coerceIn(1, 500).toLong()
        return (HOLD_BASE_MS + chars * HOLD_PER_CHAR_MS).coerceAtMost(HOLD_MAX_MS)
    }
}

/**
 * Non-blocking error popup: fades in, stays long enough to read, fades out completely,
 * then asks the owner to clear the error. A new message cancels the previous timer.
 */
@Composable
fun TransientErrorPopup(
    message: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var visible by remember { mutableStateOf(false) }
    val dismiss by rememberUpdatedState(onDismiss)
    LaunchedEffect(message) {
        if (message.isNullOrBlank()) {
            visible = false
            return@LaunchedEffect
        }
        visible = true
        delay(TransientErrorTiming.holdMillis(message))
        visible = false
        delay(TransientErrorTiming.EXIT_FADE_MS.toLong())
        dismiss()
    }
    AnimatedVisibility(
        visible = visible && !message.isNullOrBlank(),
        modifier = modifier,
        enter = fadeIn(tween(TransientErrorTiming.ENTER_FADE_MS)),
        exit = fadeOut(tween(TransientErrorTiming.EXIT_FADE_MS))
    ) {
        val text = message.orEmpty()
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.38f)),
            shadowElevation = 12.dp,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }
        ) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                ) {
                    Text("!", Modifier.padding(horizontal = 10.dp, vertical = 4.dp), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("操作没有完成", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    Text(text, fontSize = 13.sp, lineHeight = 19.sp)
                }
            }
        }
    }
}
