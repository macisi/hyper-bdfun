#!/usr/bin/env python3
"""架构不变量棘轮检查：阻断新增反模式，并强制在债务减少后收紧 config/architecture-ratchet.json。"""
import argparse
import importlib.util
import json
from pathlib import Path
import re

_LAYERING_PATH = Path(__file__).with_name('check-layering.py')
_spec = importlib.util.spec_from_file_location('check_layering', _LAYERING_PATH)
_layering = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(_layering)
code_only = _layering.code_only

SCAN_ROOTS = ('app/src/main', 'feature', 'infra', 'core')
SKIP_PARTS = {'build', 'test', 'androidTest'}
HTTPS_OWNER = 'core/common/src/main/kotlin/com/aritxonly/bdfun/core/common/BiliImageUrl.kt'
TEAK_LOADING_DEF = 'app/src/main/kotlin/com/aritxonly/bdfun/ui/TeakLoading.kt'
HAND_OFF_OWNERS = {
    'core/application/src/main/kotlin/com/aritxonly/bdfun/core/application/PlayerPageLifecycle.kt',
    'core/application/src/main/kotlin/com/aritxonly/bdfun/core/application/PlayerPageLifecyclePorts.kt',
    'core/application/src/main/kotlin/com/aritxonly/bdfun/core/application/PlaybackSessionStateHolder.kt',
    'infra/playback/src/main/kotlin/com/aritxonly/bdfun/infra/playback/AndroidBackgroundPlayback.kt',
    'app/src/main/kotlin/com/aritxonly/bdfun/playback/PlayerPageLifecycleAdapters.kt',
}
ORIENTATION_WRITE_OWNERS = {
    'app/src/main/kotlin/com/aritxonly/bdfun/BdFunActivity.kt',
    'app/src/main/kotlin/com/aritxonly/bdfun/playback/PlaybackWindowAdapters.kt',
}
WINDOW_DISPLAY_OWNER = 'app/src/main/kotlin/com/aritxonly/bdfun/ui/WindowDisplayAdapters.kt'
PLAYBACK_INSETS_FILES = {
    'app/src/main/kotlin/com/aritxonly/bdfun/VideoActivity.kt',
    'app/src/main/kotlin/com/aritxonly/bdfun/PortraitFeedActivity.kt',
    'app/src/main/kotlin/com/aritxonly/bdfun/LiveRoomActivity.kt',
    'app/src/main/kotlin/com/aritxonly/bdfun/LiveRoomEffects.kt',
    'app/src/main/kotlin/com/aritxonly/bdfun/LiveRoomRoute.kt',
    'app/src/main/kotlin/com/aritxonly/bdfun/LocalVideoActivity.kt',
    'app/src/main/kotlin/com/aritxonly/bdfun/presentation/live/LiveRoomScreen.kt',
    'app/src/main/kotlin/com/aritxonly/bdfun/presentation/localvideo/LocalVideoScreen.kt',
}

