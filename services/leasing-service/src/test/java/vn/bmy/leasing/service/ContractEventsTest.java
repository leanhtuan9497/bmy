package vn.bmy.leasing.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import vn.bmy.events.EventJson;
import vn.bmy.events.leasing.ContractUpserted;
import vn.bmy.leasing.dto.TenantRequest;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.Occupant;
import vn.bmy.leasing.entity.PaymentSchedule;
import vn.bmy.leasing.entity.Tenant;

/** Thân {@code ContractUpserted} dựng từ hợp đồng và khách: Java thuần, không cần Docker. */
class ContractEventsTest {

    static final UUID UNIT = UUID.randomUUID();
    static final UUID PROPERTY = UUID.randomUUID();
    static final UUID OWNER = UUID.randomUUID();

    private static Tenant tenant() {
        return new Tenant(new TenantRequest("Nguyễn Thị Ánh Tuyết", "0903 123 456", "tuyet@example.com",
                "012345678901", LocalDate.of(1990, 5, 17), "Việt Nam", null));
    }

    private static Contract contract(Tenant tenant, List<Occupant.Value> occupants) {
        Contract contract = new Contract(new Contract.Terms(UNIT, PROPERTY, OWNER, tenant.getId(),
                LocalDate.of(2026, 12, 10), null, 7_000_000, PaymentSchedule.DEFAULT, false));
        contract.replaceOccupants(occupants);
        return contract;
    }

    @Test void payloadCarriesStateAndCountsTenantPlusOccupants() {
        Tenant tenant = tenant();
        Contract contract = contract(tenant, List.of(new Occupant.Value("Trần Văn Hùng", "079123456789", "Chồng"),
                new Occupant.Value("Trần Gia Bảo", null, "Con")));
        ContractUpserted event = ContractEvents.payload(contract, tenant);
        assertThat(event.contractId()).isEqualTo(contract.getId());
        assertThat(event.unitId()).isEqualTo(UNIT);
        assertThat(event.propertyId()).isEqualTo(PROPERTY);
        assertThat(event.ownerId()).isEqualTo(OWNER);
        assertThat(event.status()).isEqualTo("DRAFT");
        assertThat(event.startDate()).isEqualTo(LocalDate.of(2026, 12, 10));
        assertThat(event.endDate()).isNull();
        assertThat(event.moveOutDate()).isNull();
        assertThat(event.tenant()).isEqualTo(new ContractUpserted.Tenant(tenant.getId(), "Nguyễn Thị Ánh Tuyết",
                "0903123456", "tuyet@example.com"));
        assertThat(event.occupantCount()).isEqualTo(3);
        assertThat(event.residence()).isEqualTo(new ContractUpserted.Residence("NOT_REGISTERED", null));
    }

    @Test void tenantAloneCountsAsOne() {
        Tenant tenant = tenant();
        assertThat(ContractEvents.payload(contract(tenant, List.of()), tenant).occupantCount()).isEqualTo(1);
    }

    @Test void serializedPayloadHasNoPersonalData() {
        Tenant tenant = tenant();
        Contract contract = contract(tenant, List.of(new Occupant.Value("Trần Văn Hùng", "079123456789", "Chồng")));
        String json = EventJson.mapper().writeValueAsString(ContractEvents.payload(contract, tenant));
        assertThat(json).contains("Nguyễn Thị Ánh Tuyết")
                .doesNotContain("012345678901", "079123456789", "1990-05-17", "Việt Nam", "Trần Văn Hùng");
    }
}
