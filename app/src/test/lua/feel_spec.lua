-- Run from the repo root: lua app/src/test/lua/feel_spec.lua
-- The default tooltip anchor in the touch session: over the chat with the HUD on, top centre without it, right of the hub's
-- tab rail while the hub is open.
dofile("app/src/test/lua/guard.lua")
local function eq(a, b, msg) if a ~= b then error((msg or "") .. " expected " .. tostring(b) .. " got " .. tostring(a), 2) end end

local hook
hooksecurefunc = function(name, fn) if name == "GameTooltip_SetDefaultAnchor" then hook = fn end end
UIParent = { GetEffectiveScale = function() return 2 end }
local session = true
local ns = { app = {}, Session = function() return session end, Dp = function(v) return v * 3 end }
ForeverGoUI = ns
assert(loadfile("app/src/main/assets/wow/addons/ForeverGo_Touch/Feel.lua"))("ForeverGo", ns)

local tip = { ClearAllPoints = function(self) self.point = nil end, SetPoint = function(self, ...) self.point = { ... } end }
hook(tip)
eq(tip.point[1], "TOP") eq(tip.point[2], UIParent) eq(tip.point[5], -192, "top centre, 64 dp down")

-- Hub open: its right edge (400 units at effective scale 1.6) is 320 UIParent units; the tooltip starts 36 dp past it.
_G.ForeverGoHub = { IsShown = function() return true end, GetRight = function() return 400 end, GetEffectiveScale = function() return 1.6 end }
hook(tip)
eq(tip.point[1], "TOPLEFT") eq(tip.point[2], UIParent, "anchored to UIParent, not our frame") eq(tip.point[4], 320 + 108) eq(tip.point[5], -192)

ForeverGoHub.IsShown = function() return false end
hook(tip) eq(tip.point[1], "TOP", "hub closed: top centre again")

-- HUD on: bottom-left on the chat box's bottom-left, like our own tooltips.
local hud = true
ns.On = function(key) return key == "hud" and hud end
ns.HudRects = function() return { chat = { l = 300, b = 600 } } end
hook(tip)
eq(tip.point[1], "BOTTOMLEFT") eq(tip.point[2], UIParent, "anchored to UIParent, not our frame") eq(tip.point[3], "TOPLEFT") eq(tip.point[4], 300) eq(tip.point[5], -600, "over the chat")
ForeverGoHub.IsShown = function() return true end
hook(tip) eq(tip.point[1], "TOPLEFT", "hub open still wins") eq(tip.point[4], 320 + 108)
ForeverGoHub.IsShown = function() return false end
hud = false
hook(tip) eq(tip.point[1], "TOP", "HUD off: top centre")
session = false tip.point = nil hook(tip) eq(tip.point, nil, "outside the touch session: Blizzard's anchor")
print("feel_spec: ok")