RULE_MESSAGES = {
    'no_teak_loading_stub': '禁止新增空壳 TeakLoading 调用，请使用 Miuix InfiniteProgressIndicator',
    'no_unsigned_player_v2': '禁止新增未签名 /x/player/v2 调用，请使用 WBI 签名 /x/player/wbi/v2',
    'no_busy_swallowed_dialog_dismiss': '禁止在 HyperAlertDialog/HyperWindowDialog 的 onDismissRequest 中吞掉关闭请求',
    'no_duplicate_https_normalize': '禁止重复手写 HTTPS 归一化，请复用 core.common.normalizeHttpsUrl / JSONObject.httpsUrl',
    'no_live_disc_policy_bypass': '禁止手写 liveDiscActive || 绕过悬浮圆盘策略，请走 shouldShowBackgroundDisc',
    'no_production_println': '禁止在生产代码中使用 println，请改用 LogCollector',
    'no_bili_api_stdlib_run_catching': '禁止在 infra/bili API 或传输文件中使用裸 runCatching（会吞掉 CancellationException），请改用 cancellableCatching',
    'no_static_window_weak_map': '禁止在全局/静态 WeakHashMap 中以 Window/Activity 为键（value 强引 key 会永久泄漏），请改用 decorView.setTag + WeakReference',
    'main_activity_single_top': 'MainActivity 必须声明 android:launchMode="singleTop"（禁止 singleTask 导致桌面回前台清栈停播），并由 resolveMainEntryAction 守卫非栈底多实例',
    'no_platform_media_session': '禁止在生产代码中使用旧平台 android.media.session.MediaSession，请统一走 Media3 PlaybackMediaNotificationCoordinator',
    'no_surface_view_graphics_layer_record': '禁止在视频播放层对零拷贝 SurfaceView 使用 rememberGraphicsLayer 录制，请直接驱动宿主布局尺寸',
    'no_header_unaware_cards_paging': '禁止用 last >= state.cards.size 判断带 Header 列表触底，请改用 layoutInfo.totalItemsCount',
    'no_scattered_request_hand_off': '禁止在 PlayerPageLifecycle 之外散落调用 .requestHandOff()，请统一走 PlayerPageLifecycle.requestExit()',
    'no_bili_http_path_in_domain': '禁止在 core:domain 中硬编码 B 站 HTTP 路径（/x/、/pgc/、/xlive/）',
    'no_scattered_requested_orientation': '禁止在 PlaybackWindowAdapters / BdFunActivity 之外直接写入 requestedOrientation，请统一走 PlaybackWindowCoordinator',
    'no_scattered_playback_insets_write': '禁止在播放页与 feature/video 中直接调用 getInsetsController()，请统一走 PlaybackWindowPort.applySystemBars',
    'no_scattered_window_vrr_write': '禁止在 WindowDisplayAdapters 之外直接调用窗口帧率写入 API，请统一走 WindowDisplayCoordinator',
    'no_scattered_window_hdr_write': '禁止在 WindowDisplayAdapters 之外直接修改窗口 HDR 色彩模式或 Headroom，请统一走 WindowDisplayCoordinator',
    'no_scattered_surface_frame_rate': '禁止在 WindowDisplayAdapters 之外直接调用 Surface.setFrameRate/clearFrameRate，请统一走 VideoSurfaceFrameRatePort',
    'no_singleton_compose_scroll_state': '禁止直接构造 LazyListState/LazyGridState/LazyStaggeredGridState()（避免进程单例持有 Compose 滚动状态），请改用 Compose 树内的 rememberLazy*State()',
    'no_runtime_from_video_page_extra': '禁止生产代码读写顶层 fromVideoPage/rootFromVideoPage Intent extra；Returning To Player 统一由 VideoBrowsingSession 与 Route.Video.openedFromPlayer 裁决',
}


def strip_comments_only(source):
    """仅屏蔽注释（支持嵌套块注释）并保留字符串字面量与行号。"""
    chars = list(source)
    size = len(source)
    i = 0

    def blank(start, end):
        for n in range(start, min(end, size)):
            if chars[n] != '\n':
                chars[n] = ' '

    def skip_string(pos, delimiter):
        raw = delimiter == '\"\"\"'
        pos += len(delimiter)
        while pos < size:
            if not raw and source[pos] == '\\':
                pos += 2
            elif source.startswith(delimiter, pos):
                return pos + len(delimiter)
            else:
                pos += 1
        return pos

    while i < size:
        if source.startswith('//', i):
            end = source.find('\n', i)
            end = size if end < 0 else end
            blank(i, end)
            i = end
        elif source.startswith('/*', i):
            start = i
            depth = 1
            i += 2
            while i < size and depth:
                if source.startswith('/*', i):
                    depth += 1
                    i += 2
                elif source.startswith('*/', i):
                    depth -= 1
                    i += 2
                else:
                    i += 1
            blank(start, i)
        elif source.startswith('\"\"\"', i):
            i = skip_string(i, '\"\"\"')
        elif source[i] in ('"', "'"):
            i = skip_string(i, source[i])
        else:
            i += 1
    return ''.join(chars)


