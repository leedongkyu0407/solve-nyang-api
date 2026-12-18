#!/bin/bash
# 경매 구매 부하 테스트를 로컬에서 실행한다.
#   사용: JMETER_HOME=<경로> ./load-test/run.sh <시나리오 a|b|c> <이름> <jar 경로>
#     a: 모든 사용자가 동시에 같은 상품을 산다 (LOOPS = 상품 수)
#     b: 한 판매자의 서로 다른 상품을 산다
#     c: 판매자도 상품도 서로 다르다 (충돌이 적은 평소 상황)
#   옵션: THREADS(기본 100, 최대 500) LOOPS(기본 50)
# MySQL 과 Redis 는 전용 컨테이너(loadtest-*)로 띄우고, 끝나면 앱과 컨테이너를 정리한다.
# 결과는 실행할 때마다 results/<시나리오>-<이름>-<시각> 폴더에 새로 남긴다.
set -euo pipefail
SCENARIO=$1; NAME=$2; JAR=$3
THREADS=${THREADS:-100}; LOOPS=${LOOPS:-50}; WARMUP_LOOPS=20
DIR=$(cd "$(dirname "$0")" && pwd)
MAX_LOOPS=$(( LOOPS > WARMUP_LOOPS ? LOOPS : WARMUP_LOOPS ))
case $SCENARIO in
  a) PLAN=hot-item.jmx;     ITEMS=$MAX_LOOPS;               SELLERS=$ITEMS ;;
  b) PLAN=spread-items.jmx; ITEMS=$((THREADS * MAX_LOOPS)); SELLERS=1 ;;
  c) PLAN=spread-items.jmx; ITEMS=$((THREADS * MAX_LOOPS)); SELLERS=$ITEMS ;;
  *) echo "시나리오는 a, b, c 중 하나여야 합니다."; exit 1 ;;
esac
OUT=$DIR/results/$SCENARIO-$NAME-$(date +%m%d-%H%M%S); mkdir -p "$OUT"
APP_PID=

cleanup() {
  [ -n "$APP_PID" ] && kill "$APP_PID" 2>/dev/null && wait "$APP_PID" 2>/dev/null || true
  docker rm -f loadtest-mysql loadtest-redis >/dev/null 2>&1 || true
}
trap cleanup EXIT

sql() { docker exec -i loadtest-mysql mysql -uroot -ploadtest --default-character-set=utf8mb4 "$@" loadtest 2>/dev/null; }
jmeter() {
  java -Xms512m -Xmx512m -jar "$JMETER_HOME/bin/ApacheJMeter.jar" -n -t "$DIR/$PLAN" \
    -Jthreads="$THREADS" -Jitems="$1" -l "$2" -j "$OUT/jmeter.log" > "$OUT/jmeter-console.log"
}
seed() {
  # 낙관적 락 버전에만 있는 version 컬럼에 기본값을 준다
  for t in auction members; do
    if [ -n "$(sql -N -e "SHOW COLUMNS FROM $t LIKE 'version'")" ]; then
      sql -e "ALTER TABLE $t ALTER version SET DEFAULT 0"
    fi
  done
  { echo "SET @items = $ITEMS, @sellers = $SELLERS;"; cat "$DIR/seed.sql"; } | sql
}

docker rm -f loadtest-mysql loadtest-redis >/dev/null 2>&1 || true
docker run -d --name loadtest-mysql -p 13306:3306 -e MYSQL_ROOT_PASSWORD=loadtest -e MYSQL_DATABASE=loadtest mysql:8.0 >/dev/null
docker run -d --name loadtest-redis -p 16379:6379 redis:7-alpine >/dev/null
for _ in $(seq 60); do docker exec loadtest-mysql mysqladmin ping -h127.0.0.1 -uroot -ploadtest >/dev/null 2>&1 && break; sleep 2; done

# spring.config.location 은 기본 설정 파일을 모두 대체한다 (운영 설정을 읽지 않음)
cd "$DIR"
java -Xms512m -Xmx512m -jar "$JAR" --spring.config.location=file:./application-loadtest.properties > "$OUT/app.log" 2>&1 &
APP_PID=$!
for _ in $(seq 60); do curl -s -o /dev/null localhost:18080/avatar && break; kill -0 "$APP_PID"; sleep 2; done

seed; jmeter "$WARMUP_LOOPS" "$OUT/warmup.jtl"   # 예열: 결과에 넣지 않는다
CONFLICTS=$(grep -ac "AuctionRetryFacade" "$OUT/app.log" || true)
seed; jmeter "$LOOPS" "$OUT/result.jtl"
CONFLICTS=$(( $(grep -ac "AuctionRetryFacade" "$OUT/app.log" || true) - CONFLICTS ))

# 요약 (jtl 1열=시작 시각, 2열=응답 시간, 3열=라벨)
awk -F, 'NR>1 {print $2}' "$OUT/result.jtl" | sort -n > "$OUT/elapsed.txt"
{
  echo "[$SCENARIO $NAME] 사용자=$THREADS, 반복=$LOOPS"
  awk '{a[NR]=$1; s+=$1} END {printf "요청=%d 평균=%.0fms p50=%d p90=%d p95=%d p99=%d 최대=%d\n", NR, s/NR, a[int(NR*.5)], a[int(NR*.9)], a[int(NR*.95)], a[int(NR*.99)], a[NR]}' "$OUT/elapsed.txt"
  awk -F, 'NR>1 {if(!b||$1<b)b=$1; if($1+$2>e)e=$1+$2; n++} END {printf "총 소요=%.1f초 처리량=%.0f req/s\n", (e-b)/1000, n*1000/(e-b)}' "$OUT/result.jtl"
  awk -F, 'NR>1 {c[$3]++; s[$3]+=$2} END {for (k in c) printf "%s: %d건, 평균 %.0fms\n", k, c[k], s[k]/c[k]}' "$OUT/result.jtl"
  echo "재시도 전 충돌 횟수(낙관적 락만 해당)=$CONFLICTS"
  sql -t < "$DIR/verify.sql"
} | tee "$OUT/summary.txt"
