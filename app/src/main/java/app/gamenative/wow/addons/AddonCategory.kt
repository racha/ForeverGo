package app.gamenative.wow.addons

/**
 * One category list for every addon source. CurseForge and the GitHub catalog name their
 * categories differently, so their names are mapped
 * onto these by keyword. Order is the order shown in the browser.
 */
enum class AddonCategory(val label: String, keywords: List<String>) {
    QUESTS("Quests & leveling", listOf("quest", "leveling", "character advancement")),
    MAP("Map & navigation", listOf("map", "coords", "compass", "minimap")),
    RAIDS("Raids & bosses", listOf("raid(?! frame)", "boss", "encounter", "dungeon")),
    COMBAT("Combat & meters", listOf("combat", "damage", "dps", "healer", "tank", "threat")),
    UNIT_FRAMES("Unit frames", listOf("unit", "raid frame", "ouf", "nui")),
    ACTION_BARS("Action bars", listOf("action bar")),
    BUFFS("Buffs & cooldowns", listOf("buff", "debuff", "cooldown", "casting bar", "spell")),
    BAGS("Bags & inventory", listOf("bag", "inventory", "bank")),
    AUCTION("Auction & gold", listOf("auction", "vendor", "economy", "gold")),
    PROFESSIONS(
        "Professions",
        listOf(
            "profession", "tradeskill", "alchemy", "blacksmith", "cooking", "enchanting", "engineering", "first aid",
            "fishing", "herbalism", "leatherworking", "mining", "skinning", "tailoring", "jewelcrafting", "inscription",
        ),
    ),
    CHAT("Chat & social", listOf("chat", "communication", "guild", "group", "friends", "mail")),
    TOOLTIPS("Tooltips", listOf("tooltip")),
    INTERFACE("Interface & media", listOf("graphic ui", "ui media", "hud", "artwork", "suite", "skin", "titan panel", "data broker", "fubar", "info bar")),
    CLASS("Class", listOf("class\\b", "druid", "hunter", "mage", "paladin", "priest", "rogue", "shaman", "warlock", "warrior", "death knight", "monk")),
    PVP("PvP", listOf("pvp", "arena", "battleground")),
    PETS("Mounts & pets", listOf("mount", "pet", "companion")),
    LIBRARIES("Libraries", listOf("librar", "ace", "developer", "development")),
    OTHER("Other", listOf("miscellaneous", "other", "roleplay", "music", "mini game", "minigame", "data mods", "plug-ins", "plugins")),
    ;

    private val patterns = keywords.map { Regex("\\b$it") }

    companion object {
        /**
         * Keywords match at the start of a word ("librar" matches "Libraries", "ace" doesn't match
         * "Interface"); a trailing `\b` makes one a whole word, so "Classic - General", a game-version
         * folder rather than a topic, isn't "Class". The first match wins, so CurseForge's "Skinning" is a
         * profession, not an interface skin, and its "Raid Frames" are unit frames, not raid addons.
         */
        fun fromName(name: String): AddonCategory? {
            val lower = name.lowercase()
            return entries.firstOrNull { category -> category.patterns.any { it.containsMatchIn(lower) } }
        }
    }
}
