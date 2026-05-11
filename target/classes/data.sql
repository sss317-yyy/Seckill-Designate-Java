-- 数据初始化脚本
-- 包含：管理员账号、测试用户、秒杀商品、优惠券等

-- ============================================
-- 1. 用户数据 (密码均为: 123456，BCrypt加密)
-- ============================================

-- 管理员账号
INSERT INTO users (phone, password, nickname, role, points, total_spent, level, avatar, created_at) VALUES
('13800138000', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5Eu', '超级管理员', 'ADMIN', 999999, 0, 5, '/avatar/admin.png', NOW()),
('13800138001', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5Eu', '运营管理员', 'ADMIN', 500000, 0, 4, '/avatar/admin2.png', DATE_SUB(NOW(), INTERVAL 1 DAY));

-- 普通用户 (20个测试账号)
INSERT INTO users (phone, password, nickname, role, points, total_spent, level, avatar, created_at) VALUES
('13900139001', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5Eu', '秒杀达人', 'USER', 8500, 1250000, 5, '/avatar/user1.png', DATE_SUB(NOW(), INTERVAL 30 DAY)),
('13900139002', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5Eu', '购物狂', 'USER', 6200, 890000, 4, '/avatar/user2.png', DATE_SUB(NOW(), INTERVAL 28 DAY)),
('13900139003', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5Eu', '省钱小能手', 'USER', 4800, 520000, 4, '/avatar/user3.png', DATE_SUB(NOW(), INTERVAL 25 DAY)),
('13900139004', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5Eu', '剁手党', 'USER', 3500, 380000, 3, '/avatar/user4.png', DATE_SUB(NOW(), INTERVAL 22 DAY)),
('13900139005', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5Eu', '优惠券收藏家', 'USER', 7200, 980000, 4, '/avatar/user5.png', DATE_SUB(NOW(), INTERVAL 20 DAY)),
('13900139006', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5Eu', '深夜抢购王', 'USER', 5600, 670000, 3, '/avatar/user6.png', DATE_SUB(NOW(), INTERVAL 18 DAY)),
('13900139007', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5Eu', '数码控', 'USER', 8900, 1560000, 5, '/avatar/user7.png', DATE_SUB(NOW(), INTERVAL 15 DAY)),
('13900139008', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5Eu', '品质生活', 'USER', 4200, 450000, 3, '/avatar/user8.png', DATE_SUB(NOW(), INTERVAL 14 DAY)),
('13900139009', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5Eu', '智能家居迷', 'USER', 6800, 820000, 4, '/avatar/user9.png', DATE_SUB(NOW(), INTERVAL 12 DAY)),
('13900139010', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5Eu', '极客玩家', 'USER', 9300, 2100000, 5, '/avatar/user10.png', DATE_SUB(NOW(), INTERVAL 10 DAY)),
('13900139011', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5Eu', '宝妈优选', 'USER', 3100, 290000, 3, '/avatar/user11.png', DATE_SUB(NOW(), INTERVAL 8 DAY)),
('13900139012', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5Eu', '学生党', 'USER', 1800, 150000, 2, '/avatar/user12.png', DATE_SUB(NOW(), INTERVAL 7 DAY)),
('13900139013', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5Eu', '上班族', 'USER', 5400, 610000, 3, '/avatar/user13.png', DATE_SUB(NOW(), INTERVAL 6 DAY)),
('13900139014', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5Eu', '潮流先锋', 'USER', 7600, 1120000, 4, '/avatar/user14.png', DATE_SUB(NOW(), INTERVAL 5 DAY)),
('13900139015', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5Eu', '美妆达人', 'USER', 4500, 380000, 3, '/avatar/user15.png', DATE_SUB(NOW(), INTERVAL 4 DAY)),
('13900139016', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5Eu', '运动健将', 'USER', 2900, 260000, 2, '/avatar/user16.png', DATE_SUB(NOW(), INTERVAL 3 DAY)),
('13900139017', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5Eu', '美食家', 'USER', 3600, 320000, 3, '/avatar/user17.png', DATE_SUB(NOW(), INTERVAL 2 DAY)),
('13900139018', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5Eu', '旅行爱好者', 'USER', 5100, 480000, 3, '/avatar/user18.png', DATE_SUB(NOW(), INTERVAL 1 DAY)),
('13900139019', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5Eu', '音乐发烧友', 'USER', 7800, 1350000, 4, '/avatar/user19.png', NOW()),
('13900139020', '$2a$10$N.zmdr9k7uOCQb376NoUnuTJ8iAt6Z5EHsM8lE9lBOsl7iAt6Z5Eu', '新手小白', 'USER', 500, 0, 1, '/avatar/default.png', NOW());

-- ============================================
-- 2. 商品分类
-- ============================================
INSERT INTO category (name, sort_order, status, created_at) VALUES
('手机数码', 1, 1, NOW()),
('电脑办公', 2, 1, NOW()),
('家用电器', 3, 1, NOW()),
('智能家居', 4, 1, NOW()),
('影音娱乐', 5, 1, NOW()),
('运动户外', 6, 1, NOW()),
('美妆个护', 7, 1, NOW()),
('食品饮料', 8, 1, NOW());

-- ============================================
-- 3. 秒杀商品 (30个热门商品)
-- ============================================

-- 手机数码类 (8个)
INSERT INTO product (name, description, image_url, category_id, stock, status, seckill_price, original_price, seckill_start_time, seckill_end_time, view_count, sales_count, created_at) VALUES
('iPhone 15 Pro 256GB', '苹果年度旗舰，A17 Pro芯片，钛金属机身，支持USB-C', 'https://img.example.com/iphone15pro.jpg', 1, 50, 1, 799900, 899900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 7 DAY), 15230, 423, NOW()),
('iPhone 15 128GB', '灵动岛设计，4800万像素主摄，A16仿生芯片', 'https://img.example.com/iphone15.jpg', 1, 80, 1, 599900, 699900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 7 DAY), 12500, 356, NOW()),
('华为 Mate 60 Pro', '麒麟9000S芯片，卫星通话，玄武钢化昆仑玻璃', 'https://img.example.com/mate60pro.jpg', 1, 30, 1, 699900, 799900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 5 DAY), 28900, 567, NOW()),
('小米14 Pro 12+256GB', '徕卡光学镜头，骁龙8 Gen3，2K超视感屏', 'https://img.example.com/xiaomi14pro.jpg', 1, 100, 1, 499900, 549900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 7 DAY), 8900, 234, NOW()),
('Redmi K70 Pro', '狂暴引擎3.0，第二代2K屏，120W神仙秒充', 'https://img.example.com/k70pro.jpg', 1, 150, 1, 329900, 379900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 7 DAY), 6700, 189, NOW()),
('AirPods Pro 2', '主动降噪，自适应通透模式，空间音频', 'https://img.example.com/airpodspro2.jpg', 1, 200, 1, 189900, 249900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 7 DAY), 11200, 678, NOW()),
('Sony WH-1000XM5', '行业领先的降噪，30小时续航', 'https://img.example.com/sonyxm5.jpg', 1, 60, 1, 239900, 299900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 7 DAY), 5600, 145, NOW()),
('华为 FreeBuds Pro 3', '麒麟A2芯片，超感知原声双单元', 'https://img.example.com/freebudspro3.jpg', 1, 120, 1, 149900, 199900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 7 DAY), 4300, 98, NOW());

-- 电脑办公类 (5个)
INSERT INTO product (name, description, image_url, category_id, stock, status, seckill_price, original_price, seckill_start_time, seckill_end_time, view_count, sales_count, created_at) VALUES
('MacBook Pro 14 M3', 'M3芯片，18小时续航，Liquid视网膜XDR显示屏', 'https://img.example.com/macbookpro14.jpg', 2, 25, 1, 1299900, 1499900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 5 DAY), 7800, 89, NOW()),
('联想拯救者 Y9000P', 'i9-14900HX，RTX4060，240Hz电竞屏', 'https://img.example.com/y9000p.jpg', 2, 40, 1, 899900, 1099900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 7 DAY), 9200, 156, NOW()),
('iPad Pro 11 M4', 'M4芯片，超精视网膜XDR屏，Apple Pencil Pro', 'https://img.example.com/ipadpro11.jpg', 2, 60, 1, 799900, 899900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 7 DAY), 6500, 134, NOW()),
('罗技 MX Master 3S', '8000DPI传感器，静音电磁滚轮，快充', 'https://img.example.com/mxmaster3s.jpg', 2, 300, 1, 59900, 89900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 7 DAY), 3400, 267, NOW()),
('Keychron K3机械键盘', '超薄矮轴，热插拔，支持Mac/Win双系统', 'https://img.example.com/keychronk3.jpg', 2, 200, 1, 39900, 59900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 7 DAY), 2100, 178, NOW());

-- 家用电器类 (6个)
INSERT INTO product (name, description, image_url, category_id, stock, status, seckill_price, original_price, seckill_start_time, seckill_end_time, view_count, sales_count, created_at) VALUES
('戴森 V15 Detect', '激光探测，压电式声学传感器，230AW吸力', 'https://img.example.com/dysonv15.jpg', 3, 45, 1, 449900, 549900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 5 DAY), 5600, 78, NOW()),
('科沃斯 T30 Pro', 'TrueDetect 3D避障，55℃热水洗拖布', 'https://img.example.com/ecovacsT30.jpg', 3, 80, 1, 329900, 429900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 7 DAY), 7800, 234, NOW()),
('石头 G20', '双螺旋胶刷，四区双震擦地，自动洗烘', 'https://img.example.com/roborockG20.jpg', 3, 60, 1, 499900, 599900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 7 DAY), 6700, 189, NOW()),
('米家空气净化器4 Pro', '除甲醛除菌除异味，99.99%除菌率', 'https://img.example.com/mi-air4pro.jpg', 3, 150, 1, 99900, 149900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 7 DAY), 4500, 312, NOW()),
('美的洗地机G7', '电解水除菌，热风烘干，智能脏污感应', 'https://img.example.com/mideag7.jpg', 3, 100, 1, 199900, 299900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 7 DAY), 3200, 145, NOW()),
('小米空调1.5匹', '新一级能效，全直流变频，智能自清洁', 'https://img.example.com/mi-ac.jpg', 3, 80, 1, 199900, 249900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 7 DAY), 8900, 567, NOW());

-- 智能家居类 (4个)
INSERT INTO product (name, description, image_url, category_id, stock, status, seckill_price, original_price, seckill_start_time, seckill_end_time, view_count, sales_count, created_at) VALUES
('小米智能门锁M20', '3D结构光人脸识别，全自动降噪锁体', 'https://img.example.com/mi-lock-m20.jpg', 4, 120, 1, 149900, 199900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 7 DAY), 6700, 289, NOW()),
('华为智能门锁Pro', 'AI 3D人脸识别，鸿蒙分布式猫眼', 'https://img.example.com/huawei-lock.jpg', 4, 80, 1, 249900, 329900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 7 DAY), 5400, 167, NOW()),
('米家全能扫拖机器人M30', '自动上下水，自动集尘，75天免倒垃圾', 'https://img.example.com/mi-m30.jpg', 4, 50, 1, 299900, 399900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 7 DAY), 7800, 234, NOW()),
('绿米智能窗帘电机', '静音设计，手拉启动，智能联动', 'https://img.example.com/aqara-curtain.jpg', 4, 200, 1, 49900, 79900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 7 DAY), 2100, 156, NOW());

