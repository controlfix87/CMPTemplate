#!/usr/bin/env python3
"""Fast, dependency-free checks. Scans nested modules and fails on read/parse errors."""
import argparse
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

SKIP = {'.git', '.gradle', '.kotlin', '.idea', 'build', 'node_modules', '__pycache__'}

def files(root):
    import os
    for base, dirs, names in os.walk(root):
        dirs[:] = [d for d in dirs if d not in SKIP and not d.startswith('.')]
        for name in names:
            yield Path(base) / name

PLATFORM_IMPORT = re.compile(
    r'\s*import\s+('
    r'android\.|java\.|javax\.'
    r'|androidx\.(?!compose|lifecycle|navigation|savedstate|datastore|room|sqlite)'
    r')'
)
DISPATCHERS_IMPORT = re.compile(r'\s*import\s+kotlinx\.coroutines\.Dispatchers$')
# DispatcherProvider.kt is the sanctioned abstraction everything else must inject
# instead of importing Dispatchers directly; commonTest may still call
# Dispatchers.setMain/resetMain to control the test dispatcher.
DISPATCHERS_ALLOWED_FILE = 'DispatcherProvider.kt'

# Every app ships en, he, ru, fr, es and am; en is the default `values/` directory. A language listed in
# the AppLocale enum with no resource directory does not fail the build on its own -- Compose Resources
# silently falls back to values/ -- so the pairing is asserted here instead. `iw` is the generated legacy
# mirror of `he` (see common/core/designsystem/build.gradle.kts); Compose Resources needs it too, because
# without it Hebrew silently renders English on Android <= 33.
REQUIRED_LOCALES = ('he', 'iw', 'ru', 'fr', 'es', 'am')
IOS_LOCALIZATIONS = ('en', 'he', 'ru', 'fr', 'es', 'am')

def translatable(directory, errors):
    """name -> placeholders of every translatable string, plurals and string-array in a values dir."""
    result = {}
    for path in sorted(directory.glob('*.xml')):
        for element in ET.parse(path).getroot():
            if element.tag not in ('string', 'plurals', 'string-array') or element.get('translatable') == 'false':
                continue
            name = element.get('name')
            if name in result:
                errors.append(f'{path}: duplicate string key {name}')
            found = re.findall(r'%(?:\d+\$)?[dsf]', ''.join(element.itertext()))
            # Plural forms differ per language, so only which placeholders appear matters there.
            result[name] = sorted(found if element.tag == 'string' else set(found))
    return result

def localization(root):
    """Every module with strings (Compose or Android resources) carries all of them in every language."""
    errors = []
    bases = {path.parent.parent for path in files(root) if path.suffix == '.xml' and path.parent.name == 'values'}
    # The shared strings must exist; losing them must not pass as "nothing to check".
    bases.add(root / 'common/core/designsystem/src/commonMain/composeResources')
    for base in sorted(bases):
        default = translatable(base / 'values', errors)
        if not default:
            continue
        found = {d.name[len('values-'):]: translatable(d, errors)
                 for d in base.glob('values-*') if re.fullmatch(r'values-[a-z]{2}', d.name)}
        required = set(REQUIRED_LOCALES)
        if base.name == 'res':  # Android treats he and iw as one language; either directory serves.
            required -= {'iw', 'he'}
            if not (found.get('iw') or found.get('he')):
                errors.append(f'{base}: missing values-iw (Hebrew) strings')
        for code in sorted(required):
            if not found.get(code):
                errors.append(f'{base}: missing values-{code} strings')
        for code, localized in sorted(found.items()):
            if not localized:
                continue
            if default.keys() != localized.keys():
                differ = ', '.join(sorted(default.keys() ^ localized.keys()))
                errors.append(f'{base}/values-{code}: string keys differ from default locale: {differ}')
            for key in sorted(default.keys() & localized.keys()):
                if default[key] != localized[key]:
                    errors.append(f'{base}/values-{code}: format placeholders differ for {key}')
    ios = root / 'iosApp/project.yml'
    if ios.exists():
        declared = re.search(r'^\s*CFBundleLocalizations:\s*\[([^\]]*)\]', ios.read_text(), re.MULTILINE)
        codes = {c.strip(' \'"') for c in declared.group(1).split(',')} if declared else set()
        for code in IOS_LOCALIZATIONS:
            if code not in codes:
                errors.append(f'{ios}: CFBundleLocalizations is missing {code}')
    return errors

