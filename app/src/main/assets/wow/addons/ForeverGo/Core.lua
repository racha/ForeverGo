-- ForeverGo core: namespace, settings, events and messages, the after-combat queue, screen geometry.
-- Loaded after Settings.lua (written by the Android app) and before every module. Modules never touch
-- ForeverGoAppSettings or ForeverGoDB themselves.
--
--   ns.OWNER[key]               "app", "shared" or nil (the addon's). App keys come only from Settings.lua appValues; addon
--                               keys from ForeverGoDB.settings > app defaults > DEFAULTS; shared keys from whichever side
--                               changed last (per-key epoch `at`, a tie goes to the app).
--   ns.Get(key)                 effective value. A v3 Settings.lua (older app): in-game override while its stamp matches the
--                               app's > app values > default.
--   ns.Set(key, value)          stores an in-game value (nil clears it), marks the settings dirty, fires FWT_SETTING(key).
--                               Refused (false) for app keys. With a v3 Settings.lua it is the old stamp-bound override.
--   ns.Dirty(on) / ns.IsDirty() saved data changed since load (settings, places, quick buttons, keys, drafts): it reaches disk
--                               only on a reload or logout, so the app reloads before it stops the game while this is set.
--   ns.On(key)                  true when the feature key and both masters (touch, addonUi) are on and /ftui off was
--                               not typed this session.
--   ns.Listen(event, fn)        fn(...) on a WoW event, or on a message (a name starting FWT_).
--   ns.Fire(msg, ...)           sends a message. One listener's error does not stop the others.
--   ns.AfterCombat(key, fn)     runs fn now when out of combat, else once at PLAYER_REGEN_ENABLED. A later job with
--                               the same key replaces the waiting one.
--   ns.CanTouch(frame)          false while the frame is protected and combat lockdown is on.
--   ns.Screen()                 UIParent width, height in UIParent units.
--   ns.Rect(name)               an overlay rect in UIParent units from the top-left: left, top, right, bottom; nil
--                               when the app turned that control off.
--   ns.Dock()                   the window area: { left, right, top, topWide, narrowRight, bottom }, UIParent units
--                               from the top-left (see ns.Fit).
--   ns.Fit(w, h, target)        scale, topInset for a w x h window (unscaled units): the largest scale <= target that
--                               fits the dock. A window narrower than the top button row's left edge uses the full
--                               height; a wider one starts below that row.
--   ns.SetPanelRight(x)/ns.PanelRight()  the docked window's right edge in UIParent units, or nil (Windows sets it,
--                               Bags reads it). A change fires FWT_DOCK_CHANGED.
--   ns.Print(msg)               one chat line.
--   ns.Dp(v) / ns.Unit(v)       dp -> UIParent units (1 dp = UIParent height / (screen height / density)), and back.
--   ns.Grid()                   the phone canvas in UIParent units: w, h, insets L T R B, gap (inside a cluster),
--                               cluster (between clusters). 1 dp = UIParent height / 384. Left inset is the cutout + 10.
--   ns.Session()                touch session live (touch and not sessionOff). ns.SetSession(on, mode) stores mode
--                               ("touch", "pad" or "desktop") on the character when it changes. ns.SessionKind() reads it.
--   ns.Element(def)             registers a movable HUD element: def = { id, name, frame, default = { point, x, y, scale,
--                               visible }, minScale, maxScale, apply = function(place), removable, blizz }. x, y are dp toward the
--                               screen centre from the anchor point. The saved place (CharDB.layout[id] or default) is applied
--                               out of combat, and again on FWT_LAYOUT. Returns def.
--   ns.Elements()               ordered list of defs. ns.Place(id) a copy of the effective place. ns.SetPlace(id, place) saves
--                               it and fires FWT_LAYOUT(id).
--   ns.Secure                   the session header (SecureHandlerStateTemplate): attribute "session" 1/0, shown only while the
--                               session is live. Modules parent their protected roots to it.
--   ns.SetEditing(on)           out of combat: Edit Mode clears the "type" of every button under ns.Secure, and puts it back.
--                               The first combat frame puts it back in restricted code.
-- Messages: FWT_READY (saved variables loaded), FWT_SETTING(key), FWT_ENABLED(on) (a master changed or /ftui on|off),
-- FWT_SCREEN (UI scale or display size changed), FWT_DOCK_CHANGED, FWT_LAYOUT(id), FWT_EDIT(on), FWT_ALERT(kind), FWT_PAGE(n).
local addonName, ns = ...
-- The app renders Settings.lua at launch and rewrites its heartbeat every 8 min while the game runs (TouchHeartbeat). The
-- client re-reads it at every UI load (login, character switch, /reload). A heartbeat older than this, or none, means the app
-- did not start this game or was killed: ForeverGo loads inert (no frame, event, hook, binding, CVar or Edit Mode layout),
-- and every other file returns at its top when ns.app is missing. GetServerTime is realm time and the phone clock is
-- network-synced; the 2 min over the refresh interval covers skew and a late write.
local HEARTBEAT_MAX_AGE = 600
local settings = type(ForeverGoAppSettings) == "table" and ForeverGoAppSettings
local beat = settings and tonumber(settings.heartbeat)
local now = GetServerTime and GetServerTime()
if not now or now <= 0 then now = time and time() end
if not (beat and now and now - beat <= HEARTBEAT_MAX_AGE) then return print("|cffe0b040ForeverGo|r: off, the ForeverGo app did not start this game.") end

