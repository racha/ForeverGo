-- Run from the repo root: lua app/src/test/lua/actions_spec.lua
-- Actions library (data for the touch spellbook): every source from mocked client data, rank entries (Max first, then Rank N
-- newest first), what PlaceAction stores for Max Rank and Rank N, Max records following new ranks, badge keys and the wheel
-- map, search, the picker and Describe.
dofile("app/src/test/lua/guard.lua")
local function eq(a, b, msg) if a ~= b then error((msg or "") .. " expected " .. tostring(b) .. " got " .. tostring(a), 2) end end
local function names(list) local t = {} for _, e in ipairs(list) do t[#t + 1] = e.name end return table.concat(t, ",") end
local function find(list, name) for _, e in ipairs(list) do if e.name == name then return e end end end

local listeners = {}
local combat, cursor, cleared, down = false, nil, 0, false
local cursorX, cursorY = 400, 300

local noop = function() end
local function frame(template)
	local f = { shown = false, scripts = {}, hooks = {}, template = template, points = {}, alpha = 1 }
	setmetatable(f, { __index = function(_, k) if type(k) == "string" and k:match("^%u") then return noop end end })
	function f:SetPoint(...) self.points[#self.points + 1] = { ... } end
	function f:ClearAllPoints() self.points = {} end
	function f:SetSize(w, h) self.w, self.h = w, h end
	function f:SetHeight(h) self.h = h end
	function f:SetText(t) self.text = t end
	function f:GetText() return self.text end
	function f:SetTexture(t) self.texture = t end
	function f:SetAlpha(a) self.alpha = a end
	function f:SetEnabled(v) self.enabled = v end
	function f:LockHighlight() self.lit = true end
	function f:UnlockHighlight() self.lit = false end
	function f:SetScript(k, fn) self.scripts[k] = fn end
	function f:HookScript(k, fn) self.hooks[k] = fn end
	function f:Hide() self.shown = false end
	function f:Show() self.shown = true if self.scripts.OnShow then self.scripts.OnShow(self) end end
	function f:SetShown(v) self.shown = not not v end
	function f:IsShown() return self.shown end
	function f:IsVisible() return self.shown end
	function f:IsMouseOver() return self.over end
	function f:SetFrameStrata(v) self.strata = v end
	function f:CreateTexture() return frame() end
	function f:CreateFontString() return frame() end
	if template == "SearchBoxTemplate" then f.Instructions = frame() end
	return f
end

CreateFrame = function(_, name, _, template) local f = frame(template) f.name = name return f end
UIParent = frame()
UIParent.GetEffectiveScale = function() return 2 end
InCombatLockdown = function() return combat end
GetCursorInfo = function() return cursor and cursor[1], cursor and cursor[2] end
GetCursorPosition = function() return cursorX, cursorY end
ClearCursor = function() cleared = cleared + 1 cursor = nil end
IsMouseButtonDown = function() return down end

-- Spellbook: General (Attack, a racial, a profession tracker, a passive), Arms (two ranks of Heroic Strike, Rend, Charge), an
-- off-spec line that is skipped.
local SPELLS = {
	[6603] = { "Attack" }, [26297] = { "Berserking", "Racial" }, [2383] = { "Find Herbs" }, [12] = { "Passive" },
	[78] = { "Heroic Strike", "Rank 1" }, [284] = { "Heroic Strike", "Rank 2" }, [285] = { "Heroic Strike", "Rank 3" },
	[772] = { "Rend", "Rank 1" }, [100] = { "Charge", "Rank 1" }, [999] = { "Off spec" }, [5000] = { "Swift Horse" },
}
local book = {
	{ spellID = 6603, name = "Attack", iconID = 1 }, { spellID = 26297, name = "Berserking", iconID = 2 }, { spellID = 2383, name = "Find Herbs", iconID = 3 },
	{ spellID = 12, name = "Passive", isPassive = true },
	{ spellID = 78, name = "Heroic Strike", iconID = 4 }, { spellID = 284, name = "Heroic Strike", iconID = 4 }, { spellID = 772, name = "Rend", iconID = 5 },
	{ spellID = 100, name = "Charge", iconID = 6 }, { spellID = 999, name = "Off spec" },
}
local lines = { { name = "General", itemIndexOffset = 0, numSpellBookItems = 4 }, { name = "Arms", itemIndexOffset = 4, numSpellBookItems = 4 }, { name = "Fury", itemIndexOffset = 8, numSpellBookItems = 1, offSpecID = 2 } }
C_SpellBook = {
	GetNumSpellBookSkillLines = function() return #lines end,
	GetSpellBookSkillLineInfo = function(i) return lines[i] end,
	GetSpellBookItemInfo = function(i) return book[i] end,
}
C_Spell = {
	GetSpellName = function(id) return SPELLS[id] and SPELLS[id][1] end,
	GetSpellSubtext = function(id) return SPELLS[id] and SPELLS[id][2] end,
	GetSpellPowerCost = function(id) return id == 772 and { { cost = 10, name = "RAGE" } } or {} end,
	PickupSpell = function(id) cursor = { "spell", id } end,
}
RAGE = "Rage"

local macros = { [1] = "Mine", [2] = "FG:enemy", [121] = "Char" }
GetNumMacros = function() return 2, 1 end
GetMacroInfo = function(i) return macros[i], 7 end
GetMacroIndexByName = function(name) for i, n in pairs(macros) do if n == name then return i end end return 0 end
PickupMacro = function(i) cursor = { "macro", type(i) == "number" and i or GetMacroIndexByName(i) } end

local bags = { [0] = { { itemID = 6948, itemName = "Hearthstone", iconFileID = 8 }, { itemID = 2589, itemName = "Linen Cloth" } }, [1] = { { itemID = 118, itemName = "Potion", stackCount = 3 }, { itemID = 118, itemName = "Potion", stackCount = 2 } } }
C_Container = { GetContainerNumSlots = function(bag) return bags[bag] and #bags[bag] or 0 end, GetContainerItemInfo = function(bag, slot) return bags[bag][slot] end }
C_Item = { GetItemSpell = function(id) return id ~= 2589 and "Use" or nil end, PickupItem = function(id) cursor = { "item", id } end }

-- Action slots: PlaceAction swaps the cursor with the slot, PickupAction lifts it (as WoW).
local actions = {}
GetActionInfo = function(slot) local a = actions[slot] if a then return a[1], a[2] end end
GetActionTexture = function() return 9 end
GetActionText = function() return nil end
GetActionBarPage = function() return 1 end
PlaceAction = function(slot) local old = actions[slot] actions[slot] = cursor cursor = old end
PickupAction = function(slot) cursor = actions[slot] actions[slot] = nil end
C_ActionBar = { HasAction = function(a) return actions[a] ~= nil end }

local wheelButtons = {}
for i = 1, 12 do wheelButtons[i] = frame() wheelButtons[i].fwtIndex = i end
local selected = {}
local hubOpen, opened = true, {}
local ns = {
	app = {}, char = {},
	Dp = function(v) return v end, Unit = function(v) return v end, Print = noop,
	Listen = function(e, fn) listeners[e] = listeners[e] or {} table.insert(listeners[e], fn) end,
	AfterCombat = function(_, fn) if not combat then fn() end end,
	Wheel = { buttons = wheelButtons, PAGE_BARS = { [2] = 6, [3] = 5, [4] = 3 }, GEO = { pages = 4, inner = { n = 5 }, outer = { n = 7 } }, page = 1 },
	-- The wheel's stored sets (Wheel.lua): set -> button -> entry; page p shows set PageSet(p).
	wheelSets = {},
	GoActions = {
		List = function() return { { name = "Target enemy", icon = "go", entry = { "enemy" }, group = "Targeting" }, { name = "Sit", icon = "go2", entry = { "sit" }, group = "Movement" } } end,
		MacroName = function(short) return "FG:" .. short end,
		Pickup = function(entry) PickupMacro("FG:" .. entry[1]) return "FG:" .. entry[1] end,
	},
	Slot = { Skin = function(owner) owner.skin = { icon = frame() } return owner.skin end, Size = noop, Empty = noop, Selected = function(o, on) selected[o] = on end },
	Hub = { IsOpen = function() return hubOpen end, Close = function() hubOpen = false end, Open = function(id) hubOpen = true opened[#opened + 1] = id return true end },
}
local function fire(e, ...) for _, fn in ipairs(listeners[e] or {}) do fn(...) end end

ForeverGoUI = ns

ForeverGoUI = ns
assert(loadfile("app/src/main/assets/wow/addons/ForeverGo_Touch/Actions.lua"))("ForeverGo", ns)
local api = ns.Actions

-- Sources ------------------------------------------------------------------------------------------------------------------
actions[1] = { "spell", 6603 }                                -- on the wheel: page 1 slot 1
actions[61] = { "macro", 121 }                                -- bar 6 = wheel page 2 slot 1
local all = api.Load()
eq(names(all.class), "Attack,Heroic Strike,Rend,Charge", "Class: castable, not passive, not off-spec, one entry per name")
eq(names(all.racial), "Berserking", "Racial: spell id, General tab")
eq(names(all.professions), "Find Herbs", "Professions: by profession spell name")
eq(names(all.macros), "Mine,Char", "Macros: account then character, no FG:")
eq(all.macros[1].section, "Account macros") eq(all.macros[2].section, "Character macros")
eq(names(all.items), "Hearthstone,Potion", "Items: usable only, once each") eq(find(all.items, "Potion").sub, "x5", "stacks summed")
eq(all.bars, nil, "no Action bars section any more")
eq(names(all.go), "Target enemy,Sit") eq(all.go[1].key, "macro:FG:enemy") eq(all.go[1].section, "Targeting")
eq(all.mounts, nil, "no journals: no Mounts & toys")
eq(find(all.class, "Attack").section, "General") eq(find(all.class, "Rend").section, "Arms")

-- A German client: the racial subtext is not the English word, and an unlisted racial shares that subtext.
local keptBook = { book[1].name, book[2].name, book[3].name, book[4] }
local keptSpells = { SPELLS[6603][1], SPELLS[26297], SPELLS[2383][1] }
book[1].name, book[2].name, book[3].name = "Angreifen", "Berserker", "Kräutersuche"
book[4] = { spellID = 99999, name = "Schattenflucht", iconID = 9 }
SPELLS[6603][1], SPELLS[2383][1] = "Angreifen", "Kräutersuche"
SPELLS[26297] = { "Berserker", "Rassenfähigkeit" }
SPELLS[99999] = { "Schattenflucht", "Rassenfähigkeit" }
local de = api.Spells()
eq(names(de.racial), "Berserker,Schattenflucht", "German subtext files listed and unlisted racials")
eq(names(de.class), "Angreifen,Heroic Strike,Rend,Charge", "Attack stays a class spell")
eq(names(de.professions), "Kräutersuche", "profession ids still match the localised name")
book[1].name, book[2].name, book[3].name, book[4] = keptBook[1], keptBook[2], keptBook[3], keptBook[4]
SPELLS[6603][1], SPELLS[2383][1], SPELLS[26297], SPELLS[99999] = keptSpells[1], keptSpells[3], keptSpells[2], nil

-- Ranks: lowest first on the entry; SpellFor = the highest; the cost is the subtext.
local hs = find(all.class, "Heroic Strike")
eq(#hs.ranks, 2) eq(hs.ranks[2].rank, 2) eq(api.SpellFor(hs), 284, "Max") eq(find(all.class, "Rend").sub, "10 Rage") eq(hs.sub, "Arms")
eq(find(all.class, "Attack").ranks, nil, "no rank subtext: unranked")

-- Expand: Max first, then Rank 2, Rank 1; one known rank shows only Max; unranked stays one entry.
local hsList = api.Expand(hs)
eq(#hsList, 3) eq(hsList[1].max, true) eq(hsList[1].spell, 284) eq(hsList[1].name, "Heroic Strike")
eq(hsList[2].rank, 2) eq(hsList[2].spell, 284) eq(hsList[2].max, nil) eq(hsList[3].rank, 1) eq(hsList[3].spell, 78)
eq(api.SpellFor(hsList[3]), 78, "Rank 1 places its own id") eq(api.SpellFor(hsList[1]), 284)
local rend = api.Expand(find(all.class, "Rend"))
eq(#rend, 1) eq(rend[1].max, true) eq(rend[1].rank, 1)
eq(#api.Expand(find(all.class, "Attack")), 1) eq(api.Expand(find(all.class, "Attack"))[1].max, nil)

-- Picking: Max picks the top rank's ID, Rank 1 its own (for the engine's drag from the book).
hsList[1].pick() eq(cursor[2], 284, "Max picks the highest rank")
hsList[3].pick() eq(cursor[2], 78, "Rank 1 picks rank 1") cursor = nil
api.MaxSlots() eq(ns.char.actions.ranks, nil, "old per-name pins are gone") eq(api.MarkMax, nil) eq(api.SyncRanks, nil, "no slot records kept up")

-- Badge keys and the wheel map, from the wheel's stored entries (Slotless.Key): Max by name, fixed ranks by id.
ns.Slotless = { Key = function(e) return e and (e.kind == "spell" and (e.max and "max:" .. e.name or "id:" .. e.id) or e.kind .. ":" .. e.id) end }
local sets = ns.wheelSets
ns.Wheel.PageSet = function(page) return page == 1 and 7 or ns.Wheel.PAGE_BARS[page] end
ns.Wheel.Entry = function(set, i) return sets[set] and sets[set][i] end
sets[7] = { { kind = "spell", id = 6603 }, { kind = "spell", id = 284, name = "Heroic Strike", max = true }, { kind = "spell", id = 78 } }
sets[6] = { { kind = "macro", id = "Char" } }
sets[1] = { [4] = { kind = "spell", id = 772 } }
eq(api.EntryKey(hsList[1]), "max:Heroic Strike") eq(api.EntryKey(hsList[3]), "id:78") eq(api.EntryKey(all.macros[2]), "macro:Char")
local map = api.WheelMap()
eq(map["max:Heroic Strike"], "1·2") eq(map["id:78"], "1·3") eq(map["id:6603"], "1·1") eq(map["macro:Char"], "2·1") eq(map["id:284"], nil, "Max is not Rank 2")
eq(map["id:772"], nil, "page 1 shows the stance set on show, not set 1")
ns.Wheel.GEO.outer.n = 5 sets[7][12] = { kind = "spell", id = 100 } eq(api.WheelMap()["id:100"], nil, "hidden slots do not count") ns.Wheel.GEO.outer.n = 7 sets[7][12] = nil
eq(api.Placed(map)["max:Heroic Strike"], true)

-- Search -------------------------------------------------------------------------------------------------------------------
eq(names(api.Search(all.class, "HE")), "Heroic Strike", "any case") eq(#api.Search(all.items, "zz"), 0)

-- Mounts & toys with the journals.
C_MountJournal = { GetMountIDs = function() return { 1, 2 } end, GetMountInfoByID = function(id)
	if id == 1 then return "Swift Horse", 5000, 10, false, true, 0, false, false, 0, false, true end
	return "Not mine", 5001, 11, false, true, 0, false, false, 0, false, false
end }
C_ToyBox = { GetNumFilteredToys = function() return 2 end, GetToyFromIndex = function(i) return 90 + i end, GetToyInfo = function(id) return id, "Toy " .. id, 12 end, PickupToyBoxItem = function(id) cursor = { "item", id } end }
PlayerHasToy = function(id) return id == 91 end
all = api.Load()
eq(names(all.mounts), "Swift Horse,Toy 91", "collected mounts and owned toys") eq(all.mounts[1].section, "Mounts")
C_MountJournal, C_ToyBox = nil, nil

-- Picker ---------------------------------------------------------------------------------------------------------------------
local picks, told = {}, {}
ns.Fire = function(e, v) if e == "FWT_PICK" then told[#told + 1] = v or false end end
eq(api.Use(hs), false, "no pick: a tap does nothing here")
api.Pick("Bags", function(item) picks[#picks + 1] = item.name end)
eq(api.Picking(), "Bags") eq(told[1], "Bags")
eq(api.Use(hs), true) eq(picks[1], "Heroic Strike") eq(api.Picking(), nil, "one pick") eq(told[2], false)

-- Describe: what a fixed button stores (Max: the top rank; Rank N: its id). A Go action becomes its macro; items store nothing.
local d = api.Describe(hs) eq(d.kind, "spell") eq(d.spell, api.SpellFor(hs))
eq(api.Describe(api.Expand(hs)[3]).spell, 78)
d = api.Describe({ macro = "Mine", name = "Mine", icon = 7 }) eq(d.kind, "macro") eq(d.macro, "Mine")
ns.GoActions.EnsureMacro = function(entry) return "FG:" .. entry[1] end
d = api.Describe({ entry = { "sit" }, name = "Sit", icon = "go2" }) eq(d.macro, "FG:sit")
ns.GoActions.EnsureMacro = function() return nil end eq(api.Describe({ entry = { "sit" } }), nil, "no macro slot: nothing")
eq(api.Describe({ item = 6948 }), nil)

-- No frames, no hook on the wheel buttons.
for _, b in ipairs(wheelButtons) do eq(b.hooks.PostClick, nil, "no PostClick hook") end
-- Modern professions (GetProfessions: prof1 missing, prof2 set) come from their own book range.
book[20] = { spellID = 2259, name = "Alchemy", iconID = 13 }
GetProfessions = function() return nil, 7 end
GetProfessionInfo = function(i) if i == 7 then return "Alchemy", 13, 1, 75, 1, 19 end end
eq(names(api.Spells().professions), "Find Herbs,Alchemy", "a nil first profession does not stop the scan")
print("actions_spec: ok")
