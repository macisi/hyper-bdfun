## 变更自检

- [ ] **账号与状态作用域**：新增进程级/页面级状态持有者已接入 `SessionResourceSlot` / `SessionResetRegistry`，或已在 `AppContainerSessionScopeTest` 中显式登记为账号无关
- [ ] **唯一原语与安全边界**：URL 归一化走 `normalizeHttpsUrl`/`httpsUrl`、分页加载走 `PagedLoadGuard`、播放器接口走 WBI 签名、弹窗 `onDismissRequest` 不被 `busy` 吞掉
- [ ] **契约与样本测试**：接口/Mapper/设置改动附对应单测，若改动 `settings-index.json` 已同步 `docs/settings-organizer/catalog.js`
- [ ] **本地门禁通过**：已运行 `bash tools/local-check.sh --fast` 或 `--ci`（涉及设置/发版脚本改动已同步跑通对应测试）
