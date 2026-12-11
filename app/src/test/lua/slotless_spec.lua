dofile("app/src/test/lua/guard.lua")
-- Slotless.lua: slot-free action buttons. Attributes per kind, out of combat only; native drops; our own visuals; no action slot.

local function eq(a, b, msg) if a ~= b then error((msg or "") .. " expected " .. tostring(b) .. " got " .. tostring(a), 2) end end

local combat, cursor, slotCalls, errors = false, nil, 0, {}
local function frame(kind)
	local f = { kind = kind, attrs = {}, scripts = {}, shown = true }
	function f:SetAttribute(k, v) if combat then error("SetAttribute in combat") end self.attrs[k] = v end
	function f:GetAttribute(k) return self.attrs[k] end
	function f:SetScript(k, fn) self.scripts[k] = fn end
	function f:HookScript(k, fn)
		local old = self.scripts[k]
		self.scripts[k] = old and function(...) old(...) fn(...) end or fn
	end
	function f:RegisterForClicks(...) self.clicks = { ... } end
	function f:RegisterForDrag(...) self.drag = { ... } end
	function f:CreateFontString() local t = frame("text") function t:SetPoint() end function t:SetText(v) self.text = v end return t end
	function f:SetTexture(v) self.texture = v end
	function f:SetVertexColor(r, g, b) self.colour = { r, g, b } end
	function f:SetCooldown(s, d) self.cd = { s, d } end
	function f:Clear() self.cd = nil end
	function f:IsVisible() return self.shown end
	return f
