package vn.bmy.property.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.property.dto.OwnerRequest;
import vn.bmy.property.entity.Owner;
import vn.bmy.property.entity.OwnerKind;
import vn.bmy.property.repository.OwnerRepository;

/** Sửa đồng thời: khóa lạc quan chặn ở tầng dữ liệu, và API đổi lỗi đó thành 409 CONCURRENT_UPDATE. */
@AutoConfigureMockMvc
class OwnerConcurrencyTest extends IntegrationTestBase {
    @Autowired MockMvc mvc;
    @Autowired OwnerRepository owners;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;
    @MockitoSpyBean OwnerService service;

    static final OwnerRequest REQ = new OwnerRequest("Chủ A", OwnerKind.SELF, null, null, null, null, null);

    @Test void staleWriteIsRejectedByVersionColumn() {
        Owner created = owners.saveAndFlush(new Owner(REQ));
        UUID id = created.getId();
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
            Owner loaded = owners.findById(id).orElseThrow();
            // Một giao dịch khác (ở đây: câu lệnh SQL trực tiếp) đã sửa và tăng version trước.
            var other = new TransactionTemplate(tx.getTransactionManager());
            other.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            other.executeWithoutResult(s ->
                    jdbc.update("update owner set name = 'Người khác sửa', version = version + 1 where id = ?", id));
            loaded.apply(new OwnerRequest("Sửa muộn", OwnerKind.SELF, null, null, null, null, null));
            owners.flush();
        })).isInstanceOf(ObjectOptimisticLockingFailureException.class);
        assertThat(owners.findById(id).orElseThrow().getName()).isEqualTo("Người khác sửa");
    }

    @Test void lostRaceIs409ConcurrentUpdate() throws Exception {
        UUID id = UUID.randomUUID();
        doThrow(new ObjectOptimisticLockingFailureException(Owner.class, id))
                .when(service).update(any(), any());
        mvc.perform(put("/v1/owners/" + id).with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"name\":\"X\",\"kind\":\"SELF\"}"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
    }
}
