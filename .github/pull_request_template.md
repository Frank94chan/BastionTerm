## Summary

<!-- 简要说明本次 PR 的改动目的、受影响模块及关联 Issue -->

## Type of Change

- [ ] `feat`: 新功能
- [ ] `fix`: 缺陷修复
- [ ] `ui`: 界面与交互优化
- [ ] `refactor`: 重构（无功能变化）
- [ ] `security` / `perf` / `docs` / `build` / `ci`

## Verification Checklist ([AGENTS.md](../AGENTS.md))

- [ ] `./gradlew clean test --warning-mode all` 全部通过
- [ ] `./gradlew lintDebug --continue` 无新增 Error
- [ ] 遵守 UI 防变形铁律（微标/Chip/Badge 显式配置 `maxLines = 1` 与 `softWrap = false`）
- [ ] 遵守 UX 防误触断开铁律（关闭/断开/重连/退出具备显式二次确认弹窗）
- [ ] 提交前已清理临时 `*patch*.md` 并保持工作区干净（`GIT_DIRTY=false`）
- [ ] 本次贡献同意以 GNU GPL v3.0 协议发布
