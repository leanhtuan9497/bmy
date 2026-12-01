# libs/common: thư viện chung của các dịch vụ

Artifact `vn.bmy:bmy-common`. Dịch vụ chỉ cần thêm phụ thuộc; các phần dưới đây tự cấu hình (Spring Boot auto-configuration), không phải khai báo gì thêm. Kéo theo: `bmy-events`, `spring-boot-starter-jdbc`, `spring-boot-starter-rabbitmq`, `spring-boot-starter-flyway` + `flyway-database-postgresql`, `spring-boot-starter-micrometer-metrics`, `spring-boot-starter-webmvc`, `spring-boot-starter-security-oauth2-resource-server`, `spring-boot-starter-validation`. Driver PostgreSQL do dịch vụ tự khai (thư viện này chỉ dùng nó ở phạm vi `test`). Dịch vụ thường để phạm vi `runtime`; `property-service` để `compile` vì mã của nó đọc `PSQLException` (xem `property-service.md`). JPA không kéo theo: dịch vụ có thực thể tự khai `spring-boot-starter-data-jpa` (xem "Kiểm toán"). AWS SDK S3 cũng không kéo theo: dịch vụ lưu tệp tự khai `software.amazon.awssdk:s3` (xem "Lưu tệp").

Thư viện dành cho dịch vụ web servlet. Gateway (nền phản ứng) không dùng nó; phần bảo mật và định dạng lỗi chỉ bật trong ứng dụng servlet.

Lưu ý Spring Boot 4.2: RabbitMQ kiểu cổ điển (`RabbitTemplate`, `@RabbitListener`) nằm ở `spring-boot-starter-rabbitmq`. `spring-boot-starter-amqp` giờ là máy khách AMQP 1.0, không dùng.

## Lượt Flyway chung

Bảng dùng chung (hiện có `outbox_event` và `processed_event`) nằm trong database của từng dịch vụ, cùng schema `public`. Chúng được tạo bởi một lượt Flyway riêng của thư viện (`CommonMigrationAutoConfiguration`):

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
- Không bảo đảm có hàng đợi nhận: tin gửi tới exchange khi chưa có hàng đợi nào gắn khóa đó thì RabbitMQ trả về (cờ `mandatory`). Tiến trình đẩy ghi log `WARN`, tăng `bmy.outbox.returned` và vẫn đánh dấu đã gửi: không có ai nghe là trạng thái hợp lệ, dịch vụ ra đời sau nạp dữ liệu bằng "phát lại toàn bộ". Nếu giữ dòng lại thì nó chặn mọi dòng sau mãi mãi.

### Bảng `outbox_event`

| Cột | Kiểu | Ý nghĩa |
|---|---|---|
| `id` | `uuid` khóa chính | `eventId` |
| `seq` | `bigint generated always as identity` | thứ tự ghi |
| `routing_key` | `text` | routing key, cũng là `type` của phong bì |
| `payload` | `jsonb` | JSON của toàn bộ `EventEnvelope` |
| `occurred_at` | `timestamptz` | thời điểm xảy ra |
| `sent_at` | `timestamptz null` | lúc RabbitMQ xác nhận; `null` là chưa gửi |
| `attempts` | `int not null default 0` | số lần gửi thất bại (lỗi gửi, bị từ chối, hết giờ xác nhận); migration `V0_3` |
| `last_error` | `text null` | lý do của lần thất bại gần nhất, tối đa 1000 ký tự; migration `V0_3` |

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
- Mỗi tin chờ RabbitMQ xác nhận (publisher confirm, tối đa 10 giây) rồi mới ghi `sent_at`. Gửi lỗi, bị từ chối hoặc hết giờ: trong cùng giao dịch của lượt, tăng `attempts` của dòng đó và ghi `last_error`; ghi log mức `ERROR` có `eventId`, routing key và số lần thử mới; dừng lượt đó (các dòng sau trong lô không vượt lên trước), trả số đã gửi được, không ném lỗi. Lượt sau thử lại từ dòng đó; không có giới hạn số lần thử, dòng không bao giờ bị bỏ qua. Một dòng luôn lỗi lộ ra qua `bmy.outbox.max.attempts` và log `ERROR` lặp lại.
- Tin gửi với cờ `mandatory`. Tin không có hàng đợi nào nhận bị RabbitMQ trả về (sau đó vẫn xác nhận): đọc ở `CorrelationData.getReturned()` sau khi có xác nhận; ghi log `WARN` "không có hàng đợi nào nhận sự kiện {eventId} ({routingKey})", tăng `bmy.outbox.returned{routing_key}`, **vẫn ghi `sent_at`** (xem "Không bảo đảm").
- Hàm dựng `OutboxRelay(JdbcTemplate, RabbitTemplate, TransactionTemplate, MeterRegistry)` đòi `ConnectionFactory` của template có publisher confirm kiểu `CORRELATED` **và** publisher returns, nếu thiếu thì ném `IllegalStateException` nêu thuộc tính cần đặt (`spring.rabbitmq.publisher-confirm-type=correlated`, `spring.rabbitmq.publisher-returns=true`). Nó bật `mandatory` trên template được truyền vào, nên template đó phải dành riêng cho tiến trình đẩy.
- Tự cấu hình: nếu dịch vụ chưa bật, thư viện tự bật publisher confirm `CORRELATED` và publisher returns trên `CachingConnectionFactory` của Spring Boot (bean `bmyOutboxPublisherConfirmsAndReturns`). Nếu dịch vụ đặt `spring.rabbitmq.publisher-confirm-type=simple`, ứng dụng không khởi động (báo lỗi rõ). Bean `OutboxRelay` dùng một `RabbitTemplate` riêng dựng từ `ConnectionFactory`; `RabbitTemplate` dùng chung của Boot không đổi (không `mandatory`).
- Chạy theo lịch: một lượt sau mỗi `bmy.outbox.relay-interval` (nghỉ giữa hai lượt, không chồng lượt), trên một `ThreadPoolTaskScheduler` riêng một luồng, tên luồng `bmy-outbox-relay-1`. Bộ lập lịch này không phải bean `TaskScheduler`, nên không thay bộ lập lịch mặc định của Spring Boot, và việc định kỳ khác (lịch dọn, `@Scheduled` của dịch vụ) chạy lâu không chặn việc đẩy. Bắt đầu khi ngữ cảnh dựng xong, dừng khi ngữ cảnh đóng (`SmartLifecycle`, pha cuối: dừng trước kết nối RabbitMQ và database), chờ lượt đang chạy xong tối đa 15 giây. Lỗi bất ngờ trong một lượt (ví dụ mất database) chỉ ghi log.
- Tự cấu hình khai báo exchange `bmy.events` (topic, bền).
- Tự cấu hình bật `@EnableScheduling` cho ứng dụng (lịch dọn chạy trên bộ lập lịch mặc định của Spring Boot, một luồng).

### Số đo

| Tên | Ý nghĩa |
|---|---|
| `bmy.outbox.pending` | số dòng chưa gửi |
| `bmy.outbox.oldest.pending.seconds` | tuổi (giây) của dòng chưa gửi lâu nhất; 0 khi không có |
| `bmy.outbox.max.attempts` | `max(attempts)` của các dòng chưa gửi; 0 khi không có |
| `bmy.outbox.returned` (counter, thẻ `routing_key`) | số tin bị RabbitMQ trả về vì không có hàng đợi nào nhận |

Ba gauge đầu đọc từ database mỗi lần lấy số đo. Không đọc được thì là `NaN`. Dùng để đặt cảnh báo khi triển khai (ví dụ: tuổi lớn hơn vài phút nghĩa là RabbitMQ hoặc tiến trình đẩy có vấn đề; `max.attempts` tăng đều nghĩa là một dòng đang chặn hàng). `bmy.outbox.returned` tăng với một routing key mà lẽ ra đã có bên nhận nghĩa là hàng đợi chưa được khai hoặc gắn sai khóa.

### Dọn dẹp `OutboxCleanup`

Mỗi ngày (mặc định 3 giờ 30 sáng giờ Việt Nam) xóa dòng đã gửi quá 7 ngày. Dòng chưa gửi không bao giờ bị xóa.

### Cấu hình

| Thuộc tính | Mặc định | Ý nghĩa |
|---|---|---|
| `bmy.outbox.relay-enabled` | `true` | bật tiến trình đẩy theo lịch; `false` thì chỉ chạy khi gọi `relayOnce()` |
| `bmy.outbox.relay-interval` | `1s` | khoảng nghỉ giữa hai lượt đẩy |
| `bmy.outbox.cleanup-cron` | `0 30 3 * * *` | lịch dọn (cron của Spring, múi giờ `Asia/Ho_Chi_Minh`) |

## Bên nhận: chống trùng, bỏ bản cũ, hàng đợi lỗi

Tự cấu hình bởi hai lớp trong gói `vn.bmy.common.inbox`, bật độc lập:

