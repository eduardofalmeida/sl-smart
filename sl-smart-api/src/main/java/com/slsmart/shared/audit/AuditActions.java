package com.slsmart.shared.audit;

/** Ações auditadas. Os valores são persistidos: renomear exige migração dos registros. */
public final class AuditActions {

    public static final String LOGIN_SUCCEEDED = "LOGIN_SUCCEEDED";
    public static final String LOGIN_FAILED = "LOGIN_FAILED";
    public static final String ACCOUNT_LOCKED = "ACCOUNT_LOCKED";
    public static final String LOGOUT = "LOGOUT";
    public static final String REFRESH_TOKEN_REUSE = "REFRESH_TOKEN_REUSE";
    public static final String PASSWORD_CHANGED = "PASSWORD_CHANGED";
    public static final String PASSWORD_RESET = "PASSWORD_RESET";

    public static final String ACCESS_DENIED = "ACCESS_DENIED";
    public static final String STORE_ACCESS_DENIED = "STORE_ACCESS_DENIED";
    public static final String CROSS_TENANT_ACCESS = "CROSS_TENANT_ACCESS";

    public static final String TENANT_CREATED = "TENANT_CREATED";
    public static final String TENANT_UPDATED = "TENANT_UPDATED";
    public static final String STORE_CREATED = "STORE_CREATED";
    public static final String STORE_UPDATED = "STORE_UPDATED";
    public static final String STORE_ACTIVATED = "STORE_ACTIVATED";
    public static final String STORE_DEACTIVATED = "STORE_DEACTIVATED";
    public static final String USER_CREATED = "USER_CREATED";
    public static final String USER_UPDATED = "USER_UPDATED";
    public static final String USER_ACTIVATED = "USER_ACTIVATED";
    public static final String USER_DEACTIVATED = "USER_DEACTIVATED";
    public static final String PLATFORM_ADMIN_BOOTSTRAPPED = "PLATFORM_ADMIN_BOOTSTRAPPED";
    public static final String PLATFORM_ADMIN_CREATED = "PLATFORM_ADMIN_CREATED";
    public static final String PLATFORM_ADMIN_ACTIVATED = "PLATFORM_ADMIN_ACTIVATED";
    public static final String PLATFORM_ADMIN_DEACTIVATED = "PLATFORM_ADMIN_DEACTIVATED";
    public static final String STORE_LOGO_UPDATED = "STORE_LOGO_UPDATED";
    public static final String STORE_LOGO_REMOVED = "STORE_LOGO_REMOVED";

    public static final String CATEGORY_CREATED = "CATEGORY_CREATED";
    public static final String CATEGORY_UPDATED = "CATEGORY_UPDATED";
    public static final String CATEGORY_ACTIVATED = "CATEGORY_ACTIVATED";
    public static final String CATEGORY_DEACTIVATED = "CATEGORY_DEACTIVATED";
    public static final String CATEGORY_DELETED = "CATEGORY_DELETED";
    public static final String ADDON_GROUP_CREATED = "ADDON_GROUP_CREATED";
    public static final String ADDON_GROUP_UPDATED = "ADDON_GROUP_UPDATED";
    public static final String ADDON_GROUP_ACTIVATED = "ADDON_GROUP_ACTIVATED";
    public static final String ADDON_GROUP_DEACTIVATED = "ADDON_GROUP_DEACTIVATED";
    public static final String ADDON_GROUP_DELETED = "ADDON_GROUP_DELETED";
    public static final String PRODUCT_CREATED = "PRODUCT_CREATED";
    public static final String PRODUCT_UPDATED = "PRODUCT_UPDATED";
    public static final String PRODUCT_ACTIVATED = "PRODUCT_ACTIVATED";
    public static final String PRODUCT_DEACTIVATED = "PRODUCT_DEACTIVATED";
    public static final String PRODUCT_DELETED = "PRODUCT_DELETED";
    public static final String PRODUCT_IMAGE_ADDED = "PRODUCT_IMAGE_ADDED";
    public static final String PRODUCT_IMAGE_REMOVED = "PRODUCT_IMAGE_REMOVED";
    public static final String STORE_PRICES_UPDATED = "STORE_PRICES_UPDATED";
    public static final String PRICE_RULE_CREATED = "PRICE_RULE_CREATED";
    public static final String PRICE_RULE_UPDATED = "PRICE_RULE_UPDATED";
    public static final String PRICE_RULE_ACTIVATED = "PRICE_RULE_ACTIVATED";
    public static final String PRICE_RULE_DEACTIVATED = "PRICE_RULE_DEACTIVATED";
    public static final String CATALOG_IMPORTED = "CATALOG_IMPORTED";
    public static final String CATALOG_EXPORTED = "CATALOG_EXPORTED";