def iter_production_kotlin(root):
    for rel_root in SCAN_ROOTS:
        base = root / rel_root
        if not base.exists():
            continue
        for path in sorted(base.rglob('*.kt')):
            parts = path.relative_to(base).parts
            if any(part in SKIP_PARTS for part in parts):
                continue
            yield path.relative_to(root).as_posix(), path


def count_busy_swallowed_dialogs(code):
    total = 0
    for match in re.finditer(r'\b(?:HyperAlertDialog|HyperWindowDialog)\s*\(', code):
        start = match.end() - 1
        depth = 0
        i = start
        while i < len(code):
            if code[i] == '(':
                depth += 1
            elif code[i] == ')':
                depth -= 1
                if depth == 0:
                    break
            i += 1
        call_text = code[match.start():i + 1]
        if re.search(r'onDismissRequest\s*=\s*\{[^}]*if\s*\(\s*!', call_text):
            total += 1
    return total


def scan_counts(root):
    counts = {rule: {} for rule in RULE_MESSAGES}

    def record(rule, rel, value):
        if value > 0:
            counts[rule][rel] = value

    for rel, path in iter_production_kotlin(root):
        raw = path.read_text(encoding='utf-8')
        code = code_only(raw)
        no_comments = strip_comments_only(raw)

        if rel != TEAK_LOADING_DEF:
            record('no_teak_loading_stub', rel, len(re.findall(r'\bTeakLoading\s*\(', code)))
        record('no_unsigned_player_v2', rel, len(re.findall(r'"/x/player/v2"', no_comments)))
        record('no_busy_swallowed_dialog_dismiss', rel, count_busy_swallowed_dialogs(code))
        if rel != HTTPS_OWNER:
            dup_https = len(re.findall(
                r'startsWith\("//"\)|removePrefix\("http://"\)|substring\("http://"\.length\)|replace\("http://",\s*"https://"\)',
                no_comments,
            ))
            record('no_duplicate_https_normalize', rel, dup_https)
        record('no_live_disc_policy_bypass', rel, len(re.findall(r'\bliveDiscActive\s*\|\|', code)))
        record('no_production_println', rel, len(re.findall(r'\bprintln\s*\(', code)))
        record('no_static_window_weak_map', rel, len(re.findall(r'\bWeakHashMap\s*<\s*(?:Window|Activity)\b', code)))
        record(
            'no_singleton_compose_scroll_state',
            rel,
            len(re.findall(r'(?<!remember)\bLazy(?:Grid|List|StaggeredGrid)State\s*\(', code)),
        )
        if rel != 'infra/storage/src/main/kotlin/com/aritxonly/bdfun/infra/storage/RouteJsonCodec.kt':
            record(
                'no_runtime_from_video_page_extra',
                rel,
                len(re.findall(r'"(?:rootFromVideoPage|fromVideoPage)"', no_comments)),
            )
        record('no_platform_media_session', rel, len(re.findall(r'\bandroid\.media\.session\.MediaSession\b', no_comments)))
        if rel.startswith('feature/video/src/main/'):
            record('no_surface_view_graphics_layer_record', rel, len(re.findall(r'\brememberGraphicsLayer\s*\(', code)))
        record('no_header_unaware_cards_paging', rel, len(re.findall(r'\blast\s*>=\s*state\.cards\.size\b', code)))
        if rel.startswith('core/domain/src/main/'):
            record('no_bili_http_path_in_domain', rel, len(re.findall(r'"(?:/x/|/pgc/|/xlive/)', no_comments)))
        if rel not in HAND_OFF_OWNERS:
            record('no_scattered_request_hand_off', rel, len(re.findall(r'(?<!fun\s)(?:\brequestHandOff\s*\(|::\s*requestHandOff\b)', code)))
        if rel not in ORIENTATION_WRITE_OWNERS:
            record('no_scattered_requested_orientation', rel, len(re.findall(r'\brequestedOrientation\s*=(?!=)', code)))
        if (
            rel.startswith('feature/video/src/main/')
            or rel.startswith('app/src/main/kotlin/com/aritxonly/bdfun/ui/video/')
            or rel in PLAYBACK_INSETS_FILES
        ):
            record('no_scattered_playback_insets_write', rel, len(re.findall(r'\bgetInsetsController\s*\(', code)))
        if rel != WINDOW_DISPLAY_OWNER:
            vrr_hits = len(re.findall(
                r'\b(?:setRequestedFrameRate|setFrameRateBoostOnTouchEnabled|setFrameRatePowerSavingsBalanced)\s*\(',
                code,
            ))
            record('no_scattered_window_vrr_write', rel, vrr_hits)
            hdr_hits = len(re.findall(
                r'\bcolorMode\s*=(?!=)|\bsetDesiredHdrHeadroom\s*\(|PixelFormat\.RGBA_1010102',
                code,
            ))
            record('no_scattered_window_hdr_write', rel, hdr_hits)
            surface_hits = len(re.findall(r'\.(?:setFrameRate|clearFrameRate)\s*\(', code))
            record('no_scattered_surface_frame_rate', rel, surface_hits)
        if (
            rel.startswith('infra/bili/src/main/kotlin/com/aritxonly/bdfun/infra/bili/')
            and (
                ('Api' in path.name and path.name.endswith('.kt'))
                or path.name == 'BiliVideoCacheTransfer.kt'
            )
        ):
            record('no_bili_api_stdlib_run_catching', rel, len(re.findall(r'\brunCatching\s*\{', code)))

    manifest = root / 'app/src/main/AndroidManifest.xml'
    if manifest.is_file():
        xml = re.sub(r'<!--.*?-->', '', manifest.read_text(encoding='utf-8'), flags=re.S)
        main_tag = re.search(r'<activity\b[^>]*\bandroid:name\s*=\s*"\.MainActivity"[^>]*>', xml)
        if main_tag and not re.search(r'\bandroid:launchMode\s*=\s*"singleTop"', main_tag.group(0)):
            record('main_activity_single_top', 'app/src/main/AndroidManifest.xml', 1)
    main_activity = root / 'app/src/main/kotlin/com/aritxonly/bdfun/MainActivity.kt'
    if main_activity.is_file():
        main_code = code_only(main_activity.read_text(encoding='utf-8'))
        if 'resolveMainEntryAction(' not in main_code:
            record('main_activity_single_top', 'app/src/main/kotlin/com/aritxonly/bdfun/MainActivity.kt', 1)
    return counts


