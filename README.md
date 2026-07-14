# 기프보따리 커피 주문 시스템 - 과제 설계 문서

## 목차
1. [설계 내용 (ERD)](#1-설계-내용-erd)
2. [API 명세서](#2-api-명세서)
3. [설계의 의도](#3-설계의-의도)
4. [선택한 문제해결 전략 및 분석](#4-선택한-문제해결-전략-및-분석)
5. [기술적 선택 이유](#5-기술적-선택-이유)
6. [도전 요구사항 대응 정리](#6-도전-요구사항-대응-정리)
7. [테스트 전략](#7-테스트-전략)
8. [확장 고려사항](#8-확장-고려사항)

---

## 1. 설계 내용 (ERD)

### 1-1. 엔티티 구조

```
User (사용자)
├── id (PK)
├── nickname
├── point (잔액, Long)
├── createdAt
└── updatedAt (point 변경 시 갱신)

Menu (메뉴)
├── id (PK)
├── name
├── price
├── available (판매 가능 여부, Boolean)
├── createdAt
└── updatedAt (price/available 변경 시 갱신)

Order (주문)
├── id (PK)
├── userId (FK → User)
├── menuId (FK → Menu)
├── totalPrice (주문 시점 가격 스냅샷)
├── createdAt
└── updatedAt (생성 후 불변, 일관성을 위해 보유)

PointHistory (포인트 이력)
├── id (PK)
├── userId (FK → User)
├── orderId (FK → Order, nullable — 충전 시 null)
├── type (CHARGE / USE)
├── amount
├── balanceAfter (변경 후 잔액)
├── createdAt
└── updatedAt (생성 후 불변, 일관성을 위해 보유)

OrderEvent (Outbox - 외부 전송 이벤트)
├── id (PK)
├── orderId (FK → Order)
├── payload (주문 1건을 표현하는 JSON 문자열 — 리스트 아님, 1 Order : 1 OrderEvent)
├── status (PENDING / SENT / FAILED)
├── createdAt
└── updatedAt (status 변경 시 갱신 — 재발행 스케줄러가 지연 판단 기준으로 활용)
```

**OrderEvent.payload 예시** (단일 객체, `TEXT`/`JSON` 컬럼에 직렬화하여 저장):
```json
{
  "orderId": 100,
  "userId": 1,
  "menuId": 2,
  "totalPrice": 4500,
  "createdAt": "2026-07-13T10:15:00"
}
```
재발행 시 Order를 다시 조인해 조립할 필요 없이 저장된 payload를 그대로 재사용할 수 있도록, 주문 생성 시점에 미리 완성된 형태로 저장합니다.

### 1-2. 관계
- `User 1 : N Order`
- `Menu 1 : N Order`
- `User 1 : N PointHistory`
- `Order 1 : 1 OrderEvent` (주문 성공 시 1건 생성)
- `Order 1 : N PointHistory` (구조상 1:1이지만 향후 부분결제 등 확장을 고려해 1:N 허용)

### 1-3. 인기 메뉴 데이터 저장소 (RDB 외부)
인기 메뉴 집계는 RDB 테이블이 아닌 **Redis ZSET**을 사용합니다.
- Key: `popular:menu:{yyyyMMdd}` (일자별)
- Member: `menuId`, Score: 해당 일자의 주문 횟수
- TTL: 8일 (최근 7일 조회에 필요한 기간 + 여유)

---

## 2. API 명세서

응답 규칙: 성공 시 결과 데이터를 그대로 응답 본문으로 반환하고, 실패 시에는 HTTP 상태 코드(4xx)와 함께 아래 형식의 에러 본문을 반환합니다.
```json
{ "code": "ERROR_CODE", "message": "설명" }
```

### 2-1. 커피 메뉴 목록 조회
```
GET /api/menus
```
Response:
```json
[
  { "menuId": 1, "name": "아메리카노", "price": 4000, "available": true },
  { "menuId": 2, "name": "카페라떼", "price": 4500, "available": false }
]
```
에러 케이스: 없음 (서버 오류 외 실패 조건 없음)

### 2-2. 포인트 충전하기
```
POST /api/points/charge
```
Request:
```json
{ "userId": 1, "amount": 10000 }
```
Response:
```json
{ "userId": 1, "chargedAmount": 10000, "balance": 25000 }
```
에러 케이스:
| 코드 | 조건 |
|---|---|
| `INVALID_CHARGE_AMOUNT` | amount가 0 이하 |
| `USER_NOT_FOUND` | 존재하지 않는 userId |

### 2-3. 커피 주문/결제하기
```
POST /api/orders
```
Request:
```json
{ "userId": 1, "menuId": 2 }
```
Response:
```json
{
  "orderId": 100,
  "userId": 1,
  "menuId": 2,
  "menuName": "카페라떼",
  "totalPrice": 4500,
  "balance": 20500,
  "createdAt": "2026-07-13T10:15:00"
}
```
에러 케이스:
| 코드 | 조건 |
|---|---|
| `USER_NOT_FOUND` | 존재하지 않는 userId |
| `MENU_NOT_FOUND` | 존재하지 않는 menuId |
| `MENU_NOT_AVAILABLE` | 품절/판매중단 메뉴 주문 시도 |
| `POINT_NOT_ENOUGH` | 포인트 부족 |

처리 순서 (Redis 분산 락으로 감싼 트랜잭션):
1. Redisson `RLock`으로 `lock:user:{userId}` 키에 대해 `tryLock(waitTime, leaseTime)` 획득
2. (락 획득 성공 시) DB 트랜잭션 시작 → Menu 조회 (available, price 확인)
3. 잔액 검증 (`point >= totalPrice`)
4. point 차감 + PointHistory(USE) 기록
5. Order 저장 (totalPrice 스냅샷)
6. OrderEvent(Outbox, PENDING) 저장
7. 트랜잭션 커밋
8. `finally` 블록에서 `unlock()` 호출 (커밋 성공/실패 여부와 무관하게 반드시 락 해제)
9. (AFTER_COMMIT, 비동기) Kafka로 "주문 완료 이벤트" 발행 → 이후 별도 Consumer들이 각각 소비하여 Mock 데이터 수집 플랫폼 전송, Redis ZINCRBY 처리

범위 제한: 1회 주문 = 메뉴 1개. 여러 메뉴/수량을 한 번에 담는 장바구니형 주문은 이번 범위에서 제외하며, 추후 `OrderItem` 엔티티 분리를 통해 확장 예정.

### 2-4. 인기 메뉴 목록 조회
```
GET /api/menus/popular
```
Response:
```json
[
  { "rank": 1, "menuId": 2, "name": "카페라떼", "orderCount": 152 },
  { "rank": 2, "menuId": 1, "name": "아메리카노", "orderCount": 130 },
  { "rank": 3, "menuId": 3, "name": "바닐라라떼", "orderCount": 98 }
]
```
동작 방식: 요청 시점마다 최근 7일(오늘 포함)의 일자별 ZSET 키를 `ZUNIONSTORE`로 즉시 합산한 뒤 `ZREVRANGE 0 2 WITHSCORES`로 상위 3개 조회. 매 요청마다 재계산하여 최신 주문까지 정확히 반영.

- 데이터가 3개 미만이면 있는 만큼만 반환
- 동률은 Redis ZSET 기본 정렬(동일 score 시 member 사전순) 사용
- 에러 케이스 없음

---

## 3. 설계의 의도

### 3-1. PointHistory를 감사 로그로 유지하는 이유
User.point는 현재 잔액만 담고 있어 "어떻게 그 값이 되었는지"를 설명하지 못합니다. PointHistory에 CHARGE/USE 이력과 변경 후 잔액(balanceAfter)을 남김으로써, 특정 시점의 잔액을 역추적하거나 데이터 정합성 문제 발생 시 원인을 규명할 수 있는 감사 추적(audit trail)을 확보했습니다.

### 3-2. 인기 메뉴 집계를 RDB가 아닌 Redis로 분리한 이유
"최근 7일간 인기 메뉴"는 조회가 빈번하게 발생할 가능성이 높은 반면, 매번 Order 테이블 전체를 `GROUP BY`로 스캔하는 것은 데이터가 누적될수록 비용이 커집니다. 반면 Redis ZSET은 정렬된 집합 자료구조로 상위 N개 조회에 최적화되어 있고, `ZINCRBY`가 원자적 연산이라 별도의 동시성 제어 없이도 정확한 카운트를 보장합니다. Order 테이블은 항상 "원본 데이터"로 유지하고, Redis는 그 원본 데이터로부터 만들어진 조회 성능용 파생 데이터로 취급합니다. 이 갱신 자체도 애플리케이션이 직접 하지 않고 Kafka Consumer가 전담하여, 인기 메뉴 집계 지연이 다른 기능에 영향을 주지 않도록 분리했습니다(4-2, 4-3절 참고).

---

## 4. 선택한 문제해결 전략 및 분석

### 4-1. 포인트 차감/충전 동시성 제어: Redis 분산 락 (Redisson)

**분석한 대안**
| 방식 | 장점 | 단점 |
|---|---|---|
| 비관적 락 (`SELECT ... FOR UPDATE`) | 구현 직관적, 강한 일관성, 실패 사유 구분 쉬움, 별도 인프라 불필요 | DB 커넥션을 트랜잭션 동안 점유, DB 자체의 락 경합 관리에 의존 |
| 낙관적 락 (`@Version`) | 락 대기 없음 | 충돌 잦은 hot user에겐 재시도 비용 증가, 재시도 로직 직접 구현 필요 |
| DB 원자적 UPDATE (`WHERE point >= amount`) | 락 없이 원자성 확보, 가벼움 | 실패 사유(잔액부족 vs 존재하지 않음) 구분 위해 추가 조회 필요 |
| Redis 분산 락 (Redisson) | 락 관리가 DB 커넥션과 분리됨, 다중 인스턴스 환경에서 표준적으로 쓰이는 방식, watchdog으로 안전한 TTL 관리 | 외부 인프라(Redis) 의존성 추가, Redis 장애 시 결제 전체 영향(SPOF 우려) |

**선택 이유**

포인트 차감/충전 로직은 "User row를 잠그고 갱신한다"는 점에서 DB 락(비관적 락)만으로도 충분히 해결 가능한 문제입니다. 다만 이번 설계에서는 **Redis 분산 락(Redisson `RLock`)**을 선택했는데, 이는 다음과 같은 이유 때문입니다.

- **DB 커넥션과 락 관리의 분리**: 비관적 락은 락을 쥐고 있는 동안 DB 커넥션 하나를 계속 점유합니다. 트래픽이 늘어나 커넥션 풀이 병목이 되는 상황에서는, 락 대기 자체가 DB 커넥션 고갈로 이어질 수 있습니다. Redis 분산 락은 락 획득/대기를 애플리케이션과 Redis 사이에서 처리하고, DB 트랜잭션은 락을 획득한 이후에만 짧게 열리므로 커넥션 점유 시간을 최소화할 수 있습니다.
- **다중 인스턴스 환경에서의 명시적 제어**: 여러 애플리케이션 인스턴스가 떠 있는 구조에서, 분산 락은 "이 시스템의 동시성 제어가 어디서, 어떻게 이루어지는지"를 애플리케이션 레벨에서 명시적으로 드러냅니다. DB 락은 DB가 알아서 처리해주는 반면, 분산 락은 락의 키 설계(`lock:user:{userId}`), 대기 시간(waitTime), 점유 시간(leaseTime) 등을 직접 설계하고 튜닝할 수 있어 시스템의 동시성 정책을 더 세밀하게 통제할 수 있습니다.
- **Redisson의 안전장치**: 락을 직접 구현할 때 가장 흔한 실수는 "처리 중 TTL이 만료되어 다른 요청이 동시에 락을 획득하는 것"입니다. Redisson은 watchdog을 통해 락 보유 스레드가 살아있는 동안 TTL을 자동 연장해주고, pub/sub 기반 대기로 불필요한 폴링 없이 효율적으로 락 해제를 기다립니다.

다만 이 선택에는 트레이드오프가 있습니다. Redis가 장애 상태가 되면 포인트 차감/충전 자체가 불가능해지는 SPOF(단일 장애점) 리스크가 생기고, DB 하나로 해결 가능한 문제에 외부 인프라 의존성을 추가하는 셈이라는 점에서 이번 과제 규모에는 다소 과한 선택일 수 있습니다. 이번 설계에서는 Redis를 이미 인기 메뉴 집계(ZSET)에도 사용하고 있어 인프라가 이미 구성되어 있다는 점, 그리고 분산 락 자체의 동작 원리(watchdog, pub/sub 대기, 락 키 설계)를 프로젝트에 직접 적용해보려는 학습 목적을 고려하여 채택했습니다.

### 4-2. 주문 완료 이벤트 발행: Outbox 패턴 + Kafka (다중 컨슈머)

**문제 정의**
"실시간 전송"은 배치 처리의 반대 개념으로, 주문 발생 즉시 이벤트가 나가야 함을 의미합니다. 동시에 이 전송 작업이 주문/결제라는 핵심 트랜잭션의 응답 속도나 성공 여부에 영향을 주어서는 안 됩니다. 외부 API 호출을 주문 트랜잭션 안에 동기로 포함시키면, 데이터 수집 플랫폼의 장애가 곧 커피 주문 실패로 이어지는 결합도 문제가 발생합니다. 여기에 더해, 주문 완료 후 처리해야 할 부가 작업(외부 전송, 인기 메뉴 집계)이 여러 개일 때 이들을 하나의 로직으로 묶어두면 한쪽의 장애/지연이 다른 쪽까지 전파될 위험도 있습니다.

**적용한 해결책**
1. Order 저장과 같은 트랜잭션 내에서 `OrderEvent(status=PENDING)`를 함께 적재하여, 주문이 성공하면 반드시 전송 대상 이벤트도 함께 DB에 남도록 보장(원자성 확보)
2. 트랜잭션 커밋 직후(`@TransactionalEventListener(AFTER_COMMIT)`, `@Async`) Kafka에 "주문 완료 이벤트" 1건을 즉시 발행 — 이 경로가 "실시간"을 담당
3. Kafka 발행 자체가 실패하거나 서버가 그 시점에 죽는 예외 상황에 대비해, 저빈도(예: 1분 주기) 스케줄러가 `PENDING` 상태로 남아있는 이벤트만 재확인·재발행 — 이 경로가 "유실 방지(데이터 일관성)"를 담당
4. 발행된 이벤트는 서로 독립적인 두 Consumer가 각자 소비:
    - **Consumer A (데이터 수집 플랫폼 전송)**: 이벤트를 받아 Mock API를 호출
    - **Consumer B (인기 메뉴 집계)**: 이벤트를 받아 Redis `ZINCRBY` 수행

정상 흐름에서는 스케줄러가 거의 개입하지 않고 대부분의 이벤트가 즉시 경로로 처리되므로, 실시간성과 안정성을 동시에 만족합니다. 또한 두 Consumer가 서로 다른 컨슈머 그룹으로 독립 동작하므로, 한쪽(예: Mock API 호출 지연)이 다른 쪽(Redis 집계)에 영향을 주지 않습니다.

**Kafka vs RabbitMQ 비교 분석**
| 관점 | Kafka | RabbitMQ |
|---|---|---|
| 메시지 모델 | 로그 기반(커밋 로그), Pull, 컨슈머가 오프셋 관리 | 큐 기반, Push, 브로커가 ACK 관리 |
| 처리량 | 매우 높음 | 일반적 트래픽엔 충분하나 Kafka보다 낮음 |
| 메시지 보존/재처리 | 토픽에 보존되어 재생(replay) 가능 | ACK 후 소멸, 재처리 어려움 |
| 다중 컨슈머 확장 | 컨슈머 그룹 + 파티션으로 수평 확장에 강함 | 큐를 나눠 갖는 work queue 방식 |
| 라우팅 유연성 | 상대적으로 단순 | Exchange 종류가 다양해 유연 |
| 운영 복잡도 | 파티션/리밸런싱 등 러닝커브 있음 | 상대적으로 가벼움 |

주문 완료 이벤트를 데이터 수집 플랫폼 전송과 인기 메뉴 집계라는 **서로 다른 두 소비자가 함께 구독**하는 구조라는 점에서, 컨슈머 그룹 기반으로 다수의 독립적인 소비자를 자연스럽게 지원하는 Kafka가 적합하다고 판단했습니다. RabbitMQ도 여러 큐로 라우팅해 유사한 구조를 만들 수 있지만(Fanout Exchange), 향후 소비자가 더 늘어나거나 이벤트 재처리(replay)가 필요해지는 상황을 고려하면 Kafka 쪽이 더 자연스러운 선택입니다.

**Kafka 도입 시 단점과 해결 방안**

| 단점 | 해결 방안 |
|---|---|
| 운영 복잡도가 높음 (브로커/파티션/컨슈머 그룹 관리, Zookeeper 또는 KRaft 필요) | 과제 범위에서는 Testcontainers/단일 브로커로 충분히 검증하고, 실제 운영 시에는 관리형 서비스(Confluent Cloud, AWS MSK 등)를 사용해 운영 부담을 낮출 수 있음 |
| 메시지 순서는 파티션 단위로만 보장됨 | 파티션 키를 `orderId` 또는 `userId`로 지정해, 동일 주문/동일 사용자의 이벤트는 항상 같은 파티션으로 전송되어 순서가 보장되도록 설계 |
| 최소 1회 전달(at-least-once)이 기본이라 컨슈머가 같은 메시지를 중복 수신할 수 있음 | Consumer A는 Mock API 호출 전 `OrderEvent.status`가 이미 `SENT`인지 확인, Consumer B는 `orderId`를 기준으로 이미 반영한 이벤트인지 확인 후 `ZINCRBY`를 수행하는 방식으로 각각 멱등하게 설계 |
| 이번 과제 규모(트래픽이 크지 않음)에 비해 인프라가 다소 무거움 | 트래픽이 낮은 단계에서는 Kafka 없이 `AFTER_COMMIT` 비동기 호출만으로도 충분할 수 있음을 인지하되, 확장성과 다중 컨슈머 대응력을 보여주기 위한 선택으로 채택 |

### 4-3. 인기 메뉴 집계: Redis ZSET (일자별 키 + UNIONSTORE, Kafka Consumer로 반영)

"최근 7일"이라는 조건을 정확히 만족시키기 위해, 단일 누적 ZSET이 아닌 **일자별 ZSET**(`popular:menu:yyyyMMdd`)을 사용합니다. 조회 시 최근 7개 키를 `ZUNIONSTORE`로 합산하면, 8일 이상 지난 데이터는 자연스럽게 조회 대상에서 제외됩니다. 각 키에는 TTL(8일)을 걸어 오래된 키가 자동으로 정리되도록 하여 별도의 삭제 배치가 필요 없도록 했습니다.

Redis 갱신은 애플리케이션이 직접 호출하지 않고, 4-2절의 Consumer B(주문 완료 이벤트 소비자)가 담당합니다. `ZINCRBY`는 원자적 연산이므로 동시에 여러 이벤트가 같은 메뉴로 몰려도 카운트 유실(lost update) 없이 정확합니다. 다만 Order 저장(RDB 트랜잭션)과 Redis 갱신은 서로 다른 저장소에 걸친 비동기 작업이라 완벽한 원자성을 보장할 수는 없고, Kafka가 메시지를 최소 1회는 전달하지만(at-least-once) 중복 전달할 수도 있다는 특성 때문에 Consumer B는 `orderId` 기준의 멱등 처리를 갖춥니다. 이에 대해 Order 테이블을 항상 원본 데이터로 간주하고, Redis 값이 유실되었을 경우 Order 테이블을 재집계하여 복구할 수 있다는 전제를 두었습니다(구체 구현은 확장 고려사항 참고).

---

## 5. 기술적 선택 이유

| 항목 | 선택 | 이유 |
|---|---|---|
| 동시성 제어 | Redis 분산 락 (Redisson) | DB 커넥션 점유와 락 관리를 분리, watchdog으로 안전한 TTL 관리, 다중 인스턴스 환경에서 락 정책을 애플리케이션 레벨에서 명시적으로 통제 |
| Redis 락 클라이언트 | Redisson | `RLock`으로 재진입 락/watchdog/pub-sub 대기를 기본 제공하여 직접 구현 대비 안전성 확보 (Lettuce는 저수준 클라이언트로 락 로직을 직접 구현해야 함) |
| 외부 전송 신뢰성 | Outbox 패턴 | DB 트랜잭션과 메시지 발행 사이의 원자성 문제(dual write problem)를 해결하는 표준적 방법 |
| 메시지 브로커 | Kafka | 이벤트 스트리밍 성격에 부합, 컨슈머 그룹 기반 다중 인스턴스 확장, 재처리 가능성 |
| 인기 메뉴 저장소 | Redis ZSET | 정렬된 Top-N 조회에 특화, 원자적 카운트 연산, 조회 성능과 RDB 부하 분리 |
| 가격 스냅샷 | Order.totalPrice 컬럼화 | 메뉴 가격이 변경되어도 과거 주문 금액의 불변성 보장 |

---

## 6. 도전 요구사항 대응 정리

### 6-1. 다수 인스턴스 환경 대응
- **포인트 차감/충전**: Redis는 이미 인스턴스 간 공유되는 외부 저장소이므로, `RLock`으로 잠근 `lock:user:{userId}` 키는 모든 인스턴스에서 동일하게 인식됩니다. 어느 인스턴스에서 요청이 들어오든 동일한 사용자에 대한 락은 항상 직렬화되어 정합성이 유지됩니다.
- **Kafka 발행/소비**: Producer는 인스턴스별로 독립 발행, Mock API 전송/Redis 집계 각 Consumer는 서로 다른 컨슈머 그룹으로 묶여 파티션이 자동 분배되므로 여러 인스턴스가 같은 이벤트를 중복 소비하지 않음
- **Outbox 재발행 스케줄러**: 여러 인스턴스에서 동일 스케줄러가 동시에 실행될 수 있으므로, PENDING 이벤트 선점 시 조건부 UPDATE(`UPDATE ... SET status='PROCESSING' WHERE status='PENDING'`) 또는 분산 스케줄러 락(ShedLock 등)으로 중복 처리 방지
- **Redis ZSET**: 이미 인스턴스 간 공유되는 외부 저장소이므로 자체로 다중 인스턴스 환경에 적합
- **애플리케이션 서버**: 세션 등 인스턴스 로컬 상태를 두지 않는 stateless 설계로, 로드밸런서 뒤에서 자유롭게 스케일 아웃 가능

### 6-2. 동시성 이슈
- 포인트 차감/충전: Redis 분산 락(Redisson `RLock`)으로 User 단위 직렬화 (4-1 참고)
- 인기 메뉴 카운트: Kafka Consumer가 `ZINCRBY`(원자적 연산)로 반영, 메시지 중복 전달(at-least-once) 대비 `orderId` 기준 멱등 처리 병행

### 6-3. 데이터 일관성
- 주문 성공과 포인트 차감은 단일 트랜잭션으로 원자적 처리 (하나가 실패하면 전체 롤백)
- 외부 시스템 전송은 Outbox 패턴으로 분리하여, 전송 실패가 주문 자체에 영향을 주지 않으면서도 유실 없이 재시도 가능
- Order 테이블을 모든 파생 데이터(Redis 집계 등)의 원본 데이터로 삼아, 파생 데이터 불일치 시 복구 기준을 명확히 함

### 6-4. 테스트
- 7절 참고

---

## 7. 테스트 전략

### 7-1. 단위 테스트
- 포인트 차감 시 잔액 부족이면 예외 발생
- 포인트 충전 시 0 이하 금액이면 예외 발생
- 주문 생성 시 totalPrice가 주문 시점 Menu 가격으로 스냅샷되는지
- `available=false` 메뉴 주문 시도 시 예외 발생

### 7-2. 동시성 테스트
`ExecutorService` + `CountDownLatch`로 다수 스레드가 동시에 요청하는 시나리오를 구성하며, Testcontainers(MySQL, Redis)로 실제 DB와 Redis 분산 락 동작을 함께 검증합니다.
- **포인트 차감**: 잔액 5,000P 사용자에게 동시에 10건(각 4,500P) 주문 요청 → 정확히 1건만 성공, 나머지는 `POINT_NOT_ENOUGH`
- **포인트 충전**: 동시에 10건(각 1,000P) 충전 요청 → 최종 잔액이 `초기값 + 10,000P`와 정확히 일치 (update lost 없음 검증)
- **락 타임아웃**: `tryLock`의 waitTime 내에 락을 획득하지 못한 요청이 정상적으로 실패 처리되는지 검증
- **락 해제 보장**: 처리 중 예외가 발생해도 `finally` 블록에서 `unlock()`이 호출되어 락이 정상 해제되는지 검증 (락이 해제되지 않으면 이후 요청이 영구적으로 막히는 문제 방지)
- **인기 메뉴 카운트**: 여러 스레드가 동시에 같은 메뉴로 주문 → Redis ZSET 카운트가 실제 성공한 주문 건수와 정확히 일치

### 7-3. 통합 테스트
- 충전 → 주문/결제 → 잔액 확인 → PointHistory 기록까지 전체 흐름 검증
- 주문 실패(포인트 부족) 시 Order, PointHistory, OrderEvent가 모두 생성되지 않음(트랜잭션 롤백) 검증
- 인기 메뉴 API가 실제 주문 데이터를 기반으로 올바른 순위를 반환하는지 검증

### 7-4. 외부 연동 테스트
- Testcontainers(Kafka)로 주문 성공 시 OrderEvent가 정상 발행되는지 검증
- **Consumer A**: 이벤트를 소비하여 Mock 데이터 수집 플랫폼 API를 올바른 payload(userId, menuId, 결제금액)로 호출하는지 검증(WireMock 등 활용)
- **Consumer B**: 이벤트를 소비하여 Redis ZSET 카운트가 정확히 반영되는지 검증
- 같은 이벤트가 중복 소비되어도(at-least-once 시뮬레이션) Consumer A/B가 각각 멱등하게 동작하여 중복 전송/중복 카운트가 발생하지 않는지 검증
- Kafka 발행 실패 상황을 시뮬레이션했을 때, 스케줄러가 PENDING 상태의 OrderEvent를 재발행하는지 검증

---

## 8. 확장 고려사항

과제 범위에서는 제외했으나, 실제 서비스 확장 시 고려할 사항을 명시합니다.

- **멱등성(Idempotency)**: 포인트 충전/주문 API에 네트워크 재시도로 인한 중복 요청 방지를 위해 idempotency key 도입 가능
- **장바구니형 주문**: 1주문=1메뉴 구조를 `OrderItem` 엔티티로 분리하여 다중 메뉴/수량 주문 지원 가능
- **Redis 장애 대비 폴백**: 인기 메뉴 조회 시 Redis 장애가 감지되면 Order 테이블을 직접 집계하는 폴백 로직, 또는 Redis 데이터 유실 시 Order 테이블 기반 재구성(backfill) 배치 도입 가능
- **인기 메뉴 조회 캐싱**: 트래픽이 매우 높아질 경우, 매 요청 `ZUNIONSTORE` 대신 짧은 TTL의 결과 캐시를 두어 Redis 연산 비용을 절감 가능 (현재는 정확성을 우선하여 매번 즉시 계산하는 방식 채택)