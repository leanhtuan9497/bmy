package vn.bmy.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;
import vn.bmy.events.property.OwnerUpserted;
import vn.bmy.events.property.UnitUpserted;

class EventJsonTest {
    @Test
    void envelopeRoundTripsVietnameseText() throws Exception {
        var payload = new UnitUpserted(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "P.101", "Phòng 101 tầng trệt", "ROOM", 5_500_000L, true);
        var env = new EventEnvelope<>(UUID.randomUUID(), RoutingKeys.UNIT_UPSERTED, 1,
                Instant.parse("2026-11-25T03:00:00Z"), payload.unitId(), 3L, payload);
        String json = EventJson.mapper().writeValueAsString(env);
        var back = EventJson.mapper().readValue(json,
                new TypeReference<EventEnvelope<UnitUpserted>>() {});
        assertThat(back).isEqualTo(env);
        assertThat(json).contains("\"occurredAt\":\"2026-11-25T03:00:00Z\"");
        assertThat(json).contains("Phòng 101 tầng trệt");
        assertThat(json).contains("\"aggregateVersion\":3");
    }

    @Test
    void unknownFieldsAreIgnored() throws Exception {
        String json = "{\"ownerId\":\"" + UUID.randomUUID() + "\",\"name\":\"A\",\"kind\":\"SELF\",\"active\":true,\"extra\":1}";
        assertThatCode(() -> EventJson.mapper().readValue(json, OwnerUpserted.class)).doesNotThrowAnyException();
    }
}