    public static final String STOCK_MOVED = "STOCK_MOVED";
    public static final String STOCK_TRANSFER_CREATED = "STOCK_TRANSFER_CREATED";
    public static final String STOCK_TRANSFER_RECEIVED = "STOCK_TRANSFER_RECEIVED";
    public static final String STOCK_TRANSFER_CANCELLED = "STOCK_TRANSFER_CANCELLED";
    public static final String STOCK_COUNT_CREATED = "STOCK_COUNT_CREATED";
    public static final String STOCK_COUNT_UPDATED = "STOCK_COUNT_UPDATED";
    public static final String STOCK_COUNT_APPLIED = "STOCK_COUNT_APPLIED";
    public static final String STOCK_COUNT_CANCELLED = "STOCK_COUNT_CANCELLED";
    public static final String SUPPLIER_CREATED = "SUPPLIER_CREATED";
    public static final String SUPPLIER_UPDATED = "SUPPLIER_UPDATED";
    public static final String SUPPLIER_ACTIVATED = "SUPPLIER_ACTIVATED";
    public static final String SUPPLIER_DEACTIVATED = "SUPPLIER_DEACTIVATED";
    public static final String PURCHASE_ORDER_CREATED = "PURCHASE_ORDER_CREATED";
    public static final String PURCHASE_ORDER_UPDATED = "PURCHASE_ORDER_UPDATED";
    public static final String PURCHASE_ORDER_SENT = "PURCHASE_ORDER_SENT";
    public static final String PURCHASE_ORDER_RECEIVED = "PURCHASE_ORDER_RECEIVED";
    public static final String PURCHASE_ORDER_CANCELLED = "PURCHASE_ORDER_CANCELLED";

    public static final String CASH_REGISTER_CREATED = "CASH_REGISTER_CREATED";
    public static final String CASH_REGISTER_UPDATED = "CASH_REGISTER_UPDATED";
    public static final String CASH_REGISTER_ACTIVATED = "CASH_REGISTER_ACTIVATED";
    public static final String CASH_REGISTER_DEACTIVATED = "CASH_REGISTER_DEACTIVATED";
    public static final String CASH_SESSION_OPENED = "CASH_SESSION_OPENED";
    public static final String CASH_SESSION_CLOSED = "CASH_SESSION_CLOSED";
    public static final String CASH_SESSION_REOPENED = "CASH_SESSION_REOPENED";
    public static final String CASH_SUPPLY = "CASH_SUPPLY";
    public static final String CASH_WITHDRAW = "CASH_WITHDRAW";
    public static final String PAYMENT_METHOD_CREATED = "PAYMENT_METHOD_CREATED";
    public static final String PAYMENT_METHOD_UPDATED = "PAYMENT_METHOD_UPDATED";
    public static final String PAYMENT_METHOD_ACTIVATED = "PAYMENT_METHOD_ACTIVATED";
    public static final String PAYMENT_METHOD_DEACTIVATED = "PAYMENT_METHOD_DEACTIVATED";
    public static final String SALE_CREATED = "SALE_CREATED";
    public static final String SALE_COMPLETED = "SALE_COMPLETED";
    public static final String SALE_CANCELLED = "SALE_CANCELLED";
    public static final String PAYMENT_CONFIRMED = "PAYMENT_CONFIRMED";

