package vn.bmy.common.inbox;

import java.util.ArrayList;
import java.util.List;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;

import vn.bmy.events.RoutingKeys;

/**
 * Khai báo hàng đợi của một bên nhận cùng hàng đợi lỗi đi kèm.
 *
 * <p>Tên hàng đợi theo quy ước {@code <dịch vụ>.<mục đích>}, ví dụ {@code leasing.unit-copy}.
 */
public final class ConsumerQueues {

    /** Hậu tố tên hàng đợi lỗi. */
    public static final String DEAD_LETTER_SUFFIX = ".dlq";

    private ConsumerQueues() {
    }

    /**
     * Khai báo (trả về để dịch vụ đăng ký làm bean):
     * <ul>
     *   <li>exchange {@code bmy.events} (topic, bền) và exchange lỗi {@code bmy.events.dlx} (direct, bền);</li>
     *   <li>hàng đợi bền {@code queueName}, gắn vào {@code bmy.events} theo từng khóa trong {@code routingKeys};
     *       tin bị từ chối ở đây đi sang {@code bmy.events.dlx} với routing key {@code queueName};</li>
     *   <li>hàng đợi lỗi bền {@code <queueName>.dlq}, gắn vào {@code bmy.events.dlx} với khóa {@code queueName}.</li>
     * </ul>
     *
     * <pre>{@code
     * @Bean
     * Declarables unitCopyQueues() {
     *     return ConsumerQueues.declare("leasing.unit-copy", RoutingKeys.UNIT_UPSERTED);
     * }
     * }</pre>
     */
    public static Declarables declare(String queueName, String... routingKeys) {
        if (queueName == null || queueName.isBlank()) {
            throw new IllegalArgumentException("Tên hàng đợi không được để trống");
        }
        if (routingKeys.length == 0) {
            throw new IllegalArgumentException("Hàng đợi " + queueName + " cần ít nhất một routing key");
        }
        var exchange = new TopicExchange(RoutingKeys.EXCHANGE, true, false);
        var deadLetterExchange = new DirectExchange(RoutingKeys.DEAD_LETTER_EXCHANGE, true, false);

        Queue queue = QueueBuilder.durable(queueName)
                .deadLetterExchange(RoutingKeys.DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(queueName)
                .build();
        Queue deadLetterQueue = QueueBuilder.durable(queueName + DEAD_LETTER_SUFFIX).build();

        List<Declarable> declarables = new ArrayList<>();
        declarables.add(exchange);
        declarables.add(deadLetterExchange);
        declarables.add(queue);
        declarables.add(deadLetterQueue);
        for (String routingKey : routingKeys) {
            Binding binding = BindingBuilder.bind(queue).to(exchange).with(routingKey);
            declarables.add(binding);
        }
        declarables.add(BindingBuilder.bind(deadLetterQueue).to(deadLetterExchange).with(queueName));
        return new Declarables(declarables);
    }
}
