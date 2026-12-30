#!/usr/bin/env python3
"""准备版本锁定的 Miuix 源码；默认下载，也可复制已验证的本机快照。"""
import argparse
import os
import re
from pathlib import Path
import shutil
import tarfile
import tempfile
import urllib.request

COMMIT = 'bc1024d78a154f5167efff262ae5ed66264c481e'
ROOT = Path(__file__).resolve().parents[1]
TARGET = ROOT / '.local' / ('miuix-' + COMMIT)
OVERRIDES = ROOT / 'tools' / 'miuix-patches'
URL = f'https://codeload.github.com/compose-miuix-ui/miuix/tar.gz/{COMMIT}'

# Pinned-commit overrides. NavDisplay.kt adds `predictiveBackPreview` so the app can
# reuse the same transition with and without finger tracking. Keep this list small and
# refresh the file when bumping COMMIT.
OVERRIDE_FILES = {
    'miuix-nav/src/commonMain/kotlin/top/yukonga/miuix/kmp/nav/core/NavDisplay.kt': 'NavDisplay.kt',
    # 菜单退场只保留绘制、立即释放触摸，避免回弹动画期间页面点不动。
    'miuix-glass/src/commonMain/kotlin/top/yukonga/miuix/kmp/glass/GlassPopupSurface.kt': 'GlassPopupSurface.kt',
    # 0.9.5 的 active 阈值会截掉锚点副本的收尾过冲，恢复旧版 transition 生命周期。
    'miuix-glass/src/commonMain/kotlin/top/yukonga/miuix/kmp/glass/GlassTransformPopup.kt': 'GlassTransformPopup.kt',
    'miuix-glass/src/commonMain/kotlin/top/yukonga/miuix/kmp/glass/GlassPopupBackProgress.kt': 'GlassPopupBackProgress.kt',
}


def apply_overrides(target: Path) -> None:
    for relative, name in OVERRIDE_FILES.items():
        source = OVERRIDES / name
        destination = target / relative
        if not source.is_file() or not destination.is_file():
            raise SystemExit(f'override missing: {name} -> {relative}')
        if source.read_bytes() != destination.read_bytes():
            shutil.copyfile(source, destination)
    patch_pull_to_refresh(target)
    configure_toolchain_resolver(target)


def configure_toolchain_resolver(target: Path) -> None:
    """Actions 已安装本快照需要的 JDK 21；开发机仍可使用上游的自动下载。"""
    java_home = os.environ.get('JAVA_HOME')
    release = Path(java_home) / 'release' if java_home else None
    has_ci_jdk = (
        os.environ.get('GITHUB_ACTIONS') == 'true'
        and release is not None and release.is_file()
        and re.search(r'^JAVA_VERSION="21(?:[.+-]|")', release.read_text(encoding='utf-8'), re.MULTILINE) is not None
    )
    settings = target / 'settings.gradle.kts'
    content = settings.read_text(encoding='utf-8')
    plugin = '    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"'
    disabled = '    // AdaptiveTeakUI CI uses its installed JDK 21.'
    current, replacement = (plugin, disabled) if has_ci_jdk else (disabled, plugin)
    if replacement in content:
        return
    if content.count(current) != 1:
        raise SystemExit('JDK resolver patch does not match pinned settings.gradle.kts')
    settings.write_text(content.replace(current, replacement), encoding='utf-8')


def patch_pull_to_refresh(target: Path) -> None:
    """对齐无限进度环的描边与几何；保留原生下拉和动画。"""
    source = target / 'miuix-ui/src/commonMain/kotlin/top/yukonga/miuix/kmp/basic/PullToRefresh.kt'
    content = source.read_text(encoding='utf-8')
    original = content
    replacements = {
        'val ringStrokeWidthPx = circleSize.toPx() / 11':
            'val ringStrokeWidthPx = ProgressIndicatorDefaults.DefaultInfiniteProgressIndicatorStrokeWidth.toPx() * circleSize.value / ProgressIndicatorDefaults.DefaultInfiniteProgressIndicatorSize.value',
        'val indicatorRadiusPx = max(size.minDimension / 2, circleSize.toPx() / 3.5f)':
            'val indicatorRadiusPx = (size.minDimension - ringStrokeWidthPx) / 2f\n'
            '            if (indicatorRadiusPx <= 0f) return@Canvas',
        'val center = Offset(circleSize.toPx() / 2, circleSize.toPx() / 1.8f)':
            'val center = Offset(size.width / 2f, size.height / 2f)',
        'val orbitRadius = radius - 2 * strokeWidth':
            'val orbitRadius = (radius - 2 * strokeWidth).coerceAtLeast(0f)',
    }
    for old, new in replacements.items():
        if content.count(new) == 1:
            continue
        if content.count(old) != 1:
            raise SystemExit(f'PullToRefresh patch does not match pinned source: {old}')
        content = content.replace(old, new, 1)
    if content != original:
        source.write_text(content, encoding='utf-8')


def write_sdk_location(target: Path) -> None:
    """Composite build 不会继承主工程的 local.properties，需单独写 sdk.dir。"""
    sdk = os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT')
    if not sdk:
        root_properties = ROOT / 'local.properties'
        if root_properties.is_file():
            for line in root_properties.read_text(encoding='utf-8').splitlines():
                if line.startswith('sdk.dir='):
                    sdk = line.split('=', 1)[1].strip()
                    break
    if sdk:
        escaped = sdk.replace('\\', '\\\\').replace(':', '\\:')
        (target / 'local.properties').write_text(f'sdk.dir={escaped}\n', encoding='utf-8')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--source', type=Path, help='已验证的本机源码目录')
    parser.add_argument('--target', type=Path, default=TARGET, help='快照输出目录')
    args = parser.parse_args()
    target = args.target.resolve()
    if target.exists():
        apply_overrides(target)
        write_sdk_location(target)
        print(f'已同步固定快照补丁：{target}')
        return
    with tempfile.TemporaryDirectory() as directory:
        if args.source:
            source = args.source.resolve()
        else:
            archive = Path(directory) / 'source.tar.gz'
            urllib.request.urlretrieve(URL, archive)
            with tarfile.open(archive) as bundle:
                bundle.extractall(directory, filter='data')
            source = Path(directory) / ('miuix-' + COMMIT)
        for name in ('settings.gradle.kts', 'miuix-glass/build.gradle.kts', 'LICENSE'):
            if not (source / name).is_file():
                raise SystemExit(f'快照缺少必要文件：{name}')
        shutil.copytree(
            source,
            target,
            ignore=shutil.ignore_patterns(
                'build', '.gradle', '.kotlin', '.git', 'AGENTS.md', 'CLAUDE.md',
            ),
        )
        apply_overrides(target)
        write_sdk_location(target)
    print(f'已准备 {target}；来源 {args.source or URL}')


if __name__ == '__main__':
    main()
