package vn.bmy.common;

import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Ứng dụng Spring Boot thử của {@code libs/common}: đóng vai một dịch vụ dùng thư viện chung.
 *
 * <p>Nó có migration riêng ({@code src/test/resources/db/migration}) để kiểm lượt Flyway chung chạy trước
 * lượt Flyway của dịch vụ. Các bộ điều khiển thử của những task sau đặt ở đây. Lớp này không nằm trong
 * jar phân loại {@code tests}, nên không lọt sang test của dịch vụ.
 */
@SpringBootApplication
public class TestApplication {
}
