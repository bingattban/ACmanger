package com.najimwifi.app.domain.model

/** Fixed field identifiers; editing a label must never rename a database column. */
enum class ColumnTarget { PACKAGE_JOURNAL, ARCHIVE }

enum class ColumnValueType { TEXT, WHOLE_NUMBER, MONEY_MINOR }

enum class RequiredColumnKey {
    DATE,
    PACKAGE_NAME,
    NOMINAL_VALUE,
    WITH_CUSTOMER,
    REMAINING,
    DELIVERED,
    SOLD,
    AMOUNT_DUE,
    OPERATION,
    CUSTOMER_NAME,
    EVENT_QUANTITY,
    PAYMENT_AMOUNT
}