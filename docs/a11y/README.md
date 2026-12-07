# Lighthouse 可访问性验收（issue #67）

## 复跑方式

1. 用隔离数据库启动后端（示例：`MYSQL_DB=qnct_a11y`，勿使用业务库 `qnct`），前端 `npm run dev`。
2. 在 `frontend/` 下执行：

```bash
MSYS_NO_PATHCONV=1 \
A11Y_BASE_URL=http://127.0.0.1:5175 \
A11Y_VERIFY_URL=/verify/<seed-verify-token> \
A11Y_OUT_DIR=../docs/a11y \
npm run a11y:lighthouse
```

脚本使用演示账号通过 `/api/v1/auth/login` 登录并把 token 写入 localStorage，随后用 Lighthouse 用户流对登录页、企业看板、核算报告、护照申请、省厅工作台、态势大屏、公开验真页执行 accessibility 审计（desktop，阈值 0.95）。

## 产物

- `*.lhr.json`：每页 Lighthouse 原始结果（已入库）
- `summary.md`：汇总表（已入库）
- `*.report.html`：可视化报告，运行脚本时重新生成（不入库，避免仓库体积膨胀）

当前结果：7 个页面 Accessibility 均为 100。
