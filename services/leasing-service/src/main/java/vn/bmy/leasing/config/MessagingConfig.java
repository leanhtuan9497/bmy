package vn.bmy.leasing.config;

import org.springframework.amqp.core.Declarables;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import vn.bmy.common.inbox.ConsumerQueues;
import vn.bmy.events.RoutingKeys;

/** Hàng đợi của leasing-service. */
@Configuration(proxyBeanMethods = false)
public class MessagingConfig {

    /** Hàng đợi chung cho bản sao chủ nhà, cơ sở (và phòng, đồ đạc ở Task 10): một luồng nhận, ít hàng đợi phải theo dõi. */
    public static final String PROPERTY_COPY_QUEUE = "leasing.property-copy";

    @Bean
    Declarables propertyCopyQueues() {
        return ConsumerQueues.declare(PROPERTY_COPY_QUEUE, RoutingKeys.OWNER_UPSERTED, RoutingKeys.PROPERTY_UPSERTED);
    }
}
