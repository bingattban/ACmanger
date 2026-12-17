#!/usr/bin/env python3
"""Static contract checks, not an Android build or live OAuth/Drive verification."""
from pathlib import Path
root = Path(__file__).resolve().parents[1]
src = root / 'app/src/main/java/com/najimwifi/app'
auth = (src / 'backup/DriveAuthorization.kt').read_text()
ui = (src / 'ui/settings/BackupSettingsSection.kt').read_text()
logs = (src / 'diagnostics/NajimDiagnostics.kt').read_text()
fingerprint = (src / 'backup/DriveSigningFingerprint.kt').read_text()
msg = (src / 'backup/DriveAuthMessages.kt').read_text()
assert 'https://www.googleapis.com/auth/drive.appdata' in auth
assert 'getAuthorizationResultFromIntent' in auth
assert 'ApiException' in auth and 'fun statusCode(error' in auth
assert 'outcome.data != null' in ui and 'outcome.resultCode' in ui
assert 'authIssue' in ui and 'installedSha1' in ui
assert 'نسخ بصمة SHA-1' in ui
assert 'GET_SIGNING_CERTIFICATES' in fingerprint
assert 'تفويض Drive' in logs and 'googleCode' in logs
assert 'accessToken' not in logs and 'accessToken' not in ui
assert '10 ->' in msg and '7 ->' in msg and '16 ->' in msg
assert (root/'docs/GOOGLE_DRIVE_OAUTH_SETUP_AR.md').is_file()
assert 'setAccount(Account(accountName, "com.google"))' in auth
assert 'setAlwaysShowAccountPicker(true)' in auth
assert 'client.authorize(request())' not in auth
assert 'tokenWithoutUi(accountName: String)' in auth
assert 'تغيير حساب Google' in ui and 'AccountManager.KEY_ACCOUNT_NAME' in ui
assert 'scheduler.scheduledAccount() != accountName' in ui
worker = (src / 'backup/BackupWorker.kt').read_text()
scheduler = (src / 'backup/BackupScheduler.kt').read_text()
assert 'tokenWithoutUi(accountName)' in worker
assert 'inputData.getString(BackupScheduler.ACCOUNT_KEY)' in worker
assert 'scheduler.scheduledAccount() != accountName' in worker
assert 'workDataOf(ACCOUNT_KEY to accountName)' in scheduler
assert 'remove(ACCOUNT_KEY)' in scheduler
assert 'BackupRetentionPolicy.isConsentForAccount(cleanupConsentAccount, account)' in ui
# Manual cleanup additionally requires an unprotected export; never relax account consent.
assert 'if (password == null && selectedAccount == account && cleanupAllowedFor(account))' in ui
assert 'if (!enabled) {\n            cleanupConsentAccount = null' in ui
assert 'if (selectedAccount != accountName) {\n                cleanupConsentAccount = null\n                scheduler.revokeCleanupConsent()' in ui
assert 'scheduledAccount() != null && prefs.getBoolean("cleanup_approved", false)' in scheduler
assert not list(root.rglob('*.keystore')) and not list(root.rglob('*.jks'))
print('PASS: OAuth diagnostics, installed certificate SHA-1, no token logs, no private signing keys')