def evaluate(root, ratchet_path):
    baseline = json.loads(ratchet_path.read_text(encoding='utf-8'))
    actual = scan_counts(root)
    errors = []

    unknown_rules = sorted(set(baseline) - set(RULE_MESSAGES))
    for rule in unknown_rules:
        errors.append(f'未知棘轮规则: {rule}')

    for rule, message in RULE_MESSAGES.items():
        base_map = baseline.get(rule, {})
        actual_map = actual[rule]
        for rel in sorted(set(base_map) | set(actual_map)):
            base_n = base_map.get(rel, 0)
            actual_n = actual_map.get(rel, 0)
            if actual_n > base_n:
                errors.append(f'[{rule}] {rel}: 命中 {actual_n} > 基线 {base_n} — {message}')
            elif actual_n < base_n:
                errors.append(
                    f'[{rule}] {rel}: 命中已降至 {actual_n} < 基线 {base_n} — 请同步收紧 {ratchet_path.name}'
                )
    return errors


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--root', type=Path, default=Path(__file__).resolve().parents[1])
    parser.add_argument(
        '--ratchet',
        type=Path,
        default=None,
    )
    args = parser.parse_args()
    ratchet = args.ratchet or (args.root / 'config' / 'architecture-ratchet.json')
    errors = evaluate(args.root, ratchet)
    for error in errors:
        print(error)
    raise SystemExit(bool(errors))
