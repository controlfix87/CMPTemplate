#!/usr/bin/env python3
"""Create a renamed project from an explicit allowlist; never copy local credentials."""
import argparse
import keyword
import re
import shutil
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
# Shared modules live under common/ (core, feature, sharedApp). Missing it here once produced
# projects without any shared module (found while building GameController from this template).
DIRECTORIES = ('androidApp', 'common', 'desktopApp', 'iosApp', 'build-logic', 'gradle', 'scripts', '.github', 'docs')
FILES = ('README.md', '.gitignore', 'gradlew', 'gradlew.bat', 'gradle.properties', 'settings.gradle.kts', 'build.gradle.kts', 'local.properties.example')
SKIP = {'.git', '.gradle', '.kotlin', '.idea', 'build', '__pycache__', 'local.properties', 'DerivedData', 'MODERNIZATION_PLAN.md', 'NEW_PROJECT.md', 'plans', 'TEMPLATE_AUDIT.md'}
RESERVED = {'assert', 'boolean', 'byte', 'case', 'char', 'const', 'default', 'double', 'enum', 'extends', 'final', 'finally', 'float', 'goto', 'implements', 'instanceof', 'int', 'long', 'native', 'new', 'private', 'protected', 'public', 'short', 'static', 'strictfp', 'switch', 'synchronized', 'throws', 'transient', 'void', 'volatile', 'class', 'fun', 'object', 'val', 'var', 'when', 'is', 'in', 'as', 'package', 'import', 'return', 'interface', 'null', 'true', 'false', 'this', 'super', 'if', 'else', 'for', 'while', 'do', 'try', 'catch', 'throw', 'break', 'continue', 'typealias', 'typeof'}

ONBOARDING_MODULE = 'common/feature/onboarding'
ONBOARDING_LINE = '[onboarding]'
WITHOUT_ONBOARDING = re.compile(r'^(\s*)// (.*?)\s*// without onboarding\s*$')

def strip_onboarding(text):
    """Drop `[onboarding]` lines and `region onboarding` blocks; enable `// without onboarding` lines."""
    out, skipping = [], False
    for line in text.splitlines(keepends=True):
        if 'endregion onboarding' in line:
            skipping = False
            continue
        if 'region onboarding' in line:
            skipping = True
            continue
        if skipping or ONBOARDING_LINE in line:
            continue
        match = WITHOUT_ONBOARDING.match(line.rstrip('\n'))
        out.append(f'{match.group(1)}{match.group(2)}\n' if match else line)
    return ''.join(out)

def strip_desktop(destination):
    """Remove the desktop app's wiring. Shared modules keep their desktop (JVM) target: it runs the fast tests."""
    edits = {
        'settings.gradle.kts': lambda t: ''.join(l for l in t.splitlines(keepends=True) if '":desktopApp"' not in l),
        'scripts/verify.sh': lambda t: t.replace('  :desktopApp:compileKotlinDesktop "$@"', '  "$@"')
            .replace('\n# :desktopApp:recordRoborazziDesktop / verifyRoborazziDesktop (docs/TESTING.md).', ' (docs/TESTING.md).'),
        '.github/workflows/ci.yml': lambda t: t.replace(' :desktopApp:compileKotlinDesktop', '').replace(' :desktopApp:recordRoborazziDesktop', ''),
    }
    for relative, edit in edits.items():
        path = destination / relative
        if path.exists():
            path.write_text(edit(path.read_text()))

