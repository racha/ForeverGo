-- Run from the repo root: lua app/src/test/lua/split_spec.lua
-- The core (ForeverGo/) alone, without ForeverGo_Touch: it loads the mode's addon at ADDON_LOADED, asks for a reload when the mode
-- changes (ns.reloadWanted, beacon bit 24), and in controller mode never writes, moves or hooks a Blizzard frame or calls C_EditMode.
-- ForeverGo_Controller's voice button Edit Mode runs on top, through OPEN_HUB.
dofile("app/src/test/lua/guard.lua")
local DIR = "app/src/main/assets/wow/addons/ForeverGo/"
local PAD = "app/src/main/assets/wow/addons/ForeverGo_Controller/"
local CORE = { "Core.lua", "Control.lua", "ForeverGo.lua", "Beacon.lua", "Haptics.lua", "Options.lua" }

-- Our own frames take any call. Blizzard frames log every call but reads (Get*, Is*, Has*).
local function own(name)
	local f = { name = name, scripts = {}, shown = true }
	return setmetatable(f, { __index = function(_, k)
		if k == "SetScript" then return function(self, what, fn) self.scripts[what] = fn end end
		if k == "Show" then return function(self) self.shown = true end end
		if k == "Hide" then return function(self) self.shown = false end end
		if k == "IsShown" then return function(self) return self.shown end end
		if k == "SetShown" then return function(self, on) self.shown, self.sets = not not on, (rawget(self, "sets") or 0) + 1 end end
		if k == "CreateTexture" or k == "CreateFontString" then return function() return own() end end
		if k:find("^Get") then return function() return 1 end end
		return function() end
	end })
end