-- 影音娱乐类 (4个)
INSERT INTO product (name, description, image_url, category_id, stock, status, seckill_price, original_price, seckill_start_time, seckill_end_time, view_count, sales_count, created_at) VALUES
('索尼 PS5 Slim', '超高清蓝光光驱，1TB SSD，支持4K 120Hz', 'https://img.example.com/ps5slim.jpg', 5, 30, 1, 299900, 359900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 3 DAY), 15600, 423, NOW()),
('任天堂 Switch OLED', '7英寸OLED屏幕，64GB存储，增强音频', 'https://img.example.com/switch-oled.jpg', 5, 50, 1, 189900, 259900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 5 DAY), 12300, 567, NOW()),
('大疆 Mini 4 Pro', '全向避障，4K/60fps HDR，20公里图传', 'https://img.example.com/dji-mini4.jpg', 5, 40, 1, 478800, 598800, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 5 DAY), 8900, 234, NOW()),
('极米 H6 4K', '真4K分辨率，1200 CCB流明，无感自动梯形校正', 'https://img.example.com/xgimi-h6.jpg', 5, 60, 1, 599900, 699900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 7 DAY), 6700, 189, NOW());

-- 运动户外类 (2个)
INSERT INTO product (name, description, image_url, category_id, stock, status, seckill_price, original_price, seckill_start_time, seckill_end_time, view_count, sales_count, created_at) VALUES
('Apple Watch Ultra 2', '钛金属表壳，3000尼特亮度，双频GPS', 'https://img.example.com/apple-watch-ultra2.jpg', 6, 70, 1, 599900, 649900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 7 DAY), 8900, 234, NOW()),
('DJI Action 4', '1/1.3英寸传感器，4K/120fps，18分钟快充', 'https://img.example.com/dji-action4.jpg', 6, 100, 1, 219800, 259800, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 7 DAY), 5600, 178, NOW());