| Lớp | Bật khi | Bean |
|---|---|---|
| `ConsumerAutoConfiguration` | có `JdbcTemplate` và `TransactionTemplate` (không cần RabbitMQ) | `IdempotentConsumer`, `InboxCleanup` |
| `ListenerContainerAutoConfiguration` | có `ConnectionFactory` của Spring AMQP (sau `RabbitAutoConfiguration`) | `bmyListenerContainerFactory`, `RabbitListenerConfigurer` (đặt factory mặc định), `DeadLetterMetrics` |

Chỉ hỗ trợ `spring.rabbitmq.listener.type=simple` (mặc định của Spring Boot). Đặt kiểu khác (`direct`, `stream`) thì ứng dụng không khởi động, lỗi: `bmy-common chỉ hỗ trợ spring.rabbitmq.listener.type=simple (đang đặt direct): factory thử lại và hàng đợi lỗi dựng trên SimpleRabbitListenerContainerFactory.` Kiểm bằng chính thuộc tính, vì Spring Boot 4.2 dựng `SimpleRabbitListenerContainerFactoryConfigurer` với mọi kiểu listener.

### Viết một bên nhận

1. Khai hàng đợi bằng `ConsumerQueues.declare(tên, routing key...)`, đăng ký làm bean.
2. Viết `@RabbitListener` trên hàng đợi đó. Factory `bmyListenerContainerFactory` là factory mặc định, không cần ghi `containerFactory` (ghi ra cho rõ cũng được). Không dùng factory khác.
3. Đọc phong bì bằng `EventJson.mapper()`. Bọc việc xử lý trong `IdempotentConsumer.runOnce(eventId, tên hàng đợi, ...)`.
4. Nếu giữ bản sao: lưu `aggregateVersion` cùng bản sao; gọi `VersionGuard.isStale` trước khi ghi, `true` thì bỏ qua. Số lưu riêng cho từng cặp (`aggregateId`, loại sự kiện), vì nhiều loại có thể dùng chung dãy số của một đối tượng (phòng: `UnitUpserted` và `UnitItemsReplaced`; xem `libs-events.md`).

```java
@Bean
Declarables unitCopyQueues() {
    return ConsumerQueues.declare("leasing.unit-copy", RoutingKeys.UNIT_UPSERTED);
}

@RabbitListener(queues = "leasing.unit-copy")
void onUnit(Message message) {
    // Thân tin là JSON phong bì, UTF-8. Nhận Message (hoặc byte[]) cho chắc, không dựa vào bộ chuyển đổi mặc định.
    EventEnvelope<UnitUpserted> event = EventJson.mapper().readValue(message.getBody(), new TypeReference<EventEnvelope<UnitUpserted>>() {});
    consumer.runOnce(event.eventId(), "leasing.unit-copy", () -> {
        Long stored = repository.findVersion(event.aggregateId());
        if (VersionGuard.isStale(event.aggregateVersion(), stored)) {
            return; // bản cũ hơn bản đang giữ
        }
        repository.upsert(event.payload(), event.aggregateVersion());
    });
}
```

Dựa vào `type` trong phong bì, không dựa vào routing key của tin: tin phát lại từ hàng đợi lỗi có thể mang routing key khác.

### Đặt tên hàng đợi

`<dịch vụ>.<mục đích>`, ví dụ `leasing.unit-copy`, `finance.unit-copy`. Mỗi bên nhận một hàng đợi riêng; dùng luôn tên hàng đợi làm `consumerName` cho `runOnce`.

### `ConsumerQueues.declare(String queueName, String... routingKeys): Declarables`

| Khai báo | Chi tiết |
|---|---|
| exchange `bmy.events` | topic, bền |
| exchange `bmy.events.dlx` | direct, bền |
| hàng đợi `queueName` | bền; gắn vào `bmy.events` theo từng routing key (được dùng mẫu topic như `property.#`); `x-dead-letter-exchange=bmy.events.dlx`, `x-dead-letter-routing-key=queueName` |
| hàng đợi `<queueName>.dlq` | bền; gắn vào `bmy.events.dlx` với khóa `queueName` |

RabbitMQ không cho khai lại hàng đợi đã có với tham số khác. Muốn đổi tham số của hàng đợi đang chạy: xóa hàng đợi (khi đã rỗng) rồi khởi động lại dịch vụ. Thêm hoặc bớt routing key thì không cần xóa (thêm liên kết; liên kết cũ thừa phải gỡ tay).

### `IdempotentConsumer.runOnce(UUID eventId, String consumerName, Runnable action): boolean`

- Trong một giao dịch: chèn dấu `(eventId, consumerName)` vào `processed_event` bằng `insert ... on conflict do nothing`. Chèn được thì chạy `action`, trả `true`. Đã có dấu thì không chạy, trả `false`.
- `action` ném lỗi: giao dịch hủy, dấu mất, lỗi ném tiếp ra ngoài (để factory thử lại). Lần giao sau chạy lại.
- Giao cùng sự kiện song song: lần sau chờ lần trước xong. Lần trước xác nhận thì lần sau trả `false` (không ném lỗi); lần trước hủy thì lần sau chạy.
- Tham gia giao dịch đang mở nếu có. Việc ghi của `action` bằng JPA hay `JdbcTemplate` cùng `DataSource` nằm chung giao dịch với dấu.
- Giao dịch giữ khóa dòng dấu suốt lúc `action` chạy: `action` nên ngắn, không gọi ra ngoài.

### `VersionGuard.isStale(long incomingVersion, Long storedVersion): boolean`

`true` khi `storedVersion` khác `null` và `incomingVersion < storedVersion`. Bằng nhau không phải là cũ (sự kiện phát lại, ghi đè vô hại). Chưa có bản sao (`null`) thì không cũ.

### Bảng `processed_event`

| Cột | Kiểu | Ý nghĩa |
|---|---|---|
| `event_id` | `uuid` | `eventId` của phong bì |
| `consumer` | `text` | tên bên nhận (tên hàng đợi) |
| `processed_at` | `timestamptz` | lúc xử lý |

Khóa chính `(event_id, consumer)`; chỉ mục `processed_at` cho việc dọn. Truy cập bằng `JdbcTemplate`.

### Thử lại và hàng đợi lỗi (`bmyListenerContainerFactory`)

- Factory dựng từ cài đặt `spring.rabbitmq.listener.simple.*` của Spring Boot, rồi đè phần thử lại: thử lại ngay trên luồng nhận (stateless retry của Spring AMQP 4.2, dựa trên `org.springframework.core.retry` của Spring Framework 7; không cần Spring Retry).
- Mỗi tin được gọi tối đa 3 lần. Chờ `bmy.consumer.retry-initial` (mặc định `1s`) trước lần 2, gấp 5 (`5s`) trước lần 3.
- Hết 3 lần: ghi **một dòng** log mức `ERROR` rồi từ chối tin không đưa lại hàng đợi. RabbitMQ chuyển tin sang `<queueName>.dlq`. Dòng log có hàng đợi, `messageId` = `eventId`, routing key và nguyên nhân dạng chuỗi tên lớp ngoại lệ từ ngoài vào trong (`SafeExceptions.describe`), cộng `SQLState` và tên ràng buộc khi là `SQLException`, ví dụ `nguyên nhân=...ListenerExecutionFailedException -> org.springframework.dao.DataIntegrityViolationException -> org.postgresql.util.PSQLException[SQLState=23502]`. **Không ghi thông điệp ngoại lệ, không stack trace**: PostgreSQL chép cả dòng vi phạm ràng buộc vào `Failing row contains (...)` (tên, địa chỉ, điện thoại), Jackson chép mảnh thân tin. Factory đặt error handler riêng thay `ConditionalRejectingErrorHandler` mặc định (vốn ghi `WARN` "Execution of Rabbit message listener failed" kèm cả chuỗi ngoại lệ): lỗi đã qua bước hết lượt thử thì im lặng, lỗi khác (ngoài vòng thử lại) ghi một dòng `WARN` cùng dạng. Khẳng định bằng `DeadLetterIntegrationTest.failingListenerLogsNoMessageContentButStaysDiagnosable` (chuỗi đánh dấu trong thân tin và dòng database không xuất hiện ở dòng log nào). Bên nhận của dịch vụ cũng không được ghi `getMessage()`/`toString()` của ngoại lệ đến từ dữ liệu; dùng `vn.bmy.common.logging.SafeExceptions`.
- Lỗi xảy ra ngoài vòng thử lại (ví dụ tin không chuyển đổi được) cũng bị từ chối không đưa lại (`defaultRequeueRejected=false`). Không có trường hợp thử lại vô hạn.
- Trong lúc chờ thử lại, luồng nhận đứng: các tin sau trong cùng hàng đợi chờ tối đa khoảng 6 giây cho mỗi tin hỏng (mặc định một luồng nhận mỗi hàng đợi).
- Database ngừng chạy cũng làm tin rơi vào hàng đợi lỗi sau 3 lần thử. Khi database chạy lại, phát lại hàng đợi lỗi.

### Trong hàng đợi lỗi có gì, xem và phát lại thế nào

