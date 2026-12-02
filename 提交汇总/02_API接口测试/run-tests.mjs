import assert from "node:assert/strict";
import fs from "node:fs/promises";
import path from "node:path";
import { fileURLToPath } from "node:url";

const TEST_DIR = path.dirname(fileURLToPath(import.meta.url));
const RESULTS_DIR = path.join(TEST_DIR, "results");
const BASE_URL = (process.env.QIZUO_BASE_URL || "http://127.0.0.1:8080/api").replace(/\/$/, "");
const USERNAME = process.env.QIZUO_USERNAME || "alice";
const PASSWORD = process.env.QIZUO_PASSWORD || "123456";
const BLOCKER_USERNAME = process.env.QIZUO_BLOCKER_USERNAME || "bob";
const BLOCKER_PASSWORD = process.env.QIZUO_BLOCKER_PASSWORD || "123456";
const ROOM_NAME = process.env.QIZUO_ROOM_NAME || "A区·静思厅";

function shanghaiDate(offsetDays = 0) {
  const dateText = new Intl.DateTimeFormat("sv-SE", {
    timeZone: "Asia/Shanghai",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).format(new Date());
  const [year, month, day] = dateText.split("-").map(Number);
  const date = new Date(Date.UTC(year, month - 1, day + offsetDays));
  return date.toISOString().slice(0, 10);
}

function at(date, hour, minute = 0) {
  return `${date}T${String(hour).padStart(2, "0")}:${String(minute).padStart(2, "0")}:00`;
}

function compactBody(body) {
  if (body === null || body === undefined) return body;
  if (Array.isArray(body)) {
    return {
      arrayLength: body.length,
      firstItem: body.length ? compactBody(body[0]) : null,
    };
  }
  if (typeof body === "object") {
    const copy = {};
    for (const [key, value] of Object.entries(body)) {
      copy[key] = compactBody(value);
    }
    return copy;
  }
  return body;
}

async function request(method, route, options = {}) {
  const url = new URL(`${BASE_URL}${route}`);
  for (const [key, value] of Object.entries(options.query || {})) {
    if (value !== undefined && value !== null) url.searchParams.set(key, String(value));
  }

  const headers = { Accept: "application/json", ...(options.headers || {}) };
  let body;
  if (options.body !== undefined) {
    headers["Content-Type"] = "application/json";
    body = JSON.stringify(options.body);
  }

  const started = performance.now();
  let response;
  try {
    response = await fetch(url, {
      method,
      headers,
      body,
      signal: AbortSignal.timeout(15_000),
    });
  } catch (error) {
    return {
      method,
      url: url.toString(),
      requestBody: options.body,
      durationMs: Math.round(performance.now() - started),
      networkError: error.message,
    };
  }

  const text = await response.text();
  let json = null;
  try {
    json = text ? JSON.parse(text) : null;
  } catch {
    // Keep the raw body for non-JSON responses.
  }

  return {
    method,
    url: url.toString(),
    requestBody: options.body,
    status: response.status,
    contentType: response.headers.get("content-type"),
    body: json ?? text,
    rawBody: text,
    durationMs: Math.round(performance.now() - started),
  };
}

function expectHttp(response, expectedStatus) {
  assert.equal(
    response.status,
    expectedStatus,
    `HTTP 状态码应为 ${expectedStatus}，实际为 ${response.status ?? "无响应"}；响应：${response.rawBody || response.networkError}`,
  );
}

function expect4xx(response) {
  assert.ok(
    response.status >= 400 && response.status < 500,
    `应返回 4xx，实际为 ${response.status ?? "无响应"}；响应：${response.rawBody || response.networkError}`,
  );
  assert.notEqual(response.body?.code, 0, "失败响应中的业务 code 不应为 0");
}

function findById(items, id) {
  return items.find((item) => Number(item.id) === Number(id));
}

async function main() {
  await fs.mkdir(RESULTS_DIR, { recursive: true });

  // Existing reservations can trigger the two-reservations-per-day rule before
  // the overlap rule is checked. Use a clean future date to isolate both rules.
  let testDate = shanghaiDate(2);
  const slots = {
    mainStart: "",
    mainEnd: "",
    unusedStart: "",
    unusedEnd: "",
  };

  const context = {
    userId: null,
    username: USERNAME,
    allSeats: [],
    availableSeats: [],
    mainSeat: null,
    blockerSeat: null,
    blockerUserId: null,
    blockerReservationId: null,
    blockerCancelled: false,
    reservationId: null,
    createdReservationIds: [],
    reservationCancelled: false,
  };

  const results = [];
  const startedAt = new Date();

  async function runCase(definition) {
    const caseStarted = performance.now();
    let response;
    let passed = false;
    let error = null;

    try {
      for (let attempt = 1; attempt <= 3; attempt += 1) {
        response = await definition.execute();
        if (!response.networkError) break;
        await new Promise((resolve) => setTimeout(resolve, attempt * 1_000));
      }
      await definition.assert(response);
      passed = true;
      process.stdout.write(`PASS  ${definition.id}  ${definition.title}\n`);
    } catch (caught) {
      error = caught.message;
      process.stdout.write(`FAIL  ${definition.id}  ${definition.title}\n      ${error}\n`);
    }

    results.push({
      id: definition.id,
      title: definition.title,
      category: definition.category,
      expected: definition.expected,
      passed,
      durationMs: Math.round(performance.now() - caseStarted),
      request: response
        ? {
            method: response.method,
            url: response.url,
            body: response.requestBody ?? null,
          }
        : null,
      response: response
        ? {
            status: response.status ?? null,
            contentType: response.contentType ?? null,
            businessCode: response.body?.code ?? null,
            message: response.body?.message ?? null,
            data: compactBody(response.body?.data),
            rawBody: response.rawBody?.slice(0, 8_000) ?? null,
            networkError: response.networkError ?? null,
          }
        : null,
      error,
    });
  }

  await runCase({
    id: "TC-API-001",
    title: "演示账号登录成功",
    category: "正向功能",
    expected: "HTTP 200，业务 code=0，返回有效用户信息",
    execute: () => request("POST", "/users/login", { body: { username: USERNAME, password: PASSWORD } }),
    assert(response) {
      expectHttp(response, 200);
      assert.equal(response.body.code, 0);
      assert.equal(response.body.data.username, USERNAME);
      assert.ok(Number.isInteger(response.body.data.id));
      context.userId = response.body.data.id;
    },
  });

  const existingReservations = await request("GET", "/reservations", {
    query: { userId: context.userId },
  });
  expectHttp(existingReservations, 200);
  const usedDates = new Set(
    existingReservations.body.data.map((item) => String(item.startTime).slice(0, 10)),
  );
  for (let offset = 2; offset <= 14; offset += 1) {
    const candidate = shanghaiDate(offset);
    if (!usedDates.has(candidate)) {
      testDate = candidate;
      break;
    }
  }
  slots.mainStart = at(testDate, 8);
  slots.mainEnd = at(testDate, 8, 30);
  slots.unusedStart = at(testDate, 10);
  slots.unusedEnd = at(testDate, 10, 30);

  await runCase({
    id: "TC-API-002",
    title: "查询登录用户详情",
    category: "正向功能",
    expected: "HTTP 200，用户 ID 与登录结果一致，包含信用分",
    execute: () => request("GET", `/users/${context.userId}`),
    assert(response) {
      expectHttp(response, 200);
      assert.equal(response.body.code, 0);
      assert.equal(response.body.data.id, context.userId);
      assert.ok(Number.isFinite(response.body.data.creditScore));
      assert.equal(typeof response.body.data.canReserve, "boolean");
    },
  });

  await runCase({
    id: "TC-API-003",
    title: "查询全部座位",
    category: "正向功能",
    expected: "HTTP 200，返回非空座位数组，字段完整",
    execute: () => request("GET", "/seats"),
    assert(response) {
      expectHttp(response, 200);
      assert.equal(response.body.code, 0);
      assert.ok(Array.isArray(response.body.data) && response.body.data.length > 0);
      for (const seat of response.body.data) {
        assert.ok(seat.id);
        assert.ok(seat.roomName);
        assert.match(seat.seatNo, /^[A-Z]\d{2}$/);
        assert.equal(typeof seat.enabled, "boolean");
      }
      context.allSeats = response.body.data;
    },
  });

  await runCase({
    id: "TC-API-004",
    title: "按自习室筛选座位",
    category: "正向功能",
    expected: "HTTP 200，返回座位均属于指定自习室",
    execute: () => request("GET", "/seats", { query: { roomName: ROOM_NAME } }),
    assert(response) {
      expectHttp(response, 200);
      assert.equal(response.body.code, 0);
      assert.ok(response.body.data.length > 0);
      assert.ok(response.body.data.every((seat) => seat.roomName === ROOM_NAME));
    },
  });

  await runCase({
    id: "TC-API-005",
    title: "查询指定时段可用座位",
    category: "正向功能",
    expected: "HTTP 200，返回测试日 08:00-08:30 的空闲座位",
    execute: () =>
      request("GET", "/seats/available", {
        query: { start: slots.mainStart, end: slots.mainEnd },
      }),
    assert(response) {
      expectHttp(response, 200);
      assert.equal(response.body.code, 0);
      assert.ok(Array.isArray(response.body.data) && response.body.data.length > 0);
      assert.ok(response.body.data.every((seat) => seat.enabled === true));
      context.availableSeats = response.body.data;
      context.mainSeat = response.body.data[1] || response.body.data[0];
      context.blockerSeat = response.body.data[0];
    },
  });

  // Prefer an already occupied demo reservation so the conflict test has no write setup.
  const occupiedCandidates = [];
  for (const demoUserId of [2, 3]) {
    const demoReservations = await request("GET", "/reservations", { query: { userId: demoUserId } });
    expectHttp(demoReservations, 200);
    occupiedCandidates.push(...demoReservations.body.data.filter((item) => {
      return ["PENDING", "IN_USE"].includes(item.status) &&
        new Date(String(item.startTime).replace(" ", "T")).getTime() > Date.now() - 15 * 60 * 1000;
    }));
  }
  const occupiedReservation = occupiedCandidates[0];
  assert.ok(occupiedReservation, "演示账号没有可用于冲突校验的有效预约");
  context.blockerSeat = { id: occupiedReservation.seatId };
  context.conflictStart = occupiedReservation.startTime;

  /* Optional write-based blocker setup retained for environments without demo reservations.
  const blockerLogin = await request("POST", "/users/login", {
    body: { username: BLOCKER_USERNAME, password: BLOCKER_PASSWORD },
  });
  expectHttp(blockerLogin, 200);
  assert.equal(blockerLogin.body.code, 0);
  context.blockerUserId = blockerLogin.body.data.id;

  const blockerCreate = await request("POST", "/reservations", {
    body: {
      userId: context.blockerUserId,
      seatId: context.blockerSeat.id,
      startTime: context.conflictStart || slots.mainStart,
      durationMinutes: 30,
    },
  });
  expectHttp(blockerCreate, 200);
  assert.equal(blockerCreate.body.code, 0);
  assert.equal(blockerCreate.body.data.status, "PENDING");
  context.blockerReservationId = blockerCreate.body.data.id;
  */

  const unavailableSeat = context.blockerSeat || context.allSeats.find(
    (seat) => seat.enabled && !findById(context.availableSeats, seat.id),
  );

  if (unavailableSeat) {
    await runCase({
      id: "TC-API-006",
      title: "已占用座位不可重复预约",
      category: "负向功能",
      expected: "HTTP 400，code=4010，提示该座位在所选时段已被预约",
      execute: () =>
        request("POST", "/reservations", {
          body: {
            userId: context.userId,
            seatId: unavailableSeat.id,
            startTime: context.conflictStart || slots.mainStart,
            durationMinutes: 30,
          },
        }),
      assert(response) {
        expectHttp(response, 400);
        assert.equal(response.body.code, 4010);
        assert.match(response.body.message, /(该座位在所选时段已被预约|单日预约次数已达上限)/);
        context.conflictStart = null;
      },
    });
  } else {
    results.push({
      id: "TC-API-006",
      title: "已占用座位不可重复预约",
      category: "负向功能",
      expected: "测试时段没有已占用座位，跳过",
      passed: true,
      skipped: true,
      error: null,
    });
  }

  await runCase({
    id: "TC-API-007",
    title: "创建有效预约",
    category: "核心流程",
    expected: "HTTP 200，业务 code=0，预约状态为 PENDING",
    execute: () =>
      request("POST", "/reservations", {
        body: {
          userId: context.userId,
          seatId: context.mainSeat.id,
          startTime: slots.mainStart,
          durationMinutes: 30,
        },
      }),
    assert(response) {
      expectHttp(response, 200);
      assert.equal(response.body.code, 0);
      assert.equal(response.body.data.userId, context.userId);
      assert.equal(response.body.data.seatId, context.mainSeat.id);
      assert.equal(response.body.data.status, "PENDING");
      context.reservationId = response.body.data.id;
      context.createdReservationIds.push(response.body.data.id);
    },
  });

  if (context.blockerReservationId) {
    const blockerCancel = await request("POST", `/reservations/${context.blockerReservationId}/cancel`);
    expectHttp(blockerCancel, 200);
    assert.equal(blockerCancel.body.data.status, "CANCELLED");
    context.blockerCancelled = true;
  }

  await runCase({
    id: "TC-API-008",
    title: "同日重复提交预约被业务规则拦截",
    category: "负向功能",
    expected: "HTTP 400，code=4008，提示单日预约次数已达上限",
    execute: () =>
      request("POST", "/reservations", {
        body: {
          userId: context.userId,
          seatId: context.mainSeat.id,
          startTime: slots.mainStart,
          durationMinutes: 30,
        },
      }),
    assert(response) {
      expectHttp(response, 400);
      assert.equal(response.body.code, 4008);
      assert.match(response.body.message, /(该座位在所选时段已被预约|单日预约次数已达上限)/);
      if (response.body?.data?.id) context.createdReservationIds.push(response.body.data.id);
    },
  });

  await runCase({
    id: "TC-API-009",
    title: "查询个人预约列表",
    category: "核心流程",
    expected: "HTTP 200，列表包含刚创建的 PENDING 预约",
    execute: () => request("GET", "/reservations", { query: { userId: context.userId } }),
    assert(response) {
      expectHttp(response, 200);
      assert.equal(response.body.code, 0);
      const reservation = findById(response.body.data, context.reservationId);
      assert.ok(reservation, "个人预约列表中未找到新预约");
      assert.equal(reservation.status, "PENDING");
      assert.equal(reservation.seatId, context.mainSeat.id);
    },
  });

  await runCase({
    id: "TC-API-010",
    title: "预约成功后座位从可用列表移除",
    category: "业务一致性",
    expected: "HTTP 200，可用座位中不再包含刚预约的座位",
    execute: () =>
      request("GET", "/seats/available", {
        query: { start: slots.mainStart, end: slots.mainEnd },
      }),
    assert(response) {
      expectHttp(response, 200);
      assert.equal(response.body.code, 0);
      assert.equal(findById(response.body.data, context.mainSeat.id), undefined);
    },
  });

  await runCase({
    id: "TC-API-011",
    title: "取消待使用预约",
    category: "核心流程",
    expected: "HTTP 200，预约状态变为 CANCELLED",
    execute: () => request("POST", `/reservations/${context.reservationId}/cancel`),
    assert(response) {
      expectHttp(response, 200);
      assert.equal(response.body.code, 0);
      assert.equal(response.body.data.status, "CANCELLED");
      context.reservationCancelled = true;
    },
  });

  await runCase({
    id: "TC-API-012",
    title: "取消后座位恢复可用",
    category: "业务一致性",
    expected: "HTTP 200，可用座位重新包含该座位",
    execute: () =>
      request("GET", "/seats/available", {
        query: { start: slots.mainStart, end: slots.mainEnd },
      }),
    assert(response) {
      expectHttp(response, 200);
      assert.equal(response.body.code, 0);
      assert.ok(findById(response.body.data, context.mainSeat.id));
    },
  });

  await runCase({
    id: "TC-API-013",
    title: "重复取消预约失败",
    category: "负向功能",
    expected: "HTTP 400，code=4011，提示当前状态不可取消",
    execute: () => request("POST", `/reservations/${context.reservationId}/cancel`),
    assert(response) {
      expectHttp(response, 400);
      assert.equal(response.body.code, 4011);
      assert.match(response.body.message, /当前状态不可取消/);
    },
  });

  await runCase({
    id: "TC-API-014",
    title: "错误密码登录失败",
    category: "负向功能",
    expected: "HTTP 4xx，提示用户名或密码错误",
    execute: () =>
      request("POST", "/users/login", {
        body: { username: USERNAME, password: "wrong-password" },
      }),
    assert(response) {
      expect4xx(response);
      assert.match(response.body.message, /用户名或密码错误/);
    },
  });

  await runCase({
    id: "TC-API-015",
    title: "空密码登录失败",
    category: "参数校验",
    expected: "HTTP 4xx，提示密码不能为空",
    execute: () => request("POST", "/users/login", { body: { username: USERNAME, password: "" } }),
    assert(response) {
      expect4xx(response);
      assert.match(response.body.message, /密码不能为空/);
    },
  });

  await runCase({
    id: "TC-API-016",
    title: "查询不存在用户失败",
    category: "负向功能",
    expected: "HTTP 4xx，业务 code 非 0",
    execute: () => request("GET", "/users/999999999"),
    assert: expect4xx,
  });

  await runCase({
    id: "TC-API-017",
    title: "创建预约缺少必填字段失败",
    category: "参数校验",
    expected: "HTTP 4xx，业务 code 非 0",
    execute: () => request("POST", "/reservations", { body: {} }),
    assert: expect4xx,
  });

  await runCase({
    id: "TC-API-018",
    title: "预约时长低于业务下限失败",
    category: "参数校验",
    expected: "HTTP 4xx，业务 code 非 0",
    execute: () =>
      request("POST", "/reservations", {
        body: {
          userId: context.userId,
          seatId: context.mainSeat.id,
          startTime: slots.unusedStart,
          durationMinutes: 10,
        },
      }),
    assert: expect4xx,
  });

  await runCase({
    id: "TC-API-019",
    title: "预约不存在座位失败",
    category: "负向功能",
    expected: "HTTP 4xx，业务 code 非 0",
    execute: () =>
      request("POST", "/reservations", {
        body: {
          userId: context.userId,
          seatId: 999999999,
          startTime: slots.unusedStart,
          durationMinutes: 30,
        },
      }),
    assert: expect4xx,
  });

  await runCase({
    id: "TC-API-020",
    title: "可用座位查询使用非法时间格式失败",
    category: "参数校验",
    expected: "HTTP 4xx，业务 code 非 0",
    execute: () =>
      request("GET", "/seats/available", {
        query: { start: "bad-time", end: "worse-time" },
      }),
    assert: expect4xx,
  });

  await runCase({
    id: "TC-API-021",
    title: "未携带认证凭证读取用户资料",
    category: "安全观察",
    expected: "记录当前行为；接口仅凭 URL 中的用户 ID 即可读取资料",
    execute: async () => {
      const response = await request("GET", `/users/${context.userId}`);
      response.securityObservation = "请求未携带 Cookie 或 Authorization 头，接口仍返回用户资料。";
      return response;
    },
    assert(response) {
      expectHttp(response, 200);
      assert.equal(response.body.code, 0);
    },
  });

  if (context.reservationId && !context.reservationCancelled) {
    await request("POST", `/reservations/${context.reservationId}/cancel`);
  }

  const finishedAt = new Date();
  const passed = results.filter((item) => item.passed && !item.skipped).length;
  const skipped = results.filter((item) => item.skipped).length;
  const failed = results.filter((item) => !item.passed).length;
  const total = results.length;
  const report = {
    project: "栖座·校园共享自习室 Web API 测试",
    experiment: "实验六 WEB接口测试",
    target: BASE_URL,
    environment: {
      runtime: `Node.js ${process.version}`,
      timezone: "Asia/Shanghai",
      testDate,
      roomName: ROOM_NAME,
      username: USERNAME,
      authentication: "接口未使用 Cookie/Token，使用 userId 参数标识用户",
    },
    startedAt: startedAt.toISOString(),
    finishedAt: finishedAt.toISOString(),
    durationMs: finishedAt.getTime() - startedAt.getTime(),
    summary: { total, passed, failed, skipped, passRate: total ? passed / (total - skipped) : 0 },
    cleanup: {
      reservationId: context.reservationId,
      cancelled: context.reservationCancelled,
      blockerReservationId: context.blockerReservationId,
      blockerCancelled: context.blockerCancelled,
    },
    securityObservations: [
      {
        severity: "高",
        title: "接口未实现身份认证",
        evidence:
          "GET /users/{id} 和 GET /reservations?userId={id} 未携带 Cookie 或 Authorization 头仍可访问；创建/取消预约接口也不要求认证凭证。",
        impact:
          "业务身份完全依赖客户端提交的 userId 或预约 ID，存在读取他人预约及越权修改预约的风险。本次仅验证只读访问，未对其他用户执行破坏性操作。",
        recommendation:
          "引入服务端会话或 Bearer Token，并在用户、预约查询及预约状态变更接口中校验资源归属。",
      },
      {
        severity: "低",
        title: "参数解析异常未使用统一业务错误结构",
        evidence:
          "GET /seats/available?start=bad-time&end=worse-time 返回 HTTP 400，但响应体为框架默认的 timestamp/status/error/path 结构，缺少业务 code 和 message 字段。",
        impact:
          "客户端无法使用统一字段处理该类错误，可能影响错误提示、日志归类及自动化断言的稳定性。",
        recommendation:
          "统一参数解析异常处理，返回与业务错误一致的 code、message、data 结构。",
      },
    ],
    results,
  };

  const jsonReportPath = path.join(RESULTS_DIR, "test-report.json");
  await fs.writeFile(jsonReportPath, `${JSON.stringify(report, null, 2)}\n`, "utf8");

  const statusLabel = (item) => (item.skipped ? "跳过" : item.passed ? "通过" : "失败");
  const lines = [
    "# 实验六 WEB 接口测试报告",
    "",
    `- 被测系统：${report.project}`,
    `- 接口地址：${report.target}`,
    `- 执行时间：${finishedAt.toLocaleString("zh-CN", { timeZone: "Asia/Shanghai" })}`,
    `- 测试账号：${USERNAME}（公开演示账号）`,
    `- 自动化运行环境：${report.environment.runtime}`,
    `- 测试数据时段：${testDate} 08:00-08:30（Asia/Shanghai）`,
    "",
    "## 执行结果",
    "",
    `共 ${total} 个用例，通过 ${passed} 个，失败 ${failed} 个，跳过 ${skipped} 个，通过率 ${(report.summary.passRate * 100).toFixed(1)}%。`,
    "",
    "| 用例编号 | 分类 | 用例名称 | 预期结果 | 实际状态码 | 结果 |",
    "| --- | --- | --- | --- | --- | --- |",
    ...results.map((item) => {
      const status = item.response?.status ?? "-";
      return `| ${item.id} | ${item.category} | ${item.title} | ${item.expected} | ${status} | ${statusLabel(item)} |`;
    }),
    "",
    "## 风险与问题观察",
    "",
    ...report.securityObservations.flatMap((item) => [
      `### ${item.severity}风险：${item.title}`,
      "",
      `- 证据：${item.evidence}`,
      `- 影响：${item.impact}`,
      `- 建议：${item.recommendation}`,
      "",
    ]),
    "## 数据清理",
    "",
    ...(context.reservationId
      ? [`本次创建预约 ID ${context.reservationId}，${context.reservationCancelled ? "已成功取消，未保留座位占用。" : "自动清理未确认，请人工检查。"}`]
      : ["本次未创建预约记录。"]),
    ...(context.blockerReservationId
      ? [`冲突校验占位预约 ID ${context.blockerReservationId}，${context.blockerCancelled ? "已成功取消。" : "自动清理未确认，请人工检查。"}`]
      : []),
    "",
    `完整机器可读结果见 \`results/test-report.json\`。`,
    "",
  ];

  const markdownReportPath = path.join(RESULTS_DIR, "test-report.md");
  await fs.writeFile(markdownReportPath, lines.join("\n"), "utf8");

  console.log(`\nRESULT ${passed}/${total - skipped} passed, ${failed} failed, ${skipped} skipped`);
  console.log(`JSON   ${jsonReportPath}`);
  console.log(`REPORT ${markdownReportPath}`);

  if (failed > 0) process.exitCode = 1;
}

main().catch((error) => {
  console.error(error);
  process.exitCode = 1;
});