    public static final String DINING_TABLE_CREATED = "DINING_TABLE_CREATED";
    public static final String DINING_TABLE_UPDATED = "DINING_TABLE_UPDATED";
    public static final String DINING_TABLE_ACTIVATED = "DINING_TABLE_ACTIVATED";
    public static final String DINING_TABLE_DEACTIVATED = "DINING_TABLE_DEACTIVATED";
    public static final String TAB_OPENED = "TAB_OPENED";
    public static final String TAB_UPDATED = "TAB_UPDATED";
    public static final String TAB_SENT_KITCHEN = "TAB_SENT_KITCHEN";
    public static final String TAB_CLOSED = "TAB_CLOSED";
    public static final String TAB_CANCELLED = "TAB_CANCELLED";
    public static final String TAB_TRANSFERRED = "TAB_TRANSFERRED";
    public static final String KITCHEN_STATION_CREATED = "KITCHEN_STATION_CREATED";
    public static final String KITCHEN_STATION_UPDATED = "KITCHEN_STATION_UPDATED";
    public static final String KITCHEN_STATION_ACTIVATED = "KITCHEN_STATION_ACTIVATED";
    public static final String KITCHEN_STATION_DEACTIVATED = "KITCHEN_STATION_DEACTIVATED";
    public static final String KITCHEN_TICKET_ADVANCED = "KITCHEN_TICKET_ADVANCED";
    public static final String DELIVERY_ORDER_CREATED = "DELIVERY_ORDER_CREATED";
    public static final String DELIVERY_ORDER_ACCEPTED = "DELIVERY_ORDER_ACCEPTED";
    public static final String DELIVERY_ORDER_REJECTED = "DELIVERY_ORDER_REJECTED";
    public static final String DELIVERY_ORDER_DISPATCHED = "DELIVERY_ORDER_DISPATCHED";
    public static final String DELIVERY_ORDER_DELIVERED = "DELIVERY_ORDER_DELIVERED";
    public static final String DELIVERY_ORDER_CANCELLED = "DELIVERY_ORDER_CANCELLED";

    public static final String CUSTOMER_CREATED = "CUSTOMER_CREATED";
    public static final String CUSTOMER_UPDATED = "CUSTOMER_UPDATED";
    public static final String CUSTOMER_ACTIVATED = "CUSTOMER_ACTIVATED";
    public static final String CUSTOMER_DEACTIVATED = "CUSTOMER_DEACTIVATED";
    public static final String CUSTOMER_EXPORTED = "CUSTOMER_EXPORTED";
    public static final String CUSTOMER_ANONYMIZED = "CUSTOMER_ANONYMIZED";
    public static final String FISCAL_ISSUED = "FISCAL_ISSUED";
    public static final String FISCAL_CANCELLED = "FISCAL_CANCELLED";
    public static final String FISCAL_UNUSED = "FISCAL_UNUSED";
    public static final String CAMPAIGN_CREATED = "CAMPAIGN_CREATED";
    public static final String CAMPAIGN_SENT = "CAMPAIGN_SENT";
    public static final String ACCOUNT_RECEIVABLE_CREATED = "ACCOUNT_RECEIVABLE_CREATED";
    public static final String ACCOUNT_RECEIVABLE_SETTLED = "ACCOUNT_RECEIVABLE_SETTLED";
    public static final String ACCOUNT_PAYABLE_CREATED = "ACCOUNT_PAYABLE_CREATED";
    public static final String ACCOUNT_PAYABLE_SETTLED = "ACCOUNT_PAYABLE_SETTLED";
    public static final String COMMISSION_SETTLED = "COMMISSION_SETTLED";
    public static final String SALE_REVIEWED = "SALE_REVIEWED";
    public static final String REPORT_EXPORTED = "REPORT_EXPORTED";
    public static final String PLAN_CREATED = "PLAN_CREATED";
    public static final String PLAN_UPDATED = "PLAN_UPDATED";
    public static final String SUBSCRIPTION_STARTED = "SUBSCRIPTION_STARTED";
    public static final String SUBSCRIPTION_CHANGED = "SUBSCRIPTION_CHANGED";
    public static final String SUBSCRIPTION_PAYMENT = "SUBSCRIPTION_PAYMENT";
    public static final String TENANT_SUSPENDED = "TENANT_SUSPENDED";
    public static final String TENANT_REACTIVATED = "TENANT_REACTIVATED";

    private AuditActions() {
    }
}