Tin trong `.dlq` giữ nguyên thân (JSON phong bì) và `messageId`. RabbitMQ thêm tiêu đề `x-death` (đã kiểm bằng test thử):

```
x-death = [{reason=rejected, count=1, exchange=bmy.events, routing-keys=[<routing key gốc>], queue=<queueName>, time=...}]
x-first-death-queue, x-first-death-reason, x-first-death-exchange, x-last-death-*
```

Nguyên nhân lỗi không đi theo tin (lời từ chối không mang được nội dung); tìm trong log của dịch vụ theo `messageId`.

Người vận hành:
- Xem: trang quản trị RabbitMQ (cổng 15672) → Queues → `<queueName>.dlq` → "Get messages", chọn Ack mode "Nack message requeue true" để chỉ xem, tin vẫn nằm lại.
- Phát lại (sau khi đã sửa nguyên nhân): trang quản trị → Queues → `<queueName>.dlq` → mục "Move messages", ô "Destination queue" ghi `<queueName>`, bấm "Move messages". Plugin shovel đã bật sẵn trong Compose (`infra/rabbitmq/enabled_plugins`, xem `ha-tang.md`); nút này tạo một shovel tạm, chuyển hết tin đang có rồi tự xóa. Tin phát lại có cùng `eventId`; vì lần trước lỗi nên không có dấu trong `processed_event`, nó được xử lý bình thường.
- Bỏ hẳn: "Purge Messages" trên trang hàng đợi lỗi.

### Số đo hàng đợi lỗi (`DeadLetterMetrics`)

| Tên | Thẻ | Ý nghĩa |
|---|---|---|
| `bmy.consumer.dlq.depth` | `queue=<queueName>.dlq` | số tin đang nằm trong hàng đợi lỗi |

- Một gauge cho mỗi hàng đợi có tên kết thúc bằng `.dlq` trong mọi bean `Declarables` của ứng dụng (tức mọi hàng đợi khai bằng `ConsumerQueues.declare`). Hàng đợi khai cách khác không được đo.
- Giá trị hỏi RabbitMQ (`AmqpAdmin.getQueueInfo`) mỗi lần lấy số đo. Không đọc được (mất kết nối, hàng đợi chưa có) thì là `NaN` và ghi log `WARN`.
- Dùng để đặt cảnh báo khi giá trị lớn hơn 0 (việc của task triển khai).

### Dọn dẹp `InboxCleanup`

Mỗi ngày (mặc định 3 giờ 45 sáng giờ Việt Nam) xóa dấu quá 30 ngày. Sau đó một bản giao trùng rất muộn của sự kiện ấy sẽ được xử lý lại; vô hại vì bên nhận giữ bản sao kiểm `VersionGuard`.

### Cấu hình

| Thuộc tính | Mặc định | Ý nghĩa |
|---|---|---|
| `bmy.consumer.retry-initial` | `1s` | chờ trước lần thử lại đầu; lần sau gấp 5 |
| `bmy.consumer.cleanup-cron` | `0 45 3 * * *` | lịch dọn `processed_event` (cron của Spring, múi giờ `Asia/Ho_Chi_Minh`) |

Số lần thử (3) và hệ số (5) cố định trong mã.

## Bảo mật (`vn.bmy.common.security`)

Tự cấu hình bởi `SecurityAutoConfiguration` (chỉ trong ứng dụng servlet). Dịch vụ không viết `SecurityFilterChain` riêng.

### Dịch vụ được gì

- `/actuator/health/**` và `/public/**` mở, không cần mã.
- Mọi đường dẫn khác (`/v1/**`, `/v2/**`, các đường actuator ngoài health, đường lạ...) cần mã đăng nhập (`Authorization: Bearer <JWT của Keycloak>`) có vai trò `ADMIN` hoặc `STAFF` (chặn mặc định, Q-40). Không mã: 401 `UNAUTHENTICATED`. Có mã nhưng chỉ có vai trò khác (`OWNER_VIEWER`, `TENANT`) hay không có vai trò: 403 `FORBIDDEN`, trừ đường dịch vụ mở rõ (xem "Bảo vệ một đường dẫn").
- Kiểm chữ ký, hạn và issuer của mã do bộ giải mã của Spring Boot làm, không có mã tự viết. Chưa kiểm `aud`.
- Không tải được khóa ký để kiểm mã (Keycloak chết, mạng đứt): 503 `AUTH_UNAVAILABLE`, không phải 500 hay 401 (xem dưới).
- Không phiên (stateless), tắt CSRF (mã đi trong tiêu đề, không dùng cookie).
- Bật `@PreAuthorize` (kiểm quyền ở mức phương thức).
- 401 và 403 trả `application/problem+json` (xem "Định dạng lỗi"); vẫn giữ tiêu đề `WWW-Authenticate: Bearer ...`.

### Hai thuộc tính bắt buộc

| Thuộc tính | Biến môi trường | Dùng để | Ví dụ trong Docker |
|---|---|---|---|
| `spring.security.oauth2.resourceserver.jwt.issuer-uri` | `BMY_ISSUER_URI` | so nguyên văn với claim `iss` của mã | `http://localhost:8081/realms/bmy` |
| `spring.security.oauth2.resourceserver.jwt.jwk-set-uri` | `BMY_JWK_SET_URI` | tải khóa ký | `http://keycloak:8080/realms/bmy/protocol/openid-connect/certs` |

Tách hai địa chỉ vì trong Docker, trình duyệt lấy mã qua `localhost:8081` (nên `iss` là `localhost:8081`), còn dịch vụ chỉ tới được Keycloak qua tên `keycloak:8080`. Dịch vụ khai trong `application.yml`:

```yaml
spring:
  security:
    oauth2:
      resourceserver:
        jwt:
          issuer-uri: ${BMY_ISSUER_URI}
          jwk-set-uri: ${BMY_JWK_SET_URI}
```

Thiếu một trong hai, ứng dụng không khởi động, báo lỗi `Thiếu cấu hình bảo mật <thuộc tính> (đặt qua biến môi trường BMY_..., ví dụ ...)`. Không có chế độ chạy không bảo mật. Khóa ký chỉ được tải khi có mã đầu tiên cần kiểm, nên lúc khởi động không gọi Keycloak.

### Vai trò

`KeycloakRoleConverter`: mỗi phần tử của `realm_access.roles` thành quyền `ROLE_<tên>` (`ADMIN` → `ROLE_ADMIN`). Chỉ vai trò realm được tính; vai trò của client (`resource_access`) và `scope` bị bỏ qua. Mã không có `realm_access` thì không có quyền nào (vẫn là người đã đăng nhập, nhưng bị 403 ở mọi đường không mở rõ).

### Bảo vệ một đường dẫn

Thứ tự luật của chuỗi lọc `bmySecurityFilterChain` (luật khớp đầu tiên thắng):

| # | Khớp | Luật |
|---|---|---|
| 1 | lượt chuyển `DispatcherType.ERROR` (đường `/error`) | cho qua |
| 2 | `/actuator/health/**`, `/public/**` | cho qua |
| 3 | luật của mọi bean `BmyAuthorizationRules` của dịch vụ, theo `@Order` | như bean khai |
| 4 | còn lại (mọi đường: `/v1/**`, `/v2/**`, actuator ngoài health...) | `hasAnyRole("ADMIN", "STAFF")` |

Chỉ có ba chỗ mở không cần mã: `/public/**`, `/actuator/health/**` và lượt chuyển `ERROR`. Không có đường nào "đã đăng nhập là vào được": thêm một bộ điều khiển `/v2/**` hay mở thêm một đường actuator (như `prometheus`) thì đường đó cũng tự chịu chặn mặc định.

| Đường | Không mã | `ADMIN`, `STAFF` | `OWNER_VIEWER`, `TENANT`, không vai trò |
|---|---|---|---|
| `/public/**`, `/actuator/health/**` | 200 | 200 | 200 |
| mở bằng bean `BmyAuthorizationRules` | 401 | như bean khai | như bean khai |
| mọi đường khác | 401 | qua lớp lọc (rồi tới `@PreAuthorize`) | 403 |

Mặc định: mọi API chỉ `ADMIN` và `STAFF` vào được. Cần hẹp hơn (chỉ `ADMIN`) thì ghi trên phương thức; `@PreAuthorize` chạy sau lớp lọc, nên chỉ thu hẹp được, không nới được:

```java
@PostMapping("/v1/owners")
@PreAuthorize("hasRole('ADMIN')")
OwnerResponse create(@Valid @RequestBody OwnerRequest request) { ... }

@GetMapping("/v1/owners")
@PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
List<OwnerResponse> list() { ... }
```

Đường dẫn cho khách (không cần đăng nhập) đặt dưới `/public/...`.

**Mở một đường cho vai trò khác** (`OWNER_VIEWER`, `TENANT`): cách duy nhất là một bean `BmyAuthorizationRules` trong dịch vụ, để mọi đường được mở nằm ở một chỗ đọc được. `@PreAuthorize("hasRole('OWNER_VIEWER')")` một mình không đủ: luật 4 đã chặn trước.

