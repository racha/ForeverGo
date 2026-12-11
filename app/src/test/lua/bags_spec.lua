dofile("app/src/test/lua/guard.lua")
unpack = unpack or table.unpack
-- Run from the repo root: /opt/homebrew/bin/lua app/src/test/lua/bags_spec.lua
local DIR = "app/src/main/assets/wow/addons/ForeverGo/"
local TOUCH = "app/src/main/assets/wow/addons/ForeverGo_Touch/"

local function newFrame(w, h)
	local f = { w = w, h = h, scale = 1, points = {}, protected = false, visible = true, scripts = {} }
	function f:GetWidth() return self.w end
	function f:GetHeight() return self.h end
	function f:SetScale(s) self.scale = s end
	function f:ClearAllPoints() self.points = {} end
	function f:SetPoint(...) self.points[#self.points + 1] = { ... } end
	function f:IsProtected() return self.protected end
	function f:IsCombinedBagContainer() return self.combined end
	function f:Raise() self.raised = true end
	function f:SetAllPoints() end
	function f:SetSize(w, h) self.w, self.h = w, h end
	function f:Hide() self.visible = false end
	function f:IsShown() return self.visible end
	function f:GetRect() end
	function f:RegisterEvent() end
	function f:SetScript(k, fn) self.scripts[k] = fn end
	function f:GetScale() return self.scale end
	function f:GetEffectiveScale() return 1 end
	function f:EnableMouse() end
	function f:SetFrameStrata() end
	function f:GetFrameStrata() return "MEDIUM" end
	function f:SetFrameLevel() end
	function f:GetFrameLevel() return 1 end
	function f:SetShown(on) self.visible = not not on end
	function f:SetHeight(h) self.h = h end
	return f
end

local lockdown, cvars, shown = false, { combinedBags = "0" }, {}
UIParent = newFrame(1664, 768)
local created = {}
function CreateFrame() local f = newFrame(0, 0) created[#created + 1] = f return f end
local cursorX, cursorY, now = 0, 0, 100
function GetCursorPosition() return cursorX, cursorY end
function GetTime() return now end
function InCombatLockdown() return lockdown end
function time() return os.time() end
function GetCVar(k) return cvars[k] end
function SetCVar(k, v) cvars[k] = v end
ContainerFrameSettingsManager = { GetBagsShown = function() return shown end }
local restored = 0
function UpdateContainerFrameAnchors() restored = restored + 1 end
local hook
function hooksecurefunc(_, fn) hook = fn end

local ns = {}
-- Core files from ForeverGo/, touch files from ForeverGo_Touch/.
local function load(name) assert(loadfile((name == "Settings.lua" and "app/src/test/lua/" or io.open(TOUCH .. name) and TOUCH or DIR) .. name))("ForeverGo", ns) end
load("Settings.lua")
load("Core.lua")
load("TouchCore.lua")
load("Bags.lua")
ForeverGoDB = nil
ns.Fire("ADDON_LOADED", "ForeverGo")

local function near(a, b, msg) assert(math.abs(a - b) < 0.01, (msg or "") .. " got " .. tostring(a) .. " want " .. tostring(b)) end
local function bag()
	for i = 2, #shown do shown[i] = nil end
	shown[1] = newFrame(430, 330)
	shown[1].combined = true
	return shown[1]
end

assert(cvars.combinedBags == "0", "the addon never sets CVars (the app writes combinedBags to Config.wtf)")

-- 40 dp slot cap times bagScale inside it; width <= 46% of the screen (less beside a left sheet); height <= the sheet height.
local function sheetScale(w, h, panelRight)
	local W, H = ns.Screen()
	local top, bottom, gutter = ns.Dp(10), ns.Dp(10), ns.Dp(16)
	local cap = ns.Dp(40) / 37
	local s = math.min(cap, cap * ns.Get("bagScale"))
	if w > 0 and h > 0 then
		local room = W * 0.46
		if panelRight then room = math.min(room, W - panelRight - 2 * gutter) end
		s = math.min(s, (H - top - bottom) / h, room / w)
	end

	return s, top, gutter
end

local function assertRight(b, label)
	local s, top, gutter = sheetScale(b.w, b.h, ns.PanelRight())
	local point = b.points[1]
	near(b.scale, s, label .. " scale")
	assert(point[1] == "TOPRIGHT" and point[2] == UIParent and point[3] == "TOPRIGHT", label .. " anchor")
	assert(point[1] ~= "BOTTOMLEFT" and point[1] ~= "BOTTOMRIGHT", label .. " not a bottom dock")
	near(point[4], -gutter / s, label .. " x")
	near(point[5], -top / s, label .. " y")
	assert(point[5] < 0, label .. " top, not the bottom")
	local rightEdge = ns.Screen() + point[4] * b.scale
	local leftEdge = rightEdge - b.w * b.scale
	local panelRight = ns.PanelRight()
	if panelRight then assert(leftEdge >= panelRight + gutter - 0.05, label .. " overlaps the left sheet") end

	return leftEdge
end

-- Solo: top-right sheet. A 330-tall bag is clamped by the sheet height, not parked at the bottom.
local b = bag()
hook()
assertRight(b, "solo")
assert(not b.raised)

-- Beside a docked panel ending at 541: still top-right, and it stays clear of the panel.
b = bag()
ns.SetPanelRight(541)
assertRight(b, "beside")

-- Narrow gap (panel ends at 900): shrink so the 16 dp gap and the right inset both survive.
b = bag()
ns.SetPanelRight(900)
local leftEdge = assertRight(b, "narrow")
near(leftEdge, 900 + ns.Dp(16), "16 dp gap")
assert(b.scale < ns.Dp(40) / 37, "shrunk below the slot cap")

-- bagScale multiplies the 40 dp slot cap but never exceeds it.
ns.SetPanelRight(nil)
for i = 2, #shown do shown[i] = nil end
shown[1] = newFrame(80, 40)
shown[1].combined = true
ns.Set("bagScale", 2)
hook()
near(shown[1].scale, ns.Dp(40) / 37, "bagScale stays inside the 40 dp cap")
ns.Set("bagScale", 0.5)
hook()
near(shown[1].scale, ns.Dp(40) / 37 * 0.5, "bagScale multiplies the fitted slot")
ns.Set("bagScale", 1.5)

-- Separate bags stack downward from the top-right at the same scale.
shown[1] = newFrame(200, 100)
shown[2] = newFrame(200, 100)
hook()
assert(shown[1].points[1][1] == "TOPRIGHT", "column starts at the top-right")
assert(shown[1].points[1][1] ~= "BOTTOMLEFT" and shown[1].points[1][1] ~= "BOTTOMRIGHT", "column is not a bottom dock")
assert(shown[2].scale == shown[1].scale and shown[2].points[1][2] == shown[1] and shown[2].points[1][3] == "BOTTOMRIGHT")
assert(shown[2].points[1][1] == "TOPRIGHT", "stacked bag hangs from the one above")

-- Combat: protected frame in lockdown is untouched.
b = bag()
b.protected, lockdown = true, true
hook()
assert(#b.points == 0 and b.scale == 1, "no change in combat")
lockdown = false

-- Disabled: Blizzard's anchor function is not called from addon code, and the hook no longer places.
b = bag()
ns.Set("bags", false)
assert(restored == 0 and cvars.combinedBags == "0")
hook()
assert(#b.points == 0, "no placement when off")
ns.Set("bags", true)

-- The bag window is no Edit Mode element.
for _, d in ipairs(ns.Elements()) do assert(d.id ~= "bagwindow", "no bagwindow element") end

-- Drag handle: found by its OnMouseDown script; the poller by its OnUpdate.
local poller
for _, f in ipairs(created) do if f.scripts.OnUpdate then poller = f end end
local function handle()
	poller.scripts.OnUpdate(poller, 1)
	for _, f in ipairs(created) do if f.scripts.OnMouseDown and f.visible and f.window == shown[1] then return f end end
end
local function drag(h, dx, dy)
	cursorX, cursorY = 500, 400
	h.scripts.OnMouseDown(h)
	cursorX, cursorY = 500 + dx, 400 + dy
	if h.scripts.OnUpdate then h.scripts.OnUpdate(h, 0.016) end
	h.scripts.OnMouseUp(h)
end
b = bag()
hook()
local h = handle()
assert(h, "a handle follows the open window")
local s1 = b.scale
local startX = b.points[1][4]
drag(h, -100, -50)
local saved = ns.char.bagPos
near(saved.right, ns.Dp(16) + 100, "drag left grows the right offset")
near(saved.top, ns.Dp(10) + 50, "drag down grows the top offset")
near(b.points[1][4], -saved.right / s1, "window follows the drag")
local savedRight = saved.right

-- Reopen: hook restores the saved spot, even beside a docked panel.
ns.SetPanelRight(541)
b = bag()
hook()
near(b.points[1][4], -savedRight / b.scale, "reopen restores")
ns.SetPanelRight(nil)

-- Clamp: far past every edge stays fully on screen and right of the cutout.
b = bag()
hook()
h = handle()
drag(h, 5000, 5000)
local W, H = ns.Screen()
saved = ns.char.bagPos
assert(saved.right == 0 and saved.top == 0, "clamped to the top-right corner")
drag(h, -9000, -9000)
saved = ns.char.bagPos
near(saved.right, W - ns.Cutout() - b.w * b.scale, "left edge stops at the cutout")
near(saved.top, H - b.h * b.scale, "bottom edge stops at the screen bottom")

-- Double-tap the title strip: back to the default spot.
cursorX, cursorY = 500, 400
h.scripts.OnMouseDown(h) h.scripts.OnMouseUp(h)
now = now + 0.2
h.scripts.OnMouseDown(h) h.scripts.OnMouseUp(h)
assert(ns.char.bagPos == nil, "double-tap resets")
near(b.points[1][4], -ns.Dp(16) / b.scale, "default x again")
near(b.points[1][5], -ns.Dp(10) / b.scale, "default y again")
now = now + 5

-- Combat: no drag.
lockdown = true
drag(h, -50, -50)
lockdown = false
assert(ns.char.bagPos == nil, "no move in combat")

-- Both phone sizes, alone and beside a left sheet at 60% of the width.
for _, wh in ipairs({ { 1472, 652 }, { 1734, 768 } }) do
	UIParent.w, UIParent.h = wh[1], wh[2]
	local label = wh[1] .. "x" .. wh[2]
	ns.SetPanelRight(nil)
	b = bag()
	hook()
	assertRight(b, label .. " solo")
	assert(b.w * b.scale <= wh[1] * 0.46 + 0.01, label .. " bag sheet is at most 46% of the width")
	local panelRight = wh[1] * 0.6
	ns.SetPanelRight(panelRight)
	b = bag()
	hook()
	leftEdge = assertRight(b, label .. " beside")
	near(leftEdge, panelRight + ns.Dp(16), label .. " gap")
end

print("bags_spec ok")
