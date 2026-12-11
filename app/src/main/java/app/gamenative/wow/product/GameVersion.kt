package app.gamenative.wow.product

/**
 * WoW versions by the [products] that count as each. The launcher only runs WoW Forever; the others
 * stay so an older install, a shared `.build.info` and the addon flavor/TOC rules still resolve.
 */
enum class GameVersion(val key: String, val displayName: String, val products: List<WowProduct>, val defaultFolder: String) {
    FOREVER("forever", "WoW Forever", listOf(WowProduct.FOREVER, WowProduct.BETA), "WoW Forever"),
    CLASSIC_ERA("classic_era", "Classic Era", listOf(WowProduct.CLASSIC_ERA), "World of Warcraft"),
    ANNIVERSARY("anniversary", "Burning Crusade Anniversary", listOf(WowProduct.ANNIVERSARY), "World of Warcraft"),
    MISTS("mists", "Mists of Pandaria Classic", listOf(WowProduct.MISTS), "World of Warcraft"),
    RETAIL("retail", "Retail", listOf(WowProduct.RETAIL), "World of Warcraft"),
    ;

    companion object {
        fun of(product: WowProduct): GameVersion = entries.first { product in it.products }
    }
}
