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
    'no_static_window_weak_map': {},
    'main_activity_single_top': {},
    'no_platform_media_session': {},
    'no_surface_view_graphics_layer_record': {},
    'no_header_unaware_cards_paging': {},
    'no_scattered_request_hand_off': {},
    'no_bili_http_path_in_domain': {},
    'no_scattered_requested_orientation': {},
    'no_scattered_playback_insets_write': {},
    'no_scattered_window_vrr_write': {},
    'no_scattered_window_hdr_write': {},
    'no_scattered_surface_frame_rate': {},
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

    def test_static_window_weak_map_and_platform_media_session_rejected(self):
        rel = 'app/src/main/kotlin/Sample.kt'
        bad_map = self.run_check({rel: 'val leases = WeakHashMap<Window, String>()\n'})
        self.assertNotEqual(bad_map.returncode, 0)
        self.assertIn('no_static_window_weak_map', bad_map.stdout)

        bad_activity_map = self.run_check({rel: 'val m = WeakHashMap<Activity, Int>()\n'})
        self.assertNotEqual(bad_activity_map.returncode, 0)
        self.assertIn('no_static_window_weak_map', bad_activity_map.stdout)

        bad_session = self.run_check({rel: 'import android.media.session.MediaSession\n'})
        self.assertNotEqual(bad_session.returncode, 0)
        self.assertIn('no_platform_media_session', bad_session.stdout)

        ok_comment = self.run_check({rel: '// android.media.session.MediaSession\nval m = WeakHashMap<String, Int>()\n'})
        self.assertEqual(ok_comment.returncode, 0, ok_comment.stdout + ok_comment.stderr)

    def test_surface_view_graphics_layer_and_cards_paging_rejected(self):
        video_rel = 'feature/video/src/main/kotlin/Slot.kt'
        bad_layer = self.run_check({video_rel: '@Composable fun A() { val l = rememberGraphicsLayer() }\n'})
        self.assertNotEqual(bad_layer.returncode, 0)
        self.assertIn('no_surface_view_graphics_layer_record', bad_layer.stdout)

        other_rel = 'app/src/main/kotlin/Card.kt'
        ok_other = self.run_check({other_rel: '@Composable fun A() { val l = rememberGraphicsLayer() }\n'})
        self.assertEqual(ok_other.returncode, 0, ok_other.stdout + ok_other.stderr)

        bad_paging = self.run_check({other_rel: 'val more = last >= state.cards.size - 2\n'})
        self.assertNotEqual(bad_paging.returncode, 0)
        self.assertIn('no_header_unaware_cards_paging', bad_paging.stdout)

        ok_paging = self.run_check({other_rel: 'val more = last >= total - 3\n'})
        self.assertEqual(ok_paging.returncode, 0, ok_paging.stdout + ok_paging.stderr)

    def test_main_activity_single_top_enforced(self):
        manifest = 'app/src/main/AndroidManifest.xml'
        main_kt = 'app/src/main/kotlin/com/aritxonly/bdfun/MainActivity.kt'
        valid_main_kt = 'class MainActivity { fun f() { resolveMainEntryAction(true, false, false, false, false, false) } }\n'

        missing_mode = self.run_check({
            manifest: '<manifest><application><activity android:name=".MainActivity" android:exported="true" /></application></manifest>\n',
            main_kt: valid_main_kt,
        })
        self.assertNotEqual(missing_mode.returncode, 0)
        self.assertIn('main_activity_single_top', missing_mode.stdout)

        single_task = self.run_check({
            manifest: '<manifest><application><activity android:name=".MainActivity" android:launchMode="singleTask" /></application></manifest>\n',
            main_kt: valid_main_kt,
        })
        self.assertNotEqual(single_task.returncode, 0)
        self.assertIn('main_activity_single_top', single_task.stdout)

        missing_guard = self.run_check({
            manifest: '<manifest><application><activity android:name=".MainActivity" android:launchMode="singleTop" /></application></manifest>\n',
            main_kt: 'class MainActivity {}\n',
        })
        self.assertNotEqual(missing_guard.returncode, 0)
        self.assertIn('main_activity_single_top', missing_guard.stdout)

        ok = self.run_check({
            manifest: '<manifest><application><activity android:name=".MainActivity" android:launchMode="singleTop" /></application></manifest>\n',
            main_kt: valid_main_kt,
        })
        self.assertEqual(ok.returncode, 0, ok.stdout + ok.stderr)

    def test_scattered_request_hand_off_rejected(self):
        bad_rel = 'feature/video/src/main/kotlin/Leave.kt'
        for expr in ('host.requestHandOff()', 'requestHandOff()', 'val ref = host::requestHandOff'):
            bad = self.run_check({bad_rel: f'fun leave() {{ {expr} }}\n'})
            self.assertNotEqual(bad.returncode, 0, expr)
            self.assertIn('no_scattered_request_hand_off', bad.stdout)

        ok_comment = self.run_check({bad_rel: '// host.requestHandOff()\nfun leave() {}\n'})
        self.assertEqual(ok_comment.returncode, 0, ok_comment.stdout + ok_comment.stderr)

        owner_rel = 'core/application/src/main/kotlin/com/aritxonly/bdfun/core/application/PlayerPageLifecycle.kt'
        ok_owner = self.run_check({owner_rel: 'fun exit() { background.requestHandOff() }\n'})
        self.assertEqual(ok_owner.returncode, 0, ok_owner.stdout + ok_owner.stderr)

    def test_bili_http_path_in_domain_rejected(self):
        domain_rel = 'core/domain/src/main/kotlin/com/aritxonly/bdfun/core/domain/Sample.kt'
        for path_literal in ('"/x/web-interface/view"', '"/pgc/player/web/playurl"', '"/xlive/room/v1/init"'):
            bad = self.run_check({domain_rel: f'const val PATH = {path_literal}\n'})
            self.assertNotEqual(bad.returncode, 0, path_literal)
            self.assertIn('no_bili_http_path_in_domain', bad.stdout)

        ok_comment = self.run_check({domain_rel: '// "/x/web-interface/view"\ninterface SampleRepo\n'})
        self.assertEqual(ok_comment.returncode, 0, ok_comment.stdout + ok_comment.stderr)

        infra_rel = 'infra/bili/src/main/kotlin/com/aritxonly/bdfun/infra/bili/SampleApi.kt'
        ok_infra = self.run_check({infra_rel: 'const val PATH = "/x/web-interface/view"\n'})
        self.assertEqual(ok_infra.returncode, 0, ok_infra.stdout + ok_infra.stderr)

    def test_scattered_requested_orientation_and_playback_insets_rejected(self):
        bad_ori_rel = 'feature/video/src/main/kotlin/BadOri.kt'
        bad_ori = self.run_check({bad_ori_rel: 'fun lock() { activity.requestedOrientation = 1 }\n'})
        self.assertNotEqual(bad_ori.returncode, 0)
        self.assertIn('no_scattered_requested_orientation', bad_ori.stdout)

        ok_read = self.run_check({bad_ori_rel: 'fun same() = activity.requestedOrientation == 1\n'})
        self.assertEqual(ok_read.returncode, 0, ok_read.stdout + ok_read.stderr)

        owner_ori = 'app/src/main/kotlin/com/aritxonly/bdfun/playback/PlaybackWindowAdapters.kt'
        self.assertEqual(
            self.run_check({owner_ori: 'fun apply() { activity.requestedOrientation = 1 }\n'}).returncode,
            0,
        )

        bad_insets_rel = 'app/src/main/kotlin/com/aritxonly/bdfun/LiveRoomActivity.kt'
        bad_insets = self.run_check({bad_insets_rel: 'fun bars() { WindowCompat.getInsetsController(w, v) }\n'})
        self.assertNotEqual(bad_insets.returncode, 0)
        self.assertIn('no_scattered_playback_insets_write', bad_insets.stdout)

        feature_insets_rel = 'feature/video/src/main/kotlin/BadBars.kt'
        bad_feature_insets = self.run_check({feature_insets_rel: 'fun bars() { WindowCompat.getInsetsController(w, v) }\n'})
        self.assertNotEqual(bad_feature_insets.returncode, 0)
        self.assertIn('no_scattered_playback_insets_write', bad_feature_insets.stdout)

        non_playback_insets = 'app/src/main/kotlin/com/aritxonly/bdfun/SpaceActivity.kt'
        self.assertEqual(
            self.run_check({non_playback_insets: 'fun bars() { WindowCompat.getInsetsController(w, v) }\n'}).returncode,
            0,
        )

    def test_scattered_window_display_and_surface_writes_rejected(self):
        bad_rel = 'app/src/main/kotlin/com/aritxonly/bdfun/ui/SmartRefresh.kt'
        owner_rel = 'app/src/main/kotlin/com/aritxonly/bdfun/ui/WindowDisplayAdapters.kt'

        for expr in (
            'w.decorView.setRequestedFrameRate(60f)',
            'w.setFrameRateBoostOnTouchEnabled(true)',
            'w.setFrameRatePowerSavingsBalanced(true)',
        ):
            bad = self.run_check({bad_rel: f'fun f() {{ {expr} }}\n'})
            self.assertNotEqual(bad.returncode, 0, expr)
            self.assertIn('no_scattered_window_vrr_write', bad.stdout)

        for expr in (
            'w.colorMode = 1',
            'w.setDesiredHdrHeadroom(0f)',
            'val fmt = PixelFormat.RGBA_1010102',
        ):
            bad = self.run_check({bad_rel: f'fun f() {{ {expr} }}\n'})
            self.assertNotEqual(bad.returncode, 0, expr)
            self.assertIn('no_scattered_window_hdr_write', bad.stdout)

        for expr in ('surface.setFrameRate(24f, 1, 1)', 'surface.clearFrameRate()'):
            bad = self.run_check({bad_rel: f'fun f() {{ {expr} }}\n'})
            self.assertNotEqual(bad.returncode, 0, expr)
            self.assertIn('no_scattered_surface_frame_rate', bad.stdout)

        ok_read = self.run_check({bad_rel: 'fun same() = w.colorMode == 1\n'})
        self.assertEqual(ok_read.returncode, 0, ok_read.stdout + ok_read.stderr)

        owner_src = (
            'fun apply() {\n'
            '    w.decorView.setRequestedFrameRate(60f)\n'
            '    w.colorMode = 1\n'
            '    val f = PixelFormat.RGBA_1010102\n'
            '    surface.setFrameRate(24f, 1, 1)\n'
            '}\n'
        )
        self.assertEqual(self.run_check({owner_rel: owner_src}).returncode, 0)

    def test_bare_compose_scroll_state_rejected(self):
        bad_home = 'feature/home/src/main/kotlin/HomeFeedState.kt'
        for expr in ('LazyGridState()', 'LazyListState()', 'LazyStaggeredGridState()'):
            bad = self.run_check({bad_home: f'class Holder {{ val s = {expr} }}\n'})
            self.assertNotEqual(bad.returncode, 0, expr)
            self.assertIn('no_singleton_compose_scroll_state', bad.stdout)

        ok = self.run_check({
            bad_home: '@Composable fun Screen() { val g = rememberLazyGridState(); val s = rememberLazyStaggeredGridState() }\n',
        })
        self.assertEqual(ok.returncode, 0, ok.stdout + ok.stderr)

    def test_runtime_from_video_page_extra_rejected(self):
        bad_rel = 'app/src/main/kotlin/com/aritxonly/bdfun/BadBrowsing.kt'
        for literal in ('"fromVideoPage"', '"rootFromVideoPage"'):
            bad = self.run_check({bad_rel: f'fun f() = intent.getBooleanExtra({literal}, false)\n'})
            self.assertNotEqual(bad.returncode, 0, literal)
            self.assertIn('no_runtime_from_video_page_extra', bad.stdout)

        ok_comment = self.run_check({bad_rel: '// "fromVideoPage" "rootFromVideoPage"\nfun f() = false\n'})
        self.assertEqual(ok_comment.returncode, 0, ok_comment.stdout + ok_comment.stderr)

        codec_rel = 'infra/storage/src/main/kotlin/com/aritxonly/bdfun/infra/storage/RouteJsonCodec.kt'
        ok_codec = self.run_check({codec_rel: 'fun f(v: JSONObject) = v.optBoolean("fromVideoPage")\n'})
        self.assertEqual(ok_codec.returncode, 0, ok_codec.stdout + ok_codec.stderr)


if __name__ == '__main__':
    unittest.main()
