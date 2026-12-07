#!/usr/bin/env python3
"""Fail if the device test task returns without actually running the required tests."""
from pathlib import Path
import xml.etree.ElementTree as ET

required = {
    "com.najimwifi.app.data.SiteHistoryArchiveTest",
    "com.najimwifi.app.data.ManualBalanceTransactionTest",
    "com.najimwifi.app.data.SiteWorkflowIntegrationTest",
    "com.najimwifi.app.backup.BackupLedgerInvariantTest",
    "com.najimwifi.app.backup.EncryptedDatabaseTest",
    "com.najimwifi.app.backup.SiteBackupRoundTripTest",
    "com.najimwifi.app.ui.SiteComposeInteractionTest",
}
required_ui_methods = {
    "siteActionsAndHistoryRemovalThroughRealCompose",
    "deliverySingleAndAllSettlementThroughRealCompose",
}
seen_ui_methods = set()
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
        if name in required:
            seen.add(name)
            count += 1
missing = required - seen
if missing:
    raise SystemExit(f"Missing executed instrumentation classes: {sorted(missing)}")
missing_ui = required_ui_methods - seen_ui_methods
if missing_ui:
    raise SystemExit(f"Missing executed Compose acceptance methods: {sorted(missing_ui)}")
print(f"PASS: {count} device test cases across {len(seen)} required classes.")
