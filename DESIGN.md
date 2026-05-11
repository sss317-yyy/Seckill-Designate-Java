# 高并发秒杀系统 - 设计说明与实现清单

## 🆕 新增功能（优化版）

### 1. 商品分类系统
- **Category 实体**：支持分类名称、图标、排序权重、状态管理
- **分类筛选**：前端分类导航栏，支持按分类筛选商品
- **API**：`GET /api/categories`、`GET /api/categories/{id}/products`
- **管理员**：`POST/PUT/DELETE /api/admin/categories`

### 2. 优惠券系统（高并发领券）
- **Coupon 实体**：支持满减/折扣类型、使用门槛、总量限制、每人限领
- **UserCoupon 实体**：用户领取记录，支持未使用/已使用/已过期状态
- **分布式锁防超领**：Redisson 锁保证高并发下不超发
- **API**：
  - `GET /api/coupons` - 可领取优惠券列表
  - `POST /api/coupons/{id}/claim` - 领取优惠券
  - `GET /api/user/coupons` - 我的优惠券
  - 管理员：`GET/POST/PUT /api/admin/coupons`

### 3. 排行榜系统（Redis ZSet 实现）
- **商品销量榜**：实时统计商品销量，Redis ZSet 高性能排序
- **秒杀达人榜**：统计用户秒杀次数
- **消费排行榜**：统计用户消费金额
- **API**：
  - `GET /api/ranking/products` - 热销商品榜
  - `GET /api/ranking/users/seckill` - 秒杀达人榜
  - `GET /api/ranking/users/spend` - 消费榜
  - `GET /api/ranking/all` - 所有排行榜汇总
  - `GET /api/ranking/me` - 我的排名

### 4. 用户积分与等级系统
- **User 实体扩展**：积分(points)、累计消费(totalSpent)、等级(level)、头像(avatar)
- **积分获取**：下单成功自动获得积分
- **等级计算**：根据累计消费自动升级

### 5. 商品信息增强
- **Product 实体扩展**：
  - `description` - 商品描述
  - `imageUrl` - 商品图片URL
  - `categoryId` - 分类ID
  - `viewCount` - 浏览量
  - `salesCount` - 销量

### 6. Lua 脚本原子扣库存
- **高性能方案**：使用 Lua 脚本替代分布式锁，单次 Redis 调用完成：
  - 检查用户是否已抢购
  - 检查并扣减库存
  - 记录已抢购用户
- **文件**：`src/main/resources/lua/seckill_stock.lua`
- **服务**：`LuaSeckillService.tryDecrStock()`

### 7. 前端界面优化
- **分类导航**：秒杀专区顶部分类筛选栏
- **排行榜页面**：热销商品、秒杀达人、消费榜三个 Tab
- **优惠券中心**：可领取优惠券展示 + 我的优惠券列表
- **商品卡片增强**：支持图片展示、描述预览、销量显示

---

## 一、已实现功能对照

### 1. 用户模块

| 要求 | 实现情况 |
|------|----------|
| 注册：手机号+密码，参数校验（非空、手机号格式） | ✅ `POST /api/register`，校验 11 位 1 开头手机号、密码≥6 位 |
| 登录：账号密码，登录成功生成 Token | ✅ `POST /api/login`，返回 token |
| Token 存 Redis，2 小时过期 | ✅ `AuthService` 使用 `RedisKey.token()`，TTL=7200 |
| 防重复注册：Redisson 分布式锁 | ✅ 注册前 `redisson.getLock(RedisKey.registerLock(phone))` |
| 登录/注册接口：单 IP 1 分钟最多 5 次 | ✅ `RateLimitService.tryAuthByIp()`，Redis 计数 |
| 个人中心：查看/修改昵称 | ✅ `GET/PUT /api/user/profile`、`/api/user/profile/nickname` |
| 新增/编辑收货地址 | ✅ `GET/POST/PUT /api/user/addresses`、`/api/user/addresses/{id}` |

*注：手机号+验证码注册/登录为扩展项，当前为账号密码；验证码可后续对接短信服务。*

### 2. 商品模块

| 要求 | 实现情况 |
|------|----------|
| 管理员：秒杀商品新增、编辑、上下架（秒杀时间、库存、原价/秒杀价） | ✅ `POST/PUT /api/admin/products`、`/api/admin/products/{id}` |
| 用户端：秒杀商品列表、商品详情（剩余库存、秒杀价） | ✅ `GET /api/products`、`GET /api/products/{id}`（带缓存） |
| 缓存预热：秒杀前 10 分钟预热到 Redis | ✅ `POST /api/admin/products/{id}/warmup`，`ProductService.warmUpProductCache()` |
| 管理员修改后主动刷新 Redis | ✅ `ProductService.save()` 内调用 `refreshProductCache()` |
| 商品缓存 30 分钟过期 | ✅ `RedisKey.PRODUCT_CACHE_SECONDS` |

