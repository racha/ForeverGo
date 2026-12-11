-- Run from the repo root: lua app/src/test/lua/context_spec.lua
-- Context.lua: the main button's icon follows native's interactActions priority (MainActionBarFrame.lua:242-319), the red
-- attack flash follows melee / auto shot, secret or failed reads fall to the attack icon.
dofile("app/src/test/lua/guard.lua")
local ADDON = "app/src/main/assets/wow/addons/ForeverGo/"
local TOUCH = "app/src/main/assets/wow/addons/ForeverGo_Touch/"

local SECRET = setmetatable({}, { __eq = function() error("secret compared") end })
issecretvalue = function(v) return rawequal(v, SECRET) end

local world = {}
local function reset()
	world = { units = {}, loot = {}, interact = {}, inRange = {}, gameObject = {}, petMove = false, autoShot = false, meleeOn = false, cursorArt = {} }
end
reset()

UnitExists = function(unit) return world.units[unit] end
UnitIsGameObject = function(unit) return world.gameObject[unit] end
UnitHasLootInteraction = function(unit) return world.loot[unit] end
UnitIsInteractable = function(unit) return world.interact[unit] end
UnitIsInInteractRange = function(unit) return world.inRange[unit] end
C_PetInfo = { IsPetOrderMoveToPending = function() return world.petMove end }
C_Spell = {
	GetSpellTexture = function(id) return "spell-" .. id end,
	IsAutoRepeatSpell = function(id) return id == 75 and world.autoShot end,
	IsCurrentSpell = function(id) return id == 6603 and world.meleeOn end,
}
local cursorCalls = {}
SetUnitCursorTexture = function(texture, unit, _, _, _)
	cursorCalls[#cursorCalls + 1] = unit
	local art = world.cursorArt[unit]
	if art == "error" then error("blocked") end
	if not art then return false end

	texture.texture = art
	return true
end
local timers = {}
C_Timer = { After = function(_, fn) timers[#timers + 1] = fn end }
local function flush() local list = timers; timers = {}; for _, fn in ipairs(list) do fn() end end

local handlers, fired = {}, {}
local flash = { on = false, calls = 0 }
local icon = {}
function icon:SetTexture(t) self.texture = t end
local lockdown, settings, prints, deferred = false, { questSteps = true }, {}, {}
InCombatLockdown = function() return lockdown end
local main = { icon = icon, attrs = { type = "macro" }, hooks = {} }
function main:HookScript(name, fn) self.hooks[name] = fn end
function main:SetAttribute(k, v) self.attrs[k] = v end
function main:GetAttribute(k) return self.attrs[k] end
function main:CreateFontString()
	local fs = {}
	function fs:SetPoint() end
	function fs:SetText(t) self.text = t end
	main.caption = fs
	return fs
end
local ns = {
	app = {},
	Get = function(key) return settings[key] end,
	AfterCombat = function(key, fn) if lockdown then deferred[key] = fn else fn() end end,
	Print = function(msg) prints[#prints + 1] = msg end,
	Wheel = { main = main },
	Slot = {
		Secret = function(v) return issecretvalue(v) end,
		Flash = function(owner, on) flash.on, flash.calls, flash.owner = not not on, flash.calls + 1, owner end,
	},
}
function ns.Listen(event, fn) handlers[event] = handlers[event] or {}; table.insert(handlers[event], fn) end
function ns.Fire(event, ...) fired[#fired + 1] = { event, ... }; for _, fn in ipairs(handlers[event] or {}) do fn(...) end end

ForeverGoUI = ns

ForeverGoUI = ns
assert(loadfile(TOUCH .. "Context.lua"))("ForeverGo", ns)
local C = ns.Context

local function resolve(setup)
	reset()
	setup()
	return C.Resolve(C.Read())
end

local CURSOR = "Interface\\Cursor\\"
-- One case per native row, in order: each also holds every later row's condition, so the earlier row must win.
local cases = {
	{ "1 pet move-to", function() world.petMove = true; world.units.softinteract = true; world.inRange.softinteract = true; world.loot.softinteract = true end,
		"petmove", "Interface\\Icons\\Ability_Hunter_Pet_Goto" },
	{ "2 lootable soft interact", function() world.units.softinteract = true; world.inRange.softinteract = true; world.loot.softinteract = true; world.units.target = true; world.loot.target = true end,
		"interact", CURSOR .. "LootAll" },
	{ "3 soft interact", function() world.gameObject.softinteract = true; world.inRange.softinteract = true; world.units.target = true; world.loot.target = true end,
		"interact", CURSOR .. "Interact", "softinteract" },
	{ "4 lootable target in range", function() world.units.target = true; world.loot.target = true; world.inRange.target = true; world.interact.target = true end,
		"interact", CURSOR .. "LootAll" },
	{ "4 lootable target far", function() world.units.target = true; world.loot.target = true end, "interact", CURSOR .. "UnableLootAll" },
	{ "5 interactable target", function() world.units.target = true; world.interact.target = true; world.inRange.target = true end,
		"interact", CURSOR .. "Interact", "target" },
	{ "5 interactable target far", function() world.units.target = true; world.interact.target = true end, "interact", CURSOR .. "UnableInteract", "target" },
	{ "6 attackable target", function() world.units.target = true end, "attack", "spell-6603" },
	{ "8 soft enemy only", function() world.units.softenemy = true end, "attack", "spell-6603" },
	{ "10 no target", function() end, "attack", "spell-6603" },
}
for _, case in ipairs(cases) do
	local name, setup, kind, iconPath, cursorUnit = table.unpack(case)
	local row = resolve(setup)
	assert(row.kind == kind and row.icon == iconPath and row.cursorUnit == cursorUnit, name .. ": " .. row.kind .. " " .. tostring(row.icon))
end

-- A soft interact out of interact range falls through to the target rows.
local row = resolve(function() world.units.softinteract = true; world.loot.softinteract = true; world.units.target = true; world.interact.target = true end)
assert(row.kind == "interact" and row.cursorUnit == "target" and row.icon == CURSOR .. "UnableInteract", "soft interact out of range: target row")

-- Secret values and refused reads resolve to attack.
row = resolve(function()
	world.units.softinteract, world.inRange.softinteract, world.units.target, world.interact.target = SECRET, SECRET, SECRET, SECRET
	world.petMove = SECRET
end)
assert(row.kind == "attack" and row.icon == "spell-6603", "secret reads: attack")
local realLoot = UnitHasLootInteraction
UnitHasLootInteraction = function() error("restricted") end
row = resolve(function() world.units.target = true end)
assert(row.kind == "attack", "an erroring read falls through")
UnitHasLootInteraction = realLoot

-- Hunter auto shot: spell 75's icon.
row = resolve(function() world.autoShot = true end)
assert(row.icon == "spell-75", "auto shot icon")

-- Paint: the unit's own cursor art when SetUnitCursorTexture answers true, the file icon when it answers false or errors.
reset()
world.units.target, world.interact.target, world.inRange.target = true, true, true
world.cursorArt.target = "npc-vendor-cursor"
C.Paint()
assert(icon.texture == "npc-vendor-cursor" and cursorCalls[#cursorCalls] == "target" and C.Kind() == "interact", "unit cursor art")
world.cursorArt.target = nil
C.Paint()
assert(icon.texture == CURSOR .. "Interact", "SetUnitCursorTexture false: file icon")
world.cursorArt.target = "error"
C.Paint()
assert(icon.texture == CURSOR .. "Interact", "SetUnitCursorTexture refused: file icon")
local contextFires = 0
for _, f in ipairs(fired) do if f[1] == "FWT_CONTEXT" then contextFires = contextFires + 1 end end
assert(contextFires == 1 and fired[#fired][2] == "interact", "FWT_CONTEXT fires once per kind change")

-- Attack flash: on at PLAYER_ENTER_COMBAT, off at leave; auto shot also flashes; resync reads the current swing.
reset()
ns.Fire("PLAYER_ENTER_COMBAT")
assert(flash.on and flash.owner == ns.Wheel.main and icon.texture == "spell-6603" and C.Kind() == "attack", "attacking: flash on")
ns.Fire("PLAYER_LEAVE_COMBAT")
assert(not flash.on, "flash off")
world.autoShot = true
ns.Fire("START_AUTOREPEAT_SPELL")
assert(flash.on and icon.texture == "spell-75", "auto shot: flash and icon")
world.autoShot = false
ns.Fire("STOP_AUTOREPEAT_SPELL")
assert(not flash.on)
world.meleeOn = true
ns.Fire("PLAYER_ENTERING_WORLD")
assert(flash.on, "entering world resyncs the swing")
world.meleeOn = false
ns.Fire("PLAYER_LEAVE_COMBAT")
world.petMove = true
ns.Fire("PET_ORDER_MOVE_TO_PENDING_CHANGED")
assert(icon.texture == "Interface\\Icons\\Ability_Hunter_Pet_Goto" and C.Kind() == "petmove", "pet move-to paints at once")

-- The four target / equipment events paint only after the timer fires (next frame).
for _, event in ipairs({ "PLAYER_SOFT_INTERACT_CHANGED", "PLAYER_SOFT_ENEMY_CHANGED", "PLAYER_TARGET_CHANGED", "PLAYER_EQUIPMENT_CHANGED" }) do
	reset()
	icon.texture = "stale"
	world.units.softinteract, world.inRange.softinteract, world.loot.softinteract = true, true, true
	ns.Fire(event)
	assert(icon.texture == "stale" and #timers == 1, event .. " waits a frame")
	flush()
	assert(icon.texture == CURSOR .. "LootAll", event .. " paints next frame")
end

-- Quest steps -------------------------------------------------------------------------------------------------------------
local function panel() return { shown = false, IsShown = function(self) return self.shown end } end
local function button()
	local b = panel()
	b.shown, b.enabled, b.clicks = true, true, 0
	function b:IsEnabled() return self.enabled end
	function b:Click() self.clicks = self.clicks + 1 end
	return b
end
QuestFrame, GossipFrame = panel(), panel()
QuestFrameDetailPanel, QuestFrameProgressPanel, QuestFrameRewardPanel, QuestFrameGreetingPanel = panel(), panel(), panel(), panel()
QuestFrameAcceptButton, QuestFrameCompleteButton, QuestFrameCompleteQuestButton = button(), button(), button()
QuestInfoFrame = { itemChoice = 0 }
local quest = { guid = "Creature-1", available = {}, active = {}, choices = 0, selected = {} }
UnitGUID = function(unit) return unit == "npc" and quest.guid or nil end
GetNumAvailableQuests = function() return #quest.available end
GetAvailableQuestInfo = function(i) return false, 0, false, false, quest.available[i] end
GetNumActiveQuests = function() return #quest.active end
GetActiveTitle = function(i) return "q", quest.active[i].complete end
GetActiveQuestID = function(i) return quest.active[i].id end
GetNumQuestChoices = function() return quest.choices end
SelectAvailableQuest = function(i) quest.selected[#quest.selected + 1] = "available:" .. i end
SelectActiveQuest = function(i) quest.selected[#quest.selected + 1] = "active:" .. i end
C_GossipInfo = {
	GetAvailableQuests = function() return quest.gossipAvailable or {} end,
	GetActiveQuests = function() return quest.gossipActive or {} end,
	SelectAvailableQuest = function(id) quest.selected[#quest.selected + 1] = "gossip-available:" .. id end,
	SelectActiveQuest = function(id) quest.selected[#quest.selected + 1] = "gossip-active:" .. id end,
}
local function only(frame) for _, f in ipairs({ QuestFrameDetailPanel, QuestFrameProgressPanel, QuestFrameRewardPanel, QuestFrameGreetingPanel }) do f.shown = f == frame end end
-- A tap: down then up, each wrapped in PreClick / PostClick like the client's OnClick dispatch. The type the secure handler saw.
local function tap()
	local seen = {}
	for _, down in ipairs({ true, false }) do
		main.hooks.PreClick(main, "LeftButton", down)
		seen[#seen + 1] = main.attrs.type
		main.hooks.PostClick(main, "LeftButton", down)
	end
	return seen
end
local step = C.QuestStep

reset()
assert(step() == nil, "no quest UI: no step")

-- Greeting: available quests first, then completed turn-ins, each in display order; incomplete ones skipped.
QuestFrame.shown = true
only(QuestFrameGreetingPanel)
quest.available, quest.active = { 101, 102 }, { { id = 201, complete = false }, { id = 202, complete = true } }
local s = step()
assert(s.select == SelectAvailableQuest and s.value == 1 and s.caption == "Quest", "first available")
ns.Fire("QUEST_ACCEPTED", 101)
assert(step().value == 2, "accepted 101 is skipped")
ns.Fire("QUEST_ACCEPTED", 7, 102)
s = step()
assert(s.select == SelectActiveQuest and s.value == 2, "then the completed turn-in (incomplete 201 skipped); (index, id) arg order")
ns.Fire("QUEST_TURNED_IN", 202)
assert(step() == nil, "nothing left: the normal tap")

-- GUID loop guard: the same NPC offering 101 again (a repeatable) does not loop; another NPC starts clean.
quest.active = {}
quest.available = { 101 }
assert(step() == nil, "re-offered repeatable skipped for this NPC")
quest.guid = "Creature-2"
assert(step().value == 1, "a new NPC clears the handled list")

-- Detail -> Accept through the tap. The macro is off for both halves of the tap, the click happens once on release, and the
-- type comes back.
only(QuestFrameDetailPanel)
local seen = tap()
assert(seen[1] == nil and seen[2] == nil and main.attrs.type == "macro", "macro cleared for the tap, restored after")
assert(QuestFrameAcceptButton.clicks == 1, "Accept clicked once")
C.Paint()
assert(C.Kind() == "quest" and icon.texture == "Interface\\GossipFrame\\AvailableQuestIcon" and main.caption.text == "Accept", "icon and caption show the step")
QuestFrameAcceptButton.enabled = false
tap()
assert(QuestFrameAcceptButton.clicks == 1, "a disabled button is not clicked")

-- Progress -> Continue.
only(QuestFrameProgressPanel)
tap()
assert(QuestFrameCompleteButton.clicks == 1 and step().caption == "Continue")

-- Reward: several choices wait for the player's pick; one pick (or a single reward) turns in.
only(QuestFrameRewardPanel)
quest.choices, QuestInfoFrame.itemChoice = 3, 0
tap()
assert(QuestFrameCompleteQuestButton.clicks == 0 and step().caption == "Reward" and #prints == 1, "no turn-in before a pick")
QuestInfoFrame.itemChoice = 2
tap()
assert(QuestFrameCompleteQuestButton.clicks == 1, "turned in after the pick")
quest.choices, QuestInfoFrame.itemChoice = 1, 0
assert(step().button == QuestFrameCompleteQuestButton, "a single reward needs no pick")

-- Gossip: available first, then completed turn-ins; nothing quest-related left means the normal tap.
QuestFrame.shown, GossipFrame.shown = false, true
quest.gossipAvailable = { { questID = 301 } }
quest.gossipActive = { { questID = 401, isComplete = false }, { questID = 402, isComplete = true } }
tap()
assert(quest.selected[#quest.selected] == "gossip-available:301", "gossip available first")
ns.Fire("QUEST_ACCEPTED", 301)
tap()
assert(quest.selected[#quest.selected] == "gossip-active:402", "then the completed turn-in")
ns.Fire("QUEST_TURNED_IN", 402)
assert(step() == nil, "gossip with nothing quest-related: no step")
seen = tap()
assert(seen[1] == "macro" and seen[2] == "macro", "the normal tap keeps its macro")

-- Combat: off. The type is never touched in lockdown, the icon falls back to the normal rows, the caption empties.
quest.gossipAvailable = { { questID = 302 } }
lockdown = true
assert(step() == nil, "no step in combat")
local n = #quest.selected
seen = tap()
assert(seen[2] == "macro" and #quest.selected == n, "combat tap: macro, no step")
C.Paint()
assert(C.Kind() ~= "quest" and main.caption.text == "", "combat paints the normal icon")
lockdown = false

-- The Hub toggle.
settings.questSteps = false
assert(step() == nil, "questSteps off")
settings.questSteps = true
assert(step().value == 302)

-- Blizzard interact (experimental) ---------------------------------------------------------------------------------------
QuestFrame.shown, GossipFrame.shown = false, false
local BUTTON = "GamepadMainActionBarFramePageUnitTopCenteredAnchorTopBarActionButton5"
local loads = 0
C_AddOns = { IsAddOnLoaded = function() return _G[BUTTON] ~= nil end, LoadAddOn = function() loads = loads + 1 end }
assert(main.attrs["*macrotext1"] == nil, "off by default: Wheel's macro")

-- The addon does not load or has no such button: refused with a chat line, the button keeps its macro.
settings.blizzInteract = true
local printed = #prints
ns.Fire("FWT_SETTING", "blizzInteract")
assert(loads == 1 and main.attrs["*macrotext1"] == nil and #prints == printed + 1, "missing button: refused")

-- Loaded: press and release of Blizzard's button in the macro that outranks Wheel's "macrotext".
C_AddOns.LoadAddOn = function() loads = loads + 1; _G[BUTTON] = {} end
ns.Fire("FWT_SETTING", "blizzInteract")
assert(loads == 2 and main.attrs["*macrotext1"] == "/click " .. BUTTON .. " LeftButton 1\n/click " .. BUTTON .. " LeftButton 0", "macro set")
ns.Fire("FWT_SETTING", "blizzInteract")
assert(loads == 2, "an already loaded addon is not loaded again")

-- Kind "interact" becomes "blizzard" (Beacon bit 19 off); the icon stays Context's.
reset()
world.units.target, world.interact.target, world.inRange.target = true, true, true
C.Paint()
assert(C.Kind() == "blizzard" and icon.texture == CURSOR .. "Interact", "interact rows report blizzard, our icon")

-- In combat the change waits; off clears the macro and interact comes back.
lockdown = true
settings.blizzInteract = false
ns.Fire("FWT_SETTING", "blizzInteract")
assert(main.attrs["*macrotext1"] ~= nil and deferred["context:blizzard"], "deferred in combat")
lockdown = false
deferred["context:blizzard"]()
assert(main.attrs["*macrotext1"] == nil and C.Kind() == "interact", "off: Wheel's macro and the interact kind")

print("context_spec: ok")
