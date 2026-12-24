# 归航寻亲插件接入 Halo MCP Server

归航寻亲插件贡献 13 个 MCP Tools：6 个查询工具、7 个写入工具，覆盖寻亲案例、申请审核、线索处理与统计。协议入口、访问密钥、逐工具授权和调用记录由 Halo MCP Server 提供；插件复用现有领域服务。

- API 版本：`run.halo.mcpserver:api:1.5.0`（`compileOnly` + `testImplementation`）。
- 可选依赖：`mcp-server?: ">=1.5.0 & <2.0.0"`。
- 注册方式：`HomewardMcpConfiguration` 使用 `@ConditionalOnClass(name = "run.halo.mcpserver.api.McpToolProvider")`，Provider 不参与组件扫描。
- 权限：插件无独立授权开关，`permission` 回调固定放行，由 MCP Server 的访问密钥与逐工具授权控制。

## 工具清单

| 类型 | 本地名称 | 能力与边界 |
| --- | --- | --- |
| 查询 | `list_homeward_cases` | 后台分页查询寻亲案例，支持 `status`、`keyword` |
| 查询 | `get_homeward_case` | 按 Extension name（如 `homeward-case-xxx`）查询案例 |
| 写入 | `create_homeward_case` | 创建案例；`personName` 必填，`slug` 缺省自动生成，状态默认 DRAFT |
| 写入 | `update_homeward_case` | 按 name 更新案例；仅覆盖传入字段，省略字段保持现值 |
| 写入 | `update_homeward_case_status` | 切换案例状态（DRAFT/PUBLISHED/FOUND/ARCHIVED） |
| 写入 | `delete_homeward_case` | 删除案例；不存在返回 NOT_FOUND |
| 查询 | `list_homeward_applications` | 分页查询寻亲申请，支持 `status`，`size` 上限 50 |
| 写入 | `review_homeward_application` | 审核申请：`action=accept`（创建草稿案例并关联）或 `reject`，`note` ≤ 2000 字 |
| 查询 | `list_homeward_clues` | 分页查询线索，支持 `caseSlug`、`status`、`keyword` |
| 查询 | `get_homeward_clue` | 按 name 查询线索详情（含处理历史） |
| 写入 | `update_homeward_clue_status` | 更新线索状态与处理备注，处理人固定为 `mcp` |
| 写入 | `delete_homeward_clue` | 删除线索 |
| 查询 | `get_homeward_stats` | 查询案例总数、已发布、已找到、待处理线索数 |

## 输入与输出

- 分页参数 `page` 从 1 开始，`size` 默认 20、最大 100；`list_homeward_applications` 受服务限制，`size` 最大 50。
- 枚举筛选使用枚举名称字符串：案例状态 DRAFT/PUBLISHED/FOUND/ARCHIVED，线索状态 PENDING/CONTACTED/INVALID/RESOLVED，申请状态 PENDING/CONVERTING/ACCEPTED/REJECTED。
- `create_homeward_case` 必填 `personName`；`gallery` 为字符串数组（最多 50 项）。
- `update_homeward_case` 要求 `name` 与 `personName`（服务要求姓名非空），未传入的字段保留现值；已公开案例的 `slug` 修改会返回 `CONFLICT`。
- 审核与线索处理的操作人固定为 `mcp`。
- 输出为显式白名单字段，不返回 Extension metadata 与内部字段。
- 错误统一返回结构化的 `INVALID_ARGUMENT`、`NOT_FOUND`、`CONFLICT`、`FORBIDDEN`、`TOOL_TIMEOUT`、`INTERNAL`。

## 未暴露的能力

- 访客侧提交申请、提交线索（需要 `ServerRequest` 的 remoteAddress 与用户态）以及凭回执 token 查询线索进度，继续由公开路由提供。

## 验证

```bash
./gradlew test --tests 'site.muyin.homeward.*' -x processResources -x processUiResources
```
