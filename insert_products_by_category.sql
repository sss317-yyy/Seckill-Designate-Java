-- ============================================================
-- 秒杀专区分类商品数据填充
-- 说明：DataInitializer 插入的 8 个商品没有设置 category_id，
--       所以只有「全部商品」有数据。本脚本：① 给已有商品归类；
--       ② 为每个分类新增商品，保证每个分类栏都有商品。
-- 假设：分类 id 1=数码电子 2=家居生活 3=运动户外 4=美妆护肤 5=食品饮料
--       若你库中分类 id 或商品 id 不同，请先查表后自行改数字。
-- ============================================================

-- ---------- 第一步：给已有 8 个商品设置分类 ----------
-- 若你当前商品 id 不是 1~8，请先执行: SELECT id, name FROM product; 再改下面的 id
UPDATE product SET category_id = 1 WHERE id = 1;   -- 无线蓝牙耳机 -> 数码电子
UPDATE product SET category_id = 1 WHERE id = 2;   -- 智能手表 -> 数码电子
UPDATE product SET category_id = 1 WHERE id = 3;   -- 便携充电宝 -> 数码电子
UPDATE product SET category_id = 1 WHERE id = 4;   -- 机械键盘 -> 数码电子
UPDATE product SET category_id = 1 WHERE id = 7;   -- USB-C 扩展坞 -> 数码电子
UPDATE product SET category_id = 2 WHERE id = 5;   -- 保温杯 -> 家居生活
UPDATE product SET category_id = 2 WHERE id = 6;   -- 颈枕 -> 家居生活
UPDATE product SET category_id = 2 WHERE id = 8;   -- 降噪耳塞 -> 家居生活

-- ---------- 第二步：为各分类新增商品（价格单位：分） ----------
-- 秒杀时间：从当前时间起 24 小时内有效，可按需改

-- 数码电子 (category_id = 1) 补充
INSERT INTO product (name, description, image_url, category_id, stock, status, seckill_price, original_price, seckill_start_time, seckill_end_time, view_count, sales_count, created_at) VALUES
('无线鼠标 静音便携', '静音按键，适合办公学习', NULL, 1, 100, 1, 3900, 6900, NOW(), DATE_ADD(NOW(), INTERVAL 24 HOUR), 0, 0, NOW()),
('Type-C 快充线 1米', '支持快充，耐用编织线', NULL, 1, 200, 1, 1900, 3900, NOW(), DATE_ADD(NOW(), INTERVAL 24 HOUR), 0, 0, NOW()),
('手机支架 可调节', '桌面直播追剧必备', NULL, 1, 80, 1, 2900, 5900, NOW(), DATE_ADD(NOW(), INTERVAL 24 HOUR), 0, 0, NOW());

-- 家居生活 (category_id = 2) 补充
INSERT INTO product (name, description, image_url, category_id, stock, status, seckill_price, original_price, seckill_start_time, seckill_end_time, view_count, sales_count, created_at) VALUES
('收纳盒 桌面整理', '多规格可选，整洁有序', NULL, 2, 120, 1, 4900, 8900, NOW(), DATE_ADD(NOW(), INTERVAL 24 HOUR), 0, 0, NOW()),
('抱枕 北欧简约', '柔软舒适，多色可选', NULL, 2, 90, 1, 5900, 12900, NOW(), DATE_ADD(NOW(), INTERVAL 24 HOUR), 0, 0, NOW()),
('小夜灯 触摸调光', '温馨护眼，宿舍家用', NULL, 2, 70, 1, 3900, 7900, NOW(), DATE_ADD(NOW(), INTERVAL 24 HOUR), 0, 0, NOW());

-- 运动户外 (category_id = 3)
INSERT INTO product (name, description, image_url, category_id, stock, status, seckill_price, original_price, seckill_start_time, seckill_end_time, view_count, sales_count, created_at) VALUES
('瑜伽垫 加厚防滑', 'TPE材质，环保无异味', NULL, 3, 60, 1, 7900, 15900, NOW(), DATE_ADD(NOW(), INTERVAL 24 HOUR), 0, 0, NOW()),
('运动水杯 便携弹盖', '500ml  Tritan材质', NULL, 3, 100, 1, 4900, 9900, NOW(), DATE_ADD(NOW(), INTERVAL 24 HOUR), 0, 0, NOW()),
('跳绳 计数专业', '轴承设计，不绕绳', NULL, 3, 150, 1, 2900, 5900, NOW(), DATE_ADD(NOW(), INTERVAL 24 HOUR), 0, 0, NOW()),
('跑步腰包 手机钥匙', '轻便透气，夜跑反光', NULL, 3, 80, 1, 3900, 7900, NOW(), DATE_ADD(NOW(), INTERVAL 24 HOUR), 0, 0, NOW());

-- 美妆护肤 (category_id = 4)
INSERT INTO product (name, description, image_url, category_id, stock, status, seckill_price, original_price, seckill_start_time, seckill_end_time, view_count, sales_count, created_at) VALUES
('面膜 补水保湿 5片装', '温和不刺激，日常补水', NULL, 4, 200, 1, 2990, 5990, NOW(), DATE_ADD(NOW(), INTERVAL 24 HOUR), 0, 0, NOW()),
('护手霜 滋润不油腻', '秋冬必备，多款香型', NULL, 4, 150, 1, 1900, 3900, NOW(), DATE_ADD(NOW(), INTERVAL 24 HOUR), 0, 0, NOW()),
('唇膏 润唇保湿', '无香料，男女适用', NULL, 4, 180, 1, 2900, 5900, NOW(), DATE_ADD(NOW(), INTERVAL 24 HOUR), 0, 0, NOW()),
('洗脸巾 一次性 3包', '柔软厚实，干湿两用', NULL, 4, 100, 1, 3900, 7900, NOW(), DATE_ADD(NOW(), INTERVAL 24 HOUR), 0, 0, NOW());

-- 食品饮料 (category_id = 5)
INSERT INTO product (name, description, image_url, category_id, stock, status, seckill_price, original_price, seckill_start_time, seckill_end_time, view_count, sales_count, created_at) VALUES
('坚果礼盒 混合装 250g', '每日坚果，健康小食', NULL, 5, 80, 1, 1990, 3990, NOW(), DATE_ADD(NOW(), INTERVAL 24 HOUR), 0, 0, NOW()),
('速溶咖啡 拿铁 10条', '提神醒脑，办公室必备', NULL, 5, 120, 1, 2990, 5990, NOW(), DATE_ADD(NOW(), INTERVAL 24 HOUR), 0, 0, NOW()),
('茶包 茉莉花茶 20包', '清香解腻，冷泡热泡均可', NULL, 5, 100, 1, 1590, 3590, NOW(), DATE_ADD(NOW(), INTERVAL 24 HOUR), 0, 0, NOW()),
('饼干 夹心 整箱', '下午茶零食，多口味', NULL, 5, 90, 1, 4900, 9900, NOW(), DATE_ADD(NOW(), INTERVAL 24 HOUR), 0, 0, NOW());

-- ============================================================
-- 若你前端还有「数码家电」等其它分类，请先查分类 id：
--   SELECT id, name FROM category ORDER BY id;
-- 然后仿照上面格式，把 category_id 改成对应 id 再 INSERT 即可。
-- ============================================================
