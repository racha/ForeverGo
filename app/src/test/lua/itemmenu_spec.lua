-- Run: lua app/src/test/lua/itemmenu_spec.lua   (from the repo root)
dofile("app/src/test/lua/guard.lua")
local protectedCalls = {}
local function protected(name) return function() protectedCalls[#protectedCalls + 1] = name end end

local now, hooks, ready, cursorItem = 100, {}, nil, false
local ns = { app = {}, On = function() return true end, Dock = function() return { left = 8, topWide = 84 } end, Listen = function(ev, fn) if ev == "FWT_READY" then ready = fn end end }
local clicks = 0 -- Blizzard's own handlers, to prove a single tap is just their call
UIParent = { GetHeight = function() return 768 end, GetScale = function() return 0.5 end, GetEffectiveScale = function() return 0.5 end }
GetTime = function() return now end
CursorHasItem = function() return cursorItem end
GetCursorPosition = function() return 400, 300 end
hooksecurefunc = function(t, name, fn)
	local orig = t[name]
	t[name] = function(...) local r = orig and orig(...); fn(...) return r end
end
ContainerFrameItemButton_OnClick = function() clicks = clicks + 1 end
PaperDollItemSlotButton_OnClick = function() end
MerchantItemButton_OnClick = function() end
BankPanelItemButtonMixin = { OnClick = function() end }
UseContainerItem, UseInventoryItem, BuyMerchantItem = protected("UseContainerItem"), protected("UseInventoryItem"), protected("BuyMerchantItem")

local picked, quest = {}, { isQuestItem = true, questID = 77 }
local watched = {}
C_Container = {
	GetContainerItemLink = function() return "|Hitem:1|h[Thing]|h" end,
	GetContainerItemInfo = function() return { stackCount = 5, isLocked = false } end,
	GetContainerItemQuestInfo = function() return quest end,
	PickupContainerItem = function(b, s) picked[#picked + 1] = b .. ":" .. s end,
	UseContainerItem = protected("C_Container.UseContainerItem"),
}
C_QuestLog = {
	GetQuestWatchType = function(id) return watched[id] end,
	AddQuestWatch = function(id) watched[id] = 1 end,
	RemoveQuestWatch = function(id) watched[id] = nil end,
}
GetInventoryItemLink = function() return "|Hitem:2|h[Sword]|h" end
PickupInventoryItem = function(id) picked[#picked + 1] = "inv" .. id end
GetMerchantItemLink = function() return "|Hitem:3|h[Wares]|h" end
GetBuybackItemLink = function() return nil end
local inserted, opened, previewed, split = {}, {}, {}, {}
ChatFrameUtil = { InsertLink = function() return false end, OpenChat = function(l) opened[#opened + 1] = l end }
DressUpItemLink = function(l) previewed[#previewed + 1] = l end
StackSplitFrame = { OpenStackSplitFrame = function(_, n) split[#split + 1] = n end }
local tipHidden, tipShow = 0, nil
GameTooltip = { SetOwner = function() end, SetHyperlink = function() end, Hide = function() tipHidden = tipHidden + 1 end,
	Show = function() end }
GameTooltip_ShowCompareItem = function() end

local menus = {}
MenuUtil = { CreateContextMenu = function(owner, gen)
	local root, rows = {}, {}
	root.CreateButton = function(_, text, fn)
		local row = { text = text, fn = fn, enabled = true }
		row.SetEnabled = function(self, e) self.enabled = e end
		rows[#rows + 1] = row
		return row
	end
	root.CreateDivider = function() end
	gen(owner, root)
	local menu = { rows = rows, owner = owner, shown = true, IsShown = function(self) return self.shown end }
	for _, m in ipairs({ "SetScale", "ClearAllPoints", "SetPoint", "SetClampedToScreen" }) do
		menu[m] = function(self, ...) self[m .. "Args"] = { ... } end
	end
	menu.GetEffectiveScale = function(self) return self.SetScaleArgs[1] end
	menus[#menus + 1] = menu
	return menu
end }

local chunk = assert(loadfile("app/src/main/assets/wow/addons/ForeverGo_Touch/ItemMenu.lua"))
ForeverGoUI = ns
chunk("ForeverGo", ns)
ready()

local function texts(menu) local t = {} for i, r in ipairs(menu.rows) do t[i] = r.text end return table.concat(t, "|") end
local function btn(extra)
	local b = { GetBagID = function() return 1 end, GetID = function() return 4 end,
		GetBankTabID = function() return 6 end, GetContainerSlotID = function() return 2 end }
	for k, v in pairs(extra or {}) do b[k] = v end
	return b
end

-- single tap: Blizzard's handler runs, no menu
local b = btn()
ContainerFrameItemButton_OnClick(b, "LeftButton")
assert(clicks == 1 and #menus == 0, "single tap must not open a menu")

-- slow second tap: no menu
now = now + 1
ContainerFrameItemButton_OnClick(b, "LeftButton")
assert(#menus == 0, "slow taps are not a double tap")

-- double tap on a quest stack: full list
now = now + 0.2
ContainerFrameItemButton_OnClick(b, "LeftButton")
assert(#menus == 1, "double tap opens the menu")
local m = menus[1]
assert(texts(m) == "Link in chat|Preview|Split stack|Compare|Track quest|Pick up|Cancel|" .. "Hold the item to use, equip or sell", texts(m))
assert(m.rows[#m.rows].enabled == false, "hint line is disabled")
-- scale: min(4.49, 3.63) is capped at MAX_SCALE 2.6
local s = m.SetScaleArgs[1]
assert(math.abs(s - 0.5 * 2.6) < 1e-9, s)
assert(ns.ItemMenu.scaleFor(3) <= 2.6 and ns.ItemMenu.scaleFor(30) >= 1)
-- anchored to the dock: TOPLEFT of UIParent at (dock.left + 8, -topWide), in menu units
local pt = m.SetPointArgs
assert(pt[1] == "TOPLEFT" and pt[3] == "TOPLEFT" and math.abs(pt[4] - 16 * 0.5 / 1.3) < 1e-9 and math.abs(pt[5] + 84 * 0.5 / 1.3) < 1e-9 and m.SetClampedToScreenArgs[1] == true, table.concat({ tostring(pt[4]), tostring(pt[5]) }, ","))
-- tooltip hidden on open, and again when one shows while the menu is open, except our Compare
assert(tipHidden == 1, "tooltip hidden on open")
GameTooltip:Show()
assert(tipHidden == 2, "tooltip hidden while open")

-- run every entry: no protected call, expected effects
for _, r in ipairs(m.rows) do r.fn() end
GameTooltip:Show()
assert(tipHidden == 2, "Compare tooltip stays")
m.shown = false
GameTooltip:Show()
assert(tipHidden == 2, "closed menu: tooltip untouched")
assert(#protectedCalls == 0, table.concat(protectedCalls, ","))
assert(opened[1] and previewed[1] and split[1] == 5 and picked[1] == "1:4" and watched[77], "entries act")
m.rows[5].fn() -- now tracked -> remove is not in this list, but toggling works through a rebuilt menu
local list = ns.ItemMenu.entries({ link = "x", owner = b, questID = 77 })
assert(list[4].text == "Untrack quest")

-- non-quest single item: no split, no track
quest = { isQuestItem = false }
C_Container.GetContainerItemInfo = function() return { stackCount = 1 } end
now = now + 5
local b2 = btn()
ContainerFrameItemButton_OnClick(b2, "LeftButton"); now = now + 0.1; ContainerFrameItemButton_OnClick(b2, "LeftButton")
assert(texts(menus[2]) == "Link in chat|Preview|Compare|Pick up|Cancel|Hold the item to use, equip or sell", texts(menus[2]))

-- hold = right click resets the count; cursor item suppresses the menu
now = now + 5
local b3 = btn()
ContainerFrameItemButton_OnClick(b3, "LeftButton"); ContainerFrameItemButton_OnClick(b3, "RightButton"); ContainerFrameItemButton_OnClick(b3, "LeftButton")
assert(#menus == 2, "right click breaks the double tap")
now = now + 5; cursorItem = true
ContainerFrameItemButton_OnClick(b3, "LeftButton"); ContainerFrameItemButton_OnClick(b3, "LeftButton")
assert(#menus == 2, "no menu while carrying an item"); cursorItem = false

-- paper doll, merchant, bank
now = now + 5
local p = btn()
PaperDollItemSlotButton_OnClick(p, "LeftButton"); PaperDollItemSlotButton_OnClick(p, "LeftButton")
assert(texts(menus[3]):find("^Link in chat|Preview|Compare|Pick up|Cancel"), texts(menus[3]))
now = now + 5
local mer = btn()
MerchantItemButton_OnClick(mer, "LeftButton"); MerchantItemButton_OnClick(mer, "LeftButton")
assert(texts(menus[4]) == "Link in chat|Preview|Compare|Cancel|Hold the item to use, equip or sell", texts(menus[4]))
now = now + 5
C_Container.GetContainerItemInfo = function() return { stackCount = 20 } end
local bank = btn()
BankPanelItemButtonMixin.OnClick(bank, "LeftButton"); BankPanelItemButtonMixin.OnClick(bank, "LeftButton")
assert(texts(menus[5]):find("Split stack"), texts(menus[5]))
for _, r in ipairs(menus[3].rows) do r.fn() end
for _, r in ipairs(menus[5].rows) do r.fn() end
assert(#protectedCalls == 0, "no protected calls")

-- gate off
ns.On = function() return false end
now = now + 5
local g = btn()
ContainerFrameItemButton_OnClick(g, "LeftButton"); ContainerFrameItemButton_OnClick(g, "LeftButton")
assert(#menus == 5, "addonUi off: no menu")
print("itemmenu_spec ok")
