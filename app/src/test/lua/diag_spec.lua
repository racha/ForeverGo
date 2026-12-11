-- Run from the repo root: lua app/src/test/lua/diag_spec.lua
-- Blocked-action and Edit Mode layout diagnostics. Read-only: C_EditMode.GetLayouts only.
dofile("app/src/test/lua/guard.lua")
local DIR = "app/src/main/assets/wow/addons/ForeverGo/"
local TOUCH = "app/src/main/assets/wow/addons/ForeverGo_Touch/"

local clock, combat, cvars = 5000, false, { InputDeviceInterfaceStyle = "0" }
local calls, boom = {}, false
local SECRET = {}
local layouts = { activeLayout = 3, layouts = { { layoutName = "ForeverGo" }, { layoutName = "ForeverGo Pad" } } }
local presets = { { layoutName = "Modern" }, { layoutName = "Classic" } }

GetServerTime = function() return 1000 end
function time() return clock end
function InCombatLockdown() return combat end
function GetCVar(k) return cvars[k] end
function issecretvalue(v) return rawequal(v, SECRET) end
local said = {}
function print(msg) said[#said + 1] = tostring(msg) end

local function newFrame()
	local f = { attrs = {} }
	function f:SetAttribute(k, v) self.attrs[k] = v end
	function f:SetScript() end
	function f:RegisterEvent() end
	function f:SetShown() end
	function f:GetWidth() return 1664 end
	function f:GetHeight() return 768 end
	return f
end
function CreateFrame() return newFrame() end
UIParent = newFrame()
EditModePresetLayoutManager = { GetCopyOfPresetLayouts = function() return presets end }
C_EditMode = setmetatable({
	GetLayouts = function()
		calls[#calls + 1] = "GetLayouts"
		if boom then error("layouts down") end
		return layouts
	end,
}, {
	__index = function(_, key)
		return function()
			calls[#calls + 1] = key
			error("C_EditMode." .. key)
		end
	end,
})

local ns = {}
assert(loadfile("app/src/test/lua/Settings.lua"))("ForeverGo", ns)
assert(loadfile(DIR .. "Core.lua"))("ForeverGo", ns)
assert(ns.app, "core loaded")
-- The layout diag is ForeverGo_Touch's; the blocked log stays in the core.
assert(loadfile(TOUCH .. "TouchCore.lua"))()
SlashCmdList = {}
assert(loadfile(DIR .. "Options.lua"))("ForeverGo", ns)

local function onlyReads()
	for i = 1, #calls do assert(calls[i] == "GetLayouts", "C_EditMode." .. tostring(calls[i])) end
end

local spyOk = pcall(function() C_EditMode.SaveLayouts() end)
assert(not spyOk and calls[#calls] == "SaveLayouts", "spy sees other C_EditMode calls")
calls[#calls] = nil

ns.Fire("ADDON_LOADED", "ForeverGo")
assert(type(ns.db) == "table" and ns.db.blocked == nil and ns.db.layoutDiag == nil, "no diag rows until an event")

ns.Fire("ADDON_ACTION_BLOCKED", "BadAddOn", "CastSpellByName")
local blocked = ns.db.blocked
assert(#blocked == 1, "blocked recorded")
assert(blocked[1].addon == "BadAddOn" and blocked[1].func == "CastSpellByName", "blocked names")
assert(blocked[1].t == clock and blocked[1].combat == false, "blocked time and combat")
local reads = #calls
ns.Fire("ADDON_ACTION_FORBIDDEN", "Other", "JumpOrAscendStart")
assert(#calls == reads, "blocked events do not read Edit Mode")
assert(blocked[2].addon == "Other" and blocked[2].func == "JumpOrAscendStart", "forbidden recorded")

combat, clock = true, clock + 1
ns.Fire("ADDON_ACTION_BLOCKED", SECRET, SECRET)
assert(blocked[3].addon == "secret" and blocked[3].func == "secret" and blocked[3].combat == true and blocked[3].t == clock, "secret payload")
combat = false

ns.db.blocked = nil
for i = 1, 25 do
	clock = 1000 + i
	ns.Fire("ADDON_ACTION_BLOCKED", "A" .. i, "F" .. i)
end
assert(#ns.db.blocked == 20, "blocked cap")
assert(ns.db.blocked[1].addon == "A6" and ns.db.blocked[20].addon == "A25" and ns.db.blocked[20].func == "F25", "blocked keeps the last 20")
assert(#calls == reads, "cap loop still does not read Edit Mode")

local function lastLayout() return ns.db.layoutDiag[#ns.db.layoutDiag] end

ns.Fire("CVAR_UPDATE", "cameraSmoothStyle")
ns.Fire("CVAR_UPDATE", SECRET)
assert(ns.db.layoutDiag == nil, "other and secret cvars are ignored")
ns.Fire("EDIT_MODE_LAYOUTS_UPDATED")
local row = lastLayout()
assert(row.index == 3 and row.name == "ForeverGo" and row.style == "0", "custom layout " .. tostring(row.name))
assert(row.session == "active" and row.reason == "EDIT_MODE_LAYOUTS_UPDATED" and row.t == clock, "layout reason")
layouts.activeLayout = 2
ns.Fire("EDIT_MODE_LAYOUTS_UPDATED")
row = lastLayout()
assert(row.index == 2 and row.name == "Classic", "preset layout " .. tostring(row.name))

cvars.InputDeviceInterfaceStyle = "1"
ns.Fire("CVAR_UPDATE", "inputdeviceinterfacestyle")
assert(lastLayout().style == "1" and lastLayout().reason == "CVAR_UPDATE", "style cvar")
cvars.InputDeviceInterfaceStyle = SECRET
ns.Fire("CVAR_UPDATE", "InputDeviceInterfaceStyle")
assert(lastLayout().style == "secret", "secret style")
cvars.InputDeviceInterfaceStyle = "0"

ns.SetSession(false)
assert(lastLayout().session == "off" and lastLayout().reason == "FWT_ENABLED", "session off")
ns.SetSession(true)
assert(lastLayout().session == "active" and lastLayout().reason == "FWT_ENABLED", "session on")

layouts.activeLayout = SECRET
ns.Fire("PLAYER_ENTERING_WORLD")
assert(lastLayout().index == "secret" and lastLayout().name == "secret" and lastLayout().reason == "PLAYER_ENTERING_WORLD", "secret layout")
layouts.activeLayout = 3
local kept = layouts.layouts[1].layoutName
layouts.layouts[1].layoutName = SECRET
ns.Fire("PLAYER_ENTERING_WORLD")
assert(lastLayout().index == 3 and lastLayout().name == "secret", "secret layout name")
layouts.layouts[1].layoutName = kept

boom = true
ns.Fire("PLAYER_ENTERING_WORLD")
assert(lastLayout().index == "?" and lastLayout().name == "?", "GetLayouts failure")
boom = false

ns.db.layoutDiag = nil
for i = 1, 25 do
	clock = 3000 + i
	ns.Fire("PLAYER_ENTERING_WORLD")
end
assert(#ns.db.layoutDiag == 20, "layout cap")
assert(ns.db.layoutDiag[1].t == 3006 and ns.db.layoutDiag[20].t == 3025 and ns.db.layoutDiag[20].reason == "PLAYER_ENTERING_WORLD", "layout keeps the last 20")
onlyReads()
assert(#calls > 0, "GetLayouts was used")

ns.db.blocked, ns.db.layoutDiag = nil, nil
presets = {}
for i = 1, 6 do
	clock = 4000 + i
	ns.Fire("ADDON_ACTION_BLOCKED", "b" .. i, "Fn")
	layouts.activeLayout = i
	layouts.layouts[i] = { layoutName = "L" .. i }
	ns.Fire("EDIT_MODE_LAYOUTS_UPDATED")
end
said = {}
SlashCmdList.FTUI("status")
local function tagged(tag)
	local out = {}
	for i = 1, #said do
		local text = said[i]:match("ForeverGo|r: (.*)") or said[i]
		local body = text:match("^" .. tag .. ": (.*)")
		if body then out[#out + 1] = body end
	end
	return out
end
local blockedLines, layoutLines = tagged("blocked"), tagged("layout")
assert(#blockedLines == 5 and blockedLines[1]:find("^b2 ", 1) and blockedLines[5]:find("^b6 ", 1), "status last 5 blocked")
assert(not blockedLines[1]:find("b1", 1, true), "status drops the older blocked row")
assert(#layoutLines == 5 and layoutLines[1]:find("L2", 1, true) and layoutLines[5]:find("L6", 1, true), "status last 5 layouts")
assert(not layoutLines[1]:find("L1", 1, true), "status drops the older layout row")

said = {}
SlashCmdList.FTUI("Diag Clear")
assert(ns.db.blocked == nil and ns.db.layoutDiag == nil, "diag clear")
assert(said[#said]:find("diag cleared", 1, true), "diag clear says so")
said = {}
SlashCmdList.FTUI("status")
local function has(fragment)
	for i = 1, #said do if said[i]:find(fragment, 1, true) then return true end end
	return false
end
assert(has("blocked: none") and has("layout: none"), "status empty diag")
onlyReads()

local hudFile = assert(io.open(TOUCH .. "Hud.lua"))
local hud = hudFile:read("*a")
hudFile:close()
assert(not hud:find("imported on fresh installs", 1, true), "export comment")
assert(hud:find("Export only", 1, true), "export comment")

io.write("diag_spec ok\n")
