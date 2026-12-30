"""验证架构不变量棘轮守卫的正例、反例、新增阻断与过期基线收紧提醒。"""
import json
from pathlib import Path
import subprocess
import tempfile
import unittest

SCRIPT = Path(__file__).with_name('check-architecture-invariants.py')
EMPTY_RATCHET = {
    'no_teak_loading_stub': {},
    'no_unsigned_player_v2': {},
    'no_busy_swallowed_dialog_dismiss': {},
    'no_duplicate_https_normalize': {},
    'no_live_disc_policy_bypass': {},
    'no_production_println': {},
    'no_bili_api_stdlib_run_catching': {},
}


class ArchitectureInvariantsTest(unittest.TestCase):
    def run_check(self, files, ratchet=None):
        with tempfile.TemporaryDirectory(prefix='bdfun-arch-inv-') as directory:
            root = Path(directory)
            for rel, content in files.items():
                target = root / rel
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_text(content, encoding='utf-8')
            ratchet_path = root / 'config' / 'architecture-ratchet.json'
            ratchet_path.parent.mkdir(parents=True, exist_ok=True)
            ratchet_path.write_text(json.dumps(ratchet or EMPTY_RATCHET), encoding='utf-8')
            return subprocess.run(
                ['python3', str(SCRIPT), '--root', str(root), '--ratchet', str(ratchet_path)],
                capture_output=True,
                text=True,
            )

    def test_clean_sources_pass(self):
        result = self.run_check({
            'app/src/main/kotlin/Ok.kt': '// println("x")\nval p = "/x/player/wbi/v2"\n',
            'app/src/main/kotlin/com/aritxonly/bdfun/ui/TeakLoading.kt': 'fun TeakLoading() {}\n',
            'core/common/src/main/kotlin/com/aritxonly/bdfun/core/common/BiliImageUrl.kt':
                'fun f(u: String) = if (u.startsWith("//")) "https:$u" else u\n',
        })
        self.assertEqual(result.returncode, 0, result.stdout + result.stderr)

    def test_teak_loading_stub_rejected_and_ratchet_enforced(self):
        rel = 'app/src/main/kotlin/Screen.kt'
        result = self.run_check({rel: '@Composable fun A() { TeakLoading() }\n'})
        self.assertNotEqual(result.returncode, 0)
        self.assertIn('no_teak_loading_stub', result.stdout)

        allowed = {**EMPTY_RATCHET, 'no_teak_loading_stub': {rel: 1}}
        self.assertEqual(self.run_check({rel: 'fun A() { TeakLoading() }\n'}, allowed).returncode, 0)

        tighten = self.run_check({rel: 'fun A() {}\n'}, allowed)
        self.assertNotEqual(tighten.returncode, 0)
        self.assertIn('收紧', tighten.stdout)

    def test_unsigned_player_v2_rejected_and_comment_ignored(self):
        rel = 'infra/bili/src/main/kotlin/Api.kt'
        bad = self.run_check({rel: 'val path = "/x/player/v2"\n'})
        self.assertNotEqual(bad.returncode, 0)
        self.assertIn('no_unsigned_player_v2', bad.stdout)

        ok = self.run_check({rel: '// /x/player/v2\nval path = "/x/player/wbi/v2"\n'})
        self.assertEqual(ok.returncode, 0, ok.stdout + ok.stderr)

    def test_busy_swallowed_dialog_dismiss_rejected(self):
        rel = 'app/src/main/kotlin/Dlg.kt'
        bad_source = '''
fun Dlg(busy: Boolean, onDismiss: () -> Unit) {
    HyperAlertDialog(
        show = true,
        onDismissRequest = {
            if (!busy) onDismiss()
        },
    )
}
'''
        bad = self.run_check({rel: bad_source})
        self.assertNotEqual(bad.returncode, 0)
        self.assertIn('no_busy_swallowed_dialog_dismiss', bad.stdout)

        ok_native = self.run_check({
            rel: 'fun Dlg(e: Boolean, onDismiss: () -> Unit) { Dialog(onDismissRequest = { if (!e) onDismiss() }) }\n'
        })
        self.assertEqual(ok_native.returncode, 0, ok_native.stdout + ok_native.stderr)

    def test_duplicate_https_normalize_rejected(self):
        rel = 'infra/bili/src/main/kotlin/Mapper.kt'
        for expr in ('u.startsWith("//")', 'u.removePrefix("http://")', 'u.substring("http://".length)'):
            res = self.run_check({rel: f'fun f(u: String) = {expr}\n'})
            self.assertNotEqual(res.returncode, 0, expr)
            self.assertIn('no_duplicate_https_normalize', res.stdout)

    def test_live_disc_bypass_and_println_rejected(self):
        rel = 'app/src/main/kotlin/Shell.kt'
        res_disc = self.run_check({rel: 'val show = liveDiscActive || other\n'})
        self.assertNotEqual(res_disc.returncode, 0)
        self.assertIn('no_live_disc_policy_bypass', res_disc.stdout)

        res_print = self.run_check({rel: 'fun f() { println("hi") }\n'})
        self.assertNotEqual(res_print.returncode, 0)
        self.assertIn('no_production_println', res_print.stdout)

    def test_bili_api_stdlib_run_catching_rejected(self):
        rel = 'infra/bili/src/main/kotlin/com/aritxonly/bdfun/infra/bili/SampleApi.kt'
        bad = self.run_check({rel: 'suspend fun load() = runCatching { 1 }\n'})
        self.assertNotEqual(bad.returncode, 0)
        self.assertIn('no_bili_api_stdlib_run_catching', bad.stdout)

        ok = self.run_check({rel: 'suspend fun load() = cancellableCatching { 1 }\n'})
        self.assertEqual(ok.returncode, 0, ok.stdout + ok.stderr)


if __name__ == '__main__':
    unittest.main()
