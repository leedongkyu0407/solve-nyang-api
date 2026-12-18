-- 부하 테스트 데이터. run.sh 가 앞에 SET @items = 상품 수, @sellers = 판매자 수; 를 붙여 실행한다.
--   A(인기 상품 집중): 상품마다 다른 판매자 / B(한 판매자 집중): 판매자 1명 / C(충돌 적음): 상품마다 다른 판매자
SET SESSION cte_max_recursion_depth = 100000;
SET FOREIGN_KEY_CHECKS = 0;
TRUNCATE TABLE auction;
TRUNCATE TABLE owned_avatars;
TRUNCATE TABLE avatars;
TRUNCATE TABLE members;
SET FOREIGN_KEY_CHECKS = 1;

-- 구매자 id 1~500 (buyer1~buyer500), 판매자 id 1001~
INSERT INTO members (id, username, password, verified, point, created_at)
WITH RECURSIVE n AS (SELECT 1 i UNION ALL SELECT i + 1 FROM n WHERE i < 500)
SELECT i, CONCAT('buyer', i), 'x', true, 1000000, NOW() FROM n;

INSERT INTO members (id, username, password, verified, point, created_at)
WITH RECURSIVE n AS (SELECT 1 i UNION ALL SELECT i + 1 FROM n WHERE i < @sellers)
SELECT 1000 + i, CONCAT('seller', i), 'x', true, 0, NOW() FROM n;

INSERT INTO avatars (id, name, korean_name, grade, created_at) VALUES (1, 'loadtest', '부하테스트', 1, NOW());

INSERT INTO owned_avatars (id, user_id, avatar_id, visible, sold, visible_extension, created_at)
WITH RECURSIVE n AS (SELECT 1 i UNION ALL SELECT i + 1 FROM n WHERE i < @items)
SELECT i, 1001 + (i - 1) % @sellers, 1, false, true, false, NOW() FROM n;

INSERT INTO auction (id, owned_avatar_id, price, sold, cancelled, created_at)
WITH RECURSIVE n AS (SELECT 1 i UNION ALL SELECT i + 1 FROM n WHERE i < @items)
SELECT i, i, 1000, false, false, NOW() FROM n;
