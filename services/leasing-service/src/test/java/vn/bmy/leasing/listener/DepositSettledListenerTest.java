package vn.bmy.leasing.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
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
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.events.EventEnvelope;
import vn.bmy.events.RoutingKeys;
import vn.bmy.events.finance.DepositSettled;
import vn.bmy.events.finance.InvoiceUpserted;
import vn.bmy.leasing.EventSender;
import vn.bmy.leasing.controller.ActivationApiTest;
import vn.bmy.leasing.controller.PeriodTestData;

/**
 * Nghe "cọc đã xử lý xong" của Tài chính (kế hoạch 2d, việc 8; 8.5 bước 6, Q-35): hợp đồng {@code DEPOSIT_PENDING}
 * sang {@code ENDED}, {@code ended_on} = {@code settledOn}, phiên bản + 1, một {@code ContractUpserted}. Hôm nay
 * 04/12/2026 ({@link ActivationApiTest.FixedClock}); hợp đồng đi qua báo trả và chốt quyết toán thật.
 */
@AutoConfigureMockMvc
@Import(ActivationApiTest.FixedClock.class)
@ExtendWith(OutputCaptureExtension.class)
class DepositSettledListenerTest extends IntegrationTestBase {

    private static final String QUEUE = "leasing.finance-invoice";
    private static final String DLQ = QUEUE + ".dlq";
    private static final Duration WAIT = Duration.ofSeconds(15);

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired EventSender sender;
    @Autowired AmqpAdmin amqpAdmin;

    PeriodTestData data;
    UUID property;
    long drainVersion = 100;

    @BeforeEach void setUp() throws Exception {
        data = new PeriodTestData(mvc, jdbc);
        data.cleanUp();
        amqpAdmin.purgeQueue(QUEUE, false);
        amqpAdmin.purgeQueue(DLQ, false);
        property = data.property("Apartment", true);
        data.sampleTariff(property);
    }

    @AfterEach void cleanUp() {
        data.cleanUp();
    }

    // ---- Dựng dữ liệu ----

    /** Hợp đồng 01/03/2026–28/02/2027, 6.000.000, khách "Bùi Gia Huy", kích hoạt, hóa đơn đầu đã phát hành. */
    private UUID active(UUID unit) throws Exception {
        UUID tenant = data.tenant("Bùi Gia Huy", "0903000281");
        UUID contract = data.draft(unit, tenant, "2026-03-01", "2027-02-28", 6_000_000);
        data.activate(contract);
        data.markIssued(data.firstReceivableOf(contract));
        return contract;
    }

