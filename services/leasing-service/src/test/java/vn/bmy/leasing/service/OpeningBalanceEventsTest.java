package vn.bmy.leasing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.events.RoutingKeys;
import vn.bmy.leasing.dto.TenantRequest;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.OpeningBalance;
import vn.bmy.leasing.entity.PaymentSchedule;
import vn.bmy.leasing.entity.Tenant;
import vn.bmy.leasing.exception.Constraints;
import vn.bmy.leasing.repository.ContractRepository;
import vn.bmy.leasing.repository.OpeningBalanceRepository;
import vn.bmy.leasing.repository.TenantRepository;

/** Số dư mở đầu (kế hoạch 2e, việc 1; Q-32, Q-34): một dòng outbox mỗi lần phát, ràng buộc đặt tên. */
class OpeningBalanceEventsTest extends IntegrationTestBase {

    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;
    @Autowired TenantRepository tenants;
    @Autowired ContractRepository contracts;
    @Autowired OpeningBalanceRepository balances;
    @Autowired OpeningBalanceEvents events;

    UUID unit = UUID.randomUUID();
    UUID property = UUID.randomUUID();
    UUID owner = UUID.randomUUID();
    Contract contract;

    @BeforeEach void setUp() {
        cleanUp();
        contract = tx.execute(status -> {
            Tenant tenant = tenants.save(new Tenant(new TenantRequest("Nguyễn Văn Ánh", "0903000501", null,
                    "012345678901", LocalDate.of(1990, 5, 17), "Việt Nam", null)));
            Contract c = new Contract(new Contract.Terms(unit, property, owner, tenant.getId(),
                    LocalDate.of(2026, 5, 1), null, 7_000_000, PaymentSchedule.DEFAULT, false));
            c.setInitialRent(7_000_000);
            return contracts.save(c);
        });
    }

    @AfterEach void cleanUp() {
        jdbc.update("delete from opening_balance");
        jdbc.update("delete from contract");
        jdbc.update("delete from tenant");
    }

    private OpeningBalance saved(long debt, String description) {
        return tx.execute(status -> balances.saveAndFlush(OpeningBalance.create(contract.getId(), 7_000_000, debt,
                description, LocalDate.of(2026, 11, 30))));
    }

