# Release 发布与自动更新

支持两种触发方式（均走同一套门禁、签名校验与 Release 发布流程）：

1. **手动触发**：Actions → Android 发布（手动 / Tag） → 选择待发布分支 → 填写 `version`。不必修改源码版本或预建 tag；流程构建所选提交，成功后创建 `v版本号` 标签和 Release。已经存在的标签拒绝覆盖，请递增版本重新发布。
2. **Tag 触发**：在 `CHANGELOG.md` 中按 **新增 → 优化 → 修复** 顺序归类归档到 `## <version>` 标题下（直说体验变化，去掉多余背景与实现说明）并推送后，打标签并推送即可自动发版：
   ```bash
   git tag v1.0.2
   git push hyper main v1.0.2
   ```
   工作流匹配 `v*` 标签并校验版本格式；若该标签对应的 GitHub Release 已存在则拒绝覆盖。若 `CHANGELOG.md` 缺少对应版本章节且仓库已配置 `DEEPSEEK_API_KEY`，Tag 触发会自动调用 DeepSeek Agent 生成并自审日志（且自动排除当前标签计算提交区间）。

版本规则：`preview-y.z` 或 `x.y.z`；y/z 为 0..99，x 为 0..999，禁止前导零。
versionCode = x×10000+y×100+z，preview 的 x=0。例如 preview-5.0=500，1.1.0=10100。
本地构建可用 `bash ./gradlew :app:assembleRelease -PreleaseVersion=1.1.0`。
BUILD_STAMP 仍记录构建时刻，debug 仍增加 -debug 后缀。

`notes` 支持 Markdown 列表并优先使用。留空时必须启用 `generate_notes`，由 DeepSeek
Agent 读取上一标签至 HEAD 的提交，生成列表并自审一轮。首版使用全部提交。
生成失败阻止发布，可填写手动日志重新运行。发布后应检查 Release 日志准确性。

Secrets：KEYSTORE_BASE64、KEYSTORE_PASSWORD、KEY_ALIAS、KEY_PASSWORD；
自动日志另需 DEEPSEEK_API_KEY，可用变量 DEEPSEEK_MODEL 覆盖默认 deepseek-chat。
API Key 仅供 Actions 使用，不编译进 APK。四项签名配置缺一即停止，禁止 CI 退回 debug 签名。
构建使用 JDK 21、SDK 37.2 和 Build Tools 37.0.0。手动构建、PR 校验和发布均准备相同的 Miuix、AdaptiveTeakUI 固定快照。
构建运行 domain/infra-bili/app JVM 测试及 R8 release，校验签名并附 APK、SHA256SUMS 与 mapping。
preview 自动标记 prerelease，正式版本发布为 stable。推送和 PR 不自动发布。

客户端：设置 → 关于 → 点击顶部图标/名称/版本身份区，进入页面自动检查。release 冷启动每日检查一次，debug 不自动弹更新。
preview 安装检查 preview 与正式版；正式安装只检查正式版；按 versionCode 比较，
更新比较忽略无效标签、draft 与 debug APK（旧标签仍在历史列表展示）；多 APK 时使用发布页面避免选错架构。
无更新时显示当前版本日志，底部并列 primary / 中性柔光玻璃按钮及渐进遮罩；更新日志页展示各版本日志。
有更新时底部为单条 primary 下载按钮，历史入口位于品牌头部之后。
更新页内嵌设置导航，横屏仅占右侧详情栏；独立 Activity 供启动更新提示使用。首次下载申请通知权限，
系统 DownloadManager 在通知栏显示后台下载进度，进程退出仍继续；完成后点击系统通知安装。
每个版本保留发布页入口作为浏览器兜底。
系统首次安装授权及 debug/release 不同包名遵循 Android 自身行为。

手动验证：最新/可更新/网络失败/无附件；长日志滚动；下载失败重试；退后台完成下载；
点击通知安装并核对签名覆盖升级；preview 到 stable；横竖屏与深色模式。

GitHub mapper 固定样本取自 2026-11-16 的公开 releases API 返回，包含实际 preview-5.0 当前日志、debug 附件过滤与旧标签。

接口依据：[GitHub Releases REST](https://docs.github.com/en/rest/releases/releases)、
[DeepSeek Chat Completions](https://api-docs.deepseek.com/api/create-chat-completion/)。

关于页外部的更新日志索引入口已移除，统一从检查更新页右下角“更新日志”进入。检查按钮在禁用态使用当前主题 primary 的淡色，不使用库默认蓝色。

关于页版本、快照、编译时间归入同一“版本信息”设置组，讨论等动作另组。更新日志采用原ChangelogScreen列表布局，自动加载仓储发布数据，展示加载、空与失败重试状态。

快照内容与编译时间均由 Gradle 配置阶段自动生成，快照显示 Git commit，存在本地改动时带 -dirty 后缀。

## 强制更新与最低支持版本

- 持久化策略保存在仓库 `config/update-policy.json`：
  ```json
  {
    "minSupportedVersion": null,
    "forceUpdateMessage": ""
  }
  ```
- `tools/generate-update-manifest.py` 默认读取该文件，并在 `minSupportedVersion` 非空时向 `update-manifest.json`（保持 `schemaVersion: 1` 向前兼容）写入 `minSupportedVersion`、`minSupportedVersionCode` 与 `forceUpdateMessage`。
- 手动发版（`release.yml`）支持 `force_update`（将当前发布版本设为最低支持版本）、`min_supported_version` 与 `force_update_message` 输入；日常清单刷新（`update-manifest.yml`）同样检出 `config/update-policy.json` 并同步刷新 latest Release 附件，避免后续发版静默重置最低版本。
- 客户端仅在 `currentVersionCode < minSupportedVersionCode` **且**存在 `>= minSupportedVersionCode` 的可用更新包/发布页时才进入锁定态升级页（防误配自锁）。
