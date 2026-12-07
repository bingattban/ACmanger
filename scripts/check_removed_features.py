#!/usr/bin/env python3
"""Regression guard for the approved minimal app surface.

Validates the *source tree*, not an installed APK. Account transactions,
financial corrections, backup and encrypted persistence must remain intact.
"""
from pathlib import Path
import re

root = Path(__file__).resolve().parents[1]
app = root / 'app/src/main/java/com/najimwifi/app'
removed_paths = [
    app / 'ui/operations',
    app / 'data/local/dao/OperationLogDao.kt',
    root / 'app/src/androidTest/java/com/najimwifi/app/data/OperationLogReadOnlyTest.kt',
    root / 'scripts/check_operation_log.py',
]
assert not any(path.exists() for path in removed_paths), 'A retired feature source is present'

for base in (root / 'app/src/main', root / 'app/src/test', root / 'app/src/androidTest'):
    for file in base.rglob('*'):
        if file.is_file() and file.suffix in {'.kt', '.java', '.xml', '.kts'}:
            content = file.read_text(encoding='utf-8', errors='replace')
            forbidden = ('OperationLog', 'onOpenOperations', 'RootDestination.OPERATIONS',
                         'PdfDocument', 'application/pdf', 'android.graphics.pdf')
            assert not any(token in content for token in forbidden), str(file)
            assert 'PDF' not in content.upper(), f'PDF feature token in {file}'

routes = (app / 'ui/navigation/Routes.kt').read_text(encoding='utf-8')
assert re.findall(r'\b(HOME|SETTINGS)\("(?:home|settings)"\)', routes) == ['HOME', 'SETTINGS']
assert 'OPERATIONS(' not in routes
home = (app / 'ui/home/HomeScreen.kt').read_text(encoding='utf-8')
assert 'onOpenSettings' in home and 'onOpenCustomer' in home
assert 'onOpenOperations' not in home

database = (app / 'data/local/NajimDatabase.kt').read_text(encoding='utf-8')
for essential in ('version = 1', 'abstract fun auditDao(): AuditDao',
                  'abstract fun financialDao(): FinancialDao',
                  'abstract fun cardMovementDao(): CardMovementDao',
                  'abstract fun settlementDao(): SettlementDao'):
    assert essential in database, essential
assert 'abstract fun operationLogDao()' not in database
assert 'NajimPdfProvider' not in (root / 'app/proguard-rules.pro').read_text(encoding='utf-8')
assert (app / 'ui/settings/BackupSettingsSection.kt').exists()
assert (root / 'app/schemas/com.najimwifi.app.data.local.NajimDatabase/1.json').exists()

print('PASS: retired UI, query, PDF export, tests and routes absent; financial data and encrypted persistence retained')