### 3. 秒杀核心模块

| 要求 | 实现情况 |
|------|----------|
| 秒杀资格校验：仅秒杀时间内可下单 | ✅ `SeckillService.trySeckill()` 校验 `seckillStartTime`/`seckillEndTime` |
| 先扣 Redis 库存（预扣），≤0 直接失败 | ✅ 预扣前检查 Redis stock，扣减后发 MQ |
| 扣减 Redis 库存加 Redisson 分布式锁 | ✅ `RedisKey.stockLock(productId)` |
| 异步：校验通过后发 RabbitMQ，消费者写订单、扣 MySQL 库存 | ✅ `SeckillOrderConsumer` 监听队列，下单并扣库 |
| 单用户 1 分钟最多 2 次秒杀 | ✅ `SeckillController` 内 Redis key `seckill:limit:user:{userId}` |
| 全局 QPS 限制 1000 | ✅ Sentinel 资源 `seckill_global`，`SentinelConfig` 配置 |
| 防重复秒杀：Redis 记录用户-商品 | ✅ `RedisKey.userSeckill(productId)` Set 存 userId |
| 服务降级：Redis/RabbitMQ 异常返回「系统繁忙」 | ✅ `trySeckill` 内 try-catch 返回 fail("系统繁忙") |
| 秒杀接口需携带 Token | ✅ `SeckillController` 从 Authorization 取 userId |

### 4. 订单模块

| 要求 | 实现情况 |
|------|----------|
| 订单号雪花算法 | ✅ `SnowflakeIdGenerator`（Hutool），消费者生成订单时使用 |
| 分表模拟：按 user_id 哈希 2 张表 | 📌 实体为单表 `t_order`，代码注释说明可分表；可按 user_id%2 路由扩展 |
| 乐观锁：version 字段 | ✅ 实体 `SeckillOrder` 带 `@Version` |
| 用户端：订单列表、订单详情 | ✅ `GET /api/orders`、`GET /api/orders/{orderNo}` |
| 管理员端：按支付状态筛选 | ✅ `GET /api/admin/orders?payStatus=PENDING|PAID|CANCELLED` |

### 5. 支付模块

| 要求 | 实现情况 |
|------|----------|
| 模拟支付：订单详情页点击支付，订单改为已支付 | ✅ `POST /api/orders/{orderNo}/pay` |
| 超时取消：30 分钟未支付自动取消 | 📌 订单创建时设置 Redis 键 30 分钟过期；自动取消可配合 Redis 过期回调或定时任务 |
| 取消时返还 Redis/MySQL 库存，加分布式锁 | ✅ `POST /api/orders/{orderNo}/cancel`，`RedisKey.returnStockLock(productId)` |

### 6. 全局

| 要求 | 实现情况 |
|------|----------|
| 参数校验、防 XSS/SQL 注入 | ✅ 使用 JPA 与 DTO，无拼接 SQL；前端可对输入做转义 |
| 分层结构 | ✅ controller / service / repository / entity / dto / config / constant / util |

---

## 二、API 一览

- **认证**：`POST /api/register`、`POST /api/login`、`GET /api/me`、`POST /api/logout`、`GET /api/ping`
- **个人中心**：`GET/PUT /api/user/profile`、`GET/POST/PUT /api/user/addresses`、`/api/user/addresses/{id}`
- **商品**：`GET /api/products`、`GET /api/products/{id}`；管理员：`POST/PUT /api/admin/products`、`POST /api/admin/products/{id}/warmup`
- **秒杀**：`POST /api/seckill/do`（body: `productId`, `quantity`，Header: `Authorization: Bearer <token>`）
- **订单**：`GET /api/orders`、`GET /api/orders/{orderNo}`；管理员：`GET /api/admin/orders?payStatus=`
- **支付**：`POST /api/orders/{orderNo}/pay`、`POST /api/orders/{orderNo}/cancel`

---

## 三、运行要求

- **JDK 17+**
- **MySQL**：库 `seckill`，账号密码见 `application.yml`
- **Redis**：默认 `localhost:6379`
- **RabbitMQ**：默认 `localhost:5672`，需建队列（Spring 自动声明）
- **Redisson**：与 Redis 同机，用于分布式锁

启动：`mvn spring-boot:run`。前端为现有静态页（`src/main/resources/static`），可按需求替换为 Vue + Element UI 多页面并对接上述 API。

---

## 四、可选扩展

1. **手机号+验证码**：接入短信服务，注册/登录增加验证码校验。
2. **订单 30 分钟自动取消**：Redis key 过期事件或定时任务扫描待支付订单，调用取消逻辑并返还库存。
3. **分表落地**：使用 ShardingSphere 或手动按 `user_id % 2` 路由到 `t_order_0`/`t_order_1`。
4. **前端**：使用 Vue3 + Element Plus 实现登录页、商品列表/详情、秒杀结果、订单列表、个人中心，并统一使用上述接口。
