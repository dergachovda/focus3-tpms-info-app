package io.github.dergachovda.focus3tpms.update

import android.content.Context

object AppUpdaterProvider {
    @Suppress("UNUSED_PARAMETER")
    fun create(context: Context): AppUpdater = NoOpAppUpdater
}