```java
@Bean
BmyAuthorizationRules ownerViewRules() {
    return requests -> requests
            .requestMatchers(HttpMethod.GET, "/v1/owner-reports/**").hasAnyRole("ADMIN", "STAFF", "OWNER_VIEWER");
}
```

- Đường đã khai trong bean không còn chịu luật 4: muốn giữ `ADMIN`, `STAFF` thì ghi rõ như trên.
- Không gọi `anyRequest()` trong bean (Spring Security từ chối luật đứng sau `anyRequest`, ứng dụng không khởi động).
- Interface: `@FunctionalInterface public interface BmyAuthorizationRules { void configure(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry requests); }`.

### Không tới được Keycloak (503 `AUTH_UNAVAILABLE`)

Bộ lọc mã Bearer (`BearerTokenAuthenticationFilter`) được gắn một `AuthenticationFailureHandler` riêng (qua `withObjectPostProcessor`):

- `AuthenticationServiceException`: bộ giải mã không tải được khóa ký (kết nối bị từ chối, hết giờ, tên máy không phân giải, bộ khóa hỏng). Trả 503 `AUTH_UNAVAILABLE`, problem+json, `detail` "Không kiểm tra được đăng nhập lúc này. Vui lòng thử lại sau.", `instance` là đường dẫn; log một dòng `WARN` không stack trace (phương thức, đường dẫn, tên lớp nguyên nhân gốc, ví dụ `nguyên nhân gốc=java.net.ConnectException`): khi Keycloak chết, mọi yêu cầu đều đi qua đây. Mặc định của Spring là ném lại ngoại lệ (thành 500).
- Mọi lỗi xác thực khác (mã sai dạng, sai chữ ký, hết hạn, sai issuer): 401 `UNAUTHENTICATED` như cũ.
- Không gửi mã thì không cần khóa ký: vẫn 401. Đường `/public/**` gửi kèm mã lúc Keycloak chết cũng nhận 503 (bộ lọc kiểm mã trước luật đường dẫn).

### `CurrentUser`

| Phương thức | Trả về |
|---|---|
| `CurrentUser.id()` | claim `sub` của mã |
| `CurrentUser.name()` | claim `preferred_username`; không có thì `sub` |

Không có người dùng đăng nhập (bên nhận sự kiện, việc chạy theo lịch, khách ở `/public/**`): cả hai trả `"system"` (`CurrentUser.SYSTEM`). Đọc từ `SecurityContextHolder`, nên chỉ đúng trên luồng đang xử lý yêu cầu.

## Kiểm toán (`vn.bmy.common.audit`)

Thực thể JPA kế thừa `Auditable` (`@MappedSuperclass`) để có bốn trường tự điền:

| Trường | Cột | Điền khi |
|---|---|---|
| `createdAt` (`Instant`) | `created_at timestamptz not null` | tạo |
| `createdBy` (`String`) | `created_by text not null` | tạo; = `CurrentUser.id()` |
| `updatedAt` (`Instant`) | `updated_at timestamptz not null` | tạo và mỗi lần sửa |
| `updatedBy` (`String`) | `updated_by text not null` | tạo và mỗi lần sửa; = `CurrentUser.id()` |

```java
@Entity
public class Owner extends Auditable { ... }
```

- Chỉ có getter; mã nghiệp vụ không tự ghi các trường này. Khi tạo, `updated_*` bằng `created_*`.
- Người ghi là `sub` của mã đăng nhập, hoặc `system` khi không có người dùng.
- Bật bởi `AuditAutoConfiguration` (Spring Data JPA auditing). Điều kiện: dịch vụ khai `spring-boot-starter-data-jpa` và có `EntityManagerFactory`. Dịch vụ không khai `@EnableJpaAuditing` (nếu đã khai thì thư viện lùi lại, dịch vụ tự lo người ghi và thời điểm).
- Bốn cột phải có trong migration của bảng.

## Định dạng lỗi (`vn.bmy.common.error`)

Mọi lỗi trả về `application/problem+json` (RFC 9457) có trường `code` ổn định. `ProblemHandler` (`@RestControllerAdvice`, tự cấu hình bởi `ProblemAutoConfiguration`) lo lỗi trong bộ điều khiển; bộ lọc bảo mật lo 401, 403 trước khi tới bộ điều khiển; `ProblemErrorController` lo lỗi đi qua đường `/error` của bộ chứa servlet.

```json
{"title":"Conflict","status":409,"detail":"Chủ nhà còn cơ sở đang hoạt động","instance":"/v1/owners/…/deactivate","code":"HAS_ACTIVE_CHILDREN"}
```

Lỗi nghiệp vụ: ném `DomainException(HttpStatus status, String code, String message)`. `message` thành `detail`, trả nguyên văn cho người gọi: viết tiếng Việt, không để lộ chi tiết bên trong.

```java
throw new DomainException(HttpStatus.NOT_FOUND, "OWNER_NOT_FOUND", "Không tìm thấy chủ nhà");
```

### Mã lỗi do thư viện phát ra

Hằng số trong `Problems`. Mã của từng dịch vụ (ví dụ `OWNER_NOT_FOUND`) ghi trong tài liệu dịch vụ đó.

| `code` | HTTP | Khi nào |
|---|---|---|
| `VALIDATION_FAILED` | 400 | `@Valid` trên thân yêu cầu, ràng buộc trên tham số (`@Min`...), `ConstraintViolationException`. Kèm `errors: [{field, message}]` |
| `MALFORMED_REQUEST` | 400 | JSON sai cú pháp, giá trị sai kiểu (ví dụ `?size=abc`, mã UUID sai dạng trong đường dẫn), thiếu tham số hay phần bắt buộc |
| `UNAUTHENTICATED` | 401 | thiếu mã đăng nhập; mã sai, hết hạn, sai issuer; hoặc khách chưa đăng nhập gọi phương thức có `@PreAuthorize` |
| `FORBIDDEN` | 403 | đã đăng nhập nhưng không đủ vai trò (kể cả mã không có `ADMIN`/`STAFF` gọi bất kỳ đường nào ngoài `/public/**`, health và đường được mở rõ) |
| `NOT_FOUND` | 404 | không có đường dẫn |
| `CONCURRENT_UPDATE` | 409 | hai người sửa cùng một bản ghi cùng lúc (khóa lạc quan, `@Version`; hay khóa bi quan thất bại: khóa chết, hết chờ khóa); người đến sau nhận mã này, `detail` "Dữ liệu vừa được người khác sửa. Vui lòng tải lại rồi thử lại." |
| `FILE_KIND_UNKNOWN`, `FILE_TYPE_NOT_ALLOWED`, `FILE_SIZE_INVALID`, `FILE_TOO_LARGE` | 400 | `UploadPolicy.check` từ chối tệp xin tải lên (xem "Lưu tệp") |
| `METHOD_NOT_ALLOWED` | 405 | đường dẫn không nhận phương thức HTTP này |
| `NOT_ACCEPTABLE` | 406 | không trả được kiểu nội dung trong `Accept` |
| `PAYLOAD_TOO_LARGE` | 413 | thân yêu cầu quá lớn |
| `UNSUPPORTED_MEDIA_TYPE` | 415 | `Content-Type` của thân không được nhận |
| `AUTH_UNAVAILABLE` | 503 | không kiểm tra được mã đăng nhập vì không tải được khóa ký của Keycloak; `detail` "Không kiểm tra được đăng nhập lúc này. Vui lòng thử lại sau." |
| `SERVICE_UNAVAILABLE` | 503 | tạm thời không phục vụ được |
| `INTERNAL_ERROR` | 500 | mọi lỗi không lường trước. `detail` chung chung, không có tên lớp, thông điệp hay stack trace; nguyên nhân ghi log mức `ERROR` kèm phương thức và đường dẫn: chuỗi tên lớp và stack trace, **không có thông điệp ngoại lệ** (`SafeExceptions.redacted`; thông điệp có thể chép dữ liệu người dùng gửi lên) |
| `HTTP_<số>` | khác | lỗi chuẩn khác của Spring MVC chưa có mã riêng |

- `errors[].field` là tên trường của thân (`name`) hoặc tên tham số (`size`); `errors[].message` là thông điệp của bộ kiểm tra (hiện theo ngôn ngữ mặc định của Hibernate Validator).
- `instance` là đường dẫn của yêu cầu. Không có `type` (nghĩa là `about:blank`).

### Xung đột ghi (409 `CONCURRENT_UPDATE`)

`ConcurrencyHandler` đổi `OptimisticLockingFailureException` (lỗi qua repository Spring Data) thành 409 `CONCURRENT_UPDATE`; `JpaOptimisticLockHandler` làm cùng việc cho `jakarta.persistence.OptimisticLockException` (lỗi của `EntityManager` gọi trực tiếp, như `lock()` ép tăng phiên bản). Cả hai là `@RestControllerAdvice` với `@Order(HIGHEST_PRECEDENCE)`, vì `ProblemHandler` bắt mọi `Exception` thành 500. `instance` là đường dẫn yêu cầu. `JpaOptimisticLockHandler` chỉ đăng ký khi có lớp JPA (`@ConditionalOnClass`), vì JPA là phụ thuộc `optional` của thư viện. Dịch vụ không cần viết handler riêng.

