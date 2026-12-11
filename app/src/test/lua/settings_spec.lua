-- Run from the repo root: /opt/homebrew/bin/lua app/src/test/lua/settings_spec.lua
-- Core settings: v3 fallback, v4 app/addon/shared ownership, last change wins (tie to the app), one-time import, dirty flag.
dofile("app/src/test/lua/guard.lua")
local DIR = "app/src/main/assets/wow/addons/ForeverGo/"
local TOUCH = "app/src/main/assets/wow/addons/ForeverGo_Touch/"

local function newFrame()
	local f = {}
	function f:SetScript() end
	function f:RegisterEvent() end
	function f:SetAttribute() end
	function f:SetShown() end
	return f
end
function CreateFrame() return newFrame() end
function InCombatLockdown() return false end
UIParent = newFrame()
UIParent.GetHeight = function() return 768 end
UIParent.GetWidth = function() return 1664 end
function print() end
local now = 1000
function time() return now end

local function boot(app, db, char)
	local ns = {}
	if app then app.heartbeat = now end
	ForeverGoAppSettings, ForeverywhereTouchAppSettings, ForeverywhereTouchDB, ForeverywhereTouchCharDB = app, nil, nil, nil
	ForeverGoDB, ForeverGoCharDB = db, char
	assert(loadfile(DIR .. "Core.lua"))("ForeverGo", ns)
	-- ns.Element and ns.SetPlace are ForeverGo_Touch's (TouchCore.lua).
	assert(loadfile(TOUCH .. "TouchCore.lua"))()
	ns.Fire("ADDON_LOADED", "ForeverGo")
	return ns
end

-- v3 (older app): the stamp-bound override, then app values, then defaults; Set works on any key.
local ns = boot({ v = 3, stamp = 7, touch = true, values = { dim = false, wheel = false } }, { overrides = { stamp = 7, values = { dockLeft = false } } })
assert(ns.Get("dockLeft") == false and ns.Get("dim") == false and ns.Get("wheel") == false and ns.Get("bags") == true, "v3 override > values > default")
assert(ns.Set("touch", false) == true and ns.Get("touch") == false, "v3 Set overrides any key")
assert(ForeverGoDB.overrides.stamp == 7, "v3 keeps the stamp-bound overrides")
ns = boot({ v = 3, stamp = 8, values = { dim = false } }, ForeverGoDB)
assert(ns.Get("dockLeft") == true and ns.Get("touch") == true, "v3 stamp change drops overrides")
assert(boot({ stamp = 1, values = { dim = false } }).Get("dim") == false, "no v reads as v3")

-- v4: app keys from appValues only, Set refused.
local app = {
	v = 4, stamp = 9, touch = true,
	appValues = { addonUi = true, stick = false },
	shared = { wheel = { v = false, at = 500 }, autoLoot = { v = false, at = 0 } },
	defaults = { windowScale = 1.2 },
}
ns = boot(app, { settings = { values = { touch = false, addonUi = false }, at = {} } })
assert(ns.Get("touch") == true and ns.Get("addonUi") == true and ns.Get("stick") == false, "app keys ignore saved values")
assert(ns.Set("addonUi", false) == false and ns.Get("addonUi") == true and ns.IsDirty() == false, "app key Set refused")

-- Addon keys: saved > app defaults > DEFAULTS; Set persists and marks dirty.
assert(ns.Get("windowScale") == 1.2 and ns.Get("dim") == true, "addon key falls back to app defaults then DEFAULTS")
assert(ns.Set("windowScale", 1.5) == true and ns.Get("windowScale") == 1.5, "addon Set wins over app default")
assert(ForeverGoDB.settings.values.windowScale == 1.5 and ForeverGoDB.settings.at.windowScale == now)
assert(ns.IsDirty() == true, "Set marks dirty")

-- Shared keys: newer at wins either way, a tie goes to the app.
assert(ns.Get("wheel") == false and ns.Get("autoLoot") == false, "app shared value with nothing saved")
now = 600
ns.Set("wheel", true)
assert(ns.Get("wheel") == true, "in-game change newer than the app's")
ForeverGoDB.settings.at.wheel = 500
assert(ns.Get("wheel") == false, "tie goes to the app")
ForeverGoDB.settings.at.wheel = 400
assert(ns.Get("wheel") == false, "newer app change wins")
assert(ns.Get("castOnDown") == false, "shared key absent on both sides uses DEFAULTS")

-- Load clears dirty; the stamp no longer gates v4 values.
app.stamp = 10
ns = boot(app, ForeverGoDB)
assert(ns.IsDirty() == false and ns.Get("windowScale") == 1.5, "reload clears dirty, values survive a stamp change")

-- Import once: app's old prefs, still-valid overrides on top (stamped), app keys skipped, overrides dropped.
now = 2000
app.import = { dockLeft = false, dim = false }
ns = boot(app, { overrides = { stamp = 10, values = { dim = true, bags = false, touch = false } } })
local s = ForeverGoDB.settings
assert(ns.Get("dockLeft") == false and ns.Get("dim") == true and ns.Get("bags") == false, "import then overrides")
assert(s.at.bags == 2000 and s.at.dockLeft == nil and s.values.touch == nil, "overrides stamped, app keys skipped")
assert(s.imported == true and ForeverGoDB.overrides == nil, "import marked, overrides dropped")
ns.Set("dockLeft", true)
ns = boot(app, ForeverGoDB)
assert(ns.Get("dockLeft") == true, "import runs only once")
app.import = { bags = true }
ns = boot(app, { overrides = { stamp = 3, values = { dim = false } } })
assert(ns.Get("dim") == true and ns.Get("bags") == true, "stale overrides are not imported")

-- Per-character tables keep the wheel geometry.
boot(app, ForeverGoDB, { wheel = { inner = { n = 4 } } })
assert(ForeverGoCharDB.wheel.inner.n == 4, "CharDB.wheel kept")

-- .49 phone file (chardb_49_fixture.lua): quick buttons, their places and a Buffs move made in-session were never on disk,
-- because only settings marked the data dirty and the app kills the game without a reload when nothing is dirty. Every
-- change to saved places must mark it; putting back the same place must not (no reload after an untouched Edit Mode).
dofile("app/src/test/lua/chardb_49_fixture.lua")
ns = boot(app, ForeverGoDB, ForeverGoCharDB)
assert(ns.char.quick.n == 0 and ns.char.layout.wheel and not ns.IsDirty(), "fixture loads clean")
ns.Element({ id = "wheel", default = { point = "BOTTOMRIGHT", x = 0, y = 0, scale = 1, visible = true } })
ns.Element({ id = "quick:1", default = { point = "BOTTOMRIGHT", x = 218, y = 16, scale = 1, visible = true } })
ns.SetPlace("wheel", { point = "BOTTOMRIGHT", x = 0, y = 0, scale = 1, visible = true })
assert(not ns.IsDirty(), "the same place again: still clean")
ns.SetPlace("quick:1", { point = "BOTTOMRIGHT", x = 300, y = 40, scale = 1, visible = true })
assert(ns.IsDirty() and ns.char.layout["quick:1"].x == 300 and ns.char.layout.wheel.point == "BOTTOMRIGHT", "a moved place marks dirty, others stay")

print("settings_spec ok")
