package vn.bmy.common.error;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;

/**
 * Xung đột ghi thành 409 {@code CONCURRENT_UPDATE}: khóa lạc quan (cả hai kiểu ngoại lệ) và khóa bi quan thất bại
 * (khóa chết, hết chờ khóa).
 */
@AutoConfigureMockMvc
class ConcurrencyHandlerIntegrationTest extends IntegrationTestBase {
    @Autowired MockMvc mvc;

    @Test
    void springOptimisticLockIs409() throws Exception {
        expectConflict("/v1/stale");
    }

    @Test
    void jpaOptimisticLockIs409() throws Exception {
        expectConflict("/v1/stale-jpa");
    }

    /** Khóa chết hay hết chờ khóa bi quan: người dùng thử lại được, không phải lỗi máy chủ 500. */
    @Test
    void deadlockIs409() throws Exception {
        expectConflict("/v1/deadlock");
    }

    @Test
    void pessimisticLockFailureIs409() throws Exception {
        expectConflict("/v1/pessimistic-lock");
    }

    private void expectConflict(String path) throws Exception {
        mvc.perform(get(path).with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isConflict())
           .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
           .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"))
           .andExpect(jsonPath("$.detail").value("Dữ liệu vừa được người khác sửa. Vui lòng tải lại rồi thử lại."))
           .andExpect(jsonPath("$.instance").value(path));
    }
}
