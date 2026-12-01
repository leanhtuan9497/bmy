package vn.bmy.events;

/** Tên exchange và routing key. Hậu tố {@code .v1} là phiên bản định dạng sự kiện. */
public final class RoutingKeys {
    public static final String EXCHANGE = "bmy.events";
    public static final String DEAD_LETTER_EXCHANGE = "bmy.events.dlx";

    public static final String OWNER_UPSERTED = "property.owner.upserted.v1";
    public static final String PROPERTY_UPSERTED = "property.property.upserted.v1";
    public static final String UNIT_UPSERTED = "property.unit.upserted.v1";
    public static final String UNIT_ITEMS_REPLACED = "property.unit-items.replaced.v1";

    public static final String CONTRACT_UPSERTED = "leasing.contract.upserted.v1";
    public static final String RECEIVABLE_CALCULATED = "leasing.receivable.calculated.v1";
    public static final String BILLING_PERIOD_UPSERTED = "leasing.billing-period.upserted.v1";
    public static final String OPENING_BALANCE_UPSERTED = "leasing.opening-balance.upserted.v1";

    public static final String INVOICE_UPSERTED = "finance.invoice.upserted.v1";
    public static final String DEPOSIT_SETTLED = "finance.deposit.settled.v1";

    private RoutingKeys() {
    }
}