Từ đợt sửa sau rà soát toàn nhánh kế hoạch 2d, `ConcurrencyHandler` cũng đổi `PessimisticLockingFailureException` (gồm lớp con `CannotAcquireLockException`: PostgreSQL phát hiện khóa chết `40P01` hay hết chờ khóa, đã hủy giao dịch của yêu cầu này) thành cùng 409 `CONCURRENT_UPDATE`, thay vì 500: không có gì được ghi, người dùng tải lại rồi thử lại. Handler ghi một dòng `WARN` chỉ có tên lớp ngoại lệ, phương thức và đường dẫn (không câu SQL, không tham số), vì khóa chết là dấu hiệu hai đường lấy khóa ngược chiều nhau. Ví dụ đã biết: cửa sổ hẹp của `linkMeterPhoto` ở leasing-service (`leasing-service.md`, mục "Ảnh đồng hồ").

### Đường `/error`

Lỗi không đi qua bộ xử lý ngoại lệ của Spring MVC mà do bộ chứa servlet chuyển sang `/error` (như `response.sendError(n)`, hay lỗi sinh ra trước khi tới DispatcherServlet) trước đây ra JSON mặc định của Spring Boot, không có `code`. `ProblemErrorController` (ánh xạ `${server.error.path:/error}`) đọc `jakarta.servlet.error.status_code` và `jakarta.servlet.error.request_uri`, trả problem+json với `code = Problems.codeFor(status)` (403 sinh ra theo cách này là `FORBIDDEN`, mã lạ là `HTTP_<số>`), `detail` tiếng Việt chung (4xx: "Yêu cầu không hợp lệ hoặc không thực hiện được."; 5xx: "Máy chủ tạm thời không xử lý được yêu cầu. Vui lòng thử lại sau."), `instance` là đường dẫn gốc (không phải `/error`). Thiếu thuộc tính trạng thái thì coi là 500. Có bean này thì `BasicErrorController` của Spring Boot lùi lại (`ProblemAutoConfiguration` chạy trước `ErrorMvcAutoConfiguration`).

- Bean tên `problemErrorController`, đúng tên mặc định của `@Controller` được quét: ứng dụng có quét gói `vn.bmy.common` (như ứng dụng thử) vẫn chỉ có một bean. Dùng `@RequestMapping` thay `@Controller` thì Spring MVC không nhận lớp là bộ điều khiển (Spring Framework 7), nên phải là `@Controller`.
- Chuỗi lọc bảo mật cho phép lượt chuyển `DispatcherType.ERROR` (`permitAll`, đứng đầu): không thì lượt `/error` bị đòi đăng nhập lần nữa và mọi lỗi của đường `/public/**` thành 401.

## Lưu tệp (`vn.bmy.common.files`)

Kho tệp chung qua giao thức S3 (Q-42, Q-43). Mã nghiệp vụ chỉ thấy interface `FileStorage`; cài đặt duy nhất `S3FileStorage` dùng AWS SDK cho Java v2, đường dẫn kiểu path-style. Máy phát triển và CI dùng `pgsty/minio` (xem `ha-tang.md`); kho của máy chủ thật chọn ở kế hoạch triển khai (điều kiện: nói S3, ký được đường dẫn, sao lưu hằng đêm được).

### Bật thế nào

`FileStorageAutoConfiguration` bật khi **cả hai**: có lớp `S3Client` trên classpath, và có thuộc tính `bmy.files.endpoint`. AWS SDK là phụ thuộc `optional` của thư viện, nên dịch vụ dùng tệp tự khai (phiên bản do BOM ở POM cha quản lý):

```xml
<dependency>
    <groupId>software.amazon.awssdk</groupId>
    <artifactId>s3</artifactId>
    <exclusions>
        <exclusion><groupId>software.amazon.awssdk</groupId><artifactId>netty-nio-client</artifactId></exclusion>
    </exclusions>
</dependency>
```

Dịch vụ không khai (property-service, gateway) không có SDK, không có bean, không bị ảnh hưởng. Bean: `FileStorage` (kiểu `S3FileStorage`, tên `bmyFileStorage`), `UploadPolicy` (`bmyUploadPolicy`); dịch vụ khai bean cùng kiểu thì thư viện lùi lại. Lúc khởi động không gọi tới kho. Cấu hình sai thì không khởi động, lỗi nêu tên thuộc tính:
- thiếu `bmy.files.access-key`, `secret-key` hay `prefix`: `Thiếu cấu hình kho tệp bmy.files.access-key (đặt qua biến môi trường của dịch vụ)`;
- `prefix` không khớp `[a-z0-9-]+` (có `/`, `..`, chữ hoa, khoảng trắng): `Cấu hình bmy.files.prefix chỉ gồm chữ thường, số và dấu gạch ngang: …`;
- một loại trong `kinds` thiếu `max-size` (hay không dương) hoặc `content-types` rỗng: `Thiếu cấu hình bmy.files.kinds.<loại>.max-size (lớn hơn 0)` / `….content-types`; tên loại không khớp `[a-z0-9][a-z0-9-]*` cũng lỗi.

### Cấu hình

| Thuộc tính | Mặc định | Ý nghĩa |
|---|---|---|
| `bmy.files.endpoint` | (không) | địa chỉ kho dịch vụ gọi tới, ví dụ `http://minio:9000`; có thì bật |
| `bmy.files.public-endpoint` | = `endpoint` | địa chỉ kho trình duyệt thấy, ví dụ `http://localhost:9000`; đường đã ký theo địa chỉ này |
| `bmy.files.region` | `us-east-1` | vùng dùng để ký; MinIO nhận mọi giá trị |
| `bmy.files.bucket` | `bmy-files` | bucket chung |
| `bmy.files.access-key` | (bắt buộc) | mã tài khoản kho của dịch vụ |
| `bmy.files.secret-key` | (bắt buộc) | khóa bí mật; chỉ nằm trong dịch vụ |
| `bmy.files.prefix` | (bắt buộc) | tiền tố khóa của dịch vụ, ví dụ `leasing` |
| `bmy.files.upload-ttl` | `15m` | hạn đường tải lên |
| `bmy.files.download-ttl` | `10m` | hạn đường tải xuống |
| `bmy.files.kinds.<loại>.content-types` | (rỗng) | kiểu nội dung được nhận, so không phân biệt hoa thường |
| `bmy.files.kinds.<loại>.max-size` | (không) | kích thước tối đa, dạng `DataSize` (`10MB` = 10 MiB) |

Tách `endpoint` và `public-endpoint` vì chữ ký S3 gồm tên máy: trong Docker dịch vụ nói với `minio:9000`, còn trình duyệt tải lên `localhost:9000`. Thông tin đăng nhập đọc từ biến môi trường của từng dịch vụ; máy phát triển dùng chung tài khoản `MINIO_ROOT_USER`, máy chủ thật mỗi dịch vụ một tài khoản chỉ được đụng tiền tố của mình (6.8).

Giới hạn theo Q-43 (leasing khai ở kế hoạch 2b):

```yaml
bmy:
  files:
    endpoint: ${BMY_FILES_ENDPOINT}
    public-endpoint: ${BMY_FILES_PUBLIC_ENDPOINT}
    access-key: ${BMY_FILES_ACCESS_KEY}
    secret-key: ${BMY_FILES_SECRET_KEY}
    prefix: leasing
    kinds:
      id-photo:
        content-types: image/jpeg, image/png, image/heic
        max-size: 10MB
      contract-file:
        content-types: application/pdf, application/vnd.openxmlformats-officedocument.wordprocessingml.document
        max-size: 20MB
```

### `FileStorage`

| Phương thức | Việc |
|---|---|
| `String newKey(String kind)` | khóa mới `<prefix>/<kind>/<uuid>`; `kind` chỉ gồm chữ thường, số, gạch ngang. Không chứa tên người hay số giấy tờ |
| `PresignedUpload presignUpload(String key, String contentType, long sizeBytes)` | áp `UploadPolicy` cho loại đọc từ khóa, rồi ký đường `PUT` ghi một lần, kèm `Content-Type` (đã chuẩn hóa), `Content-Length`, `If-None-Match: *`, hạn `upload-ttl` |
| `URI presignDownload(String key)` | ký đường `GET`, hạn `download-ttl` |
| `Optional<StoredFile> stat(String key)` | kích thước và kiểu của tệp trên kho (`HEAD`); rỗng khi không có |
| `void delete(String key)` | xóa; không có tệp cũng không lỗi |
| `Optional<byte[]> read(String key, long maxBytes)` | nội dung tệp (`GET`), để dịch vụ tự đọc một tệp nhỏ (leasing-service đọc mẫu hợp đồng, kế hoạch 2e việc 6); rỗng khi không có. Tệp khai lớn hơn `maxBytes` thì dừng ngay, không tải; không khai mà đọc tới byte thứ `maxBytes + 1` thì dừng; cả hai ném `IllegalStateException`. `maxBytes` âm hay quá `Integer.MAX_VALUE - 16`: `IllegalArgumentException`. Kiểm dạng khóa như mọi phương thức (`readReturnsBytesUpToLimit`) |

