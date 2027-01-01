---
name: hyper-device-ui-review
description: >-
  Run real-device UI/UX reviews and multi-device (phone + tablet) visual verification
  for hyper-bdfun over adb. Use when asked to review screens against HyperOS 4 or a
  reference app (e.g. official Bilibili), or to install debug builds and verify UI
  screenshots on connected Android devices.
---

# 真机 UI 评审与双机实拍验证

## 适用前提
- 仅在用户明确授权连接/操作真机时执行装包、点击或截图。
- 涉及锁屏或系统权限弹窗时停止并交由用户处理，不绕过限制。

## 步骤

1. **清点设备与显示规格**
   - 执行 `adb devices -l`，记录每台目标设备的 `<serial>`。
   - 对每台设备读取规格：`adb -s <serial> shell "wm size; wm density; settings get system font_scale; cmd uimode night"`，以及当前旋转角 `dumpsys window displays | grep -E "mCurrentRotation|cur="`。

2. **对标参考 App 先实拍再评**
   - 若评审要求参考外部 App（如官方 B 站），先检查是否已安装：`adb -s <serial> shell pm list packages | grep -iE "bili|danmaku"`。
   - 已安装时直接启动参考 App（如 `tv.danmaku.bili`），切到对应页面截取首页 / 滚动 / 菜单等对照图，以实拍图为依据对比，不凭记忆推演。
   - 若评审要求对标原生 HyperOS 4 规范，直接启动系统 App（`com.android.settings`、`com.android.deskclock`、`com.miui.calculator`、`com.android.calendar`、`com.android.fileexplorer`、`com.miui.weather2`）采样；获授权检视深色模式时，先记录初始 `cmd uimode night` 值，切 `yes` 采完对照图后**立即复原并二次校验**。

3. **单次构建、多机安装**
   - 完整功能修复交付前按 `AGENTS.md` 跑 `--ci`；真机验收中的小幅 UI 微调迭代跑 `--fast` 或 `--changed` 后直接 `./gradlew :app:assembleDebug`，确认通过后再统一补跑 `--ci`。
   - 按序列号逐台安装：`adb -s <serial> install -r app/build/outputs/apk/debug/app-debug.apk`（若遇签名冲突，停下汇报，不清用户数据）。

4. **精确定位与稳定截图**
   - 截图统一保存到当前会话的 `scratch/` 目录，用 `read_file`（`MediaResolution: "high"`）逐张核对四项必检项：(a) 顶栏/底栏同行元素垂直中线对齐（返回箭头与标题/头像、输入胶囊与操作胶囊）；(b) 滚动态与浮层无双顶栏或间隙透字；(c) 平板竖/横屏居中列一致；(d) 弹层内字号层级分明（顶栏标题 > 行标题/按钮 > 正文/分区标题 > 摘要/辅助时间戳）。
   - 点击小热区控件（如卡片 `⋮`）前，先用 `uiautomator dump /sdcard/ui_<tag>.xml` 解析 `content-desc` 的精确 `bounds` 中心坐标，避免盲点。
   - 提取设计规范精确指标时，结合 XML `bounds` 按 `dp = px / (density / 160)` 换算尺寸，并用 Python 标准库（`zlib` + `struct`，无需 PIL）直接从实拍 PNG 采样精确 RGB Hex，避免肉眼估色偏差。
   - 排查 Miuix 组件字号/样式异常时，先核对真机 `font_scale` 与 `wm density`，必要时直接用 `javap -c` 检查 `$GRADLE_USER_HOME/caches/modules-2/files-2.1/top.yukonga.miuix.kmp/` 下对应 `.aar` 的 `classes.jar`（如 `TextStylesKt`、`ComponentKt`、`SmallTitleKt`），确认组件实际绑定的默认样式槽位，不凭印象猜测。
   - 若遇到启动过渡未完成或偶发黑屏小图（如几十 KB），先核对 `mWakefulness=Awake` 与 `mCurrentFocus`，等待页面稳定后重拍。
   - 若平板横竖屏表现有差异，同时核验 `600–840dp` 竖屏与横屏断点下的顶栏居中、底栏拆分/收拢与列数。

5. **收尾复原**
   - 退出临时打开的菜单/弹层（`input keyevent 4`），切回被测 App 主页。
   - 删除临时 dump 文件（单引号防 zsh 展开通配符）：`adb -s <serial> shell 'rm -f /sdcard/ui_*.xml'`。
   - 若未获明确指示，不修改持久系统设置（字体缩放、深浅色、旋转锁定等）；若曾获授权临时切换深浅色，收尾时必须恢复原 `cmd uimode night` 状态并打印确认。
