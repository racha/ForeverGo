-- Run from the repo root: lua app/src/test/lua/haptics_spec.lua
-- A touch on a spell slot flips the beacon press bit (one tap in the app); a cast failure or red error flips the error bit (two taps). Never rumble. Touch session only.
dofile("app/src/test/lua/guard.lua")

local function eq(a, b, msg)
	if a ~= b then error((msg or "") .. " expected " .. tostring(b) .. " got " .. tostring(a), 2) end
end

local session, now = true, 1000
local calls, stops, timers = {}, {}, {}
local frame

CreateFrame = function()
	frame = { events = {}, unitEvents = {}, scripts = {} }
	function frame:RegisterEvent(event) self.events[event] = true end
	function frame:RegisterUnitEvent(event, unit) self.unitEvents[event] = unit end
	function frame:SetScript(name, fn) self.scripts[name] = fn end
	return frame
end
GetTime = function() return now end
C_GamePad = {
	SetVibration = function(...) calls[#calls + 1] = { select("#", ...), (select(1, ...)), (select(2, ...)) } end,
	StopVibration = function(...) stops[#stops + 1] = select("#", ...) end,
}
C_Timer = { After = function(delay, fn) timers[#timers + 1] = { delay, fn } end }

local presses, errors = 0, 0
local ns = { app = {}, Session = function() return session end, BeaconPress = function() presses = presses + 1 end, BeaconError = function() errors = errors + 1 end }
assert(loadfile("app/src/main/assets/wow/addons/ForeverGo/Haptics.lua"))("ForeverGo", ns)

eq(frame.unitEvents.UNIT_SPELLCAST_SUCCEEDED, nil, "no buzz on success")
eq(frame.unitEvents.UNIT_SPELLCAST_FAILED, "player", "failure unit")
eq(frame.events.UI_ERROR_MESSAGE, true, "ui error")

local function fire(event, ...) frame.scripts.OnEvent(frame, event, ...) end

ns.HapticTap()
eq(presses, 1, "a tap flips the press bit")
now = 1000.02
ns.HapticTap()
eq(presses, 1, "a bounce within 0.05 s is one tap")
now = 1000.1
ns.HapticTap()
eq(presses, 2, "quick taps each flip")

fire("UNIT_SPELLCAST_FAILED", "player", { secret = true })
eq(errors, 1, "a failed cast flips the error bit")
now = 1000.2
fire("UI_ERROR_MESSAGE", 51, "secret")
eq(errors, 1, "error pair within 0.25 s is one")
now = 1002
fire("UI_ERROR_MESSAGE")
eq(errors, 2, "later error")
eq(#calls, 0, "never rumbles")

session = false
now = 1010
ns.HapticTap()
fire("UNIT_SPELLCAST_FAILED")
eq(presses, 2, "no session: no tap")
eq(errors, 2, "no session: no error")

print("haptics_spec: ok")
