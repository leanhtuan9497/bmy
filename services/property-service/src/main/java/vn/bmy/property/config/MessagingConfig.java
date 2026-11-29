package vn.bmy.property.config;

import org.springframework.amqp.core.Declarables;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import vn.bmy.common.inbox.ConsumerQueues;
import vn.bmy.events.RoutingKeys;

/** Hàng đợi của property-service. */
@Configuration(proxyBeanMethods = false)
public class MessagingConfig {

    /**
     * Bản sao hợp đồng của Cho thuê (Q-47). Mỗi khóa gắn ở đây phải có nhánh trong {@code ContractCopyListener}
     * (test {@code ContractCopyListenerBindingsTest}).
     */
    public static final String CONTRACT_COPY_QUEUE = "property.contract-copy";

    @Bean
    Declarables contractCopyQueues() {
        return ConsumerQueues.declare(CONTRACT_COPY_QUEUE, RoutingKeys.CONTRACT_UPSERTED);
    }
}
