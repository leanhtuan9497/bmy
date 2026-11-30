package vn.bmy.events.finance;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;
import vn.bmy.events.EventEnvelope;
import vn.bmy.events.EventJson;
import vn.bmy.events.RoutingKeys;

class FinanceEventsJsonTest {
    private static <T> EventEnvelope<T> envelope(String type, UUID id, T payload) {
        return new EventEnvelope<>(UUID.randomUUID(), type, 1, Instant.parse("2026-12-01T03:00:00Z"), id, 3L,
                payload);
    }

    @Test
    void invoiceUpsertedRoundTrips() throws Exception {
        var payload = new InvoiceUpserted(UUID.randomUUID(), UUID.randomUUID(), 2, "ISSUED");
        var env = envelope(RoutingKeys.INVOICE_UPSERTED, payload.invoiceId(), payload);
        String json = EventJson.mapper().writeValueAsString(env);
        var back = EventJson.mapper().readValue(json, new TypeReference<EventEnvelope<InvoiceUpserted>>() {});
        assertThat(back).isEqualTo(env);
    }

    @Test
    void invoiceUpsertedToleratesFieldsAddedLater() throws Exception {
        UUID invoiceId = UUID.randomUUID();
        UUID receivableId = UUID.randomUUID();
        String json = "{\"invoiceId\":\"" + invoiceId + "\",\"receivableId\":\"" + receivableId
                + "\",\"calcNo\":2,\"status\":\"ISSUED\",\"totalVnd\":1}";
        var back = EventJson.mapper().readValue(json, InvoiceUpserted.class);
        assertThat(back).isEqualTo(new InvoiceUpserted(invoiceId, receivableId, 2, "ISSUED"));
    }

    @Test
    void depositSettledRoundTrips() throws Exception {
        var payload = new DepositSettled(UUID.randomUUID(), LocalDate.parse("2027-01-15"));
        var env = envelope(RoutingKeys.DEPOSIT_SETTLED, payload.contractId(), payload);
        String json = EventJson.mapper().writeValueAsString(env);
        var back = EventJson.mapper().readValue(json, new TypeReference<EventEnvelope<DepositSettled>>() {});
        assertThat(back).isEqualTo(env);
        assertThat(json).contains("\"settledOn\":\"2027-01-15\"");
    }

    @Test
    void routingKeysAreAsAgreed() {
        assertThat(RoutingKeys.INVOICE_UPSERTED).isEqualTo("finance.invoice.upserted.v1");
        assertThat(RoutingKeys.DEPOSIT_SETTLED).isEqualTo("finance.deposit.settled.v1");
    }
}
