#!/usr/bin/env python3
"""Fail if the device test task returns without actually running the required tests."""
from pathlib import Path
import xml.etree.ElementTree as ET

required = {
    "com.najimwifi.app.security.BiometricSessionTest",
    "com.najimwifi.app.data.SiteHistoryArchiveTest",
    "com.najimwifi.app.data.ManualBalanceTransactionTest",
    "com.najimwifi.app.data.SiteWorkflowIntegrationTest",
    "com.najimwifi.app.backup.BackupLedgerInvariantTest",
    "com.najimwifi.app.backup.EncryptedDatabaseTest",
    "com.najimwifi.app.backup.SiteBackupRoundTripTest",
    "com.najimwifi.app.ui.SiteComposeInteractionTest",
    "com.najimwifi.app.ui.BackupFeedbackInteractionTest",
    "com.najimwifi.app.ui.RtlNavigationTest",
    "com.najimwifi.app.ui.VisualUiAcceptanceTest",
}
required_ui_methods = {
    "siteActionsAndHistoryRemovalThroughRealCompose",
    "deliverySingleAndAllSettlementThroughRealCompose",
    "salesSummaryEntryCustomerSelectionAndConfirmedReset",
}
required_acceptance_methods = {
    "com.najimwifi.app.data.SiteWorkflowIntegrationTest": {
        "equalTimestampPhysicalCountBlocksEarlierSettlementReversal",
        "salesSummaryPeriodsResetsAndCanonicalLedgerStayIndependent",
    },
    "com.najimwifi.app.ui.BackupFeedbackInteractionTest": {
        "driveStatusDistinguishesConsentFromVerifiedAccess",
        "driveAuthorizationUsesExplicitAccountAndOriginalScope",
        "driveErrorPayloadUsesOnlyKnownReasons",
    },
    "com.najimwifi.app.ui.RtlNavigationTest": {
        "onlyHomeAndSettingsRemainAccessibleAsRootRoutes",
        "packageCardsFollowApprovedDimensions",
        "arabicLocaleResolvesRtl",
    },
    "com.najimwifi.app.ui.VisualUiAcceptanceTest": {
        "packageCardsKeepDimensionsRtlOrderAndSelectionAcrossModes",
        "appContentReservesChangingSystemInsetsInRtl",
        "packageGridReflowsAndCentersPartialRowsWithoutChangingTileSize",
        "historyCountersHaveEqualMeasuredWidthAndHeight",
        "packageOrderDropdownsChangeCriterionAndDirection",
        "packageOrderPersistsAcrossSettingsStoreInstances",
    },
}
seen_acceptance_methods = {name: set() for name in required_acceptance_methods}
seen_ui_methods = set()
seen_backup_feedback = False
seen = set()
count = 0
for report in Path("app/build/outputs/androidTest-results/connected").rglob("*.xml"):
    root = ET.parse(report).getroot()
    for case in root.iter("testcase"):
        if any(case.find(tag) is not None for tag in ("failure", "error", "skipped")):
            raise SystemExit(f"Instrumentation did not pass: {case.attrib}")
        name = case.get("classname")
        if name == "com.najimwifi.app.ui.SiteComposeInteractionTest":
            seen_ui_methods.add(case.get("name"))
        if name == "com.najimwifi.app.ui.BackupFeedbackInteractionTest" and case.get("name") == "successAndFailureRemainUntilAcknowledged":
            seen_backup_feedback = True
        if name in seen_acceptance_methods:
            seen_acceptance_methods[name].add(case.get("name"))
        if name in required:
            seen.add(name)
            count += 1
missing = required - seen
if missing:
    raise SystemExit(f"Missing executed instrumentation classes: {sorted(missing)}")
missing_ui = required_ui_methods - seen_ui_methods
if missing_ui:
    raise SystemExit(f"Missing executed Compose acceptance methods: {sorted(missing_ui)}")
for name, methods in required_acceptance_methods.items():
    missing_acceptance = methods - seen_acceptance_methods[name]
    if missing_acceptance:
        raise SystemExit(f"Missing executed acceptance methods in {name}: {sorted(missing_acceptance)}")
if not seen_backup_feedback:
    raise SystemExit("Missing executed backup feedback interaction test")
print(f"PASS: {count} device test cases across {len(seen)} required classes.")
