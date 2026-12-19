#!/usr/bin/env python3
"""Source-level regression guard; does not replace on-device interaction tests."""
from pathlib import Path

root = Path(__file__).resolve().parents[1]
home = root / "app/src/main/java/com/najimwifi/app/ui/home"
details = (home / "CustomerDetailsScreen.kt").read_text(encoding="utf-8")
history = (home / "SiteHistoryScreen.kt").read_text(encoding="utf-8")
manual = (home / "ManualBalanceDialog.kt").read_text(encoding="utf-8")

def require(source, tokens):
    for token in tokens:
        assert token in source, f"Missing site acceptance contract: {token}"

require(details, [
    'StitchPageHeader(customer?.name', 'contentDescription = "سجل عمليات الموقع"',
    'onClick = onOpenHistory', 'chosenPackageId.value = row.pkg.id',
    'SimpleAction.CHOOSE', 'Text("الإضافة")', 'Text("المحاسبة")', 'Text("تعديل")',
    'DeliveryDialog(', 'SettlementDialog(', 'ManualBalanceDialog(',
    'viewModel.confirmManualBalance(request)', 'posting.busy',
])
assert details.count('initialPackageId = chosen.pkg.id') == 2
assert 'bottomBar' not in details and 'NavigationBar(' not in details
require(history, [
    'ZoneId.of("Asia/Aden")', 'observeSiteHistory(customerId, archived, filter)',
    'siteHistoryTotals(rows)', 'rows.groupingBy { it.packageId }.eachCount()',
    'مجموع الكروت المعطاة', 'عدد الكروت المباعة', 'المبلغ المكتسب',
    '"اليوم والتاريخ", "نوع العملية", "عدد الكروت", "الكروت المتبقية", "المبلغ المستحق"',
    'Checkbox(', 'visible.filter { it.siteDay() in selectedDays }',
    'SiteHistoryRemoval(null, emptySet(), visible.map { it.historyKey() }.toSet(), filter)',
    'SiteHistoryRemoval(id, selectedDays, selectedRows.map { it.historyKey() }.toSet(), filter)',
    'viewModel.removeSiteHistory(customerId, request)', 'pending = null',
    'لن تتغير الأرصدة الحالية أو القيود المالية الأصلية',
    'Text("إلغاء")', 'else "تأكيد"',
])
require(manual, [
    'Text("عدد الكروت الحالية")', 'Text("زيادة")', 'Text("نقصان")',
    'adjustedBalance(captured.quantity, inc, dec)', 'captured.toSnapshot()',
    'confirmed = true', 'editable && result != null', 'submitted = true',
    'Text("إلغاء")', 'العدد بعد التعديل',
])
assert not (home / "PackageLedgerScreen.kt").exists()
print("OK: site accounting screen source contract; physical UI acceptance remains separate")
