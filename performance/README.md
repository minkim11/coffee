# 성능 테스트 실행 안내

## 현재 범위

k6 Script와 데이터·Profile·결과 양식 준비까지 완료했다. 공식 성능 수치 측정은
Docker Compose로 애플리케이션, MySQL, Redis, Kafka, Mock API와 관찰 UI를 함께 구성한
후 진행한다. 현재 로컬 서비스 상태에서 얻은 값은 공식 결과로 사용하지 않는다.

## 사전 준비

- k6 2.1.0 이상
- 성능 테스트 전용 MySQL Database
- Redis와 Kafka
- 외부 플랫폼 Consumer를 실행한다면 정상 응답하는 Mock API
- Kafka Consumer Lag을 확인할 Kafka UI
- Redis 상태를 확인할 RedisInsight

`cleanup.sql`은 대상 Database의 모든 주문·포인트·메뉴·사용자 데이터를 제거한다.
개발 또는 운영 Database에서는 절대 실행하지 않는다.

## Profile 선택

`performance/env`의 파일은 Credential을 포함하지 않는 애플리케이션 설정 예시다.
선택한 값을 IntelliJ 실행 환경변수 또는 전용 `.env`에 DB·Redis·Kafka 접속값과 함께 넣는다.

| Profile | Tomcat Thread | Hikari Pool | 용도 |
|---|---:|---:|---|
| L | 20 | 5 | 모두 제한 |
| T | 200 | 5 | Thread만 확장 |
| D | 20 | 40 | DB Pool만 확장 |
| E | 200 | 40 | 모두 확장 |

Flyway가 보류되어 있으므로 성능 전용 Database에서만 `JPA_DDL_AUTO=create`를 사용한다.
애플리케이션을 재시작하면 Schema와 Data가 초기화되므로 다시 Seed해야 한다.

## 데이터 준비

1. 선택한 Profile로 애플리케이션을 시작하여 전용 Schema를 생성한다.
2. `cleanup.sql`을 적용한다.
3. `seed.sql`을 적용한다.
4. 다음 데이터가 생성됐는지 확인한다.
   - 메뉴: `900001`
   - 일반 사용자: `1000001`부터 1,000명
   - Hot User: `2000001`부터 5명

MySQL CLI 예시는 다음과 같다. 실제 접속값은 명령 기록에 남기지 않고 환경변수나 Prompt로
전달한다.

```powershell
Get-Content -Raw performance/sql/cleanup.sql | mysql --host=localhost --user=coffee --password coffee
Get-Content -Raw performance/sql/seed.sql | mysql --host=localhost --user=coffee --password coffee
```

반복 실행 사이에도 Cleanup과 Seed를 다시 적용해 같은 초기 상태를 만든다.

## Script 검사

`inspect`는 실제 요청을 보내지 않고 Script Option과 Threshold 구문을 검사한다.

```powershell
k6 inspect performance/k6/scenarios/smoke.js
k6 inspect performance/k6/scenarios/normal-order.js
k6 inspect performance/k6/scenarios/hot-user.js
k6 inspect performance/k6/scenarios/soak.js
k6 inspect performance/k6/scenarios/spike.js
```

## 실행 안전장치

모든 Script는 `PERF_TEST_CONFIRMED=true`가 없으면 `setup` 단계에서 중단된다. 실행 전에
`BASE_URL`과 Database가 성능 전용 환경인지 직접 확인한다.

```powershell
$env:PERF_TEST_CONFIRMED='true'
$env:BASE_URL='http://localhost:8080'
$env:MENU_ID='900001'
$env:NORMAL_USER_START='1000001'
$env:NORMAL_USER_COUNT='1000'
$env:HOT_USER_START='2000001'
$env:HOT_USER_COUNT='5'
```

## Smoke 실행

본 부하 전에 반드시 실행한다.

```powershell
$env:RESULT_FILE='performance/results/raw/smoke-L-20260720.json'
k6 run performance/k6/scenarios/smoke.js
```

5건이 모두 HTTP 201이 아니면 Seed, URL, 애플리케이션 Log와 인프라 연결을 먼저 수정한다.

## 본 부하 실행

```powershell
$env:RESULT_FILE='performance/results/raw/normal-L-run1-20260720.json'
k6 run performance/k6/scenarios/normal-order.js

$env:RESULT_FILE='performance/results/raw/hot-user-L-run1-20260720.json'
k6 run performance/k6/scenarios/hot-user.js

$env:RESULT_FILE='performance/results/raw/spike-L-run1-20260720.json'
k6 run performance/k6/scenarios/spike.js

$env:RESULT_FILE='performance/results/raw/soak-L-20260720.json'
k6 run performance/k6/scenarios/soak.js
```

기본 부하 값은 환경변수로 변경할 수 있다. 처음에는 승인된 기본값으로 Baseline을 만들고,
변경 실행은 별도 결과로 남긴다.

| Scenario | 주요 환경변수 | 기본값 |
|---|---|---|
| Normal | `NORMAL_RPS_1..4`, `NORMAL_STAGE_DURATION` | 10·25·50·100 RPS, 각 2분 |
| Hot User | `HOT_USER_RPS`, `HOT_USER_DURATION` | 50 RPS, 5분 |
| Soak | `SOAK_RPS`, `SOAK_DURATION` | 30 RPS, 30분 |
| Spike | `SPIKE_LOW_RPS`, `SPIKE_HIGH_RPS` | 10 → 200 → 10 RPS |

## 반복과 관찰

- Normal은 L·T·D·E에서 각각 3회 실행한다.
- Hot User와 Spike는 L·E에서 각각 3회 실행한다.
- Soak는 L·E에서 각각 1회 이상 실행한다.
- 반복 실행 사이 Data와 Redis 파생 Key를 초기화하고 Consumer Lag 회복을 기다린다.
- Kafka UI에서 두 Consumer Group의 시작·최대·종료 Lag과 회복 시간을 기록한다.
- Docker 자원 사용량과 MySQL Connection 상태도 함께 기록한다.
- 3회 결과는 평균이 아니라 중앙값을 대표값으로 사용한다.

## 결과 파일

- k6 원본 JSON은 `performance/results/raw`에 생성되며 Git에서 제외된다.
- 요약과 결론은 `performance/results/result-template.md`를 복사해 Markdown으로 작성한다.
- 파일명에는 날짜, Git Commit, Profile과 Scenario를 포함한다.
- 측정하지 못한 값은 `0`이 아닌 `N/A`와 사유를 기록한다.

## 학습 자료

각 부하 유형과 VU·Duration·Tomcat·Hikari 설정 근거는
[`study.md`](study.md)에 정리했다.
