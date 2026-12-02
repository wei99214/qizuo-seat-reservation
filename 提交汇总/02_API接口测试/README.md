# 实验六 WEB 接口测试交付说明

本目录已按实验指导书“实验六 WEB接口测试”的要求，完成接口梳理、测试用例设计、前置/后置处理、自动化场景执行和结果导出。

## 交付文件

| 文件 | 用途 |
| --- | --- |
| `qizuo-api-test.postman_collection.json` | 21 个测试用例及 1 个只读准备请求，可直接导入 Apifox 或 Postman |
| `qizuo-api-test.postman_environment.json` | 测试环境变量，包含接口地址、测试账号和动态变量 |
| `测试用例清单.md` | 测试范围、用例编号和关键断言 |
| `run-tests.mjs` | 无第三方依赖的自动执行脚本，使用 Node.js 内置 `fetch` |
| `results/test-report.json` | 机器可读的完整执行结果 |
| `results/test-report.md` | 可直接作为实验报告引用的执行报告 |

## 对应实验步骤

| 指导书步骤 | 本项目实现 |
| --- | --- |
| 创建接口，设计前置和后置操作 | 登录后保存 `userId`；查询可用座位后保存 `seatId`；创建预约后保存 `reservationId`；场景结束自动取消预约 |
| 建立并配置测试场景 | 按“登录与基础查询 → 预约主流程 → 异常与参数校验 → 安全观察”组织集合 |
| 优化系统参数 | 使用环境变量管理地址、账号和 ID；动态生成未来日期，避免过期测试数据 |
| 执行自动化场景 | `node .\run-tests.mjs`，逐条执行并记录 HTTP 状态码、业务码、响应摘要和耗时 |
| 添加断言 | 校验 HTTP 状态、业务 `code`、用户/座位 ID、预约状态和余座一致性 |
| 导出 JSON | 提供 Postman Collection v2.1 格式，可直接导入 Apifox；另有完整运行结果 JSON |

## 在 Apifox 中导入

1. 打开 Apifox，新建项目。
2. 在“项目设置 → 导入数据”中选择 Postman。
3. 导入 `qizuo-api-test.postman_collection.json`。
4. 导入 `qizuo-api-test.postman_environment.json` 并选择该环境。
5. 按集合顺序运行整个自动化场景。

导入文件必须按顺序运行，因为 `seatId`、`reservationId` 等变量由前置请求自动写入。场景会创建一笔未来预约并在流程中取消，请勿并发重复运行。

## 命令行执行

```powershell
cd .\api-test
node .\run-tests.mjs
```

服务端地址或账号变化时：

```powershell
$env:QIZUO_BASE_URL = "https://35e58377.r22.cpolar.top/api"
$env:QIZUO_USERNAME = "alice"
$env:QIZUO_PASSWORD = "123456"
node .\run-tests.mjs
```

## 测试数据说明

- 站点登录页公示演示账号 `alice / 123456`，本场景使用该账号。
- 预约时段动态选择“后天 08:00-08:30”，避开账号已有预约和“单日最多 2 次”规则对冲突用例的干扰。
- 创建预约后自动取消；报告记录预约 ID 和清理状态。
- 未对其他用户执行取消、封禁等破坏性操作。
