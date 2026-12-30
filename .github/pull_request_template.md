## 变更自检

- [ ] **作用域先于状态**：新增缓存/持久化/全局状态已明确 `AccountScoped(mid)` / `ActivityScoped` / `ProcessScoped`，账号级已按 `mid` 分桶或接入 `SessionResetRegistry`（并更新 `AppContainerSessionScopeTest`）
- [ ] **异步写顺序或代次契约**：跨协程/线程/`delay`/Binder 的落盘与回写具备单队列串行、`generation` 校验或不可变目标快照；`infra/bili` API/传输禁裸 `runCatching`
- [ ] **升级即删旧路（单一真相）**：底层替换已同步删旧入口（零拷贝 `SurfaceView`、Media3 通知、gRPC 会话 ID、统一 URL/WBI/弹窗关闭原语）
- [ ] **列表四态齐备**：涉及列表/分页已验证首屏空、首屏错、多页去重与 `totalItemsCount` 触底、非空翻页失败可点击重试
- [ ] **契约测试与本地门禁**：附对应单测，若改动 `settings-index.json` 已同步 `docs/settings-organizer/catalog.js`；已通过 `bash tools/local-check.sh --fast` 或 `--ci`