-- 美妆个护类 (1个)
INSERT INTO product (name, description, image_url, category_id, stock, status, seckill_price, original_price, seckill_start_time, seckill_end_time, view_count, sales_count, created_at) VALUES
('戴森吹风机HD15', 'V9数码马达，智能温控，5种风嘴', 'https://img.example.com/dyson-hd15.jpg', 7, 100, 1, 259900, 319900, DATE_SUB(NOW(), INTERVAL 1 HOUR), DATE_ADD(NOW(), INTERVAL 7 DAY), 7800, 345, NOW());

-- ============================================
-- 4. 优惠券数据
-- ============================================
INSERT INTO coupon (name, type, discount_value, min_order_amount, total_quantity, remaining_quantity, limit_per_user, start_time, end_time, status, created_at) VALUES
('新人大礼包', 'AMOUNT', 5000, 10000, 10000, 10000, 1, NOW(), DATE_ADD(NOW(), INTERVAL 30 DAY), 1, NOW()),
('满100减20', 'AMOUNT', 2000, 10000, 5000, 5000, 2, NOW(), DATE_ADD(NOW(), INTERVAL 7 DAY), 1, NOW()),
('满500减50', 'AMOUNT', 5000, 50000, 3000, 3000, 2, NOW(), DATE_ADD(NOW(), INTERVAL 7 DAY), 1, NOW()),
('满1000减100', 'AMOUNT', 10000, 100000, 2000, 2000, 1, NOW(), DATE_ADD(NOW(), INTERVAL 7 DAY), 1, NOW()),
('9折券', 'PERCENT', 10, 5000, 5000, 5000, 3, NOW(), DATE_ADD(NOW(), INTERVAL 7 DAY), 1, NOW()),
('8.5折券', 'PERCENT', 15, 10000, 3000, 3000, 2, NOW(), DATE_ADD(NOW(), INTERVAL 5 DAY), 1, NOW()),
('iPhone专享券', 'AMOUNT', 10000, 50000, 500, 500, 1, NOW(), DATE_ADD(NOW(), INTERVAL 3 DAY), 1, NOW()),
('数码品类券', 'AMOUNT', 3000, 20000, 2000, 2000, 2, NOW(), DATE_ADD(NOW(), INTERVAL 7 DAY), 1, NOW());

