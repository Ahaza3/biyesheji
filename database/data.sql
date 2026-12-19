-- Fictional data for local demos only. Do not use in a public deployment.
SET NAMES utf8mb4;
SET time_zone = '+08:00';
START TRANSACTION;
INSERT INTO campus_student (id, student_no, real_name) VALUES
    (1,'DEMO001','林夏'), (2,'DEMO002','许宁'), (3,'DEMO003','陈星'),
    (4,'DEMO004','周禾'), (5,'DEMO005','方圆'), (6,'DEMO006','李可');
INSERT INTO account (id,username,password_hash,nickname,role,student_id,verified_at) VALUES
    (1,'seller','$2a$10$lPZwH7y0vgp8G1bHJsdg8uWc4IvtLvGUgHpHeA696EhJFpMd1Z3VC','夏日书摊','USER',1,NOW(3)),
    (2,'buyer1','$2a$10$hNqgr8SE49TSewbVgtB8peZMsQRmwlHTGtXaXTxUA6ACGUAteJu5O','小许','USER',2,NOW(3)),
    (3,'buyer2','$2a$10$lXwCEFBOVqzc/LkYUEIdHOFqBOyFeOeTRDC6ng3q30KVksu..rkuS','星星','USER',3,NOW(3)),
    (4,'student','$2a$10$9lwK1e595UiypvTYl.JNPOnXZZIgrgD2LVQRE1g58.6MDYkDCt8vS','新同学','USER',NULL,NULL),
    (5,'admin','$2a$10$MP/xEFN.hJ3DAVG0HVSvvesb8a8omDFEJ9QlZHX2EqeYyKr68NGI2','拾集管理员','ADMIN',NULL,NULL);
INSERT INTO category (id,name,sort_no) VALUES
    (1,'数码电子',1),(2,'图书教材',2),(3,'校园出行',3),(4,'生活用品',4),
    (5,'服饰箱包',5),(6,'运动户外',6),(7,'兴趣乐器',7);
INSERT INTO product (id,seller_id,category_id,title,price,area,condition_code,description,published_at) VALUES
    (1,1,1,'索尼 WH-1000XM5 降噪耳机',1099,'图书馆南门','95新','白色，带原装收纳包和充电线。耳罩干净，支持当面试听。',NOW(3) - INTERVAL 0 MINUTE),
    (2,1,2,'高等数学 同济版上下册及习题集',30,'一教大厅','8成新','内页有少量铅笔笔记，三本一起出。',NOW(3) - INTERVAL 1 MINUTE),
    (3,1,3,'捷安特公路自行车 轻量铝架',850,'东区操场','9成新','通勤使用，刹车和变速正常，可以在操场旁试骑。',NOW(3) - INTERVAL 2 MINUTE),
    (4,1,1,'富士 X-T30 II 微单相机套机',4399,'学生活动中心','95新','银黑配色，带套头、肩带和一块备用电池，可当面试拍。',NOW(3) - INTERVAL 3 MINUTE),
    (5,1,1,'奶绿配色无线机械键盘',159,'二食堂门口','9成新','手感轻，配有接收器和连接线。',NOW(3) - INTERVAL 4 MINUTE),
    (6,1,4,'复古橘子蘑菇灯 暖光台灯',35,'西区宿舍楼下','95新','暖色光源，适合放在床头或书桌上。',NOW(3) - INTERVAL 5 MINUTE),
    (7,1,5,'藏青色双肩包 大容量通勤款',49,'图书馆南门','9成新','有独立电脑夹层，拉链顺滑。',NOW(3) - INTERVAL 6 MINUTE),
    (8,1,6,'双人羽毛球拍 送羽毛球',68,'体育馆','9成新','两支球拍一起出，适合日常运动。',NOW(3) - INTERVAL 7 MINUTE),
    (9,1,1,'iPad Air 平板电脑含手写笔',2199,'一教大厅','95新','上课记笔记使用，屏幕无划痕。',NOW(3) - INTERVAL 8 MINUTE),
    (10,1,2,'村上春树日文原版小说合集',42,'外语楼','8成新','书角轻微磨损，适合日语阅读练习。',NOW(3) - INTERVAL 9 MINUTE),
    (11,1,4,'薄荷绿桌面静音小风扇',18,'北区食堂','9成新','三档风速，可调角度。',NOW(3) - INTERVAL 10 MINUTE),
    (12,2,7,'原木色民谣吉他 41 寸',260,'艺术楼','9成新','附拨片和琴包，刚换过琴弦。',NOW(3) - INTERVAL 11 MINUTE);
INSERT INTO product_image (product_id,file_key,sort_no)
    SELECT id, CONCAT('demo-',id-1), 0 FROM product;
INSERT INTO meetup_slot (product_id,start_at,end_at,place)
    SELECT id, CURRENT_DATE + INTERVAL 1 DAY + INTERVAL 17 HOUR,
        CURRENT_DATE + INTERVAL 1 DAY + INTERVAL 18 HOUR, area FROM product;
INSERT INTO meetup_slot (product_id,start_at,end_at,place)
    SELECT id, CURRENT_DATE + INTERVAL 2 DAY + INTERVAL 14 HOUR,
        CURRENT_DATE + INTERVAL 2 DAY + INTERVAL 15 HOUR, area FROM product WHERE id=2;
COMMIT;