    private void notice(UUID contract, String moveOut) throws Exception {
        mvc.perform(post("/v1/contracts/" + contract + "/notice").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"moveOutDate\":\"" + moveOut + "\",\"version\":" + contractVersion(contract) + "}"))
           .andExpect(status().isOk());
    }

    /**
     * Như {@code SettlementCloseApiTest.settledContractPastItsEndDateDoesNotBlockTheRoom}: hợp đồng hết hạn 30/11 (đặt
     * bằng SQL), báo trả ra 30/11, kỳ 10 đã lên hóa đơn và phát hành, phí đến 11/2026, biên bản trả phòng khóa bằng ghi
     * chú, chốt quyết toán: {@code DEPOSIT_PENDING}, dòng lịch {@code [01/03, 30/11]}.
     */
    private UUID depositPending(UUID unit) throws Exception {
        UUID contract = active(unit);
        jdbc.update("update contract set end_date = '2026-11-30' where id = ?", contract);
        jdbc.update("update occupancy set during = '[2026-03-01,2026-12-01)' where source_id = ?", contract);
        notice(contract, "2026-11-30");
        UUID p10 = data.closedPeriod(property, "2026-10", "2026-10-25");
        data.markIssued(data.periodReceivable(contract, p10, "2026-11-01", "2026-11-30", 6_000_000, "2026-10-26",
                "2026-11-05"));
        data.feesChargedThrough(contract, "2026-11");
        String handover = JsonPath.read(mvc.perform(post("/v1/contracts/" + contract + "/handovers")
                .with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"kind\":\"CHECK_OUT\",\"performedOn\":\"2026-11-30\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        long handoverVersion = jdbc.queryForObject("select version from handover where id = ?::uuid", Long.class,
                handover);
        mvc.perform(post("/v1/handovers/" + handover + "/lock").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"lockNote\":\"Khách không ký\",\"version\":" + handoverVersion + "}"))
           .andExpect(status().isOk());
        mvc.perform(post("/v1/contracts/" + contract + "/settlement/close").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":" + contractVersion(contract) + "}"))
           .andExpect(status().isOk());
        assertThat(contractStatus(contract)).isEqualTo("DEPOSIT_PENDING");
        return contract;
    }

    private EventEnvelope<DepositSettled> settled(UUID contract, String settledOn, long aggregateVersion) {
        return sender.envelope(RoutingKeys.DEPOSIT_SETTLED, contract, aggregateVersion,
                new DepositSettled(contract, settledOn == null ? null : LocalDate.parse(settledOn)));
    }

    private EventEnvelope<DepositSettled> settled(UUID contract, String settledOn) {
        return settled(contract, settledOn, 3);
    }

    /**
     * Gửi tin chốt trên cùng hàng đợi (trạng thái hóa đơn của khoản phải thu {@code receivable}, phiên bản mới, vẫn
     * {@code ISSUED}) rồi chờ nó được áp: luồng nhận chạy tuần tự nên mọi tin gửi trước đã xong.
     */
    private void awaitDrained(UUID receivable) {
        long version = ++drainVersion;
        UUID invoiceId = UUID.randomUUID();
        sender.send(sender.envelope(RoutingKeys.INVOICE_UPSERTED, invoiceId, version,
                new InvoiceUpserted(invoiceId, receivable, 1, "ISSUED")));
        await().atMost(WAIT).until(() -> version == jdbc.queryForObject(
                "select invoice_version from receivable where id = ?", Long.class, receivable));
    }

    private void awaitDrainedOn(UUID contract) {
        awaitDrained(data.firstReceivableOf(contract));
    }

    private long contractVersion(UUID id) {
        return jdbc.queryForObject("select version from contract where id = ?", Long.class, id);
    }

    private String contractStatus(UUID id) {
        return jdbc.queryForObject("select status from contract where id = ?", String.class, id);
    }

    private String endedOn(UUID id) {
        return jdbc.queryForObject("select ended_on::text from contract where id = ?", String.class, id);
    }

    private List<Map<String, Object>> contractEvents() {
        return jdbc.queryForList("""
                select payload ->> 'aggregateVersion' as version, payload -> 'payload' ->> 'status' as status,
                       payload -> 'payload' ->> 'moveOutDate' as move_out,
                       payload -> 'payload' -> 'tenant' ->> 'fullName' as tenant_name
                  from outbox_event where routing_key = ? order by seq""", RoutingKeys.CONTRACT_UPSERTED);
    }

    private long messageCount(String queueName) {
        QueueInformation info = amqpAdmin.getQueueInfo(queueName);
        return info == null ? -1 : info.getMessageCount();
    }

    // ---- Test ----

    @Test void depositSettledEndsContract() throws Exception {
        UUID unit = data.unit(property, "P.202");
        UUID contract = depositPending(unit);
        long version = contractVersion(contract);
        jdbc.update("delete from outbox_event");

        var event = settled(contract, "2026-12-10");
        sender.send(event);
        await().atMost(WAIT).until(() -> "ENDED".equals(contractStatus(contract)));

        assertThat(endedOn(contract)).isEqualTo("2026-12-10");
        assertThat(contractVersion(contract)).isEqualTo(version + 1);
        // Một ContractUpserted, phiên bản mới, tên khách tiếng Việt nguyên dấu.
        List<Map<String, Object>> events = contractEvents();
        assertThat(events).hasSize(1);
        assertThat(events.get(0)).containsEntry("status", "ENDED").containsEntry("version", String.valueOf(version + 1))
                .containsEntry("move_out", "2026-11-30").containsEntry("tenant_name", "Bùi Gia Huy");
        assertThat(data.count("select count(*) from outbox_event where routing_key <> ?",
                RoutingKeys.CONTRACT_UPSERTED)).isZero();
        assertThat(data.count("select count(*) from processed_event where event_id = ? and consumer = ?",
                event.eventId(), QUEUE)).isEqualTo(1L);
        // Dòng lịch giữ nguyên như lúc chốt quyết toán.
        assertThat(jdbc.queryForObject("select during::text from occupancy where source_id = ?", String.class,
                contract)).isEqualTo("[2026-03-01,2026-12-01)");

        mvc.perform(get("/v1/contracts/" + contract).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("ENDED"))
           .andExpect(jsonPath("$.endedOn").value("2026-12-10"))
           .andExpect(jsonPath("$.tenant.fullName").value("Bùi Gia Huy"));

        // Q-25: hợp đồng ENDED đã qua ngày kết thúc (30/11) không chặn kích hoạt hợp đồng mới trên phòng.
        UUID next = data.draft(unit, data.tenant("Lý Thu Hà", "0903000282"), "2026-12-01", "2027-11-30", 6_000_000);
        mvc.perform(post("/v1/contracts/" + next + "/activate").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":0}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test void duplicateEventRunsOnce() throws Exception {
        UUID contract = depositPending(data.unit(property, "P.203"));
        var event = settled(contract, "2026-12-10");
        sender.send(event);
        await().atMost(WAIT).until(() -> "ENDED".equals(contractStatus(contract)));
        // Sửa tay để phân biệt "xử lý lại" với "không làm gì".
        jdbc.update("update contract set status = 'DEPOSIT_PENDING', ended_on = null where id = ?", contract);
        long version = contractVersion(contract);
        jdbc.update("delete from outbox_event");

        sender.send(event); // cùng eventId
        awaitDrainedOn(contract);

        assertThat(contractStatus(contract)).isEqualTo("DEPOSIT_PENDING");
        assertThat(contractVersion(contract)).isEqualTo(version);
        assertThat(contractEvents()).isEmpty();
        assertThat(data.count("select count(*) from processed_event where event_id = ? and consumer = ?",
                event.eventId(), QUEUE)).isEqualTo(1L);
    }

    /** Tin khác (eventId mới, kể cả phiên bản cũ hơn hay ngày khác) cho hợp đồng đã ENDED: không làm gì, không lỗi. */
    @Test void settledForEndedContractDoesNothing() throws Exception {
        UUID contract = depositPending(data.unit(property, "P.204"));
        sender.send(settled(contract, "2026-12-10", 5));
        await().atMost(WAIT).until(() -> "ENDED".equals(contractStatus(contract)));
        long version = contractVersion(contract);
        jdbc.update("delete from outbox_event");

        sender.send(settled(contract, "2026-12-15", 4)); // phiên bản cũ hơn, ngày khác
        sender.send(settled(contract, "2026-12-20", 6)); // phiên bản mới hơn: vẫn không đổi ngày kết thúc
        awaitDrainedOn(contract);

        assertThat(contractStatus(contract)).isEqualTo("ENDED");
        assertThat(endedOn(contract)).isEqualTo("2026-12-10");
        assertThat(contractVersion(contract)).isEqualTo(version);
        assertThat(contractEvents()).isEmpty();
        assertThat(messageCount(DLQ)).isZero();
    }

    @Test void settledForActiveContractIsIgnoredWithWarn(CapturedOutput output) throws Exception {
        UUID contract = active(data.unit(property, "P.205"));
        long version = contractVersion(contract);
        jdbc.update("delete from outbox_event");

        sender.send(settled(contract, "2026-12-10"));
        awaitDrainedOn(contract);

        assertThat(contractStatus(contract)).isEqualTo("ACTIVE");
        assertThat(endedOn(contract)).isNull();
        assertThat(contractVersion(contract)).isEqualTo(version);
        assertThat(contractEvents()).isEmpty();
        assertThat(messageCount(DLQ)).isZero();
        assertThat(output.getAll()).contains("Bỏ qua cọc đã xử lý xong: hợp đồng " + contract
                + " đang ở trạng thái ACTIVE");
    }

    /** Quyết toán chưa chốt (còn {@code NOTICE_GIVEN}): như trạng thái khác, bỏ qua kèm WARN (brief việc 8). */
    @Test void settledForNoticeGivenContractIsIgnoredWithWarn(CapturedOutput output) throws Exception {
        UUID contract = active(data.unit(property, "P.206"));
        notice(contract, "2026-11-30");
        long version = contractVersion(contract);
        jdbc.update("delete from outbox_event");

        sender.send(settled(contract, "2026-12-10"));
        awaitDrainedOn(contract);

        assertThat(contractStatus(contract)).isEqualTo("NOTICE_GIVEN");
        assertThat(endedOn(contract)).isNull();
        assertThat(contractVersion(contract)).isEqualTo(version);
        assertThat(contractEvents()).isEmpty();
        assertThat(messageCount(DLQ)).isZero();
        assertThat(output.getAll()).contains("Bỏ qua cọc đã xử lý xong: hợp đồng " + contract
                + " đang ở trạng thái NOTICE_GIVEN");
    }

    @Test void unknownContractIsIgnoredWithWarn(CapturedOutput output) throws Exception {
        UUID contract = active(data.unit(property, "P.207"));
        UUID unknown = UUID.randomUUID();
        jdbc.update("delete from outbox_event");

        sender.send(settled(unknown, "2026-12-10"));
        awaitDrainedOn(contract);

        assertThat(messageCount(DLQ)).isZero();
        assertThat(contractEvents()).isEmpty();
        assertThat(output.getAll()).contains("Bỏ qua cọc đã xử lý xong: không có hợp đồng " + unknown);
    }

    /**
     * Ngày xử lý cọc trước ngày ra (30/11) hay sau hôm nay (04/12): vẫn kết thúc hợp đồng (Tài chính giữ sự thật về
     * cọc), nhưng ghi một dòng {@code WARN} chỉ có mã hợp đồng để người vận hành đối chiếu (kế hoạch 2d, việc 9).
     */
    @Test void settledBeforeMoveOutDateEndsWithWarn(CapturedOutput output) throws Exception {
        UUID contract = depositPending(data.unit(property, "P.209"));
        sender.send(settled(contract, "2026-11-20"));
        await().atMost(WAIT).until(() -> "ENDED".equals(contractStatus(contract)));

        assertThat(endedOn(contract)).isEqualTo("2026-11-20");
        await().atMost(WAIT).untilAsserted(() -> assertThat(output.getAll())
                .contains("Cọc của hợp đồng " + contract + " đã xử lý xong với ngày trước ngày ra"));
    }

    @Test void settledInTheFutureEndsWithWarn(CapturedOutput output) throws Exception {
        UUID contract = depositPending(data.unit(property, "P.210"));
        sender.send(settled(contract, "2026-12-05"));
        await().atMost(WAIT).until(() -> "ENDED".equals(contractStatus(contract)));

        assertThat(endedOn(contract)).isEqualTo("2026-12-05");
        await().atMost(WAIT).untilAsserted(() -> assertThat(output.getAll())
                .contains("Cọc của hợp đồng " + contract + " đã xử lý xong với ngày sau hôm nay"));
    }

    @Test void settledOnMoveOutDateOrTodayHasNoDateWarn(CapturedOutput output) throws Exception {
        UUID contract = depositPending(data.unit(property, "P.211"));
        sender.send(settled(contract, "2026-12-04"));
        await().atMost(WAIT).until(() -> "ENDED".equals(contractStatus(contract)));

        assertThat(output.getAll()).doesNotContain("Cọc của hợp đồng " + contract + " đã xử lý xong với ngày");
    }

    /**
     * Quyết toán còn đánh dấu cần tính lại ({@code needs_recalc}, phán quyết R8: sau {@code ENDED} không tính lại được
     * nữa): vẫn kết thúc, kèm {@code WARN} có mã hợp đồng và mã bản tính quyết toán.
     */
    @Test void settledWhileSettlementNeedsRecalcEndsWithWarn(CapturedOutput output) throws Exception {
        UUID contract = depositPending(data.unit(property, "P.212"));
        UUID settlement = jdbc.queryForObject(
                "select id from receivable where contract_id = ? and kind = 'SETTLEMENT'", UUID.class, contract);
        jdbc.update("update receivable set needs_recalc = true where id = ?", settlement);

        sender.send(settled(contract, "2026-12-04"));
        await().atMost(WAIT).until(() -> "ENDED".equals(contractStatus(contract)));

        await().atMost(WAIT).untilAsserted(() -> assertThat(output.getAll())
                .contains("Hợp đồng " + contract + " kết thúc khi quyết toán " + settlement
                        + " còn đánh dấu cần tính lại"));
    }

    @Test void brokenMessageGoesToDlq() throws Exception {
        sender.sendRaw(RoutingKeys.DEPOSIT_SETTLED, "đây không phải JSON {");
        await().atMost(WAIT).until(() -> messageCount(DLQ) == 1);
        assertThat(messageCount(QUEUE)).isZero();
        // Hàng đợi vẫn chạy sau tin hỏng: tin chốt gửi sau được áp.
        awaitDrainedOn(active(data.unit(property, "P.213")));
    }

    @Test void settledWithoutDateGoesToDlqAndLeavesContract() throws Exception {
        UUID contract = depositPending(data.unit(property, "P.208"));
        sender.send(settled(contract, null));
        await().atMost(WAIT).until(() -> messageCount(DLQ) == 1);
        assertThat(contractStatus(contract)).isEqualTo("DEPOSIT_PENDING");
        assertThat(endedOn(contract)).isNull();
    }
}
