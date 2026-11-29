package vn.bmy.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import vn.bmy.gateway.config.GatewayProperties;

/** Cổng vào duy nhất: kiểm tra mã đăng nhập, định tuyến tới các dịch vụ, CORS cho giao diện web. */
@SpringBootApplication
@EnableConfigurationProperties(GatewayProperties.class)
public class GatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }
}
