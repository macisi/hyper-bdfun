#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

usage() {
    cat <<'EOF'
用法: bash tools/local-check.sh [模式] [base-ref]

模式:
  --fast             快速门禁（默认）：tools 单测 + checkKotlinSizes + checkLayering
  --changed [ref]    增量校验：先快速门禁，再仅跑受 git 变更影响的单测与脚本测试
  --quick            核心测试：先快速门禁 + core:domain / core:application / infra:playback / feature:video / app 单测
  --ci               完整 CI 对齐：全部 Python 工具测试 + 快速门禁 + :app:lintDebug + 全部 JVM 单测
  --apk              核心测试 + :app:assembleDebug
  -h, --help         显示帮助
EOF
}

resolve_java21_home() {
    if [[ -n "${JAVA_HOME:-}" && -x "$JAVA_HOME/bin/java" ]]; then
        if "$JAVA_HOME/bin/java" -version 2>&1 | grep -qE '"21\.| 21\.'; then
            printf '%s\n' "$JAVA_HOME"
            return 0
        fi
    fi
    for candidate in \
        "/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home" \
        "/usr/local/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home"; do
        if [[ -x "$candidate/bin/java" ]]; then
            printf '%s\n' "$candidate"
            return 0
        fi
    done
    if [[ -x /usr/libexec/java_home ]]; then
        local mac_jdk21
        mac_jdk21="$(/usr/libexec/java_home -v 21 2>/dev/null || true)"
        if [[ -n "$mac_jdk21" && -x "$mac_jdk21/bin/java" ]]; then
            printf '%s\n' "$mac_jdk21"
            return 0
        fi
    fi
    return 1
}

MODE="${1:---fast}"
BASE_REF="HEAD"
case "$MODE" in
    -h|--help)
        usage
        exit 0
        ;;
    --changed)
        if [[ -n "${2:-}" ]]; then
            BASE_REF="$2"
        fi
        ;;
    --fast|--quick|--ci|--apk)
        ;;
    *)
        echo "未知参数: $MODE" >&2
        usage >&2
        exit 2
        ;;
esac

JAVA_21_HOME="$(resolve_java21_home)" || {
    echo "未找到 JDK 21，请安装 openjdk@21 或设置 JAVA_HOME。" >&2
    exit 1
}
export JAVA_HOME="$JAVA_21_HOME"
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-/tmp/bdfun-gradle-home}"

run_gradle() {
    bash ./gradlew "-Dorg.gradle.java.installations.paths=$JAVA_HOME" "$@"
}

run_python_tools() {
    # 静态分层与架构不变量最先执行，违规可在 2 秒内快速失败。
    python3 tools/check-layering.py
    python3 tools/check-architecture-invariants.py
    python3 tools/test_layering.py
    python3 tools/test_module_graph.py
    python3 tools/test_architecture_invariants.py
    python3 tools/test_git_hooks.py
    python3 tools/test_resolve_changed_tasks.py
    if [[ "$MODE" == "--ci" ]]; then
        python3 tools/test-release-notes-agent.py
        python3 tools/test_16kb_alignment.py
        python3 tools/test-official-release.py
        python3 tools/test-update-manifest.py
        if command -v node >/dev/null 2>&1; then
            node tools/test-settings-organizer.cjs
        fi
    fi
}

run_extra_check() {
    case "$1" in
        settings-organizer)
            if command -v node >/dev/null 2>&1; then
                node tools/test-settings-organizer.cjs
            fi
            ;;
        release-notes) python3 tools/test-release-notes-agent.py ;;
        16kb) python3 tools/test_16kb_alignment.py ;;
        official-release) python3 tools/test-official-release.py ;;
        update-manifest) python3 tools/test-update-manifest.py ;;
    esac
}

echo "使用 JAVA_HOME=$JAVA_HOME | GRADLE_USER_HOME=$GRADLE_USER_HOME | 模式=$MODE"
run_python_tools

case "$MODE" in
    --fast)
        run_gradle :tools:kotlin-audit:checkKotlinSizes checkLayering
        ;;
    --changed)
        CHANGED_FILES="$({
            git diff --name-only "$BASE_REF"
            git ls-files --others --exclude-standard
        } | sort -u)"
        EXTRA_CHECKS=()
        while IFS= read -r check; do
            [[ -n "$check" ]] && EXTRA_CHECKS+=("$check")
        done < <(printf '%s\n' "$CHANGED_FILES" | python3 tools/resolve-changed-tasks.py --mode extra)
        for check in "${EXTRA_CHECKS[@]+"${EXTRA_CHECKS[@]}"}"; do
            run_extra_check "$check"
        done

        CHANGED_TASKS=()
        while IFS= read -r task; do
            [[ -n "$task" ]] && CHANGED_TASKS+=("$task")
        done < <(printf '%s\n' "$CHANGED_FILES" | python3 tools/resolve-changed-tasks.py --mode gradle)

        run_gradle :tools:kotlin-audit:checkKotlinSizes checkLayering
        if (( ${#CHANGED_TASKS[@]} == 0 )); then
            echo "无受影响模块单测，仅执行快速门禁"
        else
            echo "受影响模块单测 (base=$BASE_REF): ${CHANGED_TASKS[*]}"
            run_gradle "${CHANGED_TASKS[@]}"
        fi
        ;;
    --quick)
        run_gradle :tools:kotlin-audit:checkKotlinSizes checkLayering
        run_gradle \
            :core:domain:test :core:application:test \
            :infra:playback:testDebugUnitTest \
            :feature:video:testDebugUnitTest \
            :app:testDebugUnitTest
        ;;
    --apk)
        run_gradle :tools:kotlin-audit:checkKotlinSizes checkLayering
        run_gradle \
            :core:domain:test :core:application:test \
            :infra:playback:testDebugUnitTest \
            :feature:video:testDebugUnitTest \
            :app:testDebugUnitTest \
            :app:assembleDebug
        ;;
    --ci)
        run_gradle :tools:kotlin-audit:checkKotlinSizes checkLayering
        run_gradle :app:lintDebug \
            :core:common:test :core:domain:test :core:application:test \
            :infra:bili:testDebugUnitTest :infra:storage:testDebugUnitTest :infra:playback:testDebugUnitTest \
            :infra:testing:testDebugUnitTest \
            :feature:home:testDebugUnitTest :feature:video:testDebugUnitTest \
            :app:testDebugUnitTest \
            :danmaku-engine:testDebugUnitTest :TeakUI:testDebugUnitTest \
            :ui-kit:lucide:testDebugUnitTest :ui-kit:adapter:testDebugUnitTest \
            :ui-kit:components:testDebugUnitTest :ui-kit:theme-hyper:testDebugUnitTest \
            :ui-kit:teakui:testDebugUnitTest
        ;;
esac
