"""验证 tools/git-hooks/pre-commit 与 pre-push 的核心拦截规则。"""
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest

HOOKS_DIR = Path(__file__).with_name('git-hooks')
PRE_COMMIT = HOOKS_DIR / 'pre-commit'
PRE_PUSH = HOOKS_DIR / 'pre-push'


class GitHooksTest(unittest.TestCase):
    def test_pre_push_blocks_origin_and_upstream_url(self):
        cases = [
            ('origin', 'https://example.com/repo.git'),
            ('upstream', 'https://github.com/QxTeak/bdFun.git'),
            ('mirror', 'git@github.com:QxTeak/bdFun.git'),
        ]
        for name, url in cases:
            result = subprocess.run(
                ['bash', str(PRE_PUSH), name, url],
                capture_output=True,
                text=True,
            )
            self.assertNotEqual(result.returncode, 0, f'{name} {url}')
            self.assertIn('hyper', result.stderr)

    def test_pre_push_allows_hyper_remote(self):
        result = subprocess.run(
            ['bash', str(PRE_PUSH), 'hyper', 'git@github.com:macisi/hyper-bdfun.git'],
            capture_output=True,
            text=True,
        )
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)

    def _init_temp_repo(self, root: Path):
        subprocess.run(['git', 'init', '-q'], cwd=root, check=True)
        tools = root / 'tools'
        hooks = tools / 'git-hooks'
        hooks.mkdir(parents=True)
        shutil.copy2(PRE_COMMIT, hooks / 'pre-commit')
        (tools / 'check-layering.py').write_text('raise SystemExit(0)\n', encoding='utf-8')
        (tools / 'check-architecture-invariants.py').write_text('raise SystemExit(0)\n', encoding='utf-8')

    def test_pre_commit_blocks_keystore_secret(self):
        with tempfile.TemporaryDirectory(prefix='bdfun-hook-') as tmp:
            root = Path(tmp)
            self._init_temp_repo(root)
            (root / 'keystore.properties').write_text('dummy=1\n', encoding='utf-8')
            subprocess.run(['git', 'add', 'keystore.properties'], cwd=root, check=True)
            result = subprocess.run(['bash', 'tools/git-hooks/pre-commit'], cwd=root, capture_output=True, text=True)
            self.assertNotEqual(result.returncode, 0)
            self.assertIn('keystore.properties', result.stderr)

    def test_pre_commit_blocks_bloated_agents_doc(self):
        with tempfile.TemporaryDirectory(prefix='bdfun-hook-') as tmp:
            root = Path(tmp)
            self._init_temp_repo(root)
            (root / 'AGENTS.md').write_text('line\n' * 71, encoding='utf-8')
            result = subprocess.run(['bash', 'tools/git-hooks/pre-commit'], cwd=root, capture_output=True, text=True)
            self.assertNotEqual(result.returncode, 0)
            self.assertIn('AGENTS.md', result.stderr)

    def test_pre_commit_passes_for_clean_temp_repo(self):
        with tempfile.TemporaryDirectory(prefix='bdfun-hook-') as tmp:
            root = Path(tmp)
            self._init_temp_repo(root)
            (root / 'AGENTS.md').write_text('line\n' * 20, encoding='utf-8')
            (root / 'docs').mkdir()
            (root / 'docs' / 'ARCHITECTURE.md').write_text('line\n' * 20, encoding='utf-8')
            result = subprocess.run(['bash', 'tools/git-hooks/pre-commit'], cwd=root, capture_output=True, text=True)
            self.assertEqual(result.returncode, 0, result.stdout + result.stderr)


if __name__ == '__main__':
    unittest.main()
