-- 부하 테스트 후 데이터 정합성 확인. sold_items = delivered, 나머지 두 열은 0 이어야 한다.
SELECT
  (SELECT COUNT(*) FROM auction WHERE sold)                                            AS sold_items,
  (SELECT COUNT(*) FROM owned_avatars WHERE user_id <= 500)                            AS delivered,
  (SELECT SUM(1000000 - point) FROM members WHERE id <= 500)
    - (SELECT COALESCE(SUM(price), 0) FROM auction WHERE sold)                         AS buyer_point_diff,
  (SELECT SUM(point) FROM members WHERE id > 1000)
    - (SELECT COALESCE(SUM(CEIL(price * 0.95)), 0) FROM auction WHERE sold)            AS seller_point_diff;