-- ============================================
-- 5. 用户地址数据
-- ============================================
INSERT INTO user_address (user_id, receiver_name, phone, address, is_default, created_at) VALUES
(3, '张三', '13900139001', '北京市朝阳区建国路88号SOHO现代城A座1201', 1, NOW()),
(4, '李四', '13900139002', '上海市浦东新区陆家嘴环路1000号恒生大厦1502', 1, NOW()),
(5, '王五', '13900139003', '广州市天河区珠江新城华夏路10号富力中心2205', 1, NOW()),
(6, '赵六', '13900139004', '深圳市南山区科技园科苑路15号科兴科学园B3栋801', 1, NOW()),
(7, '孙七', '13900139005', '杭州市西湖区文三路90号东部软件园5号楼302', 1, NOW()),
(8, '周八', '13900139006', '成都市锦江区春熙路168号太古里东区L2层', 1, NOW()),
(9, '吴九', '13900139007', '武汉市江汉区建设大道700号香格里拉大酒店', 1, NOW()),
(10, '郑十', '13900139008', '南京市鼓楼区中山路81号金丝利喜来登酒店', 1, NOW());

-- ============================================
-- 6. 生成一些历史订单数据 (模拟真实交易)
-- ============================================
INSERT INTO t_order (order_no, user_id, product_id, quantity, total_amount, coupon_discount, user_coupon_id, pay_amount, pay_status, address_id, created_at, pay_time, version) VALUES
('SN202404210001', 3, 1, 1, 799900, 10000, 1, 789900, 'PAID', 1, DATE_SUB(NOW(), INTERVAL 2 DAY), DATE_SUB(NOW(), INTERVAL 2 DAY), 1),
('SN202404210002', 3, 6, 2, 379800, 5000, 2, 374800, 'PAID', 1, DATE_SUB(NOW(), INTERVAL 1 DAY), DATE_SUB(NOW(), INTERVAL 1 DAY), 1),
('SN202404210003', 4, 2, 1, 599900, 0, NULL, 599900, 'PENDING', 2, DATE_SUB(NOW(), INTERVAL 5 HOUR), NULL, 0),
('SN202404210004', 5, 10, 1, 899900, 50000, 3, 849900, 'PAID', 3, DATE_SUB(NOW(), INTERVAL 3 DAY), DATE_SUB(NOW(), INTERVAL 3 DAY), 1),
('SN202404210005', 6, 14, 1, 149900, 0, NULL, 149900, 'PENDING', 4, DATE_SUB(NOW(), INTERVAL 1 HOUR), NULL, 0),
('SN202404210006', 7, 1, 1, 799900, 10000, 4, 789900, 'PAID', 5, DATE_SUB(NOW(), INTERVAL 5 DAY), DATE_SUB(NOW(), INTERVAL 5 DAY), 1),
('SN202404210007', 7, 8, 1, 149900, 0, NULL, 149900, 'PAID', 5, DATE_SUB(NOW(), INTERVAL 3 DAY), DATE_SUB(NOW(), INTERVAL 3 DAY), 1),
('SN202404210008', 8, 21, 1, 599900, 0, NULL, 599900, 'CANCELLED', 6, DATE_SUB(NOW(), INTERVAL 1 DAY), NULL, 1),
('SN202404210009', 9, 16, 1, 329900, 20000, 2, 309900, 'PAID', 7, DATE_SUB(NOW(), INTERVAL 4 DAY), DATE_SUB(NOW(), INTERVAL 4 DAY), 1),
('SN202404210010', 10, 19, 1, 299900, 0, NULL, 299900, 'PAID', 8, DATE_SUB(NOW(), INTERVAL 2 DAY), DATE_SUB(NOW(), INTERVAL 2 DAY), 1);

