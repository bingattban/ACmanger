#!/usr/bin/env python3
"""Structural preflight only. It does NOT compile or test Android/Kotlin code."""
from pathlib import Path
import re
import sys
import tomllib
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parent.parent
failed = []

def check(condition, message):
    status = 'PASS' if condition else 'FAIL'
    print(f'[{status}] {message}')
    if not condition:
        failed.append(message)

project = ROOT / 'app/build.gradle.kts'
build = project.read_text(encoding='utf-8')
manifest = ROOT / 'app/src/main/AndroidManifest.xml'
xml = ET.parse(manifest).getroot()
versions = tomllib.loads((ROOT / 'gradle/libs.versions.toml').read_text(encoding='utf-8'))
check('applicationId = "com.najimwifi.app"' in build and 'namespace = "com.najimwifi.app"' in build, 'Final application ID and namespace')
check('alias(libs.plugins.ksp)' in build and versions['plugins']['ksp']['version']['ref'] == 'ksp', 'KSP single-source version catalog')
check(versions['versions']['agp'] == '9.3.1' and versions['versions']['kotlin'] == '2.4.20' and versions['versions']['ksp'] == '2.3.12', 'Declared Gradle plugin versions')
check('gradle-9.6.1-bin.zip' in (ROOT / 'gradle/wrapper/gradle-wrapper.properties').read_text(), 'Wrapper version')
check((ROOT / 'gradle/wrapper/gradle-wrapper.jar').exists(), 'Wrapper jar')
check('org.jetbrains.kotlin:kotlin-gradle-plugin' not in (ROOT / 'build.gradle.kts').read_text(), 'No duplicate root Kotlin classpath')
check('fallbackToDestructiveMigration()' not in (ROOT / 'app/src/main/java/com/najimwifi/app/data/local/NajimDatabase.kt').read_text(), 'No destructive DB fallback')
check((ROOT / 'app/schemas/com.najimwifi.app.data.local.NajimDatabase/1.json').is_file(), 'Room schema retained')
check((ROOT / 'app/src/main/java/com/najimwifi/app/ui/navigation/RootNavGraph.kt').exists(), 'UI navigation')
check(all((ROOT / f'app/src/main/java/com/najimwifi/app/ui/{p}').exists() for p in ('home/HomeScreen.kt', 'settings/SettingsScreen.kt')), 'Home and settings screens retained')
check((ROOT / 'app/src/main/java/com/najimwifi/app/backup/BackupImporter.kt').exists(), 'Backup import support')
check(not list(ROOT.rglob('*.keystore')) and not list(ROOT.rglob('*.jks')) and not list(ROOT.rglob('keystore.properties')), 'No private signing key included')
check(xml.find('application') is not None, 'Manifest is parsable')

# Check only compile-time R resources for which generated IDs must have a physical resource.
res = ROOT / 'app/src/main/res'
known = {}
for path in res.rglob('*'):
    if not path.is_file():
        continue
    folder = path.parent.name.split('-')[0]
    if folder in ('drawable', 'mipmap', 'font', 'raw', 'layout', 'xml'):
        known.setdefault(folder, set()).add(path.name.split('.')[0])
    elif folder == 'values' and path.suffix == '.xml':
        try:
            root = ET.parse(path).getroot()
            for el in root.iter():
                if el.tag in ('string','color','dimen','style','plurals','array','string-array','integer-array') and el.attrib.get('name'):
                    known.setdefault({'style':'style'}.get(el.tag,el.tag),set()).add(el.attrib['name'])
        except ET.ParseError as exc:
            failed.append(f'Bad resource XML: {path.relative_to(ROOT)}: {exc}')
for src in (ROOT / 'app/src/main/java').rglob('*.kt'):
    content = src.read_text(encoding='utf-8')
    for rtype,rname in re.findall(r'(?<!android\.)\bR\.(drawable|mipmap|font|raw|xml|color|string)\.([A-Za-z][A-Za-z_0-9]*)',content):
        if rname not in known.get(rtype,set()):
            failed.append(f'Missing resource {rtype}.{rname} in {src.relative_to(ROOT)}')
check(not [x for x in failed if x.startswith('Missing resource')], 'Static resource references')
# Retired navigation assets must not silently return when updating the source tree.
retired_resources = {'watermark_bg.png', 'najim_nav_home.xml', 'najim_nav_management.xml', 'najim_nav_settings.xml', 'najim_management_customers.xml', 'najim_management_packages.xml'}
check(not any((res / 'drawable' / name).exists() for name in retired_resources),
      'Retired navigation art and unreferenced watermark removed')

print(f'\nStructural preflight: {len(failed)} issue(s).')
if failed:
    print('\n'.join(' - '+x for x in failed))
    sys.exit(1)