local blizzCalls, blizzReads = {}, {}
local function blizz(name, fields)
	return setmetatable(fields or {}, { __index = function(_, k)
		return function()
			if k:find("^Get") or k:find("^Is") or k:find("^Has") then blizzReads[#blizzReads + 1] = name .. ":" .. k return nil end
			blizzCalls[#blizzCalls + 1] = name .. ":" .. k
		end
	end })
end

local created, frames = {}, {}
function CreateFrame(_, name) local f = own(name) frames[#frames + 1] = f if name then created[name] = f end return f end
function InCombatLockdown() return false end
function GetTime() return 0 end
local now = 1000
function time() return now end
function GetPhysicalScreenSize() return 3120, 1440 end
function GetMouseFoci() return {} end
function GetCurrentKeyBoardFocus() end
function GetCursorInfo() end
function UnitExists() return false end
-- CVars persist across boots, as SetCVar's do in Config.wtf.
local cvars = { InputDeviceInterfaceStyle = "0" }
function GetCVar(k) return cvars[k] end
function SetCVar(k, v) cvars[k] = tostring(v) end
function ClearOverrideBindings() end
function SetOverrideBinding() end
function SetOverrideBindingClick() end
function GetBindingAction() end
function print() end
Enum = { InputDeviceInterfaceType = { Mkb = 0, Gamepad = 1 } }
local hooked = {}
function hooksecurefunc(target, name) hooked[#hooked + 1] = tostring(target) .. "." .. tostring(name) end

local editModeCalls = {}
C_EditMode = setmetatable({}, { __index = function(_, k) editModeCalls[#editModeCalls + 1] = k return function() end end })

local loads = {}
-- char: the character's saved variables from the run before (nil = a new character).
local function boot(mode, char)
	blizzCalls, blizzReads, hooked, editModeCalls, loads, created, frames = {}, {}, {}, {}, {}, {}, {}
	-- Each boot is a fresh UI load: Lua state, slash commands and all.
	SlashCmdList = {}
	local size = function() return 768 end
	UIParent = blizz("UIParent", { GetWidth = function() return 1664 end, GetHeight = size, GetEffectiveScale = function() return 1 end })
	WorldFrame = blizz("WorldFrame")
	ChatFrame1 = blizz("ChatFrame1")
	MinimapCluster = blizz("MinimapCluster")
	EditModeManagerFrame = blizz("EditModeManagerFrame", { editModeActive = false })
	ContainerFrameSettingsManager = blizz("ContainerFrameSettingsManager")
	-- A chat filter is Blizzard contact too (ChatFrameUtil's, or the older global).
	ChatFrameUtil = blizz("ChatFrameUtil", { ActivateChat = function() end, DeactivateChat = function() end })
	ChatFrame_AddMessageEventFilter = function() blizzCalls[#blizzCalls + 1] = "ChatFrame_AddMessageEventFilter" end
	ACTIVE_CHAT_EDIT_BOX = nil
	ForeverGoUI, ForeverGoDB, ForeverGoCharDB, ForeverywhereTouchDB, ForeverywhereTouchCharDB = nil, nil, nil, nil, nil
	GetServerTime = function() return 1000 end
	ForeverGoAppSettings = {
		v = 4, stamp = 1, heartbeat = 1000, keysStamp = 3, session = { v = mode, at = 1000 },
		appValues = { touch = true, addonUi = true, padVoice = true },
		screen = { w = 3120, h = 1440, density = 3.75, cutout = 0 },
		keys = { { key = "MIC", point = "BOTTOMLEFT", x = 20, y = 150, scale = 1, size = 48, visible = true } },
	}
	local ns = {}
	C_AddOns = { LoadAddOn = function(name)
		loads[#loads + 1] = name
		if name == "ForeverGo_Controller" then assert(loadfile(PAD .. "Controller.lua"))(name, {}) end
		return true
	end }
	for _, file in ipairs(CORE) do assert(loadfile(DIR .. file))("ForeverGo", ns) end
	ForeverGoCharDB = char
	ns.Fire("ADDON_LOADED", "ForeverGo")
	ns.Fire("PLAYER_LOGIN")
	ns.Fire("PLAYER_ENTERING_WORLD")
	return ns
end

local function command(name) created.ForeverywhereTouchCtl.scripts.OnClick(nil, name) end
local function bit(ns, n) return ns.BeaconBits():sub(n + 1, n + 1) == "1" end
local function tick(dt) for _, f in ipairs(frames) do if f.shown and f.scripts.OnUpdate then f.scripts.OnUpdate(f, dt) end end end

-- (a) The boot mode picks the addon, once.
local ns = boot("touch")
assert(#loads == 1 and loads[1] == "ForeverGo_Touch", "touch boot loads ForeverGo_Touch")
assert(not ns.reloadWanted and not bit(ns, 24), "no reload on a matching boot")

-- (b) A switch to the pad with Touch loaded: remembered, and a reload is asked for until the mode is back.
command("SESSION_PAD")
assert(ns.char.session.v == "pad" and ns.SessionKind() == "pad" and not ns.Session(), "SESSION_PAD remembered on the character")
assert(ns.reloadWanted == true and bit(ns, 24), "SESSION_PAD with Touch loaded sets bit 24")
-- The pad switch also wrote the gamepad style live, which keeps the request even back in touch.
assert(ns.styleWritten and cvars.InputDeviceInterfaceStyle == "1", "pad style written live")
command("SESSION_TOUCH")
assert(ns.reloadWanted and bit(ns, 24), "a live style write still wants a reload back in touch")
ns.styleWritten = nil
ns.UpdateReload()
assert(not ns.reloadWanted and not bit(ns, 24), "back to touch, style aside: no reload")
command("SESSION_DESKTOP")
assert(ns.reloadWanted == true, "desktop is ForeverGo_Controller's too")
assert(#loads == 1, "a switch never loads an addon live")

-- (1) No reload loop: the mode a switch saves on the character always beats the launch the switch came after, also when that
-- mode was already saved from an earlier run (pad@500 under a touch launch@1000). Both directions.
for _, case in ipairs({ { saved = "pad", launch = "touch", switch = "SESSION_PAD", addon = "ForeverGo_Controller" },
	{ saved = "touch", launch = "pad", switch = "SESSION_TOUCH", addon = "ForeverGo_Touch" } }) do
	now = 1000
	ns = boot(case.launch, { session = { v = case.saved, at = 500 } })
	assert(ns.SessionKind() == case.launch, case.launch .. " launch beats an older " .. case.saved)
	now = 1100
	command(case.switch)
	assert(ns.char.session.v == case.saved and ns.char.session.at == 1100, case.switch .. " refreshes the saved mode's time")
	assert(ns.reloadWanted, case.switch .. " asks for the reload")
	ns = boot(case.launch, ns.char)
	assert(loads[1] == case.addon and ns.SessionKind() == case.saved, "the reload boots " .. case.saved)
	assert(not ns.reloadWanted and not bit(ns, 24), "and asks for no other reload")
end
now = 1000

-- (2) Desktop -> pad within ForeverGo_Controller: no addon change, but the live style write needs a clean load. The value is
-- saved (plain SetCVar), so the reload finds it and asks for nothing: no loop.
cvars.InputDeviceInterfaceStyle = "0"
ns = boot("desktop")
assert(not ns.reloadWanted, "desktop boot with its style: no reload")
command("SESSION_PAD")
assert(cvars.InputDeviceInterfaceStyle == "1" and ns.styleWritten and ns.reloadWanted and bit(ns, 24), "desktop -> pad asks for a reload")
ns = boot("pad")
assert(not ns.styleWritten and not ns.reloadWanted and not bit(ns, 24), "the reload finds the style: no other reload")
-- The boot itself may still fix a wrong style (a crash, an old Config.wtf): that is the load the UI is built from, no reload.
cvars.InputDeviceInterfaceStyle = "0"
ns = boot("pad")
assert(cvars.InputDeviceInterfaceStyle == "1" and not ns.styleWritten and not ns.reloadWanted, "a boot write asks for no reload")

-- (a, c) A pad boot loads ForeverGo_Controller and touches no Blizzard frame, hook or Edit Mode API.
ns = boot("pad")
assert(#loads == 1 and loads[1] == "ForeverGo_Controller", "pad boot loads ForeverGo_Controller")
assert(not ns.Session() and not ns.reloadWanted and not bit(ns, 24), "pad boot: no session, no reload")
assert(boot("desktop") and loads[1] == "ForeverGo_Controller", "desktop boot loads ForeverGo_Controller")
ns = boot("pad")

local function clean(what)
	assert(#blizzCalls == 0, what .. ": Blizzard frame calls " .. table.concat(blizzCalls, ", "))
	assert(#editModeCalls == 0, what .. ": C_EditMode." .. table.concat(editModeCalls, ", C_EditMode."))
	for _, h in ipairs(hooked) do assert(h:find("^ChatFrameUtil%."), what .. ": hooksecurefunc " .. h) end
	for _, r in ipairs(blizzReads) do assert(not r:find("^ContainerFrameSettingsManager"), what .. ": bags read in pad mode") end
end
clean("pad boot")
assert(#hooked == 0, "no hooks at all in controller mode")

-- (7) Without hooks the beacon polls chat focus (bit 3, the Android keyboard) and Blizzard's Edit Mode (bit 4), reads only.
-- A refresh shows or hides the beacon frame: count those to see the poll repaint.
local beacon = created.ForeverywhereTouchBeacon
local function refreshes() return rawget(beacon, "sets") or 0 end
tick(0.25)
local before = refreshes()
tick(0.25)
assert(refreshes() == before, "nothing changed: no repaint")
ACTIVE_CHAT_EDIT_BOX = blizz("ChatFrame1EditBox", { HasFocus = function() return true end })
tick(0.1)
assert(refreshes() == before, "polled at most every 0.2 s")
tick(0.15)
assert(refreshes() == before + 1 and bit(ns, 3), "chat focus polled: typing bit repainted")
ACTIVE_CHAT_EDIT_BOX = nil
EditModeManagerFrame.editModeActive = true
tick(0.25)
assert(refreshes() == before + 2 and not bit(ns, 3) and bit(ns, 4), "Blizzard Edit Mode polled: bit 4 repainted")
EditModeManagerFrame.editModeActive = false
tick(0.25)
assert(refreshes() == before + 3 and not bit(ns, 4), "and back")
clean("controller polling")

-- (d) Without ns.Hub: the beacon paints and OPEN_HUB opens the voice button's Edit Mode.
assert(ns.Hub == nil and ns.Secure == nil and ns.PadEdit, "no touch addon, ForeverGo_Controller loaded")
ns.Fire("FWT_SCREEN")
assert(#ns.BeaconBits() == 25 and not bit(ns, 20), "beacon works without the hub")
command("OPEN_HUB")
assert(ns.PadEdit.IsOpen() and bit(ns, 4), "OPEN_HUB opens the voice button's Edit Mode; bit 4 hides the app's button")
local mover = created.ForeverGoPadEditMover
assert(mover and mover.shown, "mover shown")
SlashCmdList.FTUI("edit")
assert(not ns.PadEdit.IsOpen() and not bit(ns, 4), "/fgo edit toggles it shut")

-- Save: the MIC place lands in ForeverGoDB.keys with a stamp past the app's, and a reload is asked for so the app reads it.
SlashCmdList.FTUI("edit")
local P = ns.PadEdit
local place = { point = "BOTTOMLEFT", x = 20, y = 150, scale = 1, visible = true }
local w, h = ns.Dp(48), ns.Dp(48)
local l, t = P.ScreenRect(place, w, h)
local back = P.PlaceAt(place, l, t, w, h)
assert(back.x == 20 and back.y == 150, "ScreenRect and PlaceAt round-trip")
for _, point in ipairs({ "TOPRIGHT", "CENTER", "LEFT", "BOTTOM" }) do
	local p = { point = point, x = 12, y = -7, scale = 1.1, visible = true }
	local pl, pt = P.ScreenRect(p, w, h)
	local q = P.PlaceAt(p, pl, pt, w, h)
	assert(q.point == point and q.x == 12 and q.y == -7, point .. " round-trip")
end
P.Save()
local keys = ForeverGoDB.keys
assert(keys.stamp == 4 and keys.MIC.point == "BOTTOMLEFT" and keys.MIC.x == 20 and keys.MIC.y == 150, "MIC saved past keysStamp 3")
assert(ns.IsDirty() and ns.reloadWanted and bit(ns, 24) and not bit(ns, 4), "save closes and asks for a reload")
-- (3) A session command after the save keeps the save's request.
command("SESSION_PAD")
assert(ns.saveWanted and ns.reloadWanted and bit(ns, 24), "SESSION_PAD after a save still asks for the reload")
clean("voice button Edit Mode")

io.write("split_spec ok\n")
