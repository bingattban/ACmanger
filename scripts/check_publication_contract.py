#!/usr/bin/env python3
"""Static release gating; does not replace a signed APK/AAB or device acceptance."""
from pathlib import Path
r = Path(__file__).resolve().parents[1]
s = r/'app/src/main/java/com/najimwifi/app'
read = lambda path: (s/path).read_text(encoding='utf-8')
gradle = (r/'app/build.gradle.kts').read_text(encoding='utf-8')
settings = read('ui/settings/SettingsScreen.kt')
backup = read('ui/settings/BackupSettingsSection.kt')
diagnostics = read('diagnostics/NajimDiagnostics.kt')
auth = read('backup/DriveAuthorization.kt')
assert 'buildConfig = true' in gradle
assert 'isDebuggable = false' in gradle and 'isMinifyEnabled = true' in gradle
assert 'if (BuildConfig.DEBUG) item(key = "section_diagnostics")' in settings
assert 'if (BuildConfig.DEBUG && showDiagnostics)' in settings
assert 'if (!BuildConfig.DEBUG) return' in diagnostics
assert 'if (BuildConfig.DEBUG) DriveSigningFingerprint.installedAppSha1' in backup
assert 'if (BuildConfig.DEBUG && authIssue != null && installedSha1 != null)' in backup
assert 'if (BuildConfig.DEBUG)' in auth and 'productionStatus' in auth
assert 'APPDATA_SCOPE' in auth and 'DriveBackupClient' in read('backup/BackupWorker.kt')
assert 'signingConfig = signingConfigs.getByName("release")' in gradle
assert 'verifyReleaseSigning' in gradle
release_manifest = (r/'app/src/release/AndroidManifest.xml').read_text(encoding='utf-8')
assert 'LogSenderInstaller' in release_manifest and 'tools:node="remove"' in release_manifest
assert not any(r.rglob('*.jks')) and not any(r.rglob('*.keystore'))
assert not (r/'keystore.properties').exists()
print('PASS: Release UI hides diagnostics/SHA-1; no production performance logs; OAuth/backup intact; signing gated; no secrets')
