package vn.bmy.leasing.listener;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import vn.bmy.common.inbox.IdempotentConsumer;
import vn.bmy.common.logging.SafeExceptions;
import vn.bmy.events.EventEnvelope;
import vn.bmy.events.EventJson;
import vn.bmy.events.RoutingKeys;
import vn.bmy.events.finance.InvoiceUpserted;
import vn.bmy.leasing.config.MessagingConfig;
import vn.bmy.leasing.repository.ReceivableRepository;

/**
 * Nhận trạng thái hóa đơn của Tài chính (Q-35, Q-37) và ghi vào khoản phải thu: dữ kiện "lần tính hiện hành đã phát
 * hành chưa" quyết định ai được tính lại. Cùng cách làm với {@link PropertyCopyListener}: rẽ theo {@code type} qua
 * {@link #handlers} (test {@code FinanceInvoiceListenerBindingsTest}), mỗi tin xử lý một lần ({@code runOnce}), tin
 * không đọc được hoặc có trạng thái lạ thì ném lỗi để sang {@code leasing.finance-invoice.dlq} sau 3 lần thử.
 */
@Component
public class FinanceInvoiceListener {

    private static final Logger log = LoggerFactory.getLogger(FinanceInvoiceListener.class);
    private static final Set<String> STATUSES = Set.of("DRAFT", "ISSUED", "VOIDED");

    private final IdempotentConsumer consumer;
    private final ReceivableRepository receivables;
    private final Map<String, Consumer<Message>> handlers;

    public FinanceInvoiceListener(IdempotentConsumer consumer, ReceivableRepository receivables) {
        this.consumer = consumer;
        this.receivables = receivables;
        this.handlers = Map.of(RoutingKeys.INVOICE_UPSERTED,
                handler(new TypeReference<EventEnvelope<InvoiceUpserted>>() { }));
    }

    @RabbitListener(queues = MessagingConfig.FINANCE_INVOICE_QUEUE)
    void onMessage(Message message) {
        String type = readType(message);
        Consumer<Message> handler = handlers.get(type);
        if (handler == null) {
            log.warn("Bỏ qua tin loại lạ \"{}\" trên {} (messageId={})", type, MessagingConfig.FINANCE_INVOICE_QUEUE,
                    message.getMessageProperties().getMessageId());
            return;
        }
        handler.accept(message);
    }

    /** Các {@code type} có nhánh xử lý. */
    Set<String> handledTypes() {
        return handlers.keySet();
    }

    private Consumer<Message> handler(TypeReference<EventEnvelope<InvoiceUpserted>> type) {
        return message -> {
            EventEnvelope<InvoiceUpserted> event = read(message, type);
            consumer.runOnce(event.eventId(), MessagingConfig.FINANCE_INVOICE_QUEUE, () -> apply(event));
        };
    }

    /** Tin cũ, calcNo vượt hiện hành hoặc khoản phải thu lạ: bỏ qua (không phải lỗi, không thử lại). */
    private void apply(EventEnvelope<InvoiceUpserted> event) {
        InvoiceUpserted invoice = event.payload();
        int written = receivables.recordInvoiceStatus(invoice.receivableId(), invoice.calcNo(),
                event.aggregateVersion(), invoice.status());
        if (written > 0) {
            return;
        }
        Optional<Integer> current = receivables.currentCalcNo(invoice.receivableId());
        if (current.isEmpty()) {
            log.warn("Bỏ qua trạng thái hóa đơn {}: không có khoản phải thu {}", invoice.invoiceId(),
                    invoice.receivableId());
        } else if (invoice.calcNo() > current.get()) {
            log.warn("Bỏ qua trạng thái hóa đơn {}: calcNo {} lớn hơn calcNo hiện hành của khoản phải thu {}",
                    invoice.invoiceId(), invoice.calcNo(), invoice.receivableId());
        }
    }

    private static String readType(Message message) {
        try {
            JsonNode type = EventJson.mapper().readTree(message.getBody()).path("type");
            if (!type.isString() || type.asString().isBlank()) {
                throw new IllegalArgumentException("Phong bì không có trường type");
            }
            return type.asString();
        } catch (RuntimeException e) {
            throw unreadable(message, e);
        }
    }

    private static EventEnvelope<InvoiceUpserted> read(Message message,
            TypeReference<EventEnvelope<InvoiceUpserted>> type) {
        try {
            EventEnvelope<InvoiceUpserted> event = EventJson.mapper().readValue(message.getBody(), type);
            if (event.eventId() == null || event.payload() == null) {
                throw new IllegalArgumentException("Phong bì thiếu eventId hoặc payload");
            }
            InvoiceUpserted p = event.payload();
            if (p.receivableId() == null || p.calcNo() < 1 || !STATUSES.contains(p.status())) {
                throw new IllegalArgumentException("Sự kiện hóa đơn thiếu khoản phải thu, calcNo hoặc trạng thái hợp lệ");
            }
            return event;
        } catch (RuntimeException e) {
            throw unreadable(message, e);
        }
    }

    /** Chỉ ghi chuỗi tên lớp ngoại lệ, không ghi thông điệp ({@link SafeExceptions}). */
    private static RuntimeException unreadable(Message message, RuntimeException cause) {
        var props = message.getMessageProperties();
        log.warn("Không đọc được tin trên {} (messageId={}, routingKey={}): {}", MessagingConfig.FINANCE_INVOICE_QUEUE,
                props.getMessageId(), props.getReceivedRoutingKey(), SafeExceptions.describe(cause));
        return cause;
    }
}