**Thư viện tự áp (bên gọi không quên được):**
- **Dạng khóa.** Mọi phương thức nhận khóa chỉ nhận đúng `<prefix>/<loại>/<uuid>` của dịch vụ (`<loại>` khớp `[a-z0-9][a-z0-9-]*`, `<uuid>` chữ thường đủ 36 ký tự); khác thì `IllegalArgumentException` (lỗi lập trình, không phải lỗi của người dùng). Bị chặn: tiền tố khác (`finance/…`), tiền tố dài hơn cùng đầu (`leasing-x/…` khi tiền tố là `leasing`), `..`, thiếu hay thừa đoạn, không phải UUID, `/` ở đầu. `newKey` từ chối loại như `../x`, `A`, `a/b`, rỗng.
- **Giới hạn tệp.** `presignUpload` gọi chính `UploadPolicy.check` cho loại đọc từ khóa trước khi ký: loại lạ, kiểu ngoài danh sách (ví dụ `text/html`), kích thước 0, âm hay vượt `max-size` bị từ chối với `DomainException` 400 (mã như bảng ở `UploadPolicy`), không có đường nào được ký. Không thể ký vượt giới hạn dù dịch vụ quên gọi `check`.
- **Kiểu được ký là kiểu đã chuẩn hóa** (bỏ khoảng trắng hai đầu, chữ thường): `" IMAGE/JPEG "` được ký thành `image/jpeg`. Kiểu đã kiểm và kiểu đã ký không thể khác nhau, nên `StoredFile.contentType` luôn là một giá trị trong danh sách cho phép.
- **Ghi một lần.** Chữ ký gồm `If-None-Match: *`: kho chỉ ghi khi khóa chưa có tệp. Lần `PUT` thứ hai qua cùng đường, hay một đường ký mới cho khóa đã có tệp, nhận 412 và tệp giữ nguyên. Bỏ tiêu đề này khỏi yêu cầu thì kho từ chối (400 `AccessDenied`).
- Nếu một bản SDK sau này không ký `content-type`, `content-length` hay `if-none-match` nữa, `presignUpload` ném `IllegalStateException` thay vì trả đường không chặn được.

**Tiêu đề người tải lên phải gửi.** `PresignedUpload(key, url, headers, expiresAt)`: `headers` là các tiêu đề đã ký trừ `host`, tên viết thường; hiện đúng ba:

| Tiêu đề | Giá trị | Ai đặt |
|---|---|---|
| `content-type` | kiểu đã chuẩn hóa, ví dụ `image/jpeg` | giao diện đặt đúng giá trị này |
| `if-none-match` | `*` | giao diện đặt đúng giá trị này |
| `content-length` | số byte đã khai | trình duyệt tự đặt theo thân (không đặt tay được); thân phải đúng số byte đã khai |

Giao diện gửi `PUT` tới `url` với mọi mục của `headers` trừ `content-length`. `expiresAt` lấy từ SDK (lúc ký + `upload-ttl`). (Lưu ý CORS khi cấu hình kho cho trình duyệt: cho phép tiêu đề `Content-Type` và `If-None-Match` trên `PUT`.)

- `StoredFile(key, sizeBytes, contentType)`: `contentType` là giá trị kho lưu, đúng giá trị đã ký.
- Ký không gọi mạng; `stat`, `read` và `delete` gọi kho qua `endpoint`.

**Bên dùng vẫn phải làm:**
- Sinh khóa ở dịch vụ bằng `newKey`, lưu trong bản ghi "chờ"; không ký cho khóa do giao diện gửi lên (thư viện chỉ chặn khóa ngoài tiền tố và tệp đã có, không biết khóa nào thuộc đối tượng nào).
- Khi giao diện báo xong: `stat`, khớp kích thước và kiểu với bản ghi "chờ" rồi mới gắn (Q-43).
- Xóa bản ghi "chờ" quá 24 giờ cùng tệp (Q-43).
- Chỉ cấp đường tải xuống qua API có đăng nhập và kiểm vai trò.

### Người cầm đường tải lên làm được gì

Kiểm bằng `S3FileStorageIntegrationTest` trên `pgsty/minio` thật:

| Thử | Kết quả | Test |
|---|---|---|
| `PUT` đúng khóa, đúng kiểu, đúng kích thước, trong hạn | 200, tệp có trên kho | `uploadThroughPresignedUrlThenStatAndDownload` |
| khác kích thước đã ký (ký 1024, gửi 1000 byte) | 403, không có tệp | `uploadWithOtherSizeIsRejectedByStore` |
| khác kiểu đã ký (ký `image/jpeg`, gửi `image/png`) | 403, không có tệp | `uploadWithOtherContentTypeIsRejectedByStore` |
| sửa đường để ghi khóa khác | 403, không có tệp ở cả hai khóa | `uploadUrlCannotWriteOtherKey` |
| sau khi hết hạn | 403, không có tệp | `expiredUploadUrlIsRejected` |
| dùng lại đường trong hạn | 412, tệp giữ nguyên bản đầu | `uploadUrlIsWriteOnce` |
| đường ký mới cho khóa đã có tệp | 412, tệp giữ nguyên | `existingFileCannotBeOverwrittenByNewSignature` |
| bỏ tiêu đề `If-None-Match` đã ký | 400 `AccessDenied` ("There were headers present in the request which were not signed"), không có tệp | `droppingIfNoneMatchHeaderIsRejected` |

Đã kiểm thêm bằng cách bỏ ký `Content-Type`/`Content-Length`: kho nhận cả tệp sai kích thước lẫn sai kiểu (200), nên chính chữ ký là thứ chặn. Các trường hợp bị từ chối trước khi ký (khóa sai dạng, loại lạ, kiểu ngoài danh sách, quá lớn) kiểm ở `S3FileStorageTest`, không cần kho.

### Đường tải xuống

- Sống đúng `download-ttl` (mặc định 10 phút, `X-Amz-Expires=600`), sau đó kho trả 403 (`downloadUrlLivesForDownloadTtl`). Trong hạn, ai cầm đường cũng tải được: chỉ cấp qua API có đăng nhập và kiểm vai trò (Q-43), không ghi vào log.
- Đường lộ ra: địa chỉ `public-endpoint`, bucket, khóa tệp (`<prefix>/<loại>/<uuid>`, không có dữ liệu cá nhân), lúc ký, hạn, mã tài khoản kho (`X-Amz-Credential`) và chữ ký.

### Thông tin đăng nhập kho

- Khóa bí mật không rời dịch vụ: không nằm trong đường đã ký, trong `headers`, hay trong log (khẳng định trong `uploadThroughPresignedUrlThenStatAndDownload`, kể cả đầu ra log của cả lượt). `FilesProperties.toString()` và `S3FileStorage.toString()` che nó bằng `******` (`secretKeyIsNotInToString`). Thư viện không ghi log nào về tệp.
- **Mã tài khoản** (`access-key`) có trong mọi đường đã ký (`X-Amz-Credential=<access-key>/<ngày>/<vùng>/s3/aws4_request`). Đây là cách ký SigV4 của S3, không tránh được; mã này một mình không ký được gì. Hệ quả: máy chủ thật nên cấp mỗi dịch vụ một tài khoản riêng, quyền hẹp trong tiền tố của nó.

### `UploadPolicy`

`check(kind, contentType, sizeBytes)` kiểm theo thứ tự: loại có trong cấu hình, kiểu được nhận, kích thước lớn hơn 0, không quá giới hạn. Sai thì ném `DomainException` 400:

| `code` | Khi nào | `detail` (ví dụ) |
|---|---|---|
| `FILE_KIND_UNKNOWN` | loại không có trong `bmy.files.kinds` | `Loại tệp không được hỗ trợ: selfie` |
| `FILE_TYPE_NOT_ALLOWED` | kiểu không nằm trong danh sách (so không phân biệt hoa thường) | `Kiểu tệp không được nhận. Chỉ nhận: image/heic, image/jpeg, image/png` |
| `FILE_SIZE_INVALID` | kích thước 0 hoặc âm | `Kích thước tệp không hợp lệ: phải lớn hơn 0` |
| `FILE_TOO_LARGE` | lớn hơn `max-size` (bằng thì được) | `Tệp quá lớn: tối đa 10 MB` |

Hằng số ở `Problems`. `presignUpload` tự gọi `check`; dịch vụ gọi `check` sớm hơn (ví dụ trước khi tạo bản ghi "chờ") nếu muốn trả 400 trước khi làm việc khác. Bean `UploadPolicy` dựng từ cùng `bmy.files.kinds` nên cho cùng kết quả.

## Hỗ trợ kiểm thử (jar phân loại `tests`)

