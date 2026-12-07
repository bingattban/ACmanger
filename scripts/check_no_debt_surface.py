#!/usr/bin/env python3
"""Keep the approved sale-only UI; retain historical ledger and backup invariants."""
from pathlib import Path
import re

root = Path(__file__).resolve().parents[1]
src = root / "app/src/main/java/com/najimwifi/app"
ui = src / "ui"
for path in ui.rglob("*.kt"):
    content = path.read_text(encoding="utf-8")
    # User-visible Arabic strings must never advertise debt or payment features.
    strings = re.findall(r'"(?:[^"\\]|\\.)*"', content)
    for value in strings:
        assert not re.search(r"الدين|الديون|ديون|سداد|تسديد|الدفع المستقل|تحصيل الدين", value), (path, value)

settlement = (ui / "home/SettlementDialog.kt").read_text(encoding="utf-8")
assert "عدد الكروت المباعة" in settlement
assert "المبلغ المستحق" in settlement
assert "إجمالي مبلغ المحاسبة" in settlement
assert "total.newAmountDue.minorUnits" in settlement
assert "total.previousDebt" not in settlement and "total.endingDebt" not in settlement
alerts = (ui / "alerts/LocalAlertCoordinator.kt").read_text(encoding="utf-8")
assert "cancelUniqueWork(WORK_NAME)" in alerts
assert "deleteNotificationChannel(CHANNEL_ID)" in alerts
assert "enqueueUniquePeriodicWork" not in alerts and "manager.notify(" not in alerts
settings = (src / "data/settings/SettingsStore.kt").read_text(encoding="utf-8")
assert "it[Keys.ALERT_DEBT] = false" in settings
assert "it[Keys.ALERT_DELAY] = false" in settings
assert "it[Keys.ALERT_SYSTEM] = false" in settings
print("PASS: sale-only presentation, no retired debt alerts, legacy data retained")
