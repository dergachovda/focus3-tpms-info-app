package io.github.dergachovda.focus3tpms.update

import android.content.Context

object AppUpdaterProvider {
    fun create(context: Context): AppUpdater = GithubAppUpdater(context.applicationContext)
}
