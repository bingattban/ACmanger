#!/usr/bin/env python3
"""Offline deployment-contract checks; does NOT prove OAuth access or APK compilation."""
from pathlib import Path
r = Path(__file__).resolve().parents[1]
gradle = (r / 'app/build.gradle.kts').read_text()
props = (r / 'gradle.properties').read_text()
manifest = (r / 'app/src/release/AndroidManifest.xml').read_text()
assert (r / 'keystore.properties.example').is_file()
assert 'release-keystore.jks' in gradle
assert 'verifyReleaseSigning' in gradle and 'bundleRelease' in gradle
assert 'NAJIM_RELEASE_STORE_PASSWORD' in gradle
assert 'libs.androidx.constraintlayout' not in gradle
assert 'android.sync.suppressAgpWarnings' not in props
assert 'LogSenderInstaller' in manifest and 'tools:node="remove"' in manifest
src = r / 'app/src/main/java/com/najimwifi/app'
dao = (src / 'data/local/dao/ColumnDefinitionDao.kt').read_text()
settings = (src / 'data/settings/SettingsStore.kt').read_text()
for name in ['insertColumn', 'insertRequiredIfAbsent', 'editOptionalColumn', 'renameDisplayLabel', 'hideOptionalColumn']:
    assert name not in dao, name
assert 'updateBusinessHeader(' not in settings
assert 'saveCell(' in dao and 'removeCell(' in dao and 'observeColumns(' in dao
assert 'APPDATA_SCOPE' in (src / 'backup/DriveAuthorization.kt').read_text()
assert 'DriveBackupClient' in (src / 'backup/BackupWorker.kt').read_text()
for p in ['app/src/main/assets', 'app/schemas', 'gradle/wrapper']:
    assert (r / p).exists(), p
print('OK: independent build, release signing scaffolding, debug service exclusion, unused code removed; Drive source retained')
