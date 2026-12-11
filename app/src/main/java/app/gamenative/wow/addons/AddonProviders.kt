package app.gamenative.wow.addons

import okhttp3.OkHttpClient

import app.gamenative.utils.Net
import app.gamenative.wow.addons.provider.AddonProvider
import app.gamenative.wow.addons.provider.GitHubProvider
import app.gamenative.wow.addons.provider.CurseForgeProvider

/** CurseForge when [apiKey] is set (direct), else when [proxy] is an https base. Otherwise GitHub only. */
internal fun addonProviders(apiKey: String, proxy: String, target: AddonTarget, http: OkHttpClient = Net.http): List<AddonProvider> {
    val github = GitHubProvider(http = http, target = target)
    if (apiKey.isNotBlank()) return listOf(CurseForgeProvider(apiKey, http, target = target), github)
    if (proxy.startsWith("https://")) return listOf(CurseForgeProvider("", http, apiBase = proxy, proxy = true, target = target), github)
    return listOf(github)
}