    @Test void publishWritesOneOutboxRowWithBalanceVersion() {
        OpeningBalance balance = saved(1_250_000, "Nợ điện nước tháng 11 chưa đóng");
        tx.executeWithoutResult(status -> events.publish(balances.findById(balance.getContractId()).orElseThrow(),
                contracts.findById(contract.getId()).orElseThrow()));

        String where = " from outbox_event where routing_key = '" + RoutingKeys.OPENING_BALANCE_UPSERTED + "'";
        assertThat(jdbc.queryForObject("select count(*)" + where, Long.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select payload ->> 'aggregateId'" + where, String.class))
                .isEqualTo(contract.getId().toString());
        assertThat(jdbc.queryForObject("select payload ->> 'aggregateVersion'" + where, String.class)).isEqualTo("0");
        String body = "select payload -> 'payload' ->> ";
        assertThat(jdbc.queryForObject(body + "'contractId'" + where, String.class))
                .isEqualTo(contract.getId().toString());
        assertThat(jdbc.queryForObject(body + "'unitId'" + where, String.class)).isEqualTo(unit.toString());
        assertThat(jdbc.queryForObject(body + "'propertyId'" + where, String.class)).isEqualTo(property.toString());
        assertThat(jdbc.queryForObject(body + "'ownerId'" + where, String.class)).isEqualTo(owner.toString());
        assertThat(jdbc.queryForObject(body + "'depositHeldVnd'" + where, String.class)).isEqualTo("7000000");
        assertThat(jdbc.queryForObject(body + "'openingDebtVnd'" + where, String.class)).isEqualTo("1250000");
        assertThat(jdbc.queryForObject(body + "'debtDescription'" + where, String.class))
                .isEqualTo("Nợ điện nước tháng 11 chưa đóng");
        assertThat(jdbc.queryForObject(body + "'rentPaidThrough'" + where, String.class)).isEqualTo("2026-11-30");
        assertThat(jdbc.queryForObject(body + "'status'" + where, String.class)).isEqualTo("ACTIVE");
        assertThat(jdbc.queryForObject(body + "'tenantName'" + where, String.class)).isEqualTo("Nguyễn Văn Ánh");
        // Không số giấy tờ, ngày sinh, quốc tịch (Q-34, Q-44).
        assertThat(jdbc.queryForObject("select payload::text" + where, String.class))
                .doesNotContain("012345678901", "1990-05-17", "Việt Nam");
    }

    @Test void cancelledBalanceBumpsVersionAndPublishesCancelledStatus() {
        saved(0, null);
        tx.executeWithoutResult(status -> {
            OpeningBalance balance = balances.findById(contract.getId()).orElseThrow();
            balance.cancel();
            balances.flush();
            events.publish(balance, contracts.findById(contract.getId()).orElseThrow());
        });
        String where = " from outbox_event where routing_key = '" + RoutingKeys.OPENING_BALANCE_UPSERTED + "'";
        assertThat(jdbc.queryForObject("select payload ->> 'aggregateVersion'" + where, String.class)).isEqualTo("1");
        assertThat(jdbc.queryForObject("select payload -> 'payload' ->> 'status'" + where, String.class))
                .isEqualTo("CANCELLED");
    }

    /** Phát ngay sau khi sửa, không flush tay: tin vẫn mang phiên bản mới (trước + 1), không phải bản cũ. */
    @Test void publishAfterEditWithoutFlushCarriesNextVersion() {
        saved(0, null);
        tx.executeWithoutResult(status -> {
            OpeningBalance balance = balances.findById(contract.getId()).orElseThrow();
            balance.set(6_000_000, 0, null, LocalDate.of(2026, 11, 30));
            events.publish(balance, contracts.findById(contract.getId()).orElseThrow());
        });
        String where = " from outbox_event where routing_key = '" + RoutingKeys.OPENING_BALANCE_UPSERTED + "'";
        assertThat(jdbc.queryForObject("select payload ->> 'aggregateVersion'" + where, String.class)).isEqualTo("1");
        assertThat(jdbc.queryForObject("select payload -> 'payload' ->> 'depositHeldVnd'" + where, String.class))
                .isEqualTo("6000000");
    }

    /** Số dư mới chưa lưu: phát tự ghi nó trước, tin mang phiên bản 0 (không lỗi vì phiên bản còn rỗng). */
    @Test void publishOfNewBalanceWithoutSaveCarriesVersionZero() {
        tx.executeWithoutResult(status -> events.publish(OpeningBalance.create(contract.getId(), 7_000_000, 0, null,
                LocalDate.of(2026, 11, 30)), contracts.findById(contract.getId()).orElseThrow()));
        String where = " from outbox_event where routing_key = '" + RoutingKeys.OPENING_BALANCE_UPSERTED + "'";
        assertThat(jdbc.queryForObject("select payload ->> 'aggregateVersion'" + where, String.class)).isEqualTo("0");
        assertThat(jdbc.queryForObject("select count(*) from opening_balance", Long.class)).isEqualTo(1);
    }

    @Test void debtWithoutDescriptionViolatesNamedConstraint() {
        Throwable blank = catchThrowable(() -> saved(500_000, null));
        assertThat(Constraints.is(blank, Constraints.OPENING_BALANCE_DEBT_DESCRIPTION)).isTrue();
        Throwable spaces = catchThrowable(() -> saved(500_000, "   "));
        assertThat(Constraints.is(spaces, Constraints.OPENING_BALANCE_DEBT_DESCRIPTION)).isTrue();
    }

    @Test void negativeAmountsViolateNamedConstraints() {
        Throwable deposit = catchThrowable(() -> tx.executeWithoutResult(status -> balances.saveAndFlush(
                OpeningBalance.create(contract.getId(), -1, 0, null, LocalDate.of(2026, 11, 30)))));
        assertThat(Constraints.is(deposit, Constraints.OPENING_BALANCE_DEPOSIT)).isTrue();
        Throwable debt = catchThrowable(() -> tx.executeWithoutResult(status -> balances.saveAndFlush(
                OpeningBalance.create(contract.getId(), 0, -1, "x", LocalDate.of(2026, 11, 30)))));
        assertThat(Constraints.is(debt, Constraints.OPENING_BALANCE_DEBT)).isTrue();
    }

    @Test void importedDefaultsToFalse() {
        assertThat(jdbc.queryForObject("select imported from contract where id = ?", Boolean.class,
                contract.getId())).isFalse();
    }
}
