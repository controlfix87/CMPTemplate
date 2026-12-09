import importlib.util
import tempfile
import unittest
from pathlib import Path

def load(name):
    spec = importlib.util.spec_from_file_location(name, Path(__file__).resolve().parents[1] / f'{name}.py')
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module

class TemplateToolsTest(unittest.TestCase):
    def test_nested_platform_leak_fails(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            path = root / 'common/feature/foo/domain/src/commonMain/kotlin/Bad.kt'
            path.parent.mkdir(parents=True)
            path.write_text('import java.time.Instant\n')
            self.assertEqual(1, len(load('check_project').purity(root)))
            path.write_text('import kotlinx.datetime.LocalDate\n')
            self.assertEqual([], load('check_project').purity(root))

    def test_nested_android_only_androidx_leak_fails(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            path = root / 'common/feature/foo/data/src/commonMain/kotlin/Bad.kt'
            path.parent.mkdir(parents=True)
            path.write_text('import androidx.work.WorkManager\n')
            self.assertEqual(1, len(load('check_project').purity(root)))
            path.write_text('import androidx.lifecycle.ViewModel\nimport androidx.navigation3.runtime.NavKey\nimport androidx.savedstate.SavedState\nimport androidx.datastore.core.DataStore\n')
            self.assertEqual([], load('check_project').purity(root))

    def test_nested_direct_dispatchers_import_fails_outside_dispatcher_provider(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            bad = root / 'common/core/foo/src/commonMain/kotlin/Bad.kt'
            bad.parent.mkdir(parents=True)
            bad.write_text('import kotlinx.coroutines.Dispatchers\n')
            self.assertEqual(1, len(load('check_project').purity(root)))

            allowed = root / 'common/core/common/src/commonMain/kotlin/DispatcherProvider.kt'
            allowed.parent.mkdir(parents=True, exist_ok=True)
            allowed.write_text('import kotlinx.coroutines.Dispatchers\n')
            self.assertEqual(1, len(load('check_project').purity(root)))

            test_file = root / 'common/feature/foo/src/commonTest/kotlin/FooTest.kt'
            test_file.parent.mkdir(parents=True)
            test_file.write_text('import kotlinx.coroutines.Dispatchers\n')
            bad.unlink()
            self.assertEqual([], load('check_project').purity(root))

    def test_generator_renames_and_excludes_machine_files(self):
        with tempfile.TemporaryDirectory() as temp:
            module = load('new_project')
            result = module.create(Path(temp) / 'app', 'TestNotes', 'org.example.notes')
            self.assertTrue((result / 'androidApp/src/main/kotlin/org/example/notes/app/TestNotesApplication.kt').exists())
            self.assertFalse((result / 'local.properties').exists())
            self.assertFalse((result / '.git').exists())
            self.assertFalse((result / 'androidApp/build').exists())
            self.assertTrue((result / 'docs/ALIGNMENT_HANDOFF.md').is_file())
            self.assertFalse((result / 'docs/TEMPLATE_AUDIT.md').exists())
            self.assertFalse((result / 'docs/plans').exists())
            self.assertIn('org.example.notes.app', (result / 'androidApp/build.gradle.kts').read_text())
            self.assertEqual([], load('check_project').check(result))
            with self.assertRaises(ValueError):
                module.create(result, 'TestNotes', 'org.example.notes')

    def test_generator_keeps_shared_modules_and_apple_paths(self):
        with tempfile.TemporaryDirectory() as temp:
            root = load('new_project').create(Path(temp) / 'app', 'TestNotes', 'org.example.notes')
            for module in ('core/model', 'core/common', 'core/designsystem', 'core/network', 'feature/example', 'sharedApp'):
                self.assertTrue((root / 'common' / module / 'build.gradle.kts').is_file())
            self.assertTrue((root / 'common/feature/example/src/commonMain/kotlin/org/example/notes/feature/example/domain/ExampleRepository.kt').is_file())
            workflow = (root / '.github/workflows/ci.yml').read_text()
            self.assertIn(':common:sharedApp:linkDebugFrameworkIosSimulatorArm64', workflow)
            self.assertIn('common/sharedApp/build/bin/', workflow)
            self.assertIn('-derivedDataPath iosApp/build', workflow)
            self.assertIn(':common:sharedApp:embedAndSignAppleFrameworkForXcode', (root / 'iosApp/project.yml').read_text())

    def test_nested_module_boundaries_for_direct_and_type_safe_dependencies(self):
        with tempfile.TemporaryDirectory() as temp:
            root = load('new_project').create(Path(temp) / 'app', 'TestNotes', 'org.example.notes')
            checker = load('check_project')
            cases = (
                ('core/model', 'implementation(project(":common:feature:example"))', 'core cannot'),
                ('core/model', 'implementation(projects.common.feature.example)', 'core cannot'),
                ('core/model', 'implementation(projects.common.sharedApp)', 'core cannot'),
                ('core/model', 'implementation(projects.common.core.network)', 'pure core cannot'),
                ('core/common', 'implementation(project(":common:core:designsystem"))', 'pure core cannot'),
                ('feature/example', 'implementation(project(":common:feature:other"))', 'cross-feature'),
                ('feature/example', 'implementation(projects.common.feature.other)', 'cross-feature'),
                ('feature/example', 'implementation(projects.common.sharedApp)', 'feature cannot'),
            )
            for module, dependency, message in cases:
                with self.subTest(dependency=dependency):
                    path = root / 'common' / module / 'build.gradle.kts'
                    original = path.read_text()
                    path.write_text(original + '\n' + dependency)
                    self.assertTrue(any(message in error for error in checker.check(root)))
                    path.write_text(original)
            self.assertEqual([], checker.check(root))

    def test_domain_data_ui_and_pure_core_import_direction(self):
        checker = load('check_project')
        cases = (
            ('feature.example.domain', 'io.ktor.client.HttpClient'),
            ('feature.example.domain', 'org.koin.core.Koin'),
            ('feature.example.domain', 'com.acme.core.designsystem.Theme'),
            ('feature.example.domain', 'com.acme.core.network.HttpClientFactory'),
            ('feature.example.domain', 'com.acme.feature.example.data.RepositoryImpl'),
            ('feature.example.data', 'com.acme.feature.example.ui.ExampleState'),
            ('feature.example.ui', 'com.acme.feature.example.data.RepositoryImpl'),
            ('feature.example.ui', 'com.acme.feature.other.domain.OtherRepository'),
            ('core.model', 'com.acme.core.network.HttpClientFactory'),
        )
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            path = root / 'common/feature/example/src/commonMain/kotlin/Subject.kt'
            path.parent.mkdir(parents=True)
            for package, target in cases:
                with self.subTest(package=package, target=target):
                    path.write_text(f'package com.acme.{package}\nimport {target}\n')
                    self.assertEqual(1, len(checker.layer_imports(root)))
            path.write_text('package com.acme.feature.example.ui\nimport com.acme.feature.example.domain.ExampleRepository\nimport org.vendor.data.PublicApi\n')
            self.assertEqual([], checker.layer_imports(root))

    def test_generator_rejects_unsafe_names(self):
        module = load('new_project')
        for name, package in [('bad/name', 'com.example'), ('Notes', 'com.class'), ('Notes', 'not-a-package'), ('Notes', 'com.int')]:
            with tempfile.TemporaryDirectory() as temp, self.assertRaises(ValueError):
                module.create(Path(temp) / 'app', name, package)

    def test_weakened_release_hardening_fails(self):
        checker = load('check_project')
        with tempfile.TemporaryDirectory() as temp:
            root = load('new_project').create(Path(temp) / 'app', 'TestNotes')
            self.assertEqual([], checker.hardening(root))
            manifest = root / 'androidApp/src/main/AndroidManifest.xml'
            original = manifest.read_text()
            for old, new in (('android:allowBackup="false"', 'android:allowBackup="true"'),
                             ('android:usesCleartextTraffic="false"', 'android:usesCleartextTraffic="true"'),
                             ('</application>', '<receiver android:name=".Open" android:exported="true" /></application>'),
                             ('"firebase_analytics_collection_enabled" android:value="false"', '"firebase_analytics_collection_enabled" android:value="true"')):
                with self.subTest(change=new):
                    manifest.write_text(original.replace(old, new))
                    self.assertEqual(1, len(checker.hardening(root)))
            manifest.write_text(original)
            gradle = root / 'androidApp/build.gradle.kts'
            build = gradle.read_text()
            for old, new in (('isMinifyEnabled = true', 'isMinifyEnabled = false'),
                             ('"PLAY_ONLY", "$playOnly"', '"PLAY_ONLY", "false"'),
                             ('check(!refuse) { "Release without', 'check(true) { "Release without')):
                with self.subTest(change=new):
                    gradle.write_text(build.replace(old, new))
                    self.assertEqual(1, len(checker.hardening(root)))

    def test_missing_required_locale_fails(self):
        # A language listed in AppLocale with no values-<code>/strings.xml does not fail the build
        # on its own -- Compose Resources silently falls back to values/ -- so a deleted directory
        # ships as English text under, say, an RTL layout. It has to be caught here.
        module = load('check_project')
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            base = root / 'common/core/designsystem/src/commonMain/composeResources'
            body = '<resources><string name="a">x</string></resources>'
            for folder in ('values', *(f'values-{code}' for code in module.REQUIRED_LOCALES)):
                (base / folder).mkdir(parents=True)
                (base / folder / 'strings.xml').write_text(body)
            (root / 'androidApp/src/main').mkdir(parents=True)
            (root / 'androidApp/src/main/AndroidManifest.xml').write_text('<manifest><application /></manifest>')

            self.assertEqual([], module.check(root))

            (base / f'values-{module.REQUIRED_LOCALES[0]}/strings.xml').unlink()
            self.assertEqual(1, len(module.check(root)))

    def test_every_module_and_ios_need_every_language(self):
        module = load('check_project')
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            def write(relative, text):
                (root / relative).parent.mkdir(parents=True, exist_ok=True)
                (root / relative).write_text(text)
            def strings(base, code, body='<string name="a">%1$s</string>'):
                write(f'{base}/values{code}/strings.xml', f'<resources>{body}</resources>')
            shared = 'common/core/designsystem/src/commonMain/composeResources'
            for code in ('', *(f'-{c}' for c in module.REQUIRED_LOCALES)):
                strings(shared, code)
            wear = 'wearApp/src/main/res'
            strings(wear, '', '<string name="a">%1$s</string><string name="n" translatable="false">App</string>')
            for code in ('-iw', '-ru', '-fr', '-am'):
                strings(wear, code)
            write(f'{wear}/values-night/colors.xml', '<resources><color name="c">#000000</color></resources>')
            write('iosApp/project.yml', '        CFBundleLocalizations: [en, he, ru, fr, am]\n')

            errors = module.localization(root)
            self.assertEqual(2, len(errors), errors)
            self.assertIn('missing values-es', errors[0])
            self.assertIn('missing es', errors[1])

            strings(wear, '-es', '<string name="a">x</string>')
            write('iosApp/project.yml', '        CFBundleLocalizations: [en, he, ru, fr, es, am]\n')
            errors = module.localization(root)
            self.assertEqual(1, len(errors), errors)
            self.assertIn('placeholders differ for a', errors[0])

    def test_generator_supports_package_nested_under_template_package(self):
        module = load('new_project')
        with tempfile.TemporaryDirectory() as temp:
            result = module.create(Path(temp) / 'app', 'NestedNotes', 'net.controlfix.cmptemplate.notes')
            self.assertTrue((result / 'androidApp/src/main/kotlin/net/controlfix/cmptemplate/notes/app/NestedNotesApplication.kt').exists())

    def test_generator_defaults_to_a_controlfix_package(self):
        with tempfile.TemporaryDirectory() as temp:
            result = load('new_project').create(Path(temp) / 'app', 'TestNotes')
            self.assertTrue((result / 'androidApp/src/main/kotlin/net/controlfix/testnotes/app/TestNotesApplication.kt').exists())
            self.assertIn('applicationId = "net.controlfix.testnotes"', (result / 'androidApp/build.gradle.kts').read_text())
            self.assertIn('PRODUCT_BUNDLE_IDENTIFIER: net.controlfix.testnotes\n', (result / 'iosApp/project.yml').read_text())
            self.assertEqual([], [p for p in result.rglob('cmptemplate')])
            self.assertEqual([], load('check_project').check(result))

    def test_generator_copies_the_shared_modules_under_common(self):
        # Regression: the allowlist once named core/feature/sharedApp at the root, so generated
        # projects had no shared module at all.
        with tempfile.TemporaryDirectory() as temp:
            result = load('new_project').create(Path(temp) / 'app', 'TestNotes', 'org.example.notes')
            for module in ('common/core/designsystem', 'common/feature/about', 'common/feature/onboarding', 'common/sharedApp'):
                self.assertTrue((result / module / 'build.gradle.kts').exists(), module)
            app = (result / 'common/sharedApp/src/commonMain/kotlin/org/example/notes/app/App.kt').read_text()
            self.assertIn('OnboardingRoute', app)
            self.assertNotIn('cmptemplate', app.lower())

    def test_generator_without_onboarding_removes_module_and_wiring(self):
        with tempfile.TemporaryDirectory() as temp:
            result = load('new_project').create(Path(temp) / 'app', 'TestNotes', 'org.example.notes', onboarding=False)
            self.assertFalse((result / 'common/feature/onboarding').exists())
            for path in result.rglob('*.kt*'):
                text = path.read_text()
                self.assertNotIn('feature.onboarding', text, path)
                self.assertNotIn('[onboarding]', text, path)
                self.assertNotIn(':common:feature:onboarding', text, path)
                # Nothing may still name a class of the removed module (tests that would not compile).
                self.assertNotRegex(text, r'\bOnboarding(Screen|State|Step|ViewModel|Action)\b|\bFeatureTour\(', str(path))
            app = (result / 'common/sharedApp/src/commonMain/kotlin/org/example/notes/app/App.kt').read_text()
            self.assertIn('val start = Home', app)
            self.assertIn('onRunSetupAgain = null,', app)
            self.assertEqual([], load('check_project').check(result))

    def test_generator_makes_android_and_ios_by_default(self):
        with tempfile.TemporaryDirectory() as temp:
            result = load('new_project').create(Path(temp) / 'app', 'TestNotes', 'org.example.notes')
            self.assertTrue((result / 'androidApp').is_dir())
            self.assertTrue((result / 'iosApp').is_dir())
            self.assertFalse((result / 'desktopApp').exists())
            for relative in ('settings.gradle.kts', 'scripts/verify.sh', '.github/workflows/ci.yml', 'TASKS.md'):
                path = result / relative
                if path.exists():
                    self.assertNotIn(':desktopApp', path.read_text(), relative)
            self.assertEqual([], load('check_project').check(result))

    def test_generator_adds_the_desktop_app_on_request(self):
        with tempfile.TemporaryDirectory() as temp:
            result = load('new_project').create(Path(temp) / 'app', 'TestNotes', 'org.example.notes', desktop=True)
            self.assertTrue((result / 'desktopApp/build.gradle.kts').exists())
            self.assertIn('":desktopApp"', (result / 'settings.gradle.kts').read_text())

    def test_feature_cannot_depend_on_another_feature_under_common(self):
        module = load('check_project')
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            base = root / 'common/core/designsystem/src/commonMain/composeResources'
            for folder in ('values', *(f'values-{code}' for code in module.REQUIRED_LOCALES)):
                (base / folder).mkdir(parents=True)
                (base / folder / 'strings.xml').write_text('<resources><string name="a">x</string></resources>')
            (root / 'androidApp/src/main').mkdir(parents=True)
            (root / 'androidApp/src/main/AndroidManifest.xml').write_text('<manifest><application /></manifest>')
            feature = root / 'common/feature/one/build.gradle.kts'
            feature.parent.mkdir(parents=True)
            feature.write_text('dependencies { implementation(project(":common:feature:two")) }')
            core = root / 'common/core/model/build.gradle.kts'
            core.parent.mkdir(parents=True)
            core.write_text('dependencies { implementation(projects.common.feature.one) }')
            self.assertEqual(2, len(module.check(root)))
