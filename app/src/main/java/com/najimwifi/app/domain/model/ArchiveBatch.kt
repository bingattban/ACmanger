package com.najimwifi.app.domain.model

/** Membership points to original posted events; archiving never copies ledger money. */
enum class ArchivedRecordType {
    SETTLEMENT_GROUP,
    CARD_MOVEMENT,
    FINANCIAL_ENTRY,
    SITE_HISTORY_DELIVERY,
    SITE_HISTORY_SETTLEMENT,
    SITE_HISTORY_MANUAL
}