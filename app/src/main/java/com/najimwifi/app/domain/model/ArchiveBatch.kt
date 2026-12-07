package com.najimwifi.app.domain.model

/** Membership points to original posted events; archiving never copies ledger money. */
enum class ArchivedRecordType {
    SETTLEMENT_GROUP,
    CARD_MOVEMENT,
    FINANCIAL_ENTRY
}