end
CreateFrame = function(kind, _, _, template) local f = frame(kind) f.template = template return f end
InCombatLockdown = function() return combat end
GetCursorInfo = function() if cursor then return cursor[1], cursor[2], cursor[3], cursor[4] end end
ClearCursor = function() cursor = nil end
UIErrorsFrame = { AddMessage = function(_, m) errors[#errors + 1] = m end }
ERR_NOT_IN_COMBAT = "You can't do that while in combat"
PickupAction = function() slotCalls = slotCalls + 1 end
PlaceAction = function() slotCalls = slotCalls + 1 end
GetActionInfo = function() slotCalls = slotCalls + 1 end
UnitExists = function() return true end
local inRange, usable, noMana = true, true, false
C_Spell = {
	GetSpellName = function(id) return ({ [772] = "Rend", [6547] = "Rend" })[id] end,
	GetSpellTexture = function(id) return "spell" .. id end,
	GetSpellCooldown = function() return { startTime = 10, duration = 6 } end,
	IsSpellUsable = function() return usable, noMana end,
	IsCurrentSpell = function() return false end,
	IsSpellInRange = function() return inRange end,
	PickupSpell = function(id) cursor = { "spell", 1, "spell", id } end,
}
C_Item = {
	GetItemIconByID = function(id) return "item" .. id end, GetItemCount = function() return 5 end,
	IsItemInRange = function() return nil end, PickupItem = function(id) cursor = { "item", id } end,
}
C_Container = { GetItemCooldown = function() return 0, 0 end }
GetMacroInfo = function(i) if i == 3 or i == "Mine" then return "Mine", "macroicon" end end
GetMacroSpell = function() return nil end
PickupMacro = function(name) cursor = { "macro", 3 } end

local listened = {}
local ns = { app = true }
ns.Listen = function(e, fn) listened[e] = fn end
ns.Slot = {
	Skin = function(owner) local s = { icon = frame("icon"), box = frame("box") } owner.slot = s return s end,
	Cooldown = function(owner, cd) owner.slotCd = cd end,
	Empty = function(owner, e) owner.empty = e end,
	Selected = function(owner, on) owner.selected = on end,
	Flash = function(owner, on) owner.flash = on end,
	Secret = function() return false end,
	-- Wheel.lua's Slot.SetCooldown with plain values (wheel_spec covers the secret path).
	SetCooldown = function(cd, start, duration) if start and duration and duration > 0 then cd:SetCooldown(start, duration) else cd:Clear() end end,
	Press = function(owner, down) owner.pressed = down end,
}
local tip = { shown = false }
GameTooltip = tip
function tip:SetOwner(owner) self.owner, self.spell, self.shown = owner, nil, false end
function tip:IsOwned(owner) return self.owner == owner end
function tip:SetSpellByID(id) self.spell = id end
function tip:SetItemByID(id) self.item = id end
function tip:Show() self.shown = true end
function tip:Hide() self.shown = false end
local placed = 0
ns.TipPlace = function(t) assert(t == tip) placed = placed + 1 end
ns.GoActions = { EnsureMacro = function(row) return "FG " .. row[1] end }
ForeverGoUI = ns
assert(loadfile("app/src/main/assets/wow/addons/ForeverGo_Touch/Slotless.lua"))("ForeverGo", ns)
local S = ns.Slotless

-- Attributes per kind: a Max spell by name, a rank by its ID, an item as "item:ID", a macro by name.
local REND_MAX = { kind = "spell", id = 6547, name = "Rend", max = true }
local REND_1 = { kind = "spell", id = 772, name = "Rend" }
local POTION = { kind = "item", id = 929 }
local MINE = { kind = "macro", id = "Mine" }
local a = S.Attributes(REND_MAX) eq(a.type, "spell") eq(a.spell, "Rend", "Max: by name, the highest rank")
a = S.Attributes(REND_1) eq(a.spell, 772, "a rank: exactly that ID")
a = S.Attributes(POTION) eq(a.type, "item") eq(a.item, "item:929")
-- The game's own vehicle / override slot (the wheel's page 1 on such a bar): shown and used, never written.
a = S.Attributes({ kind = "action", id = 157 }) eq(a.type, "action") eq(a.action, 157) eq(S.Attributes(nil).action, nil)
a = S.Attributes(MINE) eq(a.type, "macro") eq(a.macro, "Mine")
eq(next(S.Attributes(nil)), nil, "nothing clears")
eq(S.Key(REND_MAX), "max:Rend") eq(S.Key(REND_1), "id:772") eq(S.Key(POTION), "item:929") eq(S.Key(MINE), "macro:Mine")

-- A button: secure action template, left clicks, draggable, our cooldown and count.
local stored
local b = S.Make("ForeverywhereTouchQuick1", nil, function(button, entry) stored = entry S.Set(button, entry) end)
eq(b.template, "SecureActionButtonTemplate") eq(b.clicks[1], "LeftButtonUp") eq(b.drag[1], "LeftButton") eq(b.attrs.action, nil, "no action slot")
-- A touch-down that becomes a drag must not cast: release only, whatever ActionButtonUseKeyDown says.
eq(#b.clicks, 1, "no LeftButtonDown") eq(b.attrs.useOnKeyDown, false, "acts on release")
eq(b.empty, true, "empty: the black disc")
assert(S.Set(b, REND_1))
-- Tap: the finger lands (enter: pressed), the app's left click at release casts; no tooltip at any point.
b.scripts.OnEnter(b) eq(b.pressed, true, "pressed as the finger lands") eq(tip.shown, false, "no tooltip on touch-down")
b.scripts.OnMouseDown(b, "LeftButton") eq(tip.shown, false, "no tooltip on a tap")
-- Hold: the app's right click at 450 ms shows it over the chat; right clicks are not registered, so no cast.
b.scripts.OnMouseDown(b, "RightButton")
eq(tip.shown, true, "a hold shows the tooltip") eq(tip.owner, b) eq(tip.spell, 772) eq(placed, 1, "placed over the chat")
for _, c in ipairs(b.clicks) do assert(not c:find("^Right"), "a hold never casts") end
b.scripts.OnLeave(b) eq(tip.shown, false, "hidden when the finger lifts (the app parks the cursor)") eq(b.pressed, false)
b.scripts.OnMouseDown(b, "RightButton") b.scripts.OnDragStart(b) eq(tip.shown, false, "hidden on a drag")
b.scripts.OnMouseDown(b, "RightButton") b.scripts.OnMouseDown(b, "LeftButton") eq(tip.shown, false, "hidden by a tap")
eq(b.attrs.type, "spell") eq(b.attrs.spell, 772) eq(b.icon.texture, "spell772") eq(b.fgCooldown.cd[2], 6, "its cooldown") eq(b.empty, false)
eq(S.Get(b), REND_1)
-- Usable greying, no mana blue, out of range red.
usable = false S.Update(b) eq(b.icon.colour[1], 0.4, "unusable: grey")
usable, noMana = false, true S.Update(b) eq(b.icon.colour[3], 1, "no mana: blue") eq(b.icon.colour[1], 0.5)
usable, noMana = true, false inRange = false S.Update(b) S.Range(b) eq(b.icon.colour[1], 0.8, "out of range: red") eq(b.icon.colour[2], 0.1)
inRange = true S.Update(b) S.Range(b) eq(b.icon.colour[1], 1, "in range: plain")
-- A wheel (action template) button: the HotKey becomes the native range dot, whose indicator needs the RANGE_INDICATOR text.
local hot = frame("hotkey") function hot:SetText(t) self.text = t end function hot:GetText() return self.text end
local seen
b.fgAction, b.HotKey, RANGE_INDICATOR, ActionButton_UpdateRangeIndicator = true, hot, "*", function(_, checks, inside) seen = { checks, inside, hot.text } end
inRange = false S.Range(b) eq(seen[1], true) eq(seen[2], false, "out of range reaches the indicator") eq(seen[3], "*", "dot text set first")
inRange = true S.Range(b) eq(seen[1], false, "in range: no dot (no grey one)")
b.fgAction, b.HotKey, RANGE_INDICATOR, ActionButton_UpdateRangeIndicator, inRange = nil, nil, nil, nil, true
assert(S.Set(b, POTION)) eq(b.attrs.type, "item") eq(b.attrs.spell, nil, "the old kind's attribute cleared") eq(b.fgCount.text, 5, "item count")
-- Combat: refused, nothing changed.
combat = true eq(S.Set(b, MINE), false) eq(b.attrs.type, "item") combat = false
assert(S.Clear(b)) eq(b.attrs.type, nil) eq(b.empty, true)

-- Native drop (OnReceiveDrag): what the cursor holds, the cursor let go, the owner stores it.
cursor = { "spell", 12, "spell", 772 }
b.scripts.OnReceiveDrag(b)
eq(stored.kind, "spell") eq(stored.id, 772) eq(stored.name, "Rend") eq(cursor, nil) eq(b.attrs.spell, 772)
cursor = { "macro", 3 } b.scripts.OnReceiveDrag(b) eq(stored.id, "Mine", "a macro by name")
-- Our book's drag: the book entry wins (a Max entry stays Max).
ns.Book = { DragEntry = function() return { spell = 6547, name = "Rend", max = true } end }
cursor = { "spell", 12, "spell", 6547 } b.scripts.OnReceiveDrag(b) eq(stored.max, true) eq(b.attrs.spell, "Rend") ns.Book = nil
-- A click while holding something places it and does not cast: no type for that click, back after it.
cursor = { "item", 929 } b.scripts.PreClick(b) eq(b.attrs.type, nil, "no cast on the dropping click") eq(stored.id, 929)
b.scripts.PostClick(b) eq(b.attrs.type, "item", "type back")
b.scripts.PreClick(b) eq(b.attrs.type, "item", "a plain click casts")
-- In combat: refused with the client's message, the cursor kept.
combat = true cursor = { "spell", 1, "spell", 772 } b.scripts.OnReceiveDrag(b)
eq(errors[1], "You can't do that while in combat") eq(stored.id, 929) eq(cursor[4], 772) combat = false cursor = nil

-- Book entries: spell, rank, item, macro, Go action (its character macro).
eq(S.FromBook({ spell = 6547, name = "Rend", max = true }).max, true)
eq(S.FromBook({ spell = 772, name = "Rend" }).max, nil)
eq(S.FromBook({ item = 929 }).kind, "item") eq(S.FromBook({ macro = "Mine" }).id, "Mine")
eq(S.FromBook({ entry = { "target" } }).id, "FG target", "a Go action: its macro")
-- To a wheel slot: picked up by id.
S.Pickup(REND_1) eq(cursor[4], 772) cursor = nil

eq(slotCalls, 0, "no action slot read, picked up or placed")

-- In combat every spell, item and action answer may be secret: comparing, adding or concatenating one errors (as the
-- client's "attempt to compare ... a secret number value"). Update and Range then run on every kind with no error, and the
-- cooldown widget still gets the values (or the duration object) untouched.
do
	local function boom() error("operated on a secret value", 2) end
	local SECRET = setmetatable({}, { __lt = boom, __le = boom, __eq = boom, __add = boom, __sub = boom, __concat = boom, __len = boom, __unm = boom })
	local DURATION = { duration = SECRET }
	local function all() return SECRET, SECRET, SECRET, SECRET end
	ns.Slot.Secret = function(...) for i = 1, select("#", ...) do if rawequal(select(i, ...), SECRET) then return true end end return false end
	ns.Slot.SetCooldown = function(cd, start, duration) if not (ns.Slot.Secret(start, duration)) then cd.cd = { start, duration } end end
	local saved = { C_Spell = C_Spell, C_Item = C_Item, C_Container = C_Container, C_ActionBar = C_ActionBar, GetActionInfo = GetActionInfo, GetMacroSpell = GetMacroSpell, UnitExists = UnitExists }
	C_Spell = {
		GetSpellName = C_Spell.GetSpellName, GetSpellTexture = C_Spell.GetSpellTexture,
		GetSpellCooldown = function() return { startTime = SECRET, duration = SECRET, isActive = SECRET } end,
		IsSpellUsable = all, IsCurrentSpell = all, IsSpellInRange = all,
	}
	C_Item = { GetItemIconByID = C_Item.GetItemIconByID, GetItemCount = all, IsItemInRange = all }
	C_Container = { GetItemCooldown = all }
	C_ActionBar = { GetActionTexture = function() return "act" end, GetActionCooldown = all, IsUsableAction = all, IsCurrentAction = all, GetActionCount = all, IsActionInRange = all }
	GetActionInfo, GetMacroSpell, UnitExists = all, all, function() return true end
	local kinds = { REND_1, POTION, MINE, { kind = "action", id = 157 } }
	for _, button in ipairs({ S.Make("ForeverywhereTouchQuick9", nil), b }) do
		for _, entry in ipairs(kinds) do
			button.fgEntry = entry
			local ok, err = pcall(function() S.Update(button) S.Range(button) end)
			assert(ok, entry.kind .. ": " .. tostring(err))
		end
	end
	-- The client's SetCooldown refuses secrets from addon code: a secret start or duration never reaches it.
	b.fgCooldown.cd = { "kept" }
	for _, entry in ipairs({ REND_1, POTION, { kind = "action", id = 157 } }) do
		b.fgEntry = entry S.Update(b)
		assert(b.fgCooldown.cd[1] == "kept", entry.kind .. ": no SetCooldown with secret values")
	end
	-- The duration API (as Blizzard's buttons and Controller Tweaks): its object, cleared when it returns nothing.
	C_Spell.GetSpellCooldownDuration = function() return DURATION end
	function b.fgCooldown:SetCooldownFromDurationObject(o) self.object = o end
	b.fgEntry = REND_1 S.Update(b)
	assert(b.fgCooldown.object == DURATION and b.fgCooldown.cd[1] == "kept", "spell: its duration object, SetCooldown untouched")
	C_Spell.GetSpellCooldownDuration = function() end
	local cleared
	function b.fgCooldown:Clear() cleared = true end
	b.fgCooldown.object = nil S.Update(b)
	assert(cleared and b.fgCooldown.object == nil and b.fgCooldown.cd[1] == "kept", "no duration object: cleared, never SetCooldown")
	-- Secret glow and cast events light nothing and raise nothing.
	assert(pcall(listened.SPELL_ACTIVATION_OVERLAY_GLOW_SHOW, SECRET), "secret glow event")
	assert(pcall(listened.UNIT_SPELLCAST_START, SECRET, nil, SECRET), "secret cast event")
	for k, v in pairs(saved) do _G[k] = v end
end
print("slotless_spec ok")
