package vn.bmy.common.inbox;

import java.util.LinkedHashSet;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueInformation;
import org.springframework.beans.factory.ObjectProvider;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;

/**
 * Số đo độ sâu hàng đợi lỗi: gauge {@code bmy.consumer.dlq.depth}, thẻ {@code queue=<tên>}, cho mỗi hàng đợi có tên
 * kết thúc bằng {@value ConsumerQueues#DEAD_LETTER_SUFFIX} trong các bean {@link Declarables} của ứng dụng.
 *
 * <p>Giá trị hỏi RabbitMQ mỗi lần lấy số đo ({@link AmqpAdmin#getQueueInfo}); không đọc được (mất kết nối, hàng đợi
 * chưa có) thì là {@code NaN} và ghi log {@code WARN}.
 */
public class DeadLetterMetrics implements MeterBinder {

    /** Tên số đo. */
    public static final String METRIC_NAME = "bmy.consumer.dlq.depth";

    private static final Logger log = LoggerFactory.getLogger(DeadLetterMetrics.class);

    private final ObjectProvider<Declarables> declarables;

    private final AmqpAdmin amqpAdmin;

    public DeadLetterMetrics(ObjectProvider<Declarables> declarables, AmqpAdmin amqpAdmin) {
        this.declarables = declarables;
        this.amqpAdmin = amqpAdmin;
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        Set<String> queueNames = new LinkedHashSet<>();
        declarables.orderedStream()
                .flatMap(group -> group.getDeclarablesByType(Queue.class).stream())
                .map(Queue::getName)
                .filter(name -> name.endsWith(ConsumerQueues.DEAD_LETTER_SUFFIX))
                .forEach(queueNames::add);
        for (String queueName : queueNames) {
            Gauge.builder(METRIC_NAME, this, metrics -> metrics.depth(queueName))
                    .description("Số tin đang nằm trong hàng đợi lỗi")
                    .tag("queue", queueName)
                    .strongReference(true)
                    .register(registry);
        }
    }

    private double depth(String queueName) {
        try {
            QueueInformation info = amqpAdmin.getQueueInfo(queueName);
            if (info == null) {
                log.warn("Không đọc được độ sâu hàng đợi lỗi {}: hàng đợi chưa có", queueName);
                return Double.NaN;
            }
            return info.getMessageCount();
        } catch (RuntimeException e) {
            log.warn("Không đọc được độ sâu hàng đợi lỗi {}: {}", queueName, e.toString());
            return Double.NaN;
        }
    }
}