def strip_common(parts):
    return tuple(parts[1:]) if parts and parts[0] == 'common' else tuple(parts)

def purity(root):
    errors = []
    for path in files(root):
        if path.suffix != '.kt' or not {'commonMain', 'commonTest'}.intersection(path.parts):
            continue
        check_dispatchers = 'commonMain' in path.parts and path.name != DISPATCHERS_ALLOWED_FILE
        for line, text in enumerate(path.read_text().splitlines(), 1):
            if PLATFORM_IMPORT.match(text) or (check_dispatchers and DISPATCHERS_IMPORT.match(text)):
                errors.append(f'{path.relative_to(root)}:{line}: platform-only import: {text.strip()}')
    return errors

def layer_imports(root):
    """Protect co-located domain/data/ui layers without forcing separate modules."""
    errors = []
    for path in files(root):
        if path.suffix != '.kt' or 'commonMain' not in path.parts:
            continue
        source = path.read_text()
        package = re.search(r'^\s*package\s+([\w.]+)', source, re.MULTILINE)
        if not package:
            continue
        owner = re.search(r'\.feature\.([^.]+)\.(domain|data|ui)(?:\.|$)', package.group(1))
        pure = re.search(r'\.core\.(model|common)(?:\.|$)', package.group(1))
        for line, text in enumerate(source.splitlines(), 1):
            imported = re.match(r'\s*import\s+([\w.]+)', text)
            if not imported:
                continue
            target = imported.group(1)
            framework = target.startswith(('androidx.', 'org.koin.', 'io.ktor.', 'platform.'))
            target_feature = re.search(r'\.feature\.([^.]+)\.([^.]+)', target)
            target_layer = re.search(r'\.feature\.[^.]+\.(data|ui|di|navigation)(?:\.|$)', target)
            if owner:
                layer = owner.group(2)
                wrong_feature = target_feature and target_feature.group(1) != owner.group(1)
                wrong_layer = target_layer and (
                    layer == 'domain' or
                    (layer == 'data' and target_layer.group(1) in {'ui', 'di', 'navigation'}) or
                    (layer == 'ui' and target_layer.group(1) in {'data', 'di'}))
                infrastructure = re.search(r'\.core\.(designsystem|network)(?:\.|$)', target)
                if wrong_feature or wrong_layer or (layer == 'domain' and (framework or infrastructure)):
                    errors.append(f'{path.relative_to(root)}:{line}: forbidden {layer} import: {target}')
            elif pure and (framework or re.search(r'\.(feature|designsystem|network)\.', target)):
                errors.append(f'{path.relative_to(root)}:{line}: pure core imports outer layer: {target}')
    return errors

