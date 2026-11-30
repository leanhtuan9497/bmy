package vn.bmy.leasing.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.QueueInformation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.events.EventEnvelope;
import vn.bmy.events.RoutingKeys;
import vn.bmy.events.finance.InvoiceUpserted;
import vn.bmy.leasing.EventSender;
import vn.bmy.leasing.repository.ReceivableRepository;

/** Bên nghe trạng thái hóa đơn của Tài chính (Q-35, Q-37): ghi {@code invoice_status} và {@code issued_calc_no}. */
@ExtendWith(OutputCaptureExtension.class)
class FinanceInvoiceListenerTest extends IntegrationTestBase {

    private static final String QUEUE = "leasing.finance-invoice";
    private static final String DLQ = QUEUE + ".dlq";
    private static final Duration WAIT = Duration.ofSeconds(15);

    @Autowired EventSender sender;
    @Autowired JdbcTemplate jdbc;
    @Autowired AmqpAdmin amqpAdmin;
    @Autowired ReceivableRepository receivables;

    private UUID contract;
    private UUID receivable;

    @BeforeEach
    void setUp() {
        cleanUp();
        amqpAdmin.purgeQueue(QUEUE, false);
        amqpAdmin.purgeQueue(DLQ, false);
        UUID tenant = UUID.randomUUID();
        contract = UUID.randomUUID();
        jdbc.update("""
                insert into tenant (id, full_name, search_text, version, created_at, created_by, updated_at, updated_by)
                values (?, 'Khách thử', 'khach thu', 0, now(), 't', now(), 't')""", tenant);
        jdbc.update("""
                insert into contract (id, unit_id, property_id, owner_id, tenant_id, status, start_date, deposit_vnd,
                                      schedule_kind, due_day, rent_timing, issue_day, schedule_customized,
                                      fees_customized, version, created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, ?, ?, 'ACTIVE', '2026-11-01', 0, 'FIXED_DAY', 5, 'PREPAID', 26, false, false, 0,
                        now(), 't', now(), 't')""", contract, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                tenant);
        receivable = insertReceivable("FIRST");
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("delete from receivable");
        jdbc.update("delete from contract");
        jdbc.update("delete from tenant");
    }

    @Test
    void issuedEventMarksReceivableIssued() {
        sender.send(invoice(receivable, 1, "ISSUED"));
        await().atMost(WAIT).until(() -> "ISSUED".equals(status(receivable)));
        assertThat(issuedCalcNo(receivable)).isEqualTo(1);
        assertThat(receivables.findById(receivable).orElseThrow().isIssued()).isTrue();
    }

    @Test
    void draftEventRecordsDraftAndIsNotIssued() {
        sender.send(invoice(receivable, 1, "DRAFT"));
        await().atMost(WAIT).until(() -> "DRAFT".equals(status(receivable)));
        assertThat(receivables.findById(receivable).orElseThrow().isIssued()).isFalse();
    }

    @Test
    void olderCalcNoIsIgnored() {
        sender.send(invoice(receivable, 3, "ISSUED"));
        await().atMost(WAIT).until(() -> "ISSUED".equals(status(receivable)));
        sender.send(invoice(receivable, 2, "VOIDED"));
        awaitDrained();
        assertThat(status(receivable)).isEqualTo("ISSUED");
        assertThat(issuedCalcNo(receivable)).isEqualTo(3);
    }

    @Test
    void voidedAfterIssuedSameCalcNo() {
        sender.send(invoice(receivable, 2, "ISSUED"));
        await().atMost(WAIT).until(() -> "ISSUED".equals(status(receivable)));
        sender.send(invoice(receivable, 2, "VOIDED"));
        await().atMost(WAIT).until(() -> "VOIDED".equals(status(receivable)));
        assertThat(issuedCalcNo(receivable)).isEqualTo(2);
        assertThat(receivables.findById(receivable).orElseThrow().isIssued()).isFalse();
    }

