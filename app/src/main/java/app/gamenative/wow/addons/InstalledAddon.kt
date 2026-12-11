package app.gamenative.wow.addons

import app.gamenative.wow.touch.TouchSpec
import kotlinx.serialization.Serializable

/** Where an addon came from: a provider id (see `ProviderIds`) plus that provider's project and file ids. */
@Serializable
data class SourceRef(val provider: String, val projectId: String, val fileId: String? = null)

/** A CurseForge project proposed for an unlinked addon. */
@Serializable
data class LinkSuggestion(val projectId: String, val name: String, val author: String)

/** One logical addon in `Interface/AddOns`, which may span several folders. */
@Serializable
data class InstalledAddon(
    val id: String,
    val name: String,
    val folders: List<String>,
    val version: String?,
    val flavor: AddonFlavor,
    val source: SourceRef?,
    val installedAt: Long,
    /** The CurseForge project searched for by name was proposed (or none fit); it isn't searched again. See [AddonLinker]. */
    val linkTried: Boolean = false,
    /** The best CurseForge candidate for an unlinked addon, offered to the player; never applied without a tap. */
    val suggestion: LinkSuggestion? = null,
    /** The player turned the suggestion down; none is made again. */
    val dismissed: Boolean = false,
    /** The app's ForeverGo addon. Shown as built-in; not removed or replaced. */
    val bundled: Boolean = false,
) {
    val linked: Boolean get() = source?.provider == ProviderIds.CURSEFORGE || source?.provider == ProviderIds.GITHUB
}

/** Folders TouchAddonInstaller writes (`TouchSpec.ADDON_FOLDERS`), by exact name: a player's own `ForeverGo_Plugin` is theirs. Compared without case. */
internal fun isBundledAddonFolder(name: String) = TouchSpec.ADDON_FOLDERS.any { it.equals(name, ignoreCase = true) }

/** Provider ids used in [SourceRef.provider] and `AddonProvider.id`. */
object ProviderIds {
    const val CURSEFORGE = "curseforge"
    const val GITHUB = "github"

    /** A direct zip URL installed via "Install from URL"; `projectId` is the URL. */
    const val URL = "url"

    /** An addon found on disk with no known source; `projectId` is its main folder. */
    const val LOCAL = "local"
}
