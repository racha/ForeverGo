-- Run from the repo root: lua app/src/test/lua/status_spec.lua
-- Core.lua ns.Status(): the /forevergo status block. Read-only: no CVar, attribute or saved variable changes.
local DIR = "app/src/main/assets/wow/addons/ForeverGo/"
local TOUCH = "app/src/main/assets/wow/addons/ForeverGo_Touch/"
dofile("app/src/test/lua/guard.lua")

local clock, cvars, units, objects, writes = 1000, { InputDeviceInterfaceStyle = "0" }, {}, {}, 0
GetServerTime = function() return clock end
local function newFrame()
	local f = { attrs = {} }
	function f:SetAttribute(k, v) self.attrs[k] = v end
	function f:SetScript() end
	function f:RegisterEvent() end
	function f:SetShown() end
	return f
end
function CreateFrame() return newFrame() end
function InCombatLockdown() return false end
function time() return os.time() end
function print() end
function GetCVar(k) return cvars[k] end
function SetCVar() writes = writes + 1 end
UnitExists = function(unit) return units[unit] end
UnitIsGameObject = function(unit) return objects[unit] end
Enum = { InputDeviceInterfaceType = { Mkb = 0, Gamepad = 1 } }
C_AddOns = { GetAddOnMetadata = function(name, key) return name == "ForeverGo" and key == "Version" and "0.4.0" or nil end }
EditModePresetLayoutManager = { GetCopyOfPresetLayouts = function() return { { layoutName = "Modern" }, { layoutName = "Classic" } } end }
local layouts = { activeLayout = 3, layouts = { { layoutName = "ForeverGo" }, { layoutName = "ForeverGo Pad" } } }
C_EditMode = { GetLayouts = function() return layouts end }
UIParent = newFrame()
UIParent.GetHeight = function() return 768 end
UIParent.GetWidth = function() return 1664 end

local ns = {}
assert(loadfile("app/src/test/lua/Settings.lua"))("ForeverGo", ns)
assert(loadfile(DIR .. "Core.lua"))("ForeverGo", ns)
assert(ns.Status()[3] == "Edit Mode layout: n/a", "the layout name comes from ForeverGo_Touch")
assert(loadfile(TOUCH .. "TouchCore.lua"))()
ns.Context = { Kind = function() return "interact" end }

clock = 1042
units.softenemy, objects.softinteract = true, true
local lines = ns.Status()
assert(#lines == 3, "three lines")
assert(lines[1] == "ForeverGo 0.4.0 · active · heartbeat 42 s · style touch", lines[1])
assert(lines[2] == "soft enemy yes · interact yes · friend no · kind interact", lines[2])
assert(lines[3] == "Edit Mode layout: ForeverGo", lines[3])

-- Controller style, a preset layout, session off, a refused read.
cvars.InputDeviceInterfaceStyle = "1"
layouts.activeLayout = 2
ns.SetSessionOff(true)
UnitExists = function(unit) if unit == "softfriend" then error("restricted") end return false end
lines = ns.Status()
assert(lines[1]:find("· off ·", 1, true) and lines[1]:find("style controller", 1, true), lines[1])
assert(lines[2]:find("friend ?", 1, true) and lines[2]:find("interact yes", 1, true), lines[2])
assert(lines[3] == "Edit Mode layout: Classic", lines[3])

-- No Edit Mode API: "?".
C_EditMode = nil
assert(ns.Status()[3] == "Edit Mode layout: ?")
assert(writes == 0, "read-only")
io.write("status_spec ok\n")