-- ============================================
-- 7. 用户领取优惠券记录
-- ============================================
INSERT INTO user_coupon (user_id, coupon_id, used_order_no, claimed_at, used_at) VALUES
(3, 1, 'SN202404210001', DATE_SUB(NOW(), INTERVAL 2 DAY), DATE_SUB(NOW(), INTERVAL 2 DAY)),
(3, 2, 'SN202404210002', DATE_SUB(NOW(), INTERVAL 2 DAY), DATE_SUB(NOW(), INTERVAL 1 DAY)),
(3, 4, NULL, DATE_SUB(NOW(), INTERVAL 1 DAY), NULL),
(4, 1, NULL, DATE_SUB(NOW(), INTERVAL 1 DAY), NULL),
(5, 3, 'SN202404210004', DATE_SUB(NOW(), INTERVAL 3 DAY), DATE_SUB(NOW(), INTERVAL 3 DAY)),
(6, 1, NULL, DATE_SUB(NOW(), INTERVAL 1 HOUR), NULL),
(7, 4, 'SN202404210006', DATE_SUB(NOW(), INTERVAL 5 DAY), DATE_SUB(NOW(), INTERVAL 5 DAY)),
(7, 8, 'SN202404210007', DATE_SUB(NOW(), INTERVAL 3 DAY), DATE_SUB(NOW(), INTERVAL 3 DAY)),
(8, 1, NULL, DATE_SUB(NOW(), INTERVAL 1 DAY), NULL),
(9, 2, 'SN202404210009', DATE_SUB(NOW(), INTERVAL 4 DAY), DATE_SUB(NOW(), INTERVAL 4 DAY)),
(10, 5, NULL, DATE_SUB(NOW(), INTERVAL 2 DAY), NULL);

