# libs/common: thư viện chung của các dịch vụ

Artifact `vn.bmy:bmy-common`. Dịch vụ chỉ cần thêm phụ thuộc; các phần dưới đây tự cấu hình (Spring Boot auto-configuration), không phải khai báo gì thêm. Kéo theo: `bmy-events`, `spring-boot-starter-jdbc`, `spring-boot-starter-rabbitmq`, `spring-boot-starter-flyway` + `flyway-database-postgresql`, `spring-boot-starter-micrometer-metrics`. Driver PostgreSQL do dịch vụ tự khai (phạm vi `runtime`).

Lưu ý Spring Boot 4.2: RabbitMQ kiểu cổ điển (`RabbitTemplate`, `@RabbitListener`) nằm ở `spring-boot-starter-rabbitmq`. `spring-boot-starter-amqp` giờ là máy khách AMQP 1.0, không dùng.

## Lượt Flyway chung

Bảng dùng chung (hiện có `outbox_event`) nằm trong database của từng dịch vụ, cùng schema `public`. Chúng được tạo bởi một lượt Flyway riêng của thư viện (`CommonMigrationAutoConfiguration`):

| | Lượt chung | Lượt của dịch vụ |
|---|---|---|
| Thư mục migration | `classpath:db/common` (trong jar `bmy-common`) | `classpath:db/migration` (mặc định Spring Boot) |
| Bảng lịch sử | `flyway_common_history` | `flyway_schema_history` |
| Số phiên bản | `V0_1`, `V0_2`... | `V1`, `V2`... |
| Thứ tự | chạy trước | chạy sau |

- Lượt chung chạy khi bean `CommonMigration` khởi tạo. Nó được khai là bước khởi tạo database (`DatabaseInitializerDetector` trong `META-INF/spring.factories`), nên Flyway của dịch vụ và các bean dùng database (như `JdbcTemplate`) chờ nó xong.
- Flyway của dịch vụ được đặt thêm `baselineOnMigrate=true`, `baselineVersion=0`. Lý do: khi lượt của dịch vụ chạy, schema đã có bảng chung nên Flyway coi là "không rỗng" và từ chối chạy nếu không có mốc (đã thử: lỗi `Found non-empty schema(s) "public" but no schema history table`). Mốc 0 để `V1` trở đi của dịch vụ vẫn chạy. Dịch vụ chưa có migration nào thì Flyway chỉ cảnh báo `No migrations found`, không lỗi.
- Lượt chung cũng đặt `baselineOnMigrate=true`, `baselineVersion=0`, để chạy được trên database đã có bảng của dịch vụ.
- Thêm bảng dùng chung sau này: thêm tệp `V0_<n>__<tên>.sql` vào `libs/common/src/main/resources/db/common`. Không đụng số phiên bản migration của dịch vụ.

## Bảng chờ gửi (transactional outbox)

### Bảo đảm và không bảo đảm

Bảo đảm:
- Sự kiện ghi cùng giao dịch với dữ liệu nghiệp vụ. Giao dịch xác nhận thì sự kiện chắc chắn được gửi (sớm hay muộn); giao dịch hủy thì sự kiện không bao giờ được gửi.
- RabbitMQ ngừng chạy không làm mất sự kiện: dòng nằm lại trong bảng và được gửi khi RabbitMQ chạy lại.
- Mỗi lượt đẩy gửi theo thứ tự `seq` trong số các dòng đã xác nhận (commit) lúc đọc. Khi một tin gửi lỗi, lượt dừng ở đó, các dòng sau nó trong lô không vượt lên trước.

Không bảo đảm:
- Không "đúng một lần". Có thể gửi trùng (ví dụ ứng dụng dừng sau khi RabbitMQ xác nhận nhưng trước khi ghi `sent_at`, hoặc hết giờ chờ xác nhận). Bên nhận phải chống trùng theo `eventId` (= `messageId`).
- Không bảo đảm gửi theo thứ tự `seq`, kể cả khi chỉ có một bản chạy. `seq` cấp lúc chèn, còn dòng chỉ thấy được khi giao dịch xác nhận. Ví dụ: giao dịch T1 nhận `seq` 10, T2 nhận `seq` 11, T2 xác nhận trước; một lượt đẩy thấy và gửi 11 khi 10 chưa xác nhận, 10 đi ở lượt sau. Sự kiện của các giao dịch chạy song song vì vậy có thể đi khác thứ tự `seq`.
- Thứ tự theo từng đối tượng chỉ giữ được nếu bên ghi khóa đối tượng đó (ví dụ khóa lạc quan theo cột `version`, hoặc `select ... for update`) để hai giao dịch sửa cùng đối tượng không chạy song song.
- Khi nhiều bản chạy song song, mỗi bản lấy các dòng khác nhau (`FOR UPDATE SKIP LOCKED`), nên thứ tự giữa các bản càng không được giữ.
- Vì vậy bên nhận luôn dựa vào `aggregateVersion` để bỏ bản cũ, không dựa vào thứ tự đến.
- Không bảo đảm có hàng đợi nhận: tin gửi tới exchange khi chưa có hàng đợi nào gắn khóa đó thì RabbitMQ bỏ (không bật `mandatory`).

