local clientId = ARGV[1]
local path = ARGV[2]
local status = tonumber(ARGV[3])
local latency = tonumber(ARGV[4])

local t = redis.call('TIME')
local seconds = tonumber(t[1])
local minute = math.floor(seconds / 60)

local statsKey = KEYS[1] .. ':' .. minute
local pathsKey = KEYS[2] .. ':' .. minute

redis.call('HINCRBY', statsKey, 'req', 1)
redis.call('HINCRBY', statsKey, 'latency_ms', latency)
if status == 429 then
  redis.call('HINCRBY', statsKey, 'limited', 1)
elseif status >= 500 then
  redis.call('HINCRBY', statsKey, 'err5xx', 1)
elseif status >= 400 then
  redis.call('HINCRBY', statsKey, 'err4xx', 1)
end
redis.call('EXPIRE', statsKey, 3600)

redis.call('PFADD', pathsKey, path)
redis.call('EXPIRE', pathsKey, 3600)

redis.call('ZADD', KEYS[3], seconds, clientId)
redis.call('ZREMRANGEBYSCORE', KEYS[3], 0, seconds - 3600)

return minute
