-- Run from the repo root: /opt/homebrew/bin/lua app/src/test/lua/rename_spec.lua
-- ForeverywhereTouch -> ForeverGo: Core adopts the old SavedVariables once and keeps a non-empty new table.
dofile("app/src/test/lua/guard.lua")
local DIR = "app/src/main/assets/wow/addons/ForeverGo/"

local function newFrame()
	local f = { attrs = {} }
	function f:SetScript() end
	function f:RegisterEvent() end
	function f:SetAttribute(k, v) self.attrs[k] = v end
	function f:SetShown() end
	return f
end
function CreateFrame() return newFrame() end
function InCombatLockdown() return false end
UIParent = newFrame()
UIParent.GetHeight = function() return 768 end
UIParent.GetWidth = function() return 1664 end
function print() end

local function boot()
	local ns = {}
	ForeverGoAppSettings = nil
	assert(loadfile("app/src/test/lua/Settings.lua"))("ForeverGo", ns)
	assert(loadfile(DIR .. "Core.lua"))("ForeverGo", ns)
	ns.Fire("ADDON_LOADED", "ForeverGo")
	return ns
end

-- Old tables only: adopted, old globals dropped.
ForeverGoDB, ForeverGoCharDB = nil, nil
ForeverywhereTouchDB = { keys = { stamp = 3 }, overrides = { stamp = 0, values = { dim = false } } }
ForeverywhereTouchCharDB = { layout = { wheel = { point = "BOTTOMRIGHT", x = 1, y = 2 } }, quick = { n = 4 }, quickSeed = 1 }
local ns = boot()
assert(ForeverGoDB.keys.stamp == 3 and ns.db == ForeverGoDB, "account table adopted")
assert(ForeverGoCharDB.layout.wheel.x == 1 and ForeverGoCharDB.quick.n == 4, "character table adopted with its quick buttons")
assert(ForeverywhereTouchDB == nil and ForeverywhereTouchCharDB == nil, "old globals dropped")
assert(ForeverGoUI == ns, "ForeverGoUI global")

-- Both present: the new table wins, the old one is still dropped.
ForeverGoDB = { keys = { stamp = 9 } }
ForeverGoCharDB = { layout = {}, quick = { n = 1 }, quickSeed = 1 }
ForeverywhereTouchDB = { keys = { stamp = 3 } }
ForeverywhereTouchCharDB = { quick = { n = 4 } }
boot()
assert(ForeverGoDB.keys.stamp == 9 and ForeverGoCharDB.quick.n == 1, "new tables kept")
assert(ForeverywhereTouchDB == nil and ForeverywhereTouchCharDB == nil)

-- Empty new table (the client's default) still adopts the old one.
ForeverGoDB, ForeverywhereTouchDB = {}, { keys = { stamp = 5 } }
boot()
assert(ForeverGoDB.keys.stamp == 5, "empty new table replaced")

-- Fresh install: nothing saved anywhere.
ForeverGoDB, ForeverGoCharDB, ForeverywhereTouchDB, ForeverywhereTouchCharDB = nil, nil, nil, nil
boot()
assert(type(ForeverGoDB) == "table" and type(ForeverGoCharDB) == "table" and ForeverGoDB.v == 1)

-- The rendered Settings.lua uses the new name; the pre-rename name no longer starts anything.
assert(boot().app.stamp ~= nil and ForeverGoAppSettings ~= nil, "Settings.lua sets ForeverGoAppSettings")
ForeverGoAppSettings, ForeverywhereTouchAppSettings = nil, { stamp = 42 }
local old = {}
assert(loadfile(DIR .. "Core.lua"))("ForeverGo", old)
assert(old.app == nil and old.Fire == nil, "old app settings name: inert")
ForeverywhereTouchAppSettings = nil

print("rename_spec ok")