ForeverGoUI = ns

local PREFIX = "|cffe0b040ForeverGo|r: "
local MARGIN, FLOOR_SCALE = 16, 0.6

ns.DEFAULTS = {
	touch = true, addonUi = true,
	dockLeft = true, oneWindow = true, windowScale = 1.15, dim = true, dimAlpha = 0.35, bigClose = true,
	winCharacter = true, winSpells = true, winMap = true, winSocial = true, winGroup = true, winCollections = true,
	winNpc = true, winBank = true, winMenus = true, winOther = true,
	bags = true, combinedBags = true, bagScale = 1.5,
	hud = true, hudTracker = true, questBox = true, hudMinimap = true, hudBuffs = true, hudChat = true, hudMicroMenu = true,
	chatPreview = true, chatPreviewLines = 3,
	beacon = true,
	wheel = true, wheelFold = false, wheelRow3Hide = true, wheelEmptyFade = true, wheelShadow = true, quickButtons = true, petCluster = true,
	hudHideBars = true, hudUnitFrames = true, winSideFit = true, itemMenu = true, touchStyle = true, padStyle = true,
	feelTargeting = true, feelCamera = true, autoLoot = true, bigNameplates = false, hideTutorials = true, castOnDown = false,
	questSteps = true, blizzInteract = false, stickLock = false, questBg = 0.35, questBgFade = true,
}

local app = settings
-- v3 is the pre-hub app: it sends every addon key in `values` and its stamp drops in-game overrides.
local legacy = (tonumber(app.v) or 3) < 4
local appValues = legacy and app.values or app.appValues
if type(appValues) ~= "table" then appValues = {} end
local appShared = type(app.shared) == "table" and app.shared or {}
local appDefaults = type(app.defaults) == "table" and app.defaults or {}
local appRects = type(app.rects) == "table" and app.rects or {}
local stamp = tonumber(app.stamp) or 0

-- Same rule as a shared key: the newer `at` wins, and a tie goes to the app. Settings.lua `session` is this launch
-- (its epoch is the launch heartbeat, not the one refreshed while the game runs), so a fresh launch beats a mode
-- remembered from the previous run. A /reload keeps the character's mode when that one is newer.
local function known(mode)
	if mode == "touch" or mode == "pad" or mode == "desktop" then return mode end
end

local function savedSession()
	local char = type(ForeverGoCharDB) == "table" and next(ForeverGoCharDB) and ForeverGoCharDB or ForeverywhereTouchCharDB
	local saved = type(char) == "table" and char.session
	if type(saved) ~= "table" then return nil, 0 end

	return known(saved.v), tonumber(saved.at) or 0
end

local function bootKind()
	local mine, mineAt = savedSession()
	local launch = type(app.session) == "table" and app.session or {}
	local launchV, launchAt = known(launch.v), tonumber(launch.at) or 0
	local newer = mine ~= nil and (launchV == nil or mineAt > launchAt)
	local mode = newer and mine or launchV or "touch"
	if mode == "pad" or mode == "desktop" then return mode end

	return "touch"
