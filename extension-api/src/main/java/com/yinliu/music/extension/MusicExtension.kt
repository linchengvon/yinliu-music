package com.yinliu.music.extension

import androidx.compose.runtime.Composable

/**
 * Optional feature supplied to the shared music host at compile time.
 *
 * The public build has no extension on its classpath, so its home screen renders nothing
 * for the extension slot. Extensions own their UI, dependencies and permissions.
 */
interface MusicExtension {
    val id: String

    /** Renders this feature's own section inside the host's scrolling home column. */
    @Composable
    fun HomeEntry()

    /** Optional private feature preferences. The public build has no extensions, so nothing renders. */
    @Composable
    fun SettingsSection() {}

    /** Optional host-level overlay, rendered above every page for transient feedback. */
    @Composable
    fun AppOverlay() {}
}