def hardening(root):
    """The release hardening every app keeps (docs/security/HARDENING.md)."""
    gradle = root / 'androidApp/build.gradle.kts'
    if not gradle.exists():
        return []
    errors = []
    build = gradle.read_text()
    release = re.search(r'\brelease\s*\{(.*?)\n        \}', build, re.DOTALL)
    if not release or 'isMinifyEnabled = true' not in release.group(1):
        errors.append(f'{gradle}: release must keep R8 on (isMinifyEnabled = true)')
    if 'isDebuggable = true' in build:
        errors.append(f'{gradle}: no build type sets isDebuggable = true')
    if not release or 'buildConfigField("boolean", "PLAY_ONLY", "$playOnly")' not in release.group(1):
        errors.append(f'{gradle}: release must keep the Play-only check (PLAY_ONLY)')
    if 'check(!refuse) { "Release without signing.certs and play.licenceKey' not in build:
        errors.append(f'{gradle}: a release without signing.certs and play.licenceKey must be refused')
    android = '{http://schemas.android.com/apk/res/android}'
    manifest = root / 'androidApp/src/main/AndroidManifest.xml'
    application = ET.parse(manifest).getroot().find('application')
    if application is None:
        return errors + [f'{manifest}: no <application>']
    for name, wanted in (('allowBackup', 'false'), ('usesCleartextTraffic', 'false')):
        if application.get(android + name) != wanted:
            errors.append(f'{manifest}: android:{name} must be "{wanted}"')
    for name in ('networkSecurityConfig', 'dataExtractionRules'):
        if not application.get(android + name):
            errors.append(f'{manifest}: android:{name} is missing')
    if application.get(android + 'debuggable'):
        errors.append(f'{manifest}: never set android:debuggable')
    meta = {node.get(android + 'name'): node.get(android + 'value') for node in application.findall('meta-data')}
    if meta.get('firebase_analytics_collection_enabled') != 'false':
        errors.append(f'{manifest}: usage statistics must start off (firebase_analytics_collection_enabled "false")')
    for node in application:
        if node.get(android + 'exported') != 'true':
            continue
        launcher = any(c.get(android + 'name') == 'android.intent.category.LAUNCHER' for c in node.iter('category'))
        # Anything else exported needs a permission, so another app cannot just call it.
        if not launcher and not node.get(android + 'permission'):
            errors.append(f'{manifest}: exported {node.tag} {node.get(android + "name")} without a permission')
    for path in files(root):
        if path.suffix in {'.jks', '.keystore', '.p12'} and 'debug' not in path.name:
            errors.append(f'{path.relative_to(root)}: signing keys never live in the project')
    return errors

def check(root, only=False):
    errors = purity(root)
    if only:
        return errors
    errors += localization(root)
    errors += hardening(root)
    for path in files(root):
        if path.suffix == '.xml':
            ET.parse(path)
        if path.name == 'build.gradle.kts':
            # Shared modules live under common/; it is a folder, not a layer, so drop it on both sides.
            module = strip_common(path.parent.relative_to(root).parts)
            source = path.read_text()
            dependencies = re.findall(r'project\(\s*["\'](:[^"\'\n]+)["\']\s*\)', source)
            dependencies += [':' + item.replace('.', ':') for item in re.findall(
                r'projects\.((?:common\.)?(?:core|feature|sharedApp|androidApp)(?:\.[a-zA-Z0-9_]+)*)', source)]
            for dependency in dependencies:
                parts = strip_common(tuple(dependency.strip(':').split(':')))
                if not parts:
                    continue
                if module and module[0] == 'core' and parts[0] in {'feature', 'androidApp', 'sharedApp', 'desktopApp'}:
                    errors.append(f'{path}: core cannot depend on {dependency}')
                if len(module) > 1 and module[0] == 'core' and module[1] in {'model', 'common'} and len(parts) > 1 and parts[0] == 'core' and parts[1] in {'network', 'designsystem'}:
                    errors.append(f'{path}: pure core cannot depend on {dependency}')
                if module and module[0] == 'feature':
                    if parts[0] in {'androidApp', 'sharedApp'}:
                        errors.append(f'{path}: feature cannot depend on {dependency}')
                    if parts[0] == 'feature' and len(module) > 1 and len(parts) > 1 and module[1] != parts[1]:
                        errors.append(f'{path}: cross-feature dependency {dependency}')
    errors.extend(layer_imports(root))
    manifest = root / 'androidApp/src/main/AndroidManifest.xml'
    for node in ET.parse(manifest).iter():
        for key, value in node.attrib.items():
            if key.endswith('screenOrientation') or (key.endswith('resizeableActivity') and value == 'false'):
                errors.append(f'{manifest}: orientation/resizing restriction')
            if key.endswith('configChanges') and {'orientation', 'screenSize', 'smallestScreenSize'}.intersection(value.split('|')):
                errors.append(f'{manifest}: configuration changes hide recreation')
    return errors

if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--purity-only', action='store_true')
    args = parser.parse_args()
    result = check(Path(__file__).resolve().parents[1], args.purity_only)
    if result:
        print('\n'.join(result), file=sys.stderr)
        sys.exit(1)
    print('Project checks passed')
