package app.gamenative.wow.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import app.gamenative.BuildConfig
import timber.log.Timber

object Links {
    const val REPO = "https://github.com/${BuildConfig.GITHUB_REPO}"
    const val BATTLE_NET = "https://account.battle.net/"

    /** Opens [url] in the device's browser. Returns false when nothing can handle it. */
    fun open(context: Context, url: String): Boolean = runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.onFailure { Timber.w(it, "No app to open $url") }.getOrDefault(false)
}
