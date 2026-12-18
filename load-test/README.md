# 경매 구매 부하 테스트

경매 구매의 동시성 제어 방식을 같은 조건에서 비교하기 위한 JMeter 테스트입니다.
측정 결과와 해석은 [docs/auction-concurrency.md](../docs/auction-concurrency.md)에 있습니다.

## 시나리오

100명이 50번씩, 모두 5,000건을 요청합니다. 예열 요청 2,000건은 결과에서 뺍니다.

| 시나리오 | 상황 | 정상 결과 |
|---|---|---|
| `a` | 모두가 같은 상품을 동시에 구매 | 50건 성공, 4,950건 "이미 판매" 거절 |
| `b` | 한 판매자의 서로 다른 상품을 구매 | 5,000건 성공 |
| `c` | 상품도 판매자도 서로 다름 | 5,000건 성공 |

## 실행

Docker, JDK 17, JMeter 5.6이 필요합니다. MySQL과 Redis는 스크립트가 전용 컨테이너로 띄우고, 끝나면 앱과 함께 정리합니다.

```bash
./gradlew bootJar
JMETER_HOME=<JMeter 설치 경로> ./load-test/run.sh <a|b|c> <이름> "$PWD/build/libs/solved-pick-0.0.1-SNAPSHOT.jar"
```

jar 경로는 절대 경로로 주세요. 스크립트가 `load-test/` 폴더로 이동한 뒤 앱을 실행합니다.

사용자 수와 반복 횟수는 `THREADS`(기본 100), `LOOPS`(기본 50)로 바꿀 수 있습니다.
결과는 `load-test/results/<시나리오>-<이름>-<시각>/summary.txt`에 남고, git에는 올라가지 않습니다.

## 파일

| 파일 | 내용 |
|---|---|
| `run.sh` | 컨테이너와 앱 실행, 데이터 준비, 예열, 측정, 요약 |
| `hot-item.jmx` | 시나리오 A. 모든 사용자가 모이면 동시에 출발 |
| `spread-items.jmx` | 시나리오 B, C. 사용자마다 다른 상품 구매 |
| `seed.sql` | 구매자 500명, 판매자, 경매 상품 생성 |
| `verify.sql` | 판매 수, 지급된 아바타 수, 포인트 합계 확인 |
| `application-loadtest.properties` | 로컬 전용 설정. 운영 설정을 읽지 않으며, 비밀 값은 모두 테스트용 가짜 값 |

실행하면 앱이 테이블을 새로 만들어(`ddl-auto=create`) 로컬 컨테이너의 데이터를 지웁니다. 운영 DB에는 연결하지 않습니다.
