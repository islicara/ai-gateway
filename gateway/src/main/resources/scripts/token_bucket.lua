local capacity = tonumber(ARGV[1])
local rpm = tonumber(ARGV[2])
local cost = tonumber(ARGV[3])

local override = redis.call('HMGET', KEYS[2], 'rpm', 'burst')
local overrideRpm = tonumber(override[1])
local overrideBurst = tonumber(override[2])
if overrideRpm ~= nil and overrideBurst ~= nil and overrideRpm > 0 and overrideBurst > 0 then
  rpm = math.min(rpm, overrideRpm)
  capacity = math.min(capacity, overrideBurst)
end
local rate = rpm / 60

local t = redis.call('TIME')
local now = tonumber(t[1]) * 1000 + math.floor(tonumber(t[2]) / 1000)

local data = redis.call('HMGET', KEYS[1], 'tokens', 'ts')
local tokens = tonumber(data[1])
local ts = tonumber(data[2])

if tokens == nil or ts == nil then
  tokens = capacity
  ts = now
end

local elapsed = math.max(0, now - ts)
tokens = math.min(capacity, tokens + (elapsed * rate / 1000))

local allowed = 0
local retry_ms = 0
if tokens >= cost then
  tokens = tokens - cost
  allowed = 1
else
  retry_ms = math.ceil((cost - tokens) * 1000 / rate)
end

redis.call('HSET', KEYS[1], 'tokens', tokens, 'ts', now)
redis.call('PEXPIRE', KEYS[1], math.max(1000, math.ceil(capacity / rate * 1000) * 2))

return string.format('%d,%d,%d,%d,%d', allowed, math.floor(tokens), retry_ms, rpm, capacity)