### Bảng `outbox_event`

| Cột | Kiểu | Ý nghĩa |
|---|---|---|
| `id` | `uuid` khóa chính | `eventId` |
| `seq` | `bigint generated always as identity` | thứ tự ghi |
| `routing_key` | `text` | routing key, cũng là `type` của phong bì |
| `payload` | `jsonb` | JSON của toàn bộ `EventEnvelope` |
| `occurred_at` | `timestamptz` | thời điểm xảy ra |
| `sent_at` | `timestamptz null` | lúc RabbitMQ xác nhận; `null` là chưa gửi |

Chỉ mục: `seq` của dòng chưa gửi; `sent_at` của dòng đã gửi. Truy cập bằng `JdbcTemplate`, không có thực thể JPA (dịch vụ không phải quét thực thể ngoài gói của nó).

### `OutboxPublisher.publish`

```java
UUID publish(String routingKey, int version, UUID aggregateId, long aggregateVersion, Object payload)
```

- Chú thích `@Transactional(propagation = MANDATORY)`: phải gọi trong giao dịch đang mở, nếu không ném `IllegalTransactionStateException`. Gọi từ phương thức `@Transactional` của dịch vụ, cùng giao dịch với việc lưu dữ liệu.
- Dựng `EventEnvelope` (`eventId` mới, `type` = `routingKey`, `occurredAt` = bây giờ), ghi JSON của nó bằng `EventJson.mapper()` vào `outbox_event`. Trả `eventId`.
- `aggregateVersion`: số phiên bản của đối tượng sau khi lưu.

```java
@Transactional
public Owner create(OwnerRequest request) {
    Owner owner = repository.save(...);
    publisher.publish(RoutingKeys.OWNER_UPSERTED, 1, owner.getId(), owner.getVersion(), toEvent(owner));
    return owner;
}
```

### Tiến trình đẩy `OutboxRelay`

- `relayOnce(): int` mở một giao dịch, lấy tối đa 100 dòng chưa gửi theo `seq` bằng `FOR UPDATE SKIP LOCKED`, gửi từng tin rồi ghi `sent_at`. Trả số tin đã gửi.
- Tin: exchange `bmy.events`, routing key của sự kiện, thân là JSON phong bì (UTF-8, `application/json`), `messageId` = `eventId`, chế độ bền (persistent).
- Mỗi tin chờ RabbitMQ xác nhận (publisher confirm, tối đa 10 giây) rồi mới ghi `sent_at`. Gửi lỗi, bị từ chối hoặc hết giờ: ghi log mức cảnh báo, dừng lượt đó (các dòng sau trong lô không vượt lên trước), trả số đã gửi được, không ném lỗi. Lượt sau thử lại từ dòng đó.
- Publisher confirm kiểu `CORRELATED` bắt buộc. Nếu dịch vụ chưa bật, thư viện tự bật trên `CachingConnectionFactory` của Spring Boot. Nếu dịch vụ đặt `spring.rabbitmq.publisher-confirm-type=simple`, ứng dụng không khởi động (báo lỗi rõ).
- Chạy theo lịch: một lượt sau mỗi `bmy.outbox.relay-interval` (nghỉ giữa hai lượt, không chồng lượt). Lỗi bất ngờ trong một lượt (ví dụ mất database) chỉ ghi log.
- Tự cấu hình khai báo exchange `bmy.events` (topic, bền).
- Tự cấu hình bật `@EnableScheduling` cho ứng dụng (lịch đẩy và lịch dọn chạy trên bộ lập lịch mặc định của Spring Boot, một luồng).

### Số đo

| Tên | Ý nghĩa |
|---|---|
| `bmy.outbox.pending` | số dòng chưa gửi |
| `bmy.outbox.oldest.pending.seconds` | tuổi (giây) của dòng chưa gửi lâu nhất; 0 khi không có |

