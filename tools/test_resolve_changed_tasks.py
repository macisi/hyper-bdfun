"""验证 tools/resolve-changed-tasks.py 的模块任务映射、去重与额外校验触发。"""
import importlib.util
from pathlib import Path
import unittest

_PATH = Path(__file__).with_name('resolve-changed-tasks.py')
_spec = importlib.util.spec_from_file_location('resolve_changed_tasks', _PATH)
_mod = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(_mod)


class ResolveChangedTasksTest(unittest.TestCase):
    def test_single_module_mappings(self):
        self.assertEqual(
            _mod.resolve_gradle_tasks(['infra/bili/src/main/kotlin/Foo.kt']),
            [':infra:bili:testDebugUnitTest'],
        )
        self.assertEqual(
            _mod.resolve_gradle_tasks(['core/domain/src/main/kotlin/Bar.kt']),
            [':core:domain:test'],
        )
        self.assertEqual(
            _mod.resolve_gradle_tasks(['infra/testing/src/main/kotlin/MemorySharedPreferences.kt']),
            [':infra:testing:testDebugUnitTest', ':infra:bili:testDebugUnitTest', ':infra:storage:testDebugUnitTest'],
        )
        self.assertEqual(
            _mod.resolve_gradle_tasks([
                'ui-kit/lucide/src/main/kotlin/Icons.kt',
                'ui-kit/adapter/src/main/kotlin/ThemeMode.kt',
                'ui-kit/components/src/main/kotlin/Glass.kt',
                'ui-kit/theme-hyper/src/main/kotlin/HyperAdapter.kt',
                'ui-kit/teakui/src/main/kotlin/TeakUITheme.kt',
            ]),
            [
                ':ui-kit:lucide:testDebugUnitTest',
                ':ui-kit:adapter:testDebugUnitTest',
                ':ui-kit:components:testDebugUnitTest',
                ':ui-kit:theme-hyper:testDebugUnitTest',
                ':ui-kit:teakui:testDebugUnitTest',
            ],
        )

    def test_multi_module_deduplication_and_model_fanout(self):
        paths = [
            './core/model/src/main/kotlin/A.kt',
            'core/domain/src/main/kotlin/B.kt',
            'app/src/main/kotlin/C.kt',
            'infra/playback/src/main/kotlin/D.kt',
        ]
        self.assertEqual(
            _mod.resolve_gradle_tasks(paths),
            [
                ':core:domain:test',
                ':core:application:test',
                ':app:testDebugUnitTest',
                ':infra:playback:testDebugUnitTest',
            ],
        )

    def test_docs_only_returns_empty_gradle_tasks(self):
        self.assertEqual(
            _mod.resolve_gradle_tasks(['AGENTS.md', 'docs/ARCHITECTURE.md', 'docs/archive/OLD.md']),
            [],
        )

    def test_extra_checks_triggered_for_settings_and_release_tools(self):
        self.assertEqual(
            _mod.resolve_extra_checks([
                'app/src/main/assets/settings-index.json',
                'docs/settings-organizer/catalog.js',
                'tools/release-notes-agent.py',
                'tools/check-16kb-alignment.py',
            ]),
            ['settings-organizer', 'release-notes', '16kb'],
        )


if __name__ == '__main__':
    unittest.main()
