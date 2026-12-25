import importlib.util
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

spec = importlib.util.spec_from_file_location('agent', 'tools/release-notes-agent.py')
agent = importlib.util.module_from_spec(spec)
spec.loader.exec_module(agent)

class ReleaseNotesTest(unittest.TestCase):
    def test_manual_notes_never_call_api(self):
        with patch.dict(os.environ, {'RELEASE_NOTES': '- 新增 唱片控件'}, clear=True), patch.object(agent, 'git') as git:
            self.assertEqual('- 新增 唱片控件', agent.generate())
            git.assert_not_called()

    def test_missing_key_fails_explicitly(self):
        with patch.dict(os.environ, {'GENERATE_NOTES': 'true'}, clear=True), patch.object(agent, 'git', side_effect=['vpreview-5.0', '新增 更新检查']):
            with self.assertRaisesRegex(SystemExit, 'DEEPSEEK_API_KEY'):
                agent.generate()

    def test_empty_changes_are_not_invented(self):
        with patch.dict(os.environ, {'GENERATE_NOTES': 'true'}, clear=True), patch.object(agent, 'git', side_effect=['vpreview-5.0', '']):
            with self.assertRaisesRegex(SystemExit, '没有提交'):
                agent.generate()

    def test_reads_matching_section_from_changelog_with_optional_date(self):
        with tempfile.TemporaryDirectory() as tmp:
            changelog = Path(tmp) / 'CHANGELOG.md'
            changelog.write_text(
                '# 更新日志\n\n## Unreleased\n\n- 新增 未归档项\n\n## 2.0.0 (2026-12-21)\n\n- 新增 澎湃 OS 4 适配\n- 优化 播放器体验\n\n## 1.2.6\n\n- 修复 旧问题\n',
                encoding='utf-8',
            )
            with patch.dict(os.environ, {'RELEASE_VERSION': '2.0.0'}, clear=True), patch.object(agent, 'git') as git:
                self.assertEqual('- 新增 澎湃 OS 4 适配\n- 优化 播放器体验', agent.generate(changelog))
                git.assert_not_called()

    def test_manual_notes_override_changelog_section(self):
        with tempfile.TemporaryDirectory() as tmp:
            changelog = Path(tmp) / 'CHANGELOG.md'
            changelog.write_text('# 更新日志\n\n## 2.0.0\n\n- 新增 自动读取项\n', encoding='utf-8')
            with patch.dict(
                os.environ,
                {'RELEASE_VERSION': '2.0.0', 'RELEASE_NOTES': '- 新增 手动覆盖项'},
                clear=True,
            ), patch.object(agent, 'git') as git:
                self.assertEqual('- 新增 手动覆盖项', agent.generate(changelog))
                git.assert_not_called()

    def test_missing_changelog_version_falls_back_to_ai_or_explicit_error(self):
        with tempfile.TemporaryDirectory() as tmp:
            changelog = Path(tmp) / 'CHANGELOG.md'
            changelog.write_text('# 更新日志\n\n## 2.0.0\n\n- 新增 已有项\n', encoding='utf-8')
            with patch.dict(os.environ, {'RELEASE_VERSION': '2.0.1'}, clear=True), patch.object(
                agent, 'git', side_effect=['v2.0.0', '新增 提交']
            ):
                with self.assertRaisesRegex(SystemExit, 'CHANGELOG.md'):
                    agent.generate(changelog)

    def test_current_tag_is_excluded_when_finding_previous_tag(self):
        calls = []

        def fake_git(*args):
            calls.append(args)
            if args[0] == 'tag':
                return 'v2.0.1\nv2.0.0'
            return ''

        with patch.dict(
            os.environ,
            {'RELEASE_VERSION': '2.0.1', 'GENERATE_NOTES': 'true', 'DEEPSEEK_API_KEY': 'test'},
            clear=True,
        ), patch.object(agent, 'git', side_effect=fake_git):
            with self.assertRaisesRegex(SystemExit, '没有提交'):
                agent.generate(Path('/nonexistent/CHANGELOG.md'))
        self.assertEqual(('log', '--no-merges', '--format=%h %s%n%b', 'v2.0.0..HEAD'), calls[1])

    def test_auto_generate_if_key_without_key_requests_changelog(self):
        with patch.dict(
            os.environ,
            {'RELEASE_VERSION': '2.0.1', 'AUTO_GENERATE_IF_KEY': 'true'},
            clear=True,
        ), patch.object(agent, 'git', side_effect=['v2.0.1\nv2.0.0', '新增 提交']):
            with self.assertRaisesRegex(SystemExit, 'CHANGELOG.md'):
                agent.generate(Path('/nonexistent/CHANGELOG.md'))

if __name__ == '__main__':
    unittest.main()
