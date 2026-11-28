package vn.bmy.common;

import org.springframework.amqp.core.Declarables;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

import vn.bmy.common.inbox.ConsumerQueues;

/**
 * Ứng dụng Spring Boot thử của {@code libs/common}: đóng vai một dịch vụ dùng thư viện chung.
 *
 * <p>Nó có migration riêng ({@code src/test/resources/db/migration}) để kiểm lượt Flyway chung chạy trước
 * lượt Flyway của dịch vụ, và một bên nhận thử ({@code TestCopyListener}) trên hàng đợi {@code test.copy}.
 * Lớp này không nằm trong jar phân loại {@code tests}, nên không lọt sang test của dịch vụ.
 */
@SpringBootApplication
public class TestApplication {

    @Bean
    Declarables testCopyQueues() {
        return ConsumerQueues.declare("test.copy", "test.#");
    }
}