    @Test
    void issuedForOlderCalcNoThanCurrentIsNotIssued() {
        jdbc.update("update receivable set calc_no = 2 where id = ?", receivable);
        sender.send(invoice(receivable, 1, "ISSUED"));
        await().atMost(WAIT).until(() -> "ISSUED".equals(status(receivable)));
        assertThat(receivables.findById(receivable).orElseThrow().isIssued()).isFalse();
    }

    @Test
    void unknownReceivableIsSkippedWithWarn(CapturedOutput output) {
        UUID unknown = UUID.randomUUID();
        sender.send(invoice(unknown, 1, "ISSUED"));
        awaitDrained();
        assertThat(messageCount(DLQ)).isZero();
        assertThat(output.getAll()).contains("không có khoản phải thu " + unknown);
    }

    @Test
    void duplicateEventRunsOnce() {
        var first = invoice(receivable, 1, "ISSUED");
        sender.send(first);
        await().atMost(WAIT).until(() -> "ISSUED".equals(status(receivable)));
        // Sửa tay để phân biệt "xử lý lại" với "không làm gì".
        jdbc.update("update receivable set invoice_status = 'DRAFT' where id = ?", receivable);
        sender.send(first); // cùng eventId
        awaitDrained();
        assertThat(status(receivable)).isEqualTo("DRAFT");
        assertThat(jdbc.queryForObject("select count(*) from processed_event where event_id = ? and consumer = ?",
                Long.class, first.eventId(), QUEUE)).isEqualTo(1L);
    }

    @Test
    void brokenMessageGoesToDlq() {
        sender.sendRaw(RoutingKeys.INVOICE_UPSERTED, "đây không phải JSON {");
        await().atMost(WAIT).until(() -> messageCount(DLQ) == 1);
        assertThat(messageCount(QUEUE)).isZero();
    }

    @Test
    void unknownStatusGoesToDlqAndLeavesReceivable() {
        sender.send(invoice(receivable, 1, "PAID"));
        await().atMost(WAIT).until(() -> messageCount(DLQ) == 1);
        assertThat(status(receivable)).isNull();
        assertThat(issuedCalcNo(receivable)).isNull();
    }

    private EventEnvelope<InvoiceUpserted> invoice(UUID receivableId, int calcNo, String status) {
        UUID invoiceId = UUID.randomUUID();
        return sender.envelope(RoutingKeys.INVOICE_UPSERTED, invoiceId, calcNo,
                new InvoiceUpserted(invoiceId, receivableId, calcNo, status));
    }

    private UUID insertReceivable(String kind) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into receivable (id, contract_id, kind, period_id, calc_no, issue_date, due_date,
                                        issue_immediately, schedule_kind, due_day, rent_timing, issue_day, total_vnd,
                                        created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, null, 1, '2026-11-01', '2026-11-05', true, 'FIXED_DAY', 5, 'PREPAID', 26, 0,
                        now(), 't', now(), 't')""", id, contract, kind);
        return id;
    }

    /** Gửi tin chốt (khoản phải thu khác) rồi chờ nó có mặt: luồng nhận chạy tuần tự nên mọi tin gửi trước đã xong. */
    private void awaitDrained() {
        UUID sentinel = insertReceivable("SETTLEMENT");
        sender.send(invoice(sentinel, 1, "DRAFT"));
        await().atMost(WAIT).until(() -> "DRAFT".equals(status(sentinel)));
    }

    private String status(UUID id) {
        return jdbc.queryForObject("select invoice_status from receivable where id = ?", String.class, id);
    }

    private Integer issuedCalcNo(UUID id) {
        return jdbc.queryForObject("select issued_calc_no from receivable where id = ?", Integer.class, id);
    }

    private long messageCount(String queueName) {
        QueueInformation info = amqpAdmin.getQueueInfo(queueName);
        return info == null ? -1 : info.getMessageCount();
    }
}