Đọc từ database mỗi lần lấy số đo. Không đọc được thì là `NaN`. Dùng để đặt cảnh báo khi triển khai (ví dụ: tuổi lớn hơn vài phút nghĩa là RabbitMQ hoặc tiến trình đẩy có vấn đề).

### Dọn dẹp `OutboxCleanup`

Mỗi ngày (mặc định 3 giờ 30 sáng giờ Việt Nam) xóa dòng đã gửi quá 7 ngày. Dòng chưa gửi không bao giờ bị xóa.

### Cấu hình

| Thuộc tính | Mặc định | Ý nghĩa |
|---|---|---|
| `bmy.outbox.relay-enabled` | `true` | bật tiến trình đẩy theo lịch; `false` thì chỉ chạy khi gọi `relayOnce()` |
| `bmy.outbox.relay-interval` | `1s` | khoảng nghỉ giữa hai lượt đẩy |
| `bmy.outbox.cleanup-cron` | `0 30 3 * * *` | lịch dọn (cron của Spring, múi giờ `Asia/Ho_Chi_Minh`) |

## Hỗ trợ kiểm thử (jar phân loại `tests`)

Jar `tests` chỉ chứa gói `vn.bmy.common.test`. `TestApplication`, test của thư viện và migration thử không nằm trong đó. Jar này không kéo phụ thuộc phạm vi `test`, nên dịch vụ tự khai:

```xml
<dependency><groupId>vn.bmy</groupId><artifactId>bmy-common</artifactId><type>test-jar</type><scope>test</scope></dependency>
<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-test</artifactId><scope>test</scope></dependency>
<dependency><groupId>org.testcontainers</groupId><artifactId>testcontainers-postgresql</artifactId><scope>test</scope></dependency>
<dependency><groupId>org.testcontainers</groupId><artifactId>testcontainers-rabbitmq</artifactId><scope>test</scope></dependency>
```

### `IntegrationTestBase`

Lớp test tích hợp kế thừa nó:
- PostgreSQL 18 và RabbitMQ 4.4 thật trong container, khởi động một lần cho cả JVM.
- `@SpringBootTest` tự tìm lớp ứng dụng theo gói của lớp test.
- `bmy.outbox.relay-enabled=false`: test tự gọi `relay.relayOnce()` khi cần.
- Nạp `TestQueue` (`@Import(TestQueue.Config.class)`).
- Trước mỗi test: xóa mọi dòng của `outbox_event` và `processed_event` (nếu bảng có) và làm rỗng `TestQueue`. Không test nào phụ thuộc dữ liệu hay tin còn sót của test khác.

### `TestQueue`

Hàng đợi thử gắn vào `bmy.events` với khóa `#`: nhận mọi sự kiện được đẩy. Mỗi ngữ cảnh Spring có một hàng đợi riêng (tên ngẫu nhiên, không bền, độc quyền).

- `receive(Duration timeout): ReceivedMessage`, trả `null` khi hết giờ.
- `record ReceivedMessage(String messageId, String routingKey, String body)`; `body` là JSON phong bì (UTF-8).

```java
class OwnerApiTest extends IntegrationTestBase {
    @Autowired OutboxRelay relay;
    @Autowired TestQueue queue;

    @Test void eventIsPublished() {
        // ... gọi API tạo chủ nhà ...
        relay.relayOnce();
        var msg = queue.receive(Duration.ofSeconds(5));
        assertThat(msg.routingKey()).isEqualTo("property.owner.upserted.v1");
    }
}
```

## Chạy test

```bash
./mvnw -q -pl libs/common -am verify
```

- `OutboxIntegrationTest` (5 test): gửi sau khi xác nhận; giao dịch hủy thì không gửi; gọi ngoài giao dịch bị từ chối; RabbitMQ chết (một `OutboxRelay` thứ hai trỏ tới cổng không ai nghe) thì sự kiện còn lại và được gửi khi có RabbitMQ; năm giao dịch nối tiếp được gửi đúng thứ tự (chỉ kiểm giao dịch nối tiếp, không phải giao dịch song song).
- `CommonMigrationIntegrationTest` (2 test): bảng chung có lịch sử riêng; migration `V1` của ứng dụng thử vẫn chạy sau lượt chung.
- `OutboxCleanupIntegrationTest` (1 test): chỉ xóa dòng đã gửi quá 7 ngày, giữ dòng chưa gửi.

Cần Docker đang chạy.