end

local kind = bootKind()
local sessionOff = kind ~= "touch"

ns.app = app

ns.OWNER = {
	touch = "app", addonUi = "app", uiMode = "app", stick = "app", stickAutoRun = "app", mic = "app", kbSwipe = "app",
	keyButtons = "app", modLatch = "app", twoFingerTurn = "app", padHandoff = "app", haptics = "app", padKeyboard = "app",
	padVoice = "app",
	wheel = "shared", stickLock = "shared", feelTargeting = "shared", feelCamera = "shared", autoLoot = "shared", castOnDown = "shared",
	bigNameplates = "shared", hideTutorials = "shared", combinedBags = "shared",
}

function ns.Print(msg) print(PREFIX .. tostring(msg)) end

local handlers, eventFrame = {}, CreateFrame("Frame")

local function run(fn, ...)
	local ok, err = pcall(fn, ...)
	if not ok then ns.Print("error skipped: " .. tostring(err)) end
end

function ns.Fire(msg, ...)
	local list = handlers[msg]
	if not list then return end

	for i = 1, #list do run(list[i], ...) end
end

function ns.Listen(event, fn)
	if not handlers[event] then
		handlers[event] = {}
		local valid = not (C_EventUtils and C_EventUtils.IsEventValid) or C_EventUtils.IsEventValid(event)
		if not event:find("^FWT_") and valid then eventFrame:RegisterEvent(event) end
	end
	local list = handlers[event]
	list[#list + 1] = fn
	if event == "FWT_READY" and ns.db then run(fn) end
end

eventFrame:SetScript("OnEvent", function(_, event, ...) ns.Fire(event, ...) end)

local function overrides()
	local saved = ns.db and ns.db.overrides
	if not saved or saved.stamp ~= stamp then return nil end

	return saved.values
end

local dirty = false

function ns.Dirty(on) dirty = not not on end

function ns.IsDirty() return dirty end

local function legacyGet(key)
	local values = overrides()
	if values and values[key] ~= nil then return values[key] end
	if key == "touch" and app.touch ~= nil then return app.touch end
	if appValues[key] ~= nil then return appValues[key] end

	return ns.DEFAULTS[key]
end

local function appGet(key)
	if appValues[key] ~= nil then return appValues[key] end
	if key == "touch" and app.touch ~= nil then return app.touch end

	return ns.DEFAULTS[key]
end

function ns.Get(key)
	if legacy then return legacyGet(key) end

	local owner = ns.OWNER[key]
	if owner == "app" then return appGet(key) end

	local saved = ns.db and ns.db.settings
	local mine = saved and saved.values[key]
	if owner == "shared" then
		local theirs = type(appShared[key]) == "table" and appShared[key] or {}
		local newer = mine ~= nil and (theirs.v == nil or (tonumber(saved.at[key]) or 0) > (tonumber(theirs.at) or 0))
		if newer then return mine end
		if theirs.v ~= nil then return theirs.v end
	end
	if mine ~= nil then return mine end
	if appDefaults[key] ~= nil then return appDefaults[key] end

	return ns.DEFAULTS[key]
end

function ns.Set(key, value)
	if not ns.db then return false end

	if legacy then
		local saved = ns.db.overrides
		if saved.stamp ~= stamp then saved = { stamp = stamp, values = {} } end
		saved.values[key] = value
		ns.db.overrides = saved
	else
		if ns.OWNER[key] == "app" then return false end

		local saved = ns.db.settings
		saved.values[key] = value
		saved.at[key] = value ~= nil and time() or nil
	end
	ns.Dirty(true)
	ns.Fire("FWT_SETTING", key)
	return true
end

function ns.On(key)
	if sessionOff or not ns.Get("touch") or not ns.Get("addonUi") then return false end

	return not not ns.Get(key)
end

function ns.Session() return not sessionOff and not not ns.Get("touch") end

function ns.SetSessionOff(off)
	sessionOff = not not off
	ns.Fire("FWT_ENABLED", not sessionOff)
end

-- Not ns.Dirty: a hand-off must not force a reload when the app stops the game. The client still writes this on /reload.
local function remember(mode)
	local char = ns.char
	if not char then return end

	local saved = char.session
	if type(saved) == "table" and saved.v == mode then return end

	char.session = { v = mode, at = time() }
end

function ns.SessionKind() return kind end

function ns.SetSession(on, mode)
	if mode ~= "touch" and mode ~= "pad" and mode ~= "desktop" then mode = on and "touch" or "pad" end
	if kind ~= mode then kind = mode; remember(kind) end
	ns.SetSessionOff(mode ~= "touch")
end

local waiting, order = {}, {}

function ns.AfterCombat(key, fn)
	if not InCombatLockdown() then return run(fn) end
	if not waiting[key] then order[#order + 1] = key end
	waiting[key] = fn
end

ns.Listen("PLAYER_REGEN_ENABLED", function()
	local keys, jobs = order, waiting
	order, waiting = {}, {}
	for i = 1, #keys do run(jobs[keys[i]]) end
end)

function ns.CanTouch(frame) return not (InCombatLockdown() and frame:IsProtected()) end

-- Edit Mode systems swap SetPoint, ClearAllPoints, SetScale and Hide for Lua that writes Edit Mode state
-- (EditModeSystemMixin:OnSystemLoad), so calling those from here taints it. The *Base copies are the original C methods.
function ns.Raw(frame, method, ...) return (frame[method .. "Base"] or frame[method])(frame, ...) end

-- Puts a Blizzard frame at point on UIParent, scale first: offsets are in the frame's own scale. A managed frame in its default
-- position is left alone, its container lays it out again on every pass.
function ns.MoveBlizz(frame, point, x, y, scale)
	if not (frame and frame.SetPoint) or not ns.CanTouch(frame) then return false end
	if frame.isManagedFrame and frame.IsInDefaultPosition and frame:IsInDefaultPosition() then return false end

	if scale then ns.Raw(frame, "SetScale", scale) end
	local s = frame.GetScale and frame:GetScale() or 1
	if not s or s == 0 then s = 1 end
	ns.Raw(frame, "ClearAllPoints")
	ns.Raw(frame, "SetPoint", point, UIParent, point, x / s, y / s)
	return true
end

function ns.Screen() return UIParent:GetWidth(), UIParent:GetHeight() end

local WHEEL_RESERVE_DP = 262
local elements, byId = {}, {}
local screenInfo = type(app.screen) == "table" and app.screen or {}

function ns.Dp(v)
	local h = tonumber(screenInfo.h) or 0
	local density = tonumber(screenInfo.density) or 0
	if h <= 0 or density <= 0 then return v end

	return v * UIParent:GetHeight() / (h / density)
end

function ns.Unit(v) return v / ns.Dp(1) end

-- Camera cutout depth in UIParent units (0 when the app reports none). It can be on either side edge.
function ns.Cutout() return ns.Dp(tonumber(screenInfo.cutout) or 0) end

-- One canvas for every touch HUD cluster. Insets are 10 top, 10 bottom, 16 right; the left inset clears the camera cutout.
local GRID_T, GRID_B, GRID_R, GRID_L, GRID_GAP, GRID_CLUSTER = 10, 10, 16, 10, 8, 16

function ns.Grid()
	local w, h = ns.Screen()
	local cut = ns.Cutout and ns.Cutout() or 0

	return {
		w = w, h = h,
		L = cut + ns.Dp(GRID_L), T = ns.Dp(GRID_T), R = ns.Dp(GRID_R), B = ns.Dp(GRID_B),
		gap = ns.Dp(GRID_GAP), cluster = ns.Dp(GRID_CLUSTER),
	}
end

-- An element's frame rect in UIParent units from the top-left, or nil while the frame has no position yet.
local function frameRect(frame)
	if not frame or not frame.GetRect then return nil end

	local l, b, w, h = frame:GetRect()
	if not l then return nil end

	local s = frame:GetEffectiveScale() / UIParent:GetEffectiveScale()
	local _, sh = ns.Screen()
	return l * s, sh - (b + h) * s, (l + w) * s, sh - b * s
end

function ns.Rect(name)
	local rect = appRects[name]
	if type(rect) == "table" then
		local w, h = ns.Screen()
		return rect[1] * w, rect[2] * h, rect[3] * w, rect[4] * h
	end

	local def = byId[name]
	if def then return frameRect(def.frame) end

	return nil
end

-- The right edge stops at the leftmost control whose centre is in the right half and below the top quarter of the screen.
local function rightLimit(w, h)
	local limit = w
	local function consider(l, t, r, b)
		if l and (l + r) / 2 > w * 0.5 and (t + b) / 2 > h * 0.25 then limit = math.min(limit, l) end
	end
	for _, rect in pairs(appRects) do
		if type(rect) == "table" then consider(rect[1] * w, rect[2] * h, rect[3] * w, rect[4] * h) end
	end
	for i = 1, #elements do
		local def = elements[i]
		if def.frame and not def.blizz and def.frame:IsShown() then consider(frameRect(def.frame)) end
	end
	-- Until Wheel.lua registers its element (or when it is off), keep the old 262 dp footprint of the spellwheel and its button column free.
	if not byId.wheel then limit = math.min(limit, w - ns.Dp(WHEEL_RESERVE_DP)) end

	return limit
end

-- Windows with the ForeverGo crest (the PortraitFrameTemplate corner: Hub.lua, Spellbook.lua) draw its ring CREST_RISE frame
-- units above their top. A window at scale (UIParent units per frame unit) whose crest may start at top (UIParent units from
-- the screen's top) puts its own top here: the whole crest on screen, 4 dp clear.
local CREST_RISE = 16
ns.CREST_RISE = CREST_RISE

function ns.CrestTop(top, scale) return top + ns.Dp(4) + CREST_RISE * scale end

-- The crest in that corner's round portrait. PortraitFrameTemplate's 62 unit slot at (-5, 7) and Blizzard's round mask inset
-- (2, 0, -2, -4): a 58 unit circle. Crest.tga's artwork (the banner's tips) reaches CREST_REACH of its half-width from the
-- centre; its corners are plain background. So it is scaled until that reach stays CREST_PAD of the circle's width clear of the
-- edge on every side, over a disc in that same background colour (the file's own bytes), so the corners melt into it.
local PORTRAIT, PORTRAIT_MASK = { size = 62, x = -5, y = 7, l = 2, t = 0, r = -2, b = 4 }, [[Interface\CharacterFrame\TempPortraitAlphaMask]]
local CREST_FILE, CREST_PAD, CREST_REACH, CREST_BACK = [[Interface\AddOns\ForeverGo\Crest]], 0.12, 65 / 64, { 16 / 255, 28 / 255, 37 / 255 }

-- The crest's side in a circle that wide; its artwork then spans circle * (1 - 2 * CREST_PAD).
function ns.CrestSize(circle) return circle * (1 - 2 * CREST_PAD) / CREST_REACH end

-- owner draws the textures (the window, or a holder above its fill); returns the crest, its disc and the mask.
function ns.CrestPortrait(owner)
	local P = PORTRAIT
	local mask = owner:CreateMaskTexture()
	mask:SetTexture(PORTRAIT_MASK, "CLAMPTOBLACKADDITIVE", "CLAMPTOBLACKADDITIVE")
	mask:SetPoint("TOPLEFT", owner, "TOPLEFT", P.x + P.l, P.y - P.t)
	mask:SetPoint("BOTTOMRIGHT", owner, "TOPLEFT", P.x + P.size + P.r, P.y - P.size + P.b)
	local back = owner:CreateTexture(nil, "OVERLAY", nil, 1)
	back:SetAllPoints(mask)
	back:SetColorTexture(CREST_BACK[1], CREST_BACK[2], CREST_BACK[3], 1)
	back:AddMaskTexture(mask)
	local crest = owner:CreateTexture(nil, "OVERLAY", nil, 2)
	local d = ns.CrestSize(P.size - P.l + P.r)
	crest:SetSize(d, d)
	crest:SetPoint("CENTER", mask, "CENTER", 0, 0)
	crest:SetTexture(CREST_FILE)
	crest:AddMaskTexture(mask)

	return crest, back, mask
end

function ns.Dock()
	local w, h = ns.Screen()
	local right = rightLimit(w, h) - MARGIN
	local rowLeft, rowTop, _, rowBottom = ns.Rect("topRow")
	local topWide, narrowRight = MARGIN, right
	if rowLeft and rowTop < h * 0.25 then
		topWide = rowBottom + MARGIN
		narrowRight = math.min(right, rowLeft - MARGIN)
	end

	-- The left edge also clears the camera cutout, which sits mid-height on the left in landscape.
	return { left = MARGIN + ns.Cutout(), right = right, top = MARGIN, topWide = topWide, narrowRight = narrowRight, bottom = h - MARGIN }
end

function ns.Fit(w, h, target)
	local dock = ns.Dock()
	local narrow = math.min(target, (dock.bottom - dock.top) / h)
	if w * narrow <= dock.narrowRight - dock.left then return math.max(narrow, FLOOR_SCALE), dock.top end

	local wide = math.min(target, (dock.bottom - dock.topWide) / h, (dock.right - dock.left) / w)
	return math.max(wide, FLOOR_SCALE), dock.topWide
end

local panelRight

function ns.PanelRight() return panelRight end

function ns.SetPanelRight(x)
	if x == panelRight then return end

	panelRight = x
	ns.Fire("FWT_DOCK_CHANGED")
end

ns.Listen("ADDON_LOADED", function(name)
	if name ~= addonName then return end

	-- The addon was ForeverywhereTouch: adopt its saved tables once (the app renamed the files), then drop the old names.
	if type(ForeverGoDB) ~= "table" or not next(ForeverGoDB) then ForeverGoDB = ForeverywhereTouchDB end
	if type(ForeverGoCharDB) ~= "table" or not next(ForeverGoCharDB) then ForeverGoCharDB = ForeverywhereTouchCharDB end
	ForeverywhereTouchDB, ForeverywhereTouchCharDB = nil, nil

	local db = type(ForeverGoDB) == "table" and ForeverGoDB or {}
	db.v = 1
	local old = type(db.overrides) == "table" and type(db.overrides.values) == "table" and db.overrides
	if legacy and not old then db.overrides = { stamp = stamp, values = {} } end
	if type(db.settings) ~= "table" then db.settings = {} end
	local settings = db.settings
	if type(settings.values) ~= "table" then settings.values = {} end
	if type(settings.at) ~= "table" then settings.at = {} end
	-- One time, on the first v4 Settings.lua: the app's old non-default prefs, then still-valid in-game overrides on top.
	if not legacy and type(app.import) == "table" and not settings.imported then
		for key, value in pairs(app.import) do settings.values[key] = value end
		for key, value in pairs(old and old.stamp == stamp and old.values or {}) do
			if ns.OWNER[key] ~= "app" then settings.values[key], settings.at[key] = value, time() end
		end
		settings.imported = true
		db.overrides = nil
	end
	if type(db.hud) ~= "table" then db.hud = {} end
	ForeverGoDB = db
	ns.db = db

	local char = type(ForeverGoCharDB) == "table" and ForeverGoCharDB or {}
	char.v = 1
	if type(char.layout) ~= "table" then char.layout = {} end
	if type(char.quick) ~= "table" then char.quick = { n = 0 } end
	-- Lasthavens shows no quick buttons until the player adds them; reset the earlier default of 2 once.
	if char.quickSeed ~= 1 then char.quick.n = 0; char.quickSeed = 1 end
	if type(char.page) ~= "number" then char.page = 1 end
	ForeverGoCharDB = char
	ns.char = char

	-- Whatever was set before this load is on disk now.
	ns.Dirty(false)
	ns.Fire("FWT_READY")
	for i = 1, #elements do ns.Fire("FWT_LAYOUT", elements[i].id) end
end)

for _, event in ipairs({ "UI_SCALE_CHANGED", "DISPLAY_SIZE_CHANGED" }) do
	ns.Listen(event, function() ns.Fire("FWT_SCREEN") end)
end

local function copy(place)
	local out = {}
	for k, v in pairs(place) do out[k] = v end

	return out
end

function ns.Elements() return elements end

function ns.Place(id)
	local def = byId[id]
	if not def then return nil end

	local saved = ns.char and ns.char.layout[id]
	return copy(type(saved) == "table" and saved or def.default)
end

local function samePlace(a, b)
	if type(a) ~= "table" or type(b) ~= "table" then return a == b end
	for k, v in pairs(a) do if b[k] ~= v then return false end end
	for k, v in pairs(b) do if a[k] ~= v then return false end end

	return true
end

function ns.SetPlace(id, place)
	if not byId[id] or not ns.char then return end

	if not samePlace(ns.char.layout[id], place) then ns.Dirty(true) end
	ns.char.layout[id] = copy(place)
	ns.Fire("FWT_LAYOUT", id)
end

local function applyPlace(def)
	local place = ns.Place(def.id)
	if def.apply then return def.apply(place) end

	local frame = def.frame
	if not frame then return end

	local point = place.point or "CENTER"
	local scale = place.scale or 1
	local x, y = ns.Dp(place.x or 0), ns.Dp(place.y or 0)
	if point:find("RIGHT") then x = -x end
	if point:find("TOP") then y = -y end
	frame:SetScale(scale)
	frame:ClearAllPoints()
	frame:SetPoint(point, UIParent, point, x / scale, y / scale)
	if frame.SetShown then frame:SetShown(place.visible ~= false) end
end

function ns.Element(def)
	if not byId[def.id] then elements[#elements + 1] = def end
	byId[def.id] = def
	if ns.char then ns.AfterCombat("layout:" .. def.id, function() applyPlace(def) end) end

	return def
end

ns.Listen("FWT_LAYOUT", function(id)
	local def = byId[id]
	if def then ns.AfterCombat("layout:" .. id, function() applyPlace(def) end) end
end)

ns.Listen("FWT_SCREEN", function()
	for i = 1, #elements do ns.Fire("FWT_LAYOUT", elements[i].id) end
end)

ns.Secure = CreateFrame("Frame", "ForeverywhereTouchSecure", UIParent, "SecureHandlerStateTemplate")

local function syncSecure()
	local secure = ns.Secure
	if not secure.SetAttribute then return end

	local live = ns.Session()
	secure:SetAttribute("session", live and 1 or 0)
	if secure.SetShown then secure:SetShown(live) end
end

-- Before Wheel.lua and Hud.lua build under this frame. FWT_READY repeats it once saved variables are normalized. A /reload in
-- combat skips it: the protected frame can't be shown then, and FWT_READY's AfterCombat catches up.
if not InCombatLockdown() then syncSecure() end
ns.Listen("FWT_READY", function() ns.AfterCombat("session", syncSecure) end)

-- _onstate-editing (self = ns.Secure): "1" moves each descendant's "type" to "fwt-type", "0" moves it back unless something
-- set a new type meanwhile. GetChildList in combat lists only protected frames, which are the ones with a type.
ns.EDIT_SNIPPET = [[
local on = newstate == "1"
local stack = newtable()
self:GetChildList(stack)
while #stack > 0 do
	local frame = tremove(stack)
	frame:GetChildList(stack)
	local kind, kept = frame:GetAttribute("type"), frame:GetAttribute("fwt-type")
	if on and kind then
		frame:SetAttribute("fwt-type", kind)
		frame:SetAttribute("type", nil)
	elseif not on and kept then
		if kind == nil then frame:SetAttribute("type", kept) end
		frame:SetAttribute("fwt-type", nil)
	end
end
]]
-- The buttons are live from the first combat frame even when the insecure PLAYER_REGEN_DISABLED handler is late or errors
-- (Touchbars COMBAT_SNIPPET, SPTouchBars.lua L746; MIT, Straw Dynamics / rollarz).
ns.COMBAT_SNIPPET = [[if newstate == "1" and self:GetAttribute("state-editing") == "1" then self:SetAttribute("state-editing", "0") end]]

if ns.Secure.SetAttribute and RegisterStateDriver then
	ns.Secure:SetAttribute("_onstate-editing", ns.EDIT_SNIPPET)
	ns.Secure:SetAttribute("_onstate-combat", ns.COMBAT_SNIPPET)
	RegisterStateDriver(ns.Secure, "combat", "[combat] 1; 0")
end

local function yes(fn, unit)
	local ok, v = pcall(fn, unit)
	if not ok or (issecretvalue and issecretvalue(v)) then return "?" end

	return v and "yes" or "no"
end

-- The active Edit Mode layout's name: Blizzard's presets come first in activeLayout's numbering (as Hud.lua combines them).
local function layoutName()
	local ok, info = pcall(C_EditMode and C_EditMode.GetLayouts)
	if not ok or type(info) ~= "table" then return "?" end

	local manager = EditModePresetLayoutManager
	local presets = manager and manager.GetCopyOfPresetLayouts and manager:GetCopyOfPresetLayouts() or {}
	local i = info.activeLayout or 0
	local layout = i <= #presets and presets[i] or (info.layouts or {})[i - #presets]

	return layout and layout.layoutName or "?"
end

-- Last 20 samples for /fgo status. A combat payload can be secret: store "secret", never test it.
local DIAG_CAP = 20

local function diagText(v)
	if issecretvalue and issecretvalue(v) then return "secret" end

	return tostring(v)
end

local function diagPush(key, row)
	if not ns.db then return end

	local list = ns.db[key]
	if type(list) ~= "table" then list = {}; ns.db[key] = list end
	list[#list + 1] = row
	while #list > DIAG_CAP do table.remove(list, 1) end
end

local function recordBlocked(addon, func)
	diagPush("blocked", {
		addon = diagText(addon), func = diagText(func), t = time(), combat = not not InCombatLockdown(),
	})
end

-- Active layout index and name; a secret index is never compared, so layoutName() is skipped.
local function activeLayout()
	local ok, info = pcall(C_EditMode and C_EditMode.GetLayouts)
	if not ok or type(info) ~= "table" then return "?", "?" end

	local i = info.activeLayout
	if issecretvalue and issecretvalue(i) then return "secret", "secret" end

	return i or "?", diagText(layoutName())
end

local function cvarStyle()
	if not GetCVar then return "?" end

	local ok, value = pcall(GetCVar, "InputDeviceInterfaceStyle")
	if not ok then return "?" end

	return diagText(value)
end

local function recordLayout(reason)
	local index, name = activeLayout()
	diagPush("layoutDiag", {
		t = time(), index = index, name = name, style = cvarStyle(),
		session = ns.Session() and "active" or "off", reason = reason,
	})
end

ns.Listen("ADDON_ACTION_BLOCKED", function(addon, func) recordBlocked(addon, func) end)
ns.Listen("ADDON_ACTION_FORBIDDEN", function(addon, func) recordBlocked(addon, func) end)
ns.Listen("EDIT_MODE_LAYOUTS_UPDATED", function() recordLayout("EDIT_MODE_LAYOUTS_UPDATED") end)
ns.Listen("PLAYER_ENTERING_WORLD", function() recordLayout("PLAYER_ENTERING_WORLD") end)
ns.Listen("FWT_ENABLED", function() recordLayout("FWT_ENABLED") end)
ns.Listen("CVAR_UPDATE", function(name)
	if (issecretvalue and issecretvalue(name)) or type(name) ~= "string" or name:lower() ~= "inputdeviceinterfacestyle" then return end

	recordLayout("CVAR_UPDATE")
end)

-- /forevergo status: one compact read-only block.
function ns.Status()
	local types = Enum and Enum.InputDeviceInterfaceType
	local style = tostring(GetCVar("InputDeviceInterfaceStyle")) == tostring(types and types.Gamepad or 1) and "controller" or "touch"
	local age = beat and (GetServerTime() - beat) .. " s" or "none"
	local version = C_AddOns and C_AddOns.GetAddOnMetadata and C_AddOns.GetAddOnMetadata(addonName, "Version") or "?"
	local soft = function(unit) return yes(UnitExists, unit) end
	local interact = yes(UnitExists, "softinteract") == "yes" and "yes" or yes(UnitIsGameObject, "softinteract")

	return {
		("ForeverGo %s · %s · heartbeat %s · style %s"):format(version, ns.Session() and "active" or "off", age, style),
		("soft enemy %s · interact %s · friend %s · kind %s"):format(soft("softenemy"), interact, soft("softfriend"), ns.Context and ns.Context.Kind() or "-"),
		("Edit Mode layout: %s"):format(layoutName()),
	}
end

function ns.SetEditing(on)
	if InCombatLockdown() or not ns.Secure.SetAttribute then return end

	ns.Secure:SetAttribute("state-editing", on and "1" or "0")
end

ns.Listen("FWT_ENABLED", function()
	ns.AfterCombat("session", syncSecure)
end)
