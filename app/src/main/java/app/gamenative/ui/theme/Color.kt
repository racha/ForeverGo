package app.gamenative.ui.theme

import androidx.compose.ui.graphics.Color

// Foreverywhere: upstream tokens remapped to the ForeverGo palette (see wow/ui/theme/ForeverywhereTheme.kt)
/**
 * Raw color primitives for the Pluvia app.
 * These are the base colors used to construct theme palettes.
 */

// Brand
val PluviaPrimary = Color(0xFFC6AF8D)
val PluviaSeed = Color(0x284561FF)

// Backgrounds
val PluviaBackground = Color(0xFF101C25)
val PluviaSurface = Color(0xFF0B151C)
val PluviaSurfaceElevated = Color(0xFF1C2D39)
val PluviaCard = Color(0xFF0B151C)

// Foregrounds
val PluviaForeground = Color(0xFFFFF2DF)
val PluviaForegroundMuted = Color(0xFFBDB09C)

// Secondary
val PluviaSecondary = Color(0xFF1C2D39)

// Accents
val PluviaCyan = Color(0xFFD9C4A3)
val PluviaPurple = Color(0xFFC6AF8D)
val PluviaPink = Color(0xFFC6AF8D)

// Semantic
val PluviaSuccess = Color(0xFF6CC28F)
val PluviaWarning = Color(0xFFE8A43C)
val PluviaDanger = Color(0xFFE8806C)
val PluviaDestructive = Color(0xFF7F1D1D)

// Border
val PluviaBorder = Color(0xFF263845)

// Status - Installed/Download states
val StatusInstalled = Color(0xFF4CAF50)
val StatusDownloading = Color(0xFF00BCD4)
val StatusAvailable = Color(0xFF2196F3)
val StatusAway = Color(0xFFFF9800)
val StatusOffline = Color(0xFF9E9E9E)

// Friend states
val FriendOnline = Color(0xFF6DCFF6)
val FriendOffline = Color(0xFF7A7A7A)
val FriendInGame = Color(0xFF90BA3C)
val FriendAwayOrSnooze = Color(0x806DCFF6)
val FriendInGameAwayOrSnooze = Color(0x8090BA3C)
val FriendBlocked = Color(0xFF983D3D)

// WoW Forever
val WowBackgroundGradient = listOf(Color(0xFF101C25), Color(0xFF101C25)) // flat: Foreverywhere has no gradients
val WowGold = Color(0xFFC6AF8D)
val WowBronze = Color(0xFFC6AF8D)
val WowMuted = Color(0xFFBDB09C)
val WowSubtle = Color(0xFFBDB09C)
val WowError = Color(0xFFE8925A)

// Compatibility
val CompatibilityGood = Color(0xFF4CAF50)
val CompatibilityGoodBg = Color(0xFF1B5E20)
val CompatibilityPartial = Color(0xFF8BC34A)
val CompatibilityPartialBg = Color(0xFF33691E)
val CompatibilityUnknown = Color(0xFF9E9E9E)
val CompatibilityUnknownBg = Color(0xFF424242)
val CompatibilityBad = Color(0xFFEF5350)
val CompatibilityBadBg = Color(0xFFB71C1C)
