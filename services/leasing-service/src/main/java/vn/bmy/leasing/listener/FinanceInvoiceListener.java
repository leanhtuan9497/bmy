package vn.bmy.leasing.listener;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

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
import vn.bmy.events.finance.DepositSettled;
import vn.bmy.events.finance.InvoiceUpserted;
import vn.bmy.leasing.config.MessagingConfig;
import vn.bmy.leasing.entity.ContractStatus;
import vn.bmy.leasing.repository.ReceivableRepository;
import vn.bmy.leasing.service.MoveOutService;

/**
 * Nhận tin của Tài chính trên {@code leasing.finance-invoice}: trạng thái hóa đơn (Q-35, Q-37), ghi vào khoản phải
 * thu (dữ kiện "lần tính hiện hành đã phát hành chưa" quyết định ai được tính lại); và "cọc đã xử lý xong" (8.5 bước 6,
 * kế hoạch 2d, việc 8), kết thúc hợp đồng. Cùng cách làm với {@link PropertyCopyListener}: rẽ theo {@code type} qua
 * {@link #handlers} (test {@code FinanceInvoiceListenerBindingsTest}), mỗi tin xử lý một lần ({@code runOnce}), tin
 * không đọc được hoặc thiếu trường bắt buộc thì ném lỗi để sang {@code leasing.finance-invoice.dlq} sau 3 lần thử.
 */
@Component
public class FinanceInvoiceListener {

    private static final Logger log = LoggerFactory.getLogger(FinanceInvoiceListener.class);
    private static final Set<String> STATUSES = Set.of("DRAFT", "ISSUED", "VOIDED");

    private final IdempotentConsumer consumer;
    private final ReceivableRepository receivables;
    private final MoveOutService moveOut;
    private final Map<String, Consumer<Message>> handlers;

    public FinanceInvoiceListener(IdempotentConsumer consumer, ReceivableRepository receivables,
            MoveOutService moveOut) {
        this.consumer = consumer;
        this.receivables = receivables;
        this.moveOut = moveOut;
        this.handlers = Map.of(
                RoutingKeys.INVOICE_UPSERTED, handler(new TypeReference<EventEnvelope<InvoiceUpserted>>() { },
                        p -> p.receivableId() != null && p.calcNo() >= 1 && STATUSES.contains(p.status()),
                        "Sự kiện hóa đơn thiếu khoản phải thu, calcNo hoặc trạng thái hợp lệ", this::applyInvoice),
                RoutingKeys.DEPOSIT_SETTLED, handler(new TypeReference<EventEnvelope<DepositSettled>>() { },
                        p -> p.contractId() != null && p.settledOn() != null,
                        "Sự kiện cọc đã xử lý xong thiếu hợp đồng hoặc ngày", this::applyDepositSettled));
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

    private <T> Consumer<Message> handler(TypeReference<EventEnvelope<T>> type, Predicate<T> valid,
            String invalidMessage, Consumer<EventEnvelope<T>> apply) {
        return message -> {
            EventEnvelope<T> event = read(message, type, valid, invalidMessage);
            consumer.runOnce(event.eventId(), MessagingConfig.FINANCE_INVOICE_QUEUE, () -> apply.accept(event));
        };
    }

    /** Tin cũ, calcNo vượt hiện hành hoặc khoản phải thu lạ: bỏ qua (không phải lỗi, không thử lại). */
    private void applyInvoice(EventEnvelope<InvoiceUpserted> event) {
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

    /**
     * {@code DEPOSIT_PENDING} → {@code ENDED} ({@link MoveOutService#endAfterDepositSettled}). Hợp đồng đã
     * {@code ENDED} (tin khác báo lại): không làm gì. Không có hợp đồng hay trạng thái khác: bỏ qua, một dòng
     * {@code WARN} chỉ có mã (không lỗi, không thử lại). {@code aggregateVersion} là bộ đếm của Tài chính, không so:
     * {@code ENDED} là trạng thái cuối nên tin đến sau, cũ hay mới, đều không đổi gì.
     */
    private void applyDepositSettled(EventEnvelope<DepositSettled> event) {
        DepositSettled settled = event.payload();
        Optional<ContractStatus> before = moveOut.endAfterDepositSettled(settled.contractId(), settled.settledOn());
        if (before.isEmpty()) {
            log.warn("Bỏ qua cọc đã xử lý xong: không có hợp đồng {} (eventId={})", settled.contractId(),
                    event.eventId());
        } else if (before.get() == ContractStatus.ENDED) {
            log.info("Bỏ qua cọc đã xử lý xong: hợp đồng {} đã kết thúc (eventId={})", settled.contractId(),
                    event.eventId());
        } else if (before.get() != ContractStatus.DEPOSIT_PENDING) {
            log.warn("Bỏ qua cọc đã xử lý xong: hợp đồng {} đang ở trạng thái {} (eventId={})", settled.contractId(),
                    before.get(), event.eventId());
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

    private static <T> EventEnvelope<T> read(Message message, TypeReference<EventEnvelope<T>> type,
            Predicate<T> valid, String invalidMessage) {
        try {
            EventEnvelope<T> event = EventJson.mapper().readValue(message.getBody(), type);
            if (event.eventId() == null || event.payload() == null) {
                throw new IllegalArgumentException("Phong bì thiếu eventId hoặc payload");
            }
            if (!valid.test(event.payload())) {
                throw new IllegalArgumentException(invalidMessage);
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
