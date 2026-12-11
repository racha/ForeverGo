-- Write guard, loaded first by every spec: dofile("app/src/test/lua/guard.lua").
-- Whatever mock a spec installs for a guarded WoW write is wrapped. A call whose nearest Lua caller is an addon file throws
-- unless that file is allowed. Edit Mode layout writes are allowed nowhere: the account's layouts sync to the player's PC.
-- Calls made by the spec itself pass, so setup and simulated users still work. Addon code wraps some writes in pcall, which
-- would swallow the throw, so every violation is also printed to stderr at once and makes the process exit 1 when the spec ends.
local ADDON = "/addons/ForeverGo[^/]*/"
local SELF = debug.getinfo(1, "S").source

local guard = { violations = {} }

local ANY = {}
local CVAR = { files = { ["Control.lua"] = true } }
local OVERRIDE = { files = { ["Control.lua"] = true, ["ForeverGo.lua"] = true } }

-- Global functions. Persistent bindings (SetBinding*, SaveBindings) are allowed nowhere; override bindings die with their owner.
local FUNCTIONS = {
	SetCVar = CVAR, SetTempCVar = CVAR, SetCVarBitfield = CVAR,
	SetBinding = ANY, SetBindingClick = ANY, SetBindingSpell = ANY, SetBindingItem = ANY, SetBindingMacro = ANY, SaveBindings = ANY, LoadBindings = ANY,
	SetOverrideBinding = OVERRIDE, SetOverrideBindingClick = OVERRIDE, SetOverrideBindingSpell = OVERRIDE, SetOverrideBindingItem = OVERRIDE,
	SetOverrideBindingMacro = OVERRIDE, ClearOverrideBindings = OVERRIDE,
}

-- API tables: an explicit rule, else any key matching a write prefix is allowed nowhere. Convert* and Get* are pure reads.
local APIS = {
	C_EditMode = { rules = {}, write = { "^Set", "^Save", "^Delete", "^Rename", "^Reset", "^Add", "^Remove", "^Import", "^OnLayout" } },
	C_CVar = { rules = { SetCVar = CVAR, SetTempCVar = CVAR, SetCVarBitfield = CVAR }, write = { "^Set", "^Reset" } },
}

-- Blizzard tables: the addon never writes them, except new SlashCmdList keys for its own commands.
local TABLES = { UISpecialFrames = "all", UIPanelWindows = "all", UIMenus = "all", UIChildWindows = "all", StaticPopupDialogs = "all", SlashCmdList = "existing" }

local function caller()
	for level = 3, 200 do
		local info = debug.getinfo(level, "Sl")
		if not info then return nil end
		if info.what ~= "C" and info.source ~= SELF then
			local file = info.source:match(ADDON .. "([^/]+)$")
			return file, file and (file .. ":" .. info.currentline)
		end
	end
end

local function violate(what, where)
	local msg = "guard: " .. where .. " wrote " .. what
	guard.violations[#guard.violations + 1] = msg
	io.stderr:write("*** " .. msg .. "\n" .. debug.traceback("", 3) .. "\n")
	error(msg, 0)
end

local function check(name, rule)
	local file, where = caller()
	if not file then return end
	if rule.files and rule.files[file] then return end
	violate(name, where)
end

local wrapped = setmetatable({}, { __mode = "k" })

local function wrap(name, rule, fn)
	if type(fn) ~= "function" or wrapped[fn] then return fn end
	local out = function(...) check(name, rule) return fn(...) end
	wrapped[out] = true
	return out
end

local function ruleFor(api, key)
	if api.rules[key] then return api.rules[key] end
	if type(key) ~= "string" then return nil end
	for _, prefix in ipairs(api.write) do if key:find(prefix) then return ANY end end
end

local proxies = setmetatable({}, { __mode = "k" })

local function proxy(real, onWrite)
	local p = setmetatable({}, {
		__index = real,
		__newindex = function(_, k, v) real[k] = onWrite(k, v) end,
		__len = function() return #real end,
		__pairs = function() return next, real, nil end,
	})
	proxies[p] = true
	return p
end

local function apiProxy(tableName, api, real)
	if type(real) ~= "table" or proxies[real] then return real end
	for k, v in pairs(real) do
		local rule = ruleFor(api, k)
		if rule then real[k] = wrap(tableName .. "." .. k, rule, v) end
	end
	return proxy(real, function(k, v)
		local rule = ruleFor(api, k)
		return rule and wrap(tableName .. "." .. k, rule, v) or v
	end)
end

local function blizzardProxy(tableName, mode, real)
	if type(real) ~= "table" or proxies[real] then return real end
	return proxy(real, function(k, v)
		local file, where = caller()
		if file and (mode == "all" or rawget(real, k) ~= nil) then violate(tableName .. "[" .. tostring(k) .. "]", where) end
		return v
	end)
end

local function guarded(key, value)
	if FUNCTIONS[key] then return wrap(key, FUNCTIONS[key], value) end
	if APIS[key] then return apiProxy(key, APIS[key], value) end
	if TABLES[key] then return blizzardProxy(key, TABLES[key], value) end
	return value
end

-- Guarded globals live in a shadow table so every assignment, even over an existing value, passes through __newindex.
local shadow = {}
for key in pairs(FUNCTIONS) do shadow[key], _G[key] = guarded(key, rawget(_G, key)), nil end
for key in pairs(APIS) do shadow[key], _G[key] = guarded(key, rawget(_G, key)), nil end
for key in pairs(TABLES) do shadow[key], _G[key] = guarded(key, rawget(_G, key)), nil end
assert(getmetatable(_G) == nil, "guard: _G already has a metatable")
setmetatable(_G, {
	__index = shadow,
	__newindex = function(t, k, v)
		if FUNCTIONS[k] or APIS[k] or TABLES[k] then shadow[k] = guarded(k, v) else rawset(t, k, v) end
	end,
})

-- A spec that provokes a violation on purpose clears it here, so the exit check stays green.
function guard.take()
	local out = guard.violations
	guard.violations = {}
	return out
end

-- Finalizers run on lua_close when the spec ends; a swallowed violation still fails the process.
guard.sentinel = setmetatable({}, { __gc = function()
	if #guard.violations == 0 then return end
	io.stderr:write("guard: " .. #guard.violations .. " violation(s)\n")
	os.exit(1, false)
end })

return guard
