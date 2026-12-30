#!/usr/bin/env python3
"""根据 git 变更路径解析受影响的 Gradle 单测任务与额外工具校验。"""
import argparse
import sys

GRADLE_PREFIX_RULES = (
    ('core/common/', (':core:common:test',)),
    ('core/domain/', (':core:domain:test',)),
    ('core/application/', (':core:application:test',)),
    ('core/model/', (':core:domain:test', ':core:application:test', ':app:testDebugUnitTest')),
    ('core/navigation/', (':core:domain:test', ':core:application:test', ':app:testDebugUnitTest')),
    ('infra/bili/', (':infra:bili:testDebugUnitTest',)),
    ('infra/storage/', (':infra:storage:testDebugUnitTest',)),
    ('infra/playback/', (':infra:playback:testDebugUnitTest',)),
    ('infra/testing/', (':infra:testing:testDebugUnitTest', ':infra:bili:testDebugUnitTest', ':infra:storage:testDebugUnitTest')),
    ('feature/home/', (':feature:home:testDebugUnitTest',)),
    ('feature/video/', (':feature:video:testDebugUnitTest',)),
    ('danmaku-engine/', (':danmaku-engine:testDebugUnitTest',)),
    ('TeakUI/', (':TeakUI:testDebugUnitTest',)),
    ('ui-kit/lucide/', (':ui-kit:lucide:testDebugUnitTest',)),
    ('ui-kit/adapter/', (':ui-kit:adapter:testDebugUnitTest',)),
    ('ui-kit/components/', (':ui-kit:components:testDebugUnitTest',)),
    ('ui-kit/theme-hyper/', (':ui-kit:theme-hyper:testDebugUnitTest',)),
    ('ui-kit/teakui/', (':ui-kit:teakui:testDebugUnitTest',)),
    ('app/', (':app:testDebugUnitTest',)),
)

GRADLE_EXACT_FILES = {
    'build.gradle.kts': (':core:domain:test', ':core:application:test', ':app:testDebugUnitTest'),
    'settings.gradle.kts': (':core:domain:test', ':core:application:test', ':app:testDebugUnitTest'),
    'gradle/libs.versions.toml': (':core:domain:test', ':core:application:test', ':app:testDebugUnitTest'),
}

EXTRA_RULES = (
    (('app/src/main/assets/settings-index.json', 'docs/settings-organizer/'), 'settings-organizer'),
    (('tools/release-notes-agent.py', 'tools/test-release-notes-agent.py'), 'release-notes'),
    (('tools/check-16kb-alignment.py', 'tools/test_16kb_alignment.py'), '16kb'),
    (('tools/official-release', 'tools/test-official-release.py'), 'official-release'),
    (('tools/update-manifest', 'tools/test-update-manifest.py'), 'update-manifest'),
)


def normalize_path(raw: str) -> str:
    path = raw.strip().replace('\\', '/')
    while path.startswith('./'):
        path = path[2:]
    return path


def resolve_gradle_tasks(paths) -> list[str]:
    result: list[str] = []
    seen: set[str] = set()

    def add_all(tasks):
        for task in tasks:
            if task not in seen:
                seen.add(task)
                result.append(task)

    for raw in paths:
        path = normalize_path(raw)
        if not path:
            continue
        if path in GRADLE_EXACT_FILES:
            add_all(GRADLE_EXACT_FILES[path])
            continue
        for prefix, tasks in GRADLE_PREFIX_RULES:
            if path.startswith(prefix):
                add_all(tasks)
                break
    return result


def resolve_extra_checks(paths) -> list[str]:
    result: list[str] = []
    seen: set[str] = set()
    for raw in paths:
        path = normalize_path(raw)
        if not path:
            continue
        for patterns, check in EXTRA_RULES:
            if any(path == p or path.startswith(p) for p in patterns):
                if check not in seen:
                    seen.add(check)
                    result.append(check)
    return result


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument('--mode', choices=('gradle', 'extra'), required=True)
    parser.add_argument('paths', nargs='*')
    args = parser.parse_args()
    raw_paths = args.paths if args.paths else sys.stdin.read().splitlines()
    items = resolve_gradle_tasks(raw_paths) if args.mode == 'gradle' else resolve_extra_checks(raw_paths)
    for item in items:
        print(item)
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
