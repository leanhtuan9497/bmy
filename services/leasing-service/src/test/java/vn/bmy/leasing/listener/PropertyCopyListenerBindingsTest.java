package vn.bmy.leasing.listener;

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
import vn.bmy.leasing.config.MessagingConfig;

/**
 * Mỗi routing key gắn vào {@code leasing.property-copy} phải có nhánh xử lý trong {@link PropertyCopyListener}:
 * thiếu nhánh thì tin rơi vào "loại lạ", được xác nhận và mất. Đọc mọi {@link Declarables} trong ngữ cảnh, nên bắt
 * được cả liên kết khai ở nơi khác ngoài {@link MessagingConfig}.
 */
class PropertyCopyListenerBindingsTest extends IntegrationTestBase {

    @Autowired List<Declarables> declarables;
    @Autowired PropertyCopyListener listener;

    @Test
    void everyRoutingKeyBoundToQueueHasHandler() {
        Set<String> bound = declarables.stream()
                .flatMap(d -> d.getDeclarablesByType(Binding.class).stream())
                .filter(b -> b.getDestination().equals(MessagingConfig.PROPERTY_COPY_QUEUE)
                        && b.getExchange().equals(RoutingKeys.EXCHANGE))
                .map(Binding::getRoutingKey)
                .collect(Collectors.toSet());
        assertThat(bound).containsExactlyInAnyOrder(RoutingKeys.OWNER_UPSERTED, RoutingKeys.PROPERTY_UPSERTED,
                RoutingKeys.UNIT_UPSERTED, RoutingKeys.UNIT_ITEMS_REPLACED);
        assertThat(listener.handledTypes())
                .as("routing key gắn vào hàng đợi mà bên nhận không có nhánh xử lý")
                .containsAll(bound);
        assertThat(bound)
                .as("bên nhận có nhánh xử lý cho loại không gắn vào hàng đợi (tin không bao giờ tới)")
                .containsAll(listener.handledTypes());
    }
}