Jar `tests` chỉ chứa gói `vn.bmy.common.test`. `TestApplication`, test của thư viện và migration thử không nằm trong đó. Jar này không kéo phụ thuộc phạm vi `test`, nên dịch vụ tự khai:

```xml
<dependency><groupId>vn.bmy</groupId><artifactId>bmy-common</artifactId><type>test-jar</type><scope>test</scope></dependency>
<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-test</artifactId><scope>test</scope></dependency>
<dependency><groupId>org.testcontainers</groupId><artifactId>testcontainers-postgresql</artifactId><scope>test</scope></dependency>
<dependency><groupId>org.testcontainers</groupId><artifactId>testcontainers-rabbitmq</artifactId><scope>test</scope></dependency>
<!-- MockMvc và TestJwt -->
<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-webmvc-test</artifactId><scope>test</scope></dependency>
<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-security-oauth2-resource-server-test</artifactId><scope>test</scope></dependency>
```

Spring Boot 4.2: `@AutoConfigureMockMvc` ở gói `org.springframework.boot.webmvc.test.autoconfigure` (artifact `spring-boot-webmvc-test`).

### `IntegrationTestBase`

Lớp test tích hợp kế thừa nó:
- PostgreSQL 18 và RabbitMQ 4.4 thật trong container, khởi động một lần cho cả JVM.
- `@SpringBootTest` tự tìm lớp ứng dụng theo gói của lớp test.
- `bmy.outbox.relay-enabled=false`: test tự gọi `relay.relayOnce()` khi cần. Đặt bằng `@SpringBootTest(properties = ...)`, không bằng `@DynamicPropertySource`: giá trị `@DynamicPropertySource` của lớp cha thắng giá trị cùng tên của lớp con, nên lớp con muốn bật lịch đẩy (như `OutboxRelayScheduleIntegrationTest`) đặt `true` bằng `@DynamicPropertySource` của nó.
- Nạp `TestQueue` (`@Import(TestQueue.Config.class)`).
- Đặt sẵn hai thuộc tính bảo mật bắt buộc với địa chỉ giả `http://keycloak.invalid/...`, qua `@SpringBootTest(properties = ...)`. Không có Keycloak trong test và không gọi mạng: `TestJwt` đưa sẵn người dùng, bỏ qua bước giải mã. Một test gửi tiêu đề `Authorization` có mã JWT thật sẽ làm bộ giải mã đi tìm khóa ở địa chỉ giả và thất bại (503 `AUTH_UNAVAILABLE`); muốn kiểm mã thật thì lớp test con trỏ `jwk-set-uri` tới máy chủ khóa thử của nó bằng `@DynamicPropertySource` (ưu tiên cao hơn), như `RealTokenIntegrationTest`.
- Trước mỗi test: xóa mọi dòng của `outbox_event` và `processed_event` (nếu bảng có) và làm rỗng `TestQueue`. Không test nào phụ thuộc dữ liệu hay tin còn sót của test khác.
- **Không được tắt `spring.test.context.cache.pause`** (mặc định của Spring Framework 7 là tạm dừng các context đang nằm trong bộ đệm mà không dùng). Hàng đợi bền như `test.copy` hay `leasing.property-copy` có listener ở mọi context; nhiều test dựa vào việc chỉ context đang chạy nhận tin. Tắt việc tạm dừng thì listener của context khác giành tin và test chập chờn.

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

### `TestJwt`

Đăng nhập giả cho MockMvc, dùng với `.with(...)`:

| Phương thức | Người dùng |
|---|---|
| `TestJwt.withRoles(String... roles)` | `sub` = `preferred_username` = `test-user` (`TestJwt.TEST_USER`) |
| `TestJwt.withSubjectAndRoles(String sub, String... roles)` | `sub` = `preferred_username` = `sub` cho trước |

Vai trò viết không có tiền tố (`"ADMIN"`), đặt vào `realm_access.roles` và đổi thành quyền bằng chính `KeycloakRoleConverter`, nên kết quả giống mã thật.

```java
@AutoConfigureMockMvc
class OwnerApiTest extends IntegrationTestBase {
    @Autowired MockMvc mvc;

    @Test void staffCannotCreate() throws Exception {
        mvc.perform(post("/v1/owners").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(BODY))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
}
```

## Chạy test

```bash
./mvnw -q -pl libs/common -am verify
```

