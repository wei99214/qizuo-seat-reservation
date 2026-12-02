# 栖座 Web 自动化测试

本目录是针对「栖座校园共享自习室」的 Selenium WebDriver 自动化测试项目。

## 环境要求

- JDK 17 或更高版本
- Maven 3.8+
- Microsoft Edge 浏览器
- `drivers/msedgedriver.exe`（已放置；如本机 Edge 版本变化，请下载对应版本驱动）

## 被测地址

默认地址：

```text
https://35e58377.r22.cpolar.top
```

可通过系统属性覆盖：

```powershell
mvn -Dapp.baseUrl=https://35e58377.r22.cpolar.top test
```

## 运行测试

```powershell
cd C:\Users\Lenovo\Desktop\aiwork\softest\exco\autolize
mvn test
```

默认会打开 Edge 窗口，方便观察测试过程。若要使用无头模式，可执行：

```powershell
mvn -Dapp.headless=true test
```

运行全部测试后应看到：

```text
Tests run: 9, Failures: 0, Errors: 0, Skipped: 0
```

## 测试用例

| 编号 | 测试方法 | 覆盖功能 | 断言重点 |
| --- | --- | --- | --- |
| WEB-001 | `shouldShowLoginPage` | 登录页展示 | 用户名、密码输入框和登录按钮可见 |
| WEB-002 | `shouldRegisterThroughUi` | 用户注册 | 注册成功后自动进入系统 |
| WEB-003 | `shouldRejectInvalidPassword` | 登录异常场景 | 错误密码不能进入系统 |
| WEB-004 | `shouldLoginAndShowRoomList` | 登录、自习室列表 | 登录后跳转 `/rooms` 且存在自习室卡片 |
| WEB-005 | `shouldReserveSeatAndViewReservation` | 选座预约 | 能选择空闲座位、确认预约并查看预约记录 |
| WEB-006 | `shouldCheckInReservation` | 预约签到 | 待签到预约可签到并变为使用中 |
| WEB-007 | `shouldCancelReservation` | 取消预约 | 未开始的预约可取消并变为已取消 |
| WEB-008 | `shouldSubmitIssue` | 问题上报 | 能选择问题类型、提交描述并看到上报记录 |
| WEB-009 | `shouldShowProfileCreditScore` | 个人中心 | 页面展示信用分 |

## 功能覆盖率说明

按学生端核心功能点统计，当前自动化测试覆盖了：

注册、登录、浏览自习室、查看并选择空座、创建预约、查看我的预约、签到、取消预约、问题上报、查看信用分，共 `10/12` 项，覆盖率约为 `83%`，已超过 Web 自动化测试要求的 `70%`。

说明：管理员端和超级管理员端功能不在此 Web 自动化测试范围内；如果按系统全部角色功能统一计算，当前自动化测试不足 `70%`。

## 驱动说明

测试启动时会优先使用：

```text
drivers/msedgedriver.exe
```

如果当前机器的 Edge 版本与驱动版本不一致，请从以下地址下载对应版本的 `edgedriver_win64.zip`，将 `msedgedriver.exe` 解压到 `drivers/` 目录：

```text
https://developer.microsoft.com/en-us/microsoft-edge/tools/webdriver/
```

## 目录结构

```text
autolize/
├─ pom.xml
├─ README.md
├─ drivers/
│  └─ msedgedriver.exe
└─ src/test/java/cn/swust/cqa/demo/uitest/
   └─ SeatReservationWebTest.java
```
