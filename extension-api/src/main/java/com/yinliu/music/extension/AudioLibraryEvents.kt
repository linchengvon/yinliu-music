package com.yinliu.music.extension

import android.net.Uri
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Neutral bridge from a compile-time extension to the shared library.
 *
 * A null URI asks the host to refresh its normal device scan. A non-null URI asks it to
 * rescan a Storage Access Framework tree that the extension has just written to.
 */
object AudioLibraryEvents {
    private val _imports = MutableSharedFlow<Uri?>(extraBufferCapacity = 8)
    val imports: SharedFlow<Uri?> = _imports.asSharedFlow()

    fun notifyImported(treeUri: Uri? = null) {
        _imports.tryEmit(treeUri)
    }
}
