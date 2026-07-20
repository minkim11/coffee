# Docker Compose 실행 및 검증

## 사전 준비

- Docker Desktop과 Docker Compose를 실행한다.
- Root `.env`에 `.env.example`의 Compose 변수를 추가하고 Placeholder Password를 변경한다.
- Redis는 Password를 설정하지 않는다.
- 다음 Port가 사용 중이면 `.env`에서 변경한다.

| Service | 기본 주소 |
|---|---|
| 애플리케이션 | `http://localhost:8080` |
| MySQL | `localhost:3306` |
| Redis | `localhost:6379` |
| Kafka | `localhost:9092` |
| Mock API | `http://localhost:8081` |
| Kafka UI | `http://localhost:8082` |
| RedisInsight | `http://localhost:5540` |

모든 Port는 `127.0.0.1`에만 Bind된다.

## 구성 검사

실제 Container를 시작하기 전에 환경변수와 Compose 문법을 확인한다.

```powershell
docker compose config --quiet
```

필수 Credential이 없으면 이 단계에서 오류가 발생한다. 실제 값이 들어간 출력 전체를
공유하거나 Commit하지 않는다.

## IntelliJ에서 애플리케이션 실행

인프라와 UI만 Container로 실행한다.

```powershell
docker compose up -d --build
docker compose ps
```

IntelliJ 애플리케이션은 `.env`의 Host 주소를 사용한다.

```text
DB_URL=jdbc:mysql://localhost:3306/coffee
REDIS_HOST=localhost
KAFKA_BOOTSTRAP_SERVERS=localhost:9092
EXTERNAL_PLATFORM_BASE_URL=http://localhost:8081
```

빈 Database를 처음 사용할 때는 IntelliJ 실행에서 `JPA_DDL_AUTO=update`를 사용한다.
Schema 생성 후 Local Seed를 적용한다.

## 애플리케이션까지 Container로 실행

IntelliJ 애플리케이션을 종료한 뒤 `app` Profile을 사용한다.

```powershell
docker compose --profile app up -d --build
docker compose --profile app ps
```

Compose 애플리케이션은 `COMPOSE_JPA_DDL_AUTO=update`를 사용한다. 이는 로컬 개발 전용이며
운영 Schema 전략이 아니다.

## Local Seed

애플리케이션이 한 번 정상 기동하여 Entity Schema를 만든 뒤 실행한다.

```powershell
Get-Content -Raw docker/mysql/seed-local.sql |
  docker compose exec -T mysql sh -c 'mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"'
```

생성되는 데이터는 다음과 같다.

- 사용자 `1`: 100,000 Point
- 판매 메뉴 `1`: Americano 4,000
- 판매 메뉴 `2`: Cafe Latte 4,500
- 품절 메뉴 `3`: 5,000

`INSERT IGNORE`를 사용하므로 기존 ID가 있으면 수정하지 않는다.

## 기본 상태 확인

```powershell
docker compose --profile app ps
curl.exe --fail http://localhost:8080/api/menus
curl.exe --fail http://localhost:8081/health
curl.exe --fail http://localhost:5540/api/health/
```

Kafka Topic은 다음 명령으로 확인한다.

```powershell
docker compose exec kafka /opt/kafka/bin/kafka-topics.sh `
  --bootstrap-server kafka:29092 --describe
```

다음 세 Topic과 승인된 Partition 수가 있어야 한다.

- `coffee.order.completed.v1`
- `coffee.order.completed.v1.external-platform.dlt`
- `coffee.order.completed.v1.popular-menu.dlt`

## API 흐름 확인

```powershell
curl.exe -X POST http://localhost:8080/api/points/charge `
  -H "Content-Type: application/json" `
  -d '{"userId":1,"amount":10000}'

curl.exe -X POST http://localhost:8080/api/orders `
  -H "Content-Type: application/json" `
  -d '{"userId":1,"menuId":2}'

curl.exe http://localhost:8080/api/menus/popular
```

Kafka UI에서 Source Topic의 Key, Header와 Payload를 확인한다. Mock API 수신은 다음 Log에서
확인한다.

```powershell
docker compose logs --since=5m mock-platform
```

RedisInsight에서는 `popular:menu:{popular}:*` Key의 ZSET Score, 처리 완료 Key와 TTL을
확인한다.

RedisInsight 3.6을 처음 열면 사용자가 화면에서 약관에 직접 동의해야 한다. 동의 전에는
환경변수 기반 사전 연결 검색이 실행되지 않는다. 동의 후 `coffee-local` 연결이 생성되고
Host가 `redis`, Port가 `6379`인지 확인한다. Compose는 법적 동의를 대신 설정하지 않는다.

## Mock API Mode

정상 Mode:

```powershell
curl.exe -X PUT http://localhost:8081/admin/mode/success
```

재시도 가능한 500:

```powershell
curl.exe -X PUT http://localhost:8081/admin/mode/server-error
```

재시도하지 않는 400:

```powershell
curl.exe -X PUT http://localhost:8081/admin/mode/client-error
```

Read Timeout:

```powershell
curl.exe -X PUT http://localhost:8081/admin/mode/timeout
```

처리한 Idempotency Key와 Mode 초기화:

```powershell
curl.exe -X POST http://localhost:8081/admin/reset
```

실패 Mode에서는 새 주문 Event를 생성하거나 Kafka UI에서 Event를 발행한 뒤 Consumer Retry와
각 전용 DLT를 확인한다. 검증 후 반드시 `success`로 되돌린다.

## Kafka 장애와 Outbox 복구

1. `docker compose stop kafka`로 Broker를 중지한다.
2. 주문을 생성하고 MySQL의 Order와 Outbox 상태를 확인한다.
3. `docker compose start kafka`로 Broker를 복구한다.
4. Kafka UI에서 재발행 Event를 확인한다.
5. Outbox가 `SENT`로 전이되는지 확인한다.

Kafka 중단 중에는 Kafka UI도 연결 오류가 나는 것이 정상이다.

## Log와 종료

```powershell
docker compose --profile app logs -f app kafka mock-platform
docker compose --profile app down
```

일반 `down`은 Named Volume을 유지한다. 다음 명령은 MySQL, Redis, Kafka와 RedisInsight의
모든 로컬 데이터를 삭제하므로 반드시 대상 Project를 확인한 뒤 사용한다.

```powershell
docker compose --profile app down -v
```

## T-11 성능 테스트 연결

Compose Stack이 정상화되면 Root `performance/README.md` 순서에 따라 전용 성능 Database와
k6 Smoke를 먼저 실행한다. Local Seed와 성능 Seed를 같은 Database에서 혼용하지 않는다.

Kafka Consumer Lag은 Kafka UI에서 시작·최대·종료·회복 시간을 기록하고 Redis 파생 상태는
RedisInsight에서 확인한다.

## 문제 확인 순서

1. `docker compose config --quiet`
2. `docker compose ps`
3. `docker compose logs <service>`
4. Host Port 충돌 여부
5. `.env` 필수 Credential과 내부·외부 주소 구분
6. 기존 Volume이 과거 설정을 유지하고 있는지 확인
