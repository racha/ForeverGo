-- Run from the repo root: lua app/src/test/lua/hubparty_spec.lua
-- Party page: rows bind to Hud.lua party options, grey while the unit frames are off; the details button opens the box.
dofile("app/src/test/lua/guard.lua")
local DIR = "app/src/main/assets/wow/addons/ForeverGo/"
local TOUCH = "app/src/main/assets/wow/addons/ForeverGo_Touch/"

local noop = function() end
local made = {}
local frame
local methods = {
	Show = function(self) self.shown = true end,
	Hide = function(self) self.shown = false end,
	IsShown = function(self) return self.shown end,
	SetShown = function(self, v) self.shown = not not v end,
	SetScript = function(self, k, fn) self.scripts[k] = fn end,
	SetSize = function(self, w, h) self.w, self.h = w, h end,
	SetHeight = function(self, h) self.h = h end,
	SetWidth = function(self, w) self.w = w end,
	GetHeight = function(self) return self.h or 0 end,
	GetWidth = function(self) return self.w or 0 end,
	SetText = function(self, t) self.text = t end,
	GetText = function(self) return self.text end,
	SetFontObject = function(self, f) self.fontObject = f end,
	SetEnabled = function(self, v) self.enabled = not not v end,
	IsEnabled = function(self) return self.enabled ~= false end,
	LockHighlight = function(self) self.lit = true end,
	UnlockHighlight = function(self) self.lit = false end,
	SetVerticalScroll = function(self, y) self.scroll = y end,
	GetVerticalScroll = function(self) return self.scroll or 0 end,
	SetPoint = function(self, ...) self.point = { ... } end,
	GetTexCoord = function() return 0, 0, 0, 1, 1, 0, 1, 1 end,
	GetFrameLevel = function() return 1 end,
	IsMouseOver = function() return false end,
	Click = function(self) self.scripts.OnClick(self) end,
}
local function create() return frame() end
frame = function(template)
	local f = setmetatable({ shown = true, scripts = {}, template = template }, {
		__index = function(_, k)
			if methods[k] then return methods[k] end
			if type(k) ~= "string" or not k:find("^%u") then return nil end
			if k:find("^Create") then return create end
			return noop
		end,
	})
	if template == "SettingsFrameTemplate" then
		f.Bg, f.NineSlice, f.ClosePanelButton = frame(), frame(), frame()
		f.NineSlice.Text = frame()
	end
	if template == "InsetFrameTemplate" then f.Bg = frame() end
	return f
end

function CreateFrame(kind, name, parent, template)
	local f = frame(template)
	f.kind, f.name, f.parent = kind, name, parent
	made[#made + 1] = f
	return f
end
local lockdown, prints, timers = false, {}, {}
function InCombatLockdown() return lockdown end
function time() return os.time() end
function print(msg) prints[#prints + 1] = msg end
function GetCursorPosition() return 0, 0 end
C_Timer = { After = function(t, fn) if t == 0 then fn() else timers[#timers + 1] = fn end end }
SlashCmdList = {}
UIParent = frame()
UIParent.h, UIParent.w = 768, 1664
UIParent.GetEffectiveScale = function() return 1 end
function ClearOverrideBindings() end
function SetOverrideBindingClick() end
function GetCVar() end

local ns = {}
-- Core files from ForeverGo/, touch files from ForeverGo_Touch/.
local function load(name) assert(loadfile((name == "Settings.lua" and "app/src/test/lua/" or io.open(TOUCH .. name) and TOUCH or DIR) .. name))("ForeverGo", ns) end
local scale, sets, debug = 100, {}, 0
ns.HUD_GROUP_SCALE = { min = 50, max = 150, default = 100 }
function ns.HudGroupScale(v)
	if v == nil then return scale end
	sets[#sets + 1] = v
	scale = math.max(50, math.min(150, v))
	return true
end
function ns.HudPartyDebug() debug = debug + 1 end
for _, name in ipairs({ "Settings.lua", "Core.lua", "TouchCore.lua", "Control.lua", "Options.lua", "Hub.lua", "HubParty.lua" }) do load(name) end
ForeverGoDB, ForeverGoCharDB = nil, nil
ns.Fire("ADDON_LOADED", "ForeverGo")
local Hub = ns.Hub

local function row(label) for _, f in ipairs(made) do if f.label and f.label.text == label then return f end end end
local function button(text) for _, f in ipairs(made) do if f.text == text and f.scripts.OnClick then return f end end end

assert(Hub.Open("party"), "party page opens")
local size = row("Group frames size")
assert(size and size.kind ~= "info", "one editable size row")
assert(not row("Width") and not row("Height") and not row("Border"), "Edit Mode settings gone from the page")
assert(size.value.text == "100%", "shows our stored scale: " .. tostring(size.value.text))
size.plus:Click()
assert(scale == 105 and size.value.text == "105%", "steps by 5%")
for _ = 1, 20 do size.plus:Click() end
assert(scale == 150 and not size.plus.enabled, "stops at 150%")
assert(#sets == 10, "one write per tap that changes the value: " .. #sets)

ns.Set("hudUnitFrames", false)
Hub.Refresh()
assert(not size.plus.enabled and size.desc.text:find("Unit frames"), "greyed while the unit frames are off")
ns.Set("hudUnitFrames", true)
Hub.Refresh()
assert(size.minus.enabled, "enabled again")

button("Show group frame details"):Click()
assert(debug == 1, "details button opens the party box")
io.write("hubparty_spec ok\n")