def create(destination, name, package=None, onboarding=True, desktop=False):
    destination = Path(destination).expanduser().resolve()
    if destination.exists():
        raise ValueError('Destination already exists; choose a new directory')
    if destination == ROOT or ROOT in destination.parents:
        raise ValueError('Destination must be outside the template')
    if not re.fullmatch(r'[A-Z][A-Za-z0-9]*', name):
        raise ValueError('Name must be a PascalCase identifier, for example MyNotes')
    package = package or f'net.controlfix.{name.lower()}'
    if not re.fullmatch(r'[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+', package) or any(p in RESERVED for p in package.split('.')):
        raise ValueError('Package must be a lowercase reverse-DNS identifier without Kotlin keywords')
    slug = name.lower()
    old_name = re.search(r'rootProject.name\s*=\s*"([^"]+)"', (ROOT / 'settings.gradle.kts').read_text()).group(1)
    old_package = re.search(r'namespace\s*=\s*"([^"]+)\.app"', (ROOT / 'androidApp/build.gradle.kts').read_text()).group(1)
    destination.mkdir(parents=True)
    try:
        for namepart in FILES:
            source = ROOT / namepart
            if source.exists():
                shutil.copy2(source, destination / namepart)
        for dirname in DIRECTORIES:
            if dirname == 'desktopApp' and not desktop:
                continue
            source = ROOT / dirname
            if source.exists():
                shutil.copytree(source, destination / dirname, ignore=shutil.ignore_patterns(*SKIP, '*.keystore', '*.jks', '*.p12', '*.mobileprovision', '.env*', '*.xcworkspace', '*.xcodeproj'))
        if not onboarding:
            shutil.rmtree(destination / ONBOARDING_MODULE)
        if not desktop:
            strip_desktop(destination)
        # Only known template tokens are substituted; binary wrapper/icons stay intact.
        for path in sorted(destination.rglob('*'), key=lambda p: len(p.parts), reverse=True):
            if path.is_file():
                try:
                    contents = path.read_text()
                except UnicodeDecodeError:
                    contents = None
                if contents is not None and path.relative_to(destination).as_posix() not in {'scripts/new_project.py', 'scripts/tests/test_template_tools.py'}:
                    for old, new in [(old_package, package), (old_name, name), (old_name.lower(), slug)]:
                        contents = contents.replace(old, new)
                    if not onboarding and path.suffix in {'.kt', '.kts'}:
                        contents = strip_onboarding(contents)
                    path.write_text(contents)
                renamed = path.name.replace(old_name, name)
                if renamed != path.name:
                    path.rename(path.with_name(renamed))
        # Relocate all Kotlin package trees, independent of package depth.
        for source in list(destination.glob('**/' + old_package.replace('.', '/'))):
            source_root = source.parents[len(old_package.split('.')) - 1]
            target = source_root.joinpath(*package.split('.'))
            if source == target:
                continue
            # Stage outside the old package so a destination nested inside the old
            # package (for example net.controlfix.cmptemplate.notes) is also safe to rename.
            staging = source_root / '.package-rename'
            source.rename(staging)
            target.parent.mkdir(parents=True, exist_ok=True)
            staging.rename(target)
            old_parent = source.parent
            while old_parent != source_root and old_parent.exists() and not any(old_parent.iterdir()):
                old_parent.rmdir()
                old_parent = old_parent.parent
        (destination / 'androidApp/src/main/res/values/strings.xml').write_text(f'<resources>\n    <string name="app_name" translatable="false">{name}</string>\n</resources>\n')
        desktop_shots = ', :desktopApp:recordRoborazziDesktop' if desktop else ''
        tour_task = "\n- [ ] Feature tour pages (FeatureTour.kt): the product's own features, or remove the tour." if onboarding else ''
        (destination / 'TASKS.md').write_text(f'# {name} startup tasks\n\n- [ ] Run scripts/verify.sh on this generated project.\n- [ ] Run device restoration/inset tests.\n- [ ] Build and run the iOS simulator host on macOS.\n- [ ] Replace the example with the first real feature, including DI and tests.\n- [ ] Write the About line (about_body) and set the privacy policy link (ControlFixLinks.PRIVACY).\n- [ ] Record and review the screenshots: :androidApp:recordRoborazziDebug{desktop_shots}.\n- [ ] Configure product identity, icons, backup policy and signing before release.\n- [ ] Set the ad places (BannerLocations) and the AdMob ids; create the app on the config server; publish the privacy points (docs/PRIVACY.md).{tour_task}\n- [ ] Terms page: publish docs/TERMS.md and set ControlFixLinks.TERMS.\n- [ ] Owner, Play Console: the app (Play App Signing), one-time products donate_1, donate_2, donate_3, donate_5; copy the licence key and the app signing SHA-256 into play.licenceKey / signing.certs (docs/security/HARDENING.md).\n- [ ] Owner, ControlFix-RemoteConfig worker: Google service account access to the app, add it to ENTITLEMENT_APPS (products, consumable, certificates) and deploy; until then purchases and the server genuine check do not answer.\n- [ ] Optional statistics: androidApp/google-services.json from Firebase, listing the package and the package.debug.\n')
        (destination / 'docs/VALIDATION.md').write_text('# Generated project validation\n\nThis copy has not been validated yet. The source template validation does not\nprove this project builds. Run `./scripts/verify.sh`, `:androidApp:assembleRelease`,\ndevice tests and the macOS checks; record exact results here.\n')
        readme = destination / 'README.md'
        readme.write_text(readme.read_text().replace(', and the workspace [project plans](../MODERNIZATION.md)', ''))
        (destination / 'gradlew').chmod(0o755)
    except Exception:
        shutil.rmtree(destination)
        raise
    return destination

if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--name', required=True)
    parser.add_argument('--package', help='default: net.controlfix.<name in lowercase>')
    parser.add_argument('--destination', required=True)
    parser.add_argument('--without-onboarding', action='store_true', help='leave out the optional first-run setup module')
    parser.add_argument('--with-desktop', action='store_true', help='also include the desktop app (default: Android and iOS)')
    args = parser.parse_args()
    try:
        result = create(args.destination, args.name, args.package, onboarding=not args.without_onboarding, desktop=args.with_desktop)
    except ValueError as error:
        parser.error(str(error))
    print(f'Created {result}\nSet ANDROID_HOME or local.properties, then run ./scripts/verify.sh')