- `OutboxIntegrationTest` (5 test): gửi sau khi xác nhận; giao dịch hủy thì không gửi; gọi ngoài giao dịch bị từ chối; RabbitMQ chết (một `OutboxRelay` thứ hai trỏ tới cổng không ai nghe) thì sự kiện còn lại và được gửi khi có RabbitMQ; năm giao dịch nối tiếp được gửi đúng thứ tự (chỉ kiểm giao dịch nối tiếp, không phải giao dịch song song).
- `OutboxRelayTest` (2 test, không container): `last_error` dài hơn 1000 ký tự được cắt còn 1000; đúng 1000 ký tự giữ nguyên.
- `OutboxRelayFailureIntegrationTest` (2 test): hai lượt gửi tới RabbitMQ chết làm dòng đầu có `attempts` = 2 và `last_error`, dòng sau giữ 0, `bmy.outbox.max.attempts` = 2; RabbitMQ thật đẩy cả hai đúng thứ tự và số đo về 0. Tin có routing key không hàng đợi nào nhận (gỡ tạm liên kết `#` của `TestQueue`) được ghi `sent_at` và tăng `bmy.outbox.returned`.
- `OutboxRelayScheduleIntegrationTest` (1 test): bật lịch đẩy; một `@Scheduled` thử ngủ 30 giây chiếm luồng duy nhất của bộ lập lịch mặc định, sự kiện vẫn tới `TestQueue` trong 5 giây. Ngữ cảnh của lớp đóng sau lớp (`@DirtiesContext`), để lịch đẩy của nó không đẩy dòng của test khác.
- `CommonMigrationIntegrationTest` (2 test): bảng chung có lịch sử riêng; migration `V1` của ứng dụng thử vẫn chạy sau lượt chung.
- `OutboxCleanupIntegrationTest` (1 test): chỉ xóa dòng đã gửi quá 7 ngày, giữ dòng chưa gửi.
- `IdempotentConsumerTest` (3 test): một sự kiện chạy một lần cho mỗi bên nhận; `action` lỗi không để lại dấu; 8 luồng giao cùng sự kiện chỉ chạy một lần.
- `VersionGuardTest` (4 test): cũ hơn, bằng, mới hơn, chưa có bản sao.
- `DeadLetterIntegrationTest` (2 test): tin "boom" được gọi đúng 3 lần rồi sang `test.copy.dlq`, tin sau nó vẫn được xử lý. Tin "pii:<chuỗi đánh dấu>" làm lệnh ghi database vi phạm NOT NULL (PostgreSQL chép dòng chứa thân tin vào thông báo lỗi): vẫn 3 lần rồi sang hàng đợi lỗi, chuỗi đánh dấu không có ở dòng log nào, dòng log theo `messageId` có hàng đợi, routing key, chuỗi lớp ngoại lệ và `SQLState=23502`. Hàng đợi `test.copy` và bên nhận thử `TestCopyListener` khai trong ứng dụng thử; `src/test/resources/application.properties` đặt `bmy.consumer.retry-initial=10ms`.
- `DeadLetterMetricsIntegrationTest` (1 test): `bmy.consumer.dlq.depth{queue=test.copy.dlq}` là 0 khi hàng đợi rỗng và thành 1 sau khi tin "boom" rơi vào hàng đợi lỗi.
- `ListenerContainerAutoConfigurationTest` (3 test, không container): `spring.rabbitmq.listener.type=direct` làm ứng dụng không khởi động với thông báo rõ; kiểu mặc định có `bmyListenerContainerFactory` và `IdempotentConsumer`; không có RabbitMQ thì vẫn có `IdempotentConsumer`, không có factory.
- `InboxCleanupIntegrationTest` (1 test): chỉ xóa dấu quá 30 ngày.
- `SecurityIntegrationTest` (21 test): 401 không mã, STAFF đọc được, STAFF không sửa cấu hình, ADMIN sửa được, `/public/**` và `/actuator/health` không cần mã, `DomainException` thành problem+json, thân problem+json của 401/403, mã sai dạng, khách gọi phương thức có `@PreAuthorize`, `CurrentUser`, `/actuator/info` cần mã; chặn mặc định: `OWNER_VIEWER`, `TENANT`, mã không vai trò bị 403 `FORBIDDEN` trên `/v1/ping`; `/v1/owner-view/ping` (mở bằng bean `BmyAuthorizationRules` của ứng dụng thử) cho `OWNER_VIEWER`, chặn `STAFF`; ngoài `/v1/**` cũng chặn mặc định (`/v2/ping`, `/actuator/info`: `TENANT` và mã không vai trò bị 403; `STAFF` 200 trên `/v2/ping`); biên của bộ khớp: `TENANT` gọi `/v1` và `/v1/ping/` bị 403.
- `AuthUnavailableIntegrationTest` (4 test): `jwk-set-uri` trỏ tới một cổng vừa mở rồi đóng; mã `ADMIN` ký đúng nhận 503 `AUTH_UNAVAILABLE` problem+json có `instance`; không mã vẫn 401; mã sai dạng vẫn 401; log một dòng `WARN` kết thúc bằng `nguyên nhân gốc=java.net.ConnectException`, không stack trace.
- `ProblemHandlerIntegrationTest` (9 test): `VALIDATION_FAILED` cho thân và tham số, tiếng Việt đi về nguyên vẹn, `MALFORMED_REQUEST` cho JSON hỏng và sai kiểu, `NOT_FOUND`, `METHOD_NOT_ALLOWED`, `INTERNAL_ERROR` không lộ chi tiết; log của lỗi 500 có tên lớp và vết gọi nhưng không có thông điệp ngoại lệ.
- `ConcurrencyHandlerIntegrationTest` (4 test): `OptimisticLockingFailureException`, `jakarta.persistence.OptimisticLockException`, `CannotAcquireLockException` (khóa chết) và `PessimisticLockingFailureException` đều thành 409 `CONCURRENT_UPDATE` có `detail` và `instance` (hai đường thử `/v1/deadlock`, `/v1/pessimistic-lock` của `TestApplication`).
- `ErrorPathIntegrationTest` (3 test, máy chủ thật `RANDOM_PORT`, `HttpClient`): `response.sendError(418)` thành problem+json `HTTP_418` với `instance` là đường dẫn gốc; 503 thành `SERVICE_UNAVAILABLE` có `detail` tiếng Việt; gọi thẳng `GET /error` không đăng nhập thì 401 `UNAUTHENTICATED`.
- `SecurityAutoConfigurationTest` (4 test, không container): khởi động với hai địa chỉ mà không gọi chúng; thiếu `issuer-uri` hay `jwk-set-uri` thì không khởi động, lỗi nêu tên biến; không bật trong ứng dụng phản ứng.
- `KeycloakRoleConverterTest` (4 test), `CurrentUserTest` (4 test), `SafeExceptionsTest` (4 test: chuỗi tên lớp không có thông điệp, kèm `SQLState`; bản che giữ vết gọi; có tên ràng buộc mà không có thông điệp; chuỗi nguyên nhân vòng vẫn dừng).
- `RealTokenIntegrationTest` (12 test): chuỗi xác thực thật, không qua `TestJwt`. Mã JWT ký RS256 bằng khóa RSA thử, gửi trong `Authorization: Bearer`; khóa, hàm ký và máy chủ khóa (`HttpServer` của JDK trên cổng ngẫu nhiên, `jwk-set-uri`) nằm ở `SignedTestTokens` (test, không vào jar `tests`); `issuer-uri` là chuỗi cố định không bao giờ được gọi. Kiểm: mã `ADMIN` sửa được cấu hình; mã `STAFF` bị 403 khi sửa, 200 khi đọc; `CurrentUser` đọc từ mã thật; `iss` khác → 401; hết hạn → 401; ký bằng khóa khác → 401; khóa được tải từ địa chỉ thử; mã `OWNER_VIEWER`, `TENANT`, không vai trò → 403 `FORBIDDEN` problem+json trên `/v1/ping`; mã `OWNER_VIEWER` vào được `/v1/owner-view/ping`, mã `STAFF` thì không; `/v2/ping`: mã `TENANT` và mã không vai trò bị 403, mã `STAFF` 200. Bỏ cách nối `JwtAuthenticationConverter` thì test `ADMIN` hỏng (403).
- `AuditIntegrationTest` (3 test): tạo điền đủ bốn cột từ `sub`; không có người dùng thì `system`; sửa chỉ đổi `updated_*`. Thực thể thử `AuditedThing` (bảng `audited_thing` ở migration `V1` của ứng dụng thử).
- `UploadPolicyTest` (7 test, không container): đúng giới hạn 10 MiB được nhận, thêm 1 byte là `FILE_TOO_LARGE` với "10 MB"; `image/gif` bị từ chối; `IMAGE/JPEG` được nhận; loại lạ; kích thước 0 và -1; PDF 20 MiB cho `contract-file`.
- `S3FileStorageIntegrationTest` (13 test; kế hoạch 2e việc 6 thêm `readReturnsBytesUpToLimit`: đọc đủ byte, vượt giới hạn thì lỗi, không có tệp thì rỗng, khóa ngoài tiền tố bị chặn): `pgsty/minio` thật (cùng digest với Compose) trong container tĩnh, tải lên và tải xuống bằng `HttpClient` của JDK như trình duyệt. Tải lên rồi `stat` và tải xuống (kèm: đúng ba tiêu đề đã ký, khóa bí mật không có trong đường, tiêu đề hay log); khác kích thước, khác kiểu, khác khóa, hết hạn: 403 và không có tệp; ghi một lần (lần hai 412), đường mới cho khóa đã có tệp 412, bỏ `If-None-Match` bị từ chối; `expiresAt` = lúc ký + 15 phút; xóa và xóa lần hai; ký theo `public-endpoint`; đường tải xuống dùng được trong hạn (kiểm trên đường hạn dài `X-Amz-Expires=600`) và bị từ chối khi hết hạn. Phía hết hạn (tải lên và tải xuống) ký với hạn 3 giây và chờ 6 giây: SigV4 cắt `X-Amz-Date` về giây nguyên và đồng hồ máy ảo Docker có thể lệch, nên không kiểm "dùng được" trên đường hạn 1 giây.
- `S3FileStorageTest` (11 test, không container): dạng khóa của `newKey`; `newKey` từ chối loại không an toàn; khóa tiền tố khác, tiền tố dài hơn cùng đầu, có `..`, sai dạng bị cả bốn phương thức từ chối; `presignUpload` tự từ chối loại lạ, kiểu ngoài danh sách, quá lớn, kích thước 0 với đúng mã, không cần gọi `check`; kiểu được ký là kiểu đã chuẩn hóa.
- `FileStorageAutoConfigurationTest` (7 test, không container): không có `endpoint` thì không có bean; đủ cấu hình thì có `FileStorage` và `UploadPolicy`; thiếu `access-key` thì không khởi động, lỗi nêu tên thuộc tính; loại thiếu `max-size` hay `content-types`, tiền tố không an toàn: không khởi động, lỗi nêu tên thuộc tính; `toString` không lộ khóa bí mật.
- Các đường dẫn thử (`/v1/ping`, `/v1/config`, `/v1/owner-view/ping`, `/v2/ping`, `/v1/boom`, `/v1/stale`, `/v1/stale-jpa`, `/public/send-error`, `/public/hello`...) nằm trong `TestApplication.TestEndpoints`; bean `ownerViewRules` của `TestApplication` mở `/v1/owner-view/**` cho `OWNER_VIEWER`.

Cần Docker đang chạy.

## Log không chứa dữ liệu dòng (`vn.bmy.common.logging`)

Khi PostgreSQL từ chối một câu lệnh vì vi phạm ràng buộc, thông báo của nó chép cả dữ liệu của dòng (`Failing row contains (...)`, `Key (...)=(...)`): tên, liên hệ, tài khoản ngân hàng. Hibernate 7 ghi thông báo đó ở `WARN`/`ERROR` qua logger **`org.hibernate.orm.jdbc.error`** (lớp `SqlExceptionHelper` ghi qua logger này; đặt mức theo tên lớp `org.hibernate.engine.jdbc.spi.SqlExceptionHelper` không có tác dụng).

- `QuietSqlLoggingPostProcessor` (`EnvironmentPostProcessor`, đăng ký trong `META-INF/spring.factories` của `bmy-common`, giao diện `org.springframework.boot.EnvironmentPostProcessor` của Spring Boot 4) thêm nguồn thuộc tính `bmyLoggingDefaults` ở **cuối** danh sách (ưu tiên thấp nhất) với `logging.level.org.hibernate.orm.jdbc.error=OFF`. Mọi dịch vụ có `bmy-common` nhận mặc định này, không phải sửa `application.yml`. Logger `org.hibernate.orm.jdbc.warn` vẫn bật: nó ghi cảnh báo SQL (`SQLWarning`) của câu lệnh, không phải vi phạm ràng buộc.
- Dịch vụ muốn bật lại (ví dụ khi gỡ lỗi) đặt `logging.level.org.hibernate.orm.jdbc.error: WARN` trong `application.yml` của mình; giá trị của dịch vụ thắng. Không bật lại trên môi trường có dữ liệu thật.
- Ngoại lệ vẫn tới người gọi: trên đường HTTP, `ProblemHandler` trả 409/500 đã che; `SafeExceptions.describe` ghi tên lớp, `SQLState` và tên ràng buộc (không ghi thông báo).
- Test: `QuietSqlLoggingPostProcessorTest` (mặc định `OFF`, giá trị của dịch vụ thắng), `SafeExceptionsTest.describeIncludesConstraintNameButNotMessage`, và ở property-service `ConstraintLogRedactionTest` (trùng mã phòng qua API; not-null qua phiên Hibernate).
