-- Run from the repo root: lua app/src/test/lua/padmsg_spec.lua
dofile("app/src/test/lua/guard.lua")
local DIR = "app/src/main/assets/wow/addons/ForeverGo/"
local TOUCH = "app/src/main/assets/wow/addons/ForeverGo_Touch/"

local function newFrame(name)
	local f = { name = name, attrs = {} }
	function f:SetScript() end
	function f:RegisterEvent() end
	function f:RegisterForClicks() end
	function f:SetAttribute(k, v) self.attrs[k] = v end
	function f:SetShown() end
	function f:IsProtected() return false end
	return f
end
function CreateFrame(_, name) return newFrame(name) end
function InCombatLockdown() return false end
function time() return os.time() end
function GetCVar() end
function SetCVar() end
function ClearOverrideBindings() end
function SetOverrideBinding() end
function SetOverrideBindingClick() end
function GetBindingAction() end
SlashCmdList = {}
UIParent = newFrame("UIParent")
UIParent.GetHeight = function() return 768 end
UIParent.GetWidth = function() return 1664 end
function hooksecurefunc() end
function print() end

local filters = {}
ChatFrameUtil = { AddMessageEventFilter = function(event, fn) filters[event] = fn end }

local ns = {}
-- Core files from ForeverGo/, touch files from ForeverGo_Touch/.
local function load(name) assert(loadfile((name == "Settings.lua" and "app/src/test/lua/" or io.open(TOUCH .. name) and TOUCH or DIR) .. name))("ForeverGo", ns) end
load("Settings.lua")
load("Core.lua")
load("Chat.lua")
ns.Fire("ADDON_LOADED", "ForeverGo")

local filter = assert(filters.CHAT_MSG_SYSTEM, "system chat filter registered")
assert(ns.Session(), "touch session")
assert(filter(nil, "CHAT_MSG_SYSTEM", "GamePad 1 connected: Xbox 360 Controller") == true, "connect hidden on touch")
assert(filter(nil, "CHAT_MSG_SYSTEM", "GamePad 1 disconnected: Xbox 360 Controller") == true, "disconnect hidden on touch")
assert(filter(nil, "CHAT_MSG_SYSTEM", "You are now Away: AFK") == false, "other system lines pass")
assert(filter(nil, "CHAT_MSG_SYSTEM", nil) == false)

issecretvalue = function() return true end
assert(filter(nil, "CHAT_MSG_SYSTEM", "GamePad 1 connected: Xbox 360 Controller") == false, "secret strings untouched")
issecretvalue = nil

ns.SetSession(false)
assert(filter(nil, "CHAT_MSG_SYSTEM", "GamePad 1 connected: Xbox 360 Controller") == false, "a real controller session shows it")
io.write("padmsg_spec ok\n")
