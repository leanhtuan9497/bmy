package vn.bmy.leasing.config;

import org.springframework.amqp.core.Declarables;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import vn.bmy.common.inbox.ConsumerQueues;
import vn.bmy.events.RoutingKeys;

/** Hàng đợi của leasing-service. */
@Configuration(proxyBeanMethods = false)
public class MessagingConfig {

    /**
     * Hàng đợi chung cho bản sao chủ nhà, cơ sở, phòng và đồ đạc: một luồng nhận, ít hàng đợi phải theo dõi. Mỗi khóa
     * gắn ở đây phải có nhánh trong {@code PropertyCopyListener} (test {@code PropertyCopyListenerBindingsTest}).
     */
    public static final String PROPERTY_COPY_QUEUE = "leasing.property-copy";

    @Bean
    Declarables propertyCopyQueues() {
        return ConsumerQueues.declare(PROPERTY_COPY_QUEUE, RoutingKeys.OWNER_UPSERTED, RoutingKeys.PROPERTY_UPSERTED,
                RoutingKeys.UNIT_UPSERTED, RoutingKeys.UNIT_ITEMS_REPLACED);
    }

    /**
     * Tin của Tài chính: trạng thái hóa đơn (Q-35, Q-37) và "cọc đã xử lý xong" (8.5 bước 6; kế hoạch 2d, việc 8). Khóa
     * gắn ở đây phải có nhánh trong {@code FinanceInvoiceListener}.
     */
    public static final String FINANCE_INVOICE_QUEUE = "leasing.finance-invoice";

    @Bean
    Declarables financeInvoiceQueues() {
        return ConsumerQueues.declare(FINANCE_INVOICE_QUEUE, RoutingKeys.INVOICE_UPSERTED,
                RoutingKeys.DEPOSIT_SETTLED);
    }
}