-- ============================================
-- 8. 拍卖商品数据 (用于测试实时拍卖功能)
-- ============================================
INSERT INTO auction_product (name, description, image_url, starting_price, reserve_price, current_price, highest_bidder_id, end_time, status, view_count, bid_count, created_at) VALUES
('限量版劳力士手表', '经典潜航者系列，绿水鬼，保真带证书', 'https://img.example.com/rolex.jpg', 5000000, 8000000, 6500000, 10, DATE_ADD(NOW(), INTERVAL 2 DAY), 'ACTIVE', 1250, 23, NOW()),
('RTX 4090显卡', 'NVIDIA旗舰，24GB GDDR6X，游戏发烧友必备', 'https://img.example.com/rtx4090.jpg', 1200000, 1500000, 1380000, 7, DATE_ADD(NOW(), INTERVAL 1 DAY), 'ACTIVE', 8900, 156, NOW()),
('茅台飞天53度', '2024年产，500ml，带防伪码', 'https://img.example.com/maotai.jpg', 280000, 300000, 295000, 5, DATE_ADD(NOW(), INTERVAL 12 HOUR), 'ACTIVE', 2300, 45, NOW()),
('Hermès Birkin 30', '经典橙色，Togo皮，金扣', 'https://img.example.com/birkin.jpg', 8000000, 12000000, 9500000, 15, DATE_ADD(NOW(), INTERVAL 3 DAY), 'ACTIVE', 560, 8, NOW());

-- ============================================
-- 9. 拼团活动数据
-- ============================================
INSERT INTO group_buy (product_id, leader_id, target_size, joined_size, status, expire_at, created_at) VALUES
(6, 3, 3, 3, 'SUCCESS', DATE_ADD(NOW(), INTERVAL 1 DAY), DATE_SUB(NOW(), INTERVAL 1 DAY)),
(6, 4, 3, 2, 'PENDING', DATE_ADD(NOW(), INTERVAL 2 DAY), DATE_SUB(NOW(), INTERVAL 2 HOUR)),
(14, 5, 5, 1, 'PENDING', DATE_ADD(NOW(), INTERVAL 3 DAY), DATE_SUB(NOW(), INTERVAL 1 HOUR)),
(21, 6, 3, 3, 'SUCCESS', DATE_ADD(NOW(), INTERVAL 1 DAY), DATE_SUB(NOW(), INTERVAL 2 DAY));

-- 拼团成员
INSERT INTO group_buy_member (group_id, user_id, created_at) VALUES
(1, 3, DATE_SUB(NOW(), INTERVAL 1 DAY)),
(1, 4, DATE_SUB(NOW(), INTERVAL 23 HOUR)),
(1, 5, DATE_SUB(NOW(), INTERVAL 22 HOUR)),
(2, 4, DATE_SUB(NOW(), INTERVAL 2 HOUR)),
(2, 7, DATE_SUB(NOW(), INTERVAL 1 HOUR)),
(4, 6, DATE_SUB(NOW(), INTERVAL 2 DAY)),
(4, 8, DATE_SUB(NOW(), INTERVAL 47 HOUR)),
(4, 9, DATE_SUB(NOW(), INTERVAL 46 HOUR));
