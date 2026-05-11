-- 秒杀扣库存Lua脚本：原子操作，替代分布式锁方案
-- KEYS[1] = 库存key (seckill:stock:{productId})
-- KEYS[2] = 已秒杀用户集合key (seckill:seckill:done:{productId})
-- ARGV[1] = 用户ID
-- ARGV[2] = 扣减数量
-- 返回值：1=成功, 0=库存不足, -1=已抢购过

local stockKey = KEYS[1]
local doneKey = KEYS[2]
local userId = ARGV[1]··

local quantity = tonumber(ARGV[2])

-- 检查是否已抢购
local isMember = redis.call('SISMEMBER', doneKey, userId)
if isMember == 1 then
    return -1
end

-- 获取当前库存
local stock = tonumber(redis.call('GET', stockKey) or '0')
if stock < quantity then
    return 0
end

-- 扣减库存
redis.call('DECRBY', stockKey, quantity)

-- 记录已抢购
redis.call('SADD', doneKey, userId)
redis.call('EXPIRE', doneKey, 86400)

return 1
