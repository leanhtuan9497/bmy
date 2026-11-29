package vn.bmy.property.listener;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Declarables;
import org.springframework.beans.factory.annotation.Autowired;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.events.RoutingKeys;
import vn.bmy.property.config.MessagingConfig;

/**
 * Mỗi routing key gắn vào {@code property.contract-copy} phải có nhánh xử lý trong {@link ContractCopyListener}:
 * thiếu nhánh thì tin rơi vào "loại lạ", được xác nhận và mất. Đọc mọi {@link Declarables} trong ngữ cảnh.
 */
class ContractCopyListenerBindingsTest extends IntegrationTestBase {

    @Autowired List<Declarables> declarables;
    @Autowired ContractCopyListener listener;

    @Test
    void everyRoutingKeyBoundToQueueHasHandler() {
        Set<String> bound = declarables.stream()
                .flatMap(d -> d.getDeclarablesByType(Binding.class).stream())
                .filter(b -> b.getDestination().equals(MessagingConfig.CONTRACT_COPY_QUEUE)
                        && b.getExchange().equals(RoutingKeys.EXCHANGE))
                .map(Binding::getRoutingKey)
                .collect(Collectors.toSet());
        assertThat(bound).containsExactlyInAnyOrder(RoutingKeys.CONTRACT_UPSERTED);
        assertThat(listener.handledTypes())
                .as("routing key gắn vào hàng đợi mà bên nhận không có nhánh xử lý")
                .containsAll(bound);
        assertThat(bound)
                .as("bên nhận có nhánh xử lý cho loại không gắn vào hàng đợi (tin không bao giờ tới)")
                .containsAll(listener.handledTypes());
    }
}
