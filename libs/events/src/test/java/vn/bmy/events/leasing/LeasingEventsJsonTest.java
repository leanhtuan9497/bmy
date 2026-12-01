package vn.bmy.events.leasing;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import vn.bmy.events.EventEnvelope;
import vn.bmy.events.EventJson;
import vn.bmy.events.RoutingKeys;

class LeasingEventsJsonTest {
    private static ContractUpserted contract(LocalDate endDate) {
        return new ContractUpserted(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "ACTIVE", LocalDate.parse("2026-12-10"), endDate, null,
                new ContractUpserted.Tenant(UUID.randomUUID(), "Nguyễn Văn Ánh", "0901234567", null),
                2, new ContractUpserted.Residence("NOT_REGISTERED", null));
    }

    private static ReceivableCalculated receivable() {
        var line = new ReceivableCalculated.Line("RENT", "Tiền thuê 10/12–31/12", 1, 3_800_000L, 3_800_000L,
                LocalDate.parse("2026-12-10"), LocalDate.parse("2026-12-31"), null, null, null);
        var meter = new ReceivableCalculated.Line("ELECTRICITY", "Điện tháng 11", 120, 3_500L, 420_000L,
                null, null, UUID.randomUUID(), 1000L, 1120L);
        return new ReceivableCalculated(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), "FIRST", null, null, 1, LocalDate.parse("2026-12-10"),
                LocalDate.parse("2026-12-12"), true, false, "Nguyễn Văn Ánh", "P.201", null,
                List.of(line, meter));
    }

    private static <T> EventEnvelope<T> envelope(String type, UUID id, T payload) {
        return new EventEnvelope<>(UUID.randomUUID(), type, 1, Instant.parse("2026-12-01T03:00:00Z"), id, 2L,
                payload);
    }

    @Test
    void contractRoundTripsWithNullEndDate() throws Exception {
        var payload = contract(null);
        var env = envelope(RoutingKeys.CONTRACT_UPSERTED, payload.contractId(), payload);
        String json = EventJson.mapper().writeValueAsString(env);
        var back = EventJson.mapper().readValue(json,
                new TypeReference<EventEnvelope<ContractUpserted>>() {});
        assertThat(back).isEqualTo(env);
        assertThat(back.payload().endDate()).isNull();
        assertThat(json).contains("\"startDate\":\"2026-12-10\"");
        assertThat(json).contains("Nguyễn Văn Ánh");
    }

    @Test
    void contractJsonHasExactlyTheAgreedTopLevelKeys() throws Exception {
        JsonNode node = EventJson.mapper().valueToTree(contract(LocalDate.parse("2027-12-09")));
        Set<String> keys = new TreeSet<>();
        node.propertyNames().forEach(keys::add);
        assertThat(keys).containsExactlyInAnyOrder("contractId", "unitId", "propertyId", "ownerId", "status",
                "startDate", "endDate", "moveOutDate", "tenant", "occupantCount", "residence");
    }

    @Test
    void receivableRoundTripsWithVietnameseDescriptionAndDates() throws Exception {
        var payload = receivable();
        var env = envelope(RoutingKeys.RECEIVABLE_CALCULATED, payload.receivableId(), payload);
        String json = EventJson.mapper().writeValueAsString(env);
        var back = EventJson.mapper().readValue(json,
                new TypeReference<EventEnvelope<ReceivableCalculated>>() {});
        assertThat(back).isEqualTo(env);
        assertThat(json).contains("\"issueDate\":\"2026-12-10\"");
        assertThat(json).contains("Tiền thuê 10/12–31/12");
        assertThat(back.payload().lines().get(1).readingTo()).isEqualTo(1120L);
    }

    private static Set<String> keys(JsonNode node) {
        Set<String> keys = new TreeSet<>();
        node.propertyNames().forEach(keys::add);
        return keys;
    }

    @Test
    void contractNestedObjectsHaveExactlyTheAgreedKeys() throws Exception {
        JsonNode node = EventJson.mapper().valueToTree(contract(null));
        assertThat(keys(node.get("tenant"))).containsExactlyInAnyOrder("tenantId", "fullName", "phone", "email");
        assertThat(keys(node.get("residence"))).containsExactlyInAnyOrder("status", "registeredOn");
    }

    @Test
    void receivableLineHasExactlyTheAgreedKeys() throws Exception {
        JsonNode node = EventJson.mapper().valueToTree(receivable().lines().get(1));
        assertThat(keys(node)).containsExactlyInAnyOrder("type", "description", "quantity", "unitPriceVnd",
                "amountVnd", "periodFrom", "periodTo", "meterId", "readingFrom", "readingTo");
    }

    @Test
    void billingPeriodRoundTripsAndKeepsNullReceivableCount() throws Exception {
        var open = new BillingPeriodUpserted(UUID.randomUUID(), UUID.randomUUID(), "2026-11",
                LocalDate.parse("2026-12-01"), "OPEN", null, null);
        var env = envelope(RoutingKeys.BILLING_PERIOD_UPSERTED, open.periodId(), open);
        String json = EventJson.mapper().writeValueAsString(env);
        var back = EventJson.mapper().readValue(json,
                new TypeReference<EventEnvelope<BillingPeriodUpserted>>() {});
        assertThat(back).isEqualTo(env);
        assertThat(back.payload().receivableCount()).isNull();
        assertThat(back.payload().closedAt()).isNull();

        var closed = new BillingPeriodUpserted(open.periodId(), open.propertyId(), "2026-11",
                LocalDate.parse("2026-12-01"), "CLOSED", Instant.parse("2026-12-02T03:00:00Z"), 12);
        var env2 = envelope(RoutingKeys.BILLING_PERIOD_UPSERTED, closed.periodId(), closed);
        var back2 = EventJson.mapper().readValue(EventJson.mapper().writeValueAsString(env2),
                new TypeReference<EventEnvelope<BillingPeriodUpserted>>() {});
        assertThat(back2).isEqualTo(env2);
        assertThat(back2.payload().receivableCount()).isEqualTo(12);
    }

    @Test
    void openingBalanceUpsertedRoundTripsWithVietnameseText() throws Exception {
        var payload = new OpeningBalanceUpserted(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), 7_000_000L, 1_250_000L, "Nợ điện nước tháng 11 chưa đóng",
                LocalDate.parse("2026-11-30"), "ACTIVE", "Nguyễn Văn Ánh");
        var env = envelope(RoutingKeys.OPENING_BALANCE_UPSERTED, payload.contractId(), payload);
        String json = EventJson.mapper().writeValueAsString(env);
        var back = EventJson.mapper().readValue(json,
                new TypeReference<EventEnvelope<OpeningBalanceUpserted>>() {});
        assertThat(back).isEqualTo(env);
        assertThat(json).contains("Nợ điện nước tháng 11 chưa đóng").contains("Nguyễn Văn Ánh");
        assertThat(json).contains("\"rentPaidThrough\":\"2026-11-30\"");
        assertThat(keys(EventJson.mapper().valueToTree(payload))).containsExactlyInAnyOrder("contractId", "unitId",
                "propertyId", "ownerId", "depositHeldVnd", "openingDebtVnd", "debtDescription", "rentPaidThrough",
                "status", "tenantName");

        var noDebt = new OpeningBalanceUpserted(payload.contractId(), payload.unitId(), payload.propertyId(),
                payload.ownerId(), 0L, 0L, null, LocalDate.parse("2026-11-30"), "CANCELLED", "Nguyễn Văn Ánh");
        var back2 = EventJson.mapper().readValue(EventJson.mapper().writeValueAsString(
                envelope(RoutingKeys.OPENING_BALANCE_UPSERTED, noDebt.contractId(), noDebt)),
                new TypeReference<EventEnvelope<OpeningBalanceUpserted>>() {});
        assertThat(back2.payload().debtDescription()).isNull();
    }

    @Test
    void routingKeysAreAsAgreed() {
        assertThat(RoutingKeys.OPENING_BALANCE_UPSERTED).isEqualTo("leasing.opening-balance.upserted.v1");
        assertThat(RoutingKeys.BILLING_PERIOD_UPSERTED).isEqualTo("leasing.billing-period.upserted.v1");
        assertThat(RoutingKeys.CONTRACT_UPSERTED).isEqualTo("leasing.contract.upserted.v1");
        assertThat(RoutingKeys.RECEIVABLE_CALCULATED).isEqualTo("leasing.receivable.calculated.v1");
    }
}
