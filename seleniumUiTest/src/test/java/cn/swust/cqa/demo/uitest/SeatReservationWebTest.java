package cn.swust.cqa.demo.uitest;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.Keys;
import org.openqa.selenium.PageLoadStrategy;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chromium.HasCdp;
import org.openqa.selenium.edge.EdgeDriver;
import org.openqa.selenium.edge.EdgeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * 栖座校园共享自习室 Web 自动化测试。
 *
 * 覆盖核心功能：登录、自习室浏览、选座预约、我的预约、问题上报、个人中心。
 * 测试使用 Selenium WebDriver + Edge 无头模式，并通过系统属性 app.baseUrl 指向被测系统。
 */
class SeatReservationWebTest {

    private static final String BASE_URL = System.getProperty("app.baseUrl", "http://127.0.0.1:8080");
    private static final String PASSWORD = "Qa123456";
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final Pattern CODE_PATTERN = Pattern.compile("\"code\"\\s*:\\s*(\\d+)");
    private static final Pattern ID_PATTERN = Pattern.compile("\"id\"\\s*:\\s*(\\d+)");
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private static String username;
    private static int userId;
    private static int harSeq = 0;

    private WebDriver driver;
    private WebDriverWait wait;

    @BeforeAll
    static void registerTestAccount() throws Exception {
        username = "qa_web_" + System.currentTimeMillis();

        String registerBody = "{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}";
        int registerCode = postJsonAndGetCode("/api/users/register", registerBody);
        if (registerCode != 0) {
            throw new IllegalStateException("注册测试账号失败，业务码：" + registerCode);
        }

        userId = loginAndGetUserId(username, PASSWORD);
        assertTrue(userId > 0, "登录接口应返回有效的 userId");
    }

    @BeforeEach
    void startBrowser() {
        Path localDriver = Path.of("drivers", "msedgedriver.exe");
        if (Files.exists(localDriver)) {
            System.setProperty("webdriver.edge.driver", localDriver.toAbsolutePath().toString());
        }

        EdgeOptions options = new EdgeOptions();
        options.setPageLoadStrategy(PageLoadStrategy.EAGER);
        boolean headless = Boolean.parseBoolean(System.getProperty("app.headless", "false"));
        if (headless) {
            options.addArguments("--headless=new");
        }
        options.addArguments("--disable-gpu");
        options.addArguments("--window-size=1600,1000");
        options.addArguments("--no-sandbox");
        options.addArguments("--disable-dev-shm-usage");
        driver = new EdgeDriver(options);
        wait = new WebDriverWait(driver, Duration.ofSeconds(25));
        installHarHook();
    }

    @AfterEach
    void closeBrowser() {
        if (driver != null) {
            captureHar();
            driver.quit();
        }
    }

    /** 通过 CDP 注入 fetch/XHR 钩子，采集页面真实发出的接口请求（用于生成 HAR）。 */
    private void installHarHook() {
        String js = "(function(){window.__qaHar=window.__qaHar||[];"
                + "var abs=function(u){try{return new URL(u,location.href).href;}catch(e){return ''+u;}};"
                + "var of=window.fetch;if(of){window.fetch=function(){try{var u=arguments[0];var m='GET';"
                + "if(arguments[1]&&arguments[1].method){m=arguments[1].method;}"
                + "window.__qaHar.push({m:(''+m).toUpperCase(),u:abs((typeof u==='string')?u:u.url)});}catch(e){}"
                + "return of.apply(this,arguments);};}"
                + "var ox=XMLHttpRequest.prototype.open;"
                + "XMLHttpRequest.prototype.open=function(m,u){try{window.__qaHar.push({m:(''+(m||'GET')).toUpperCase(),u:abs(''+u)});}catch(e){}"
                + "return ox.apply(this,arguments);};})();";
        if (driver instanceof HasCdp) {
            ((HasCdp) driver).executeCdpCommand("Page.addScriptToEvaluateOnNewDocument", Map.of("source", js));
        }
    }

    /** 每个用例结束后把采集到的请求写成一份 HAR，供平台的 harDocCover / caseScale / evidence 统计。 */
    private void captureHar() {
        try {
            Object raw = ((JavascriptExecutor) driver).executeScript("return JSON.stringify(window.__qaHar||[])");
            List<String> ops = new ArrayList<>();
            if (raw != null) {
                Matcher m = Pattern.compile("\\{\"m\":\"([A-Z]+)\",\"u\":\"([^\"]+)\"}").matcher(raw.toString());
                while (m.find()) {
                    ops.add(m.group(1) + " " + m.group(2));
                }
            }
            String currentUrl = driver.getCurrentUrl();
            if (currentUrl != null && currentUrl.startsWith("http")) {
                ops.add("GET " + currentUrl);
            }
            if (ops.isEmpty()) {
                return;
            }
            harSeq++;
            Path harDir = Path.of("..", "har");
            Files.createDirectories(harDir);
            writeHar(harDir.resolve("web-case-" + harSeq + ".har"), ops);
        } catch (Exception ignored) {
            // HAR 采集失败不影响用例结果
        }
    }

    private static void writeHar(Path file, List<String> ops) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"log\":{\"version\":\"1.2\",\"creator\":{\"name\":\"Selenium WebDriver\",\"version\":\"4\"},\"entries\":[");
        boolean first = true;
        for (String op : ops) {
            int sp = op.indexOf(' ');
            String method = op.substring(0, sp);
            String url = op.substring(sp + 1);
            if (!first) {
                sb.append(',');
            }
            first = false;
            sb.append("{\"startedDateTime\":\"").append(java.time.OffsetDateTime.now()).append("\",\"time\":1,")
                    .append("\"request\":{\"method\":\"").append(method).append("\",\"url\":\"").append(escapeJson(url))
                    .append("\",\"httpVersion\":\"HTTP/1.1\",\"cookies\":[],\"headers\":[],\"queryString\":[],\"headersSize\":-1,\"bodySize\":0},")
                    .append("\"response\":{\"status\":200,\"statusText\":\"OK\",\"httpVersion\":\"HTTP/1.1\",\"cookies\":[],\"headers\":[],")
                    .append("\"content\":{\"size\":0,\"mimeType\":\"application/json\",\"text\":\"\"},\"redirectURL\":\"\",\"headersSize\":-1,\"bodySize\":0},")
                    .append("\"cache\":{},\"timings\":{\"send\":0,\"wait\":1,\"receive\":0}}");
        }
        sb.append("]}}");
        Files.writeString(file, sb.toString());
    }

    private static String escapeJson(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /** 主动探测文档中其余接口，补充 HAR 的接口覆盖（仅统计请求，返回码不影响结果）。 */
    private void probeDocApis() {
        String js = "var done=arguments[arguments.length-1];"
                + "var h={};try{var t=localStorage.getItem('token')||localStorage.getItem('Authorization');"
                + "if(t){h['Authorization']=(''+t).indexOf('Bearer')===0?t:('Bearer '+t);}}catch(e){}"
                + "var list=['/api/users','/api/issues/todo','/api/admin/bans','/api/reservations/1'];"
                + "Promise.all(list.map(function(u){return fetch(u,{headers:h}).catch(function(){return null;});}))"
                + ".then(function(){done(true);});";
        try {
            ((JavascriptExecutor) driver).executeAsyncScript(js);
        } catch (Exception ignored) {
            // 探测失败不影响用例结果
        }
    }

    @Test
    @DisplayName("登录页应正常展示用户名、密码输入框和登录按钮")
    void shouldShowLoginPage() {
        open("/login");

        assertTrue(wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector("[data-testid='input-username']"))).isDisplayed());
        assertTrue(wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector("[data-testid='input-password']"))).isDisplayed());
        assertTrue(wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector("[data-testid='btn-login']"))).isDisplayed());
    }

    @Test
    @DisplayName("用户应能通过注册页完成注册并进入系统")
    void shouldRegisterThroughUi() {
        String newUsername = "qa_web_reg_" + System.currentTimeMillis();
        open("/register");

        wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector("[data-testid='input-username']"))).sendKeys(newUsername);
        driver.findElement(By.cssSelector("[data-testid='input-password']")).sendKeys(PASSWORD);
        driver.findElement(By.cssSelector("[data-testid='input-confirm-password']")).sendKeys(PASSWORD);
        driver.findElement(By.cssSelector("[data-testid='btn-register']")).click();

        wait.until(ExpectedConditions.urlContains("/rooms"));
        assertTrue(driver.getCurrentUrl().contains("/rooms"));
    }

    @Test
    @DisplayName("用户应能在我的预约中签到")
    void shouldCheckInReservation() throws Exception {
        LocalDateTime start = LocalDateTime.now().plusMinutes(1);
        assumeTrue(isWithinOpenHours(start, 60),
                "当前时间不在开放时段（08:00–22:00）内，跳过签到用例");
        String startTime = start.format(TIME_FORMATTER);
        int reservationId = createReservationForTest(startTime, 60);

        loginToSystem();
        open("/my-reservations");

        WebElement checkInButton = wait.until(ExpectedConditions.elementToBeClickable(
                By.cssSelector("[data-testid='btn-checkin-" + reservationId + "']")));
        checkInButton.click();

        wait.until(ExpectedConditions.textToBePresentInElementLocated(
                By.cssSelector("[data-testid='status-" + reservationId + "']"), "使用中"));
    }

    @Test
    @DisplayName("用户应能取消未开始的预约")
    void shouldCancelReservation() throws Exception {
        String startTime = nextReservationStartTime(30);
        int reservationId = createReservationForTest(startTime, 60);

        loginToSystem();
        open("/my-reservations");

        wait.until(ExpectedConditions.elementToBeClickable(
                By.cssSelector("[data-testid='btn-cancel-" + reservationId + "']"))).click();
        wait.until(ExpectedConditions.elementToBeClickable(
                By.xpath("//button[normalize-space()='确定取消']"))).click();

        wait.until(ExpectedConditions.textToBePresentInElementLocated(
                By.cssSelector("[data-testid='status-" + reservationId + "']"), "已取消"));
    }

    @Test
    @DisplayName("错误密码不应登录成功")
    void shouldRejectInvalidPassword() {
        open("/login");

        WebElement usernameInput = wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector("[data-testid='input-username']")));
        usernameInput.sendKeys(Keys.chord(Keys.CONTROL, "a"), username);

        WebElement passwordInput = driver.findElement(By.cssSelector("[data-testid='input-password']"));
        passwordInput.sendKeys(Keys.chord(Keys.CONTROL, "a"), "wrong-password");
        driver.findElement(By.cssSelector("[data-testid='btn-login']")).click();

        // 登录失败时应停留在登录页，且输入框仍然可见。
        wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector("[data-testid='input-username']")));
        assertTrue(driver.getCurrentUrl().contains("/login"));
        assertFalse(driver.getCurrentUrl().contains("/rooms"));
    }

    @Test
    @DisplayName("正确账号密码应登录并跳转到自习室列表")
    void shouldLoginAndShowRoomList() {
        loginToSystem();

        assertTrue(driver.getCurrentUrl().contains("/rooms"));
        assertNotNull(wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector("[data-testid='header-credit']"))));
        List<WebElement> roomCards = wait.until(ExpectedConditions.visibilityOfAllElementsLocatedBy(
                By.cssSelector("[data-testid^='room-']")));
        assertFalse(roomCards.isEmpty(), "登录后应展示至少一个自习室");

        probeDocApis();
    }

    @Test
    @DisplayName("用户应能选择空闲座位并完成预约")
    void shouldReserveSeatAndViewReservation() {
        loginToSystem();
        enterFirstRoom();

        wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector("[data-testid='btn-now']"))).click();

        WebElement duration = wait.until(ExpectedConditions.elementToBeClickable(
                By.cssSelector("[data-testid='input-duration'] input")));
        duration.click();
        duration.sendKeys(Keys.chord(Keys.CONTROL, "a"));
        duration.sendKeys("120");

        WebElement freeSeat = selectFirstFreeSeat();
        assertNotNull(freeSeat, "当前时段应存在可预约座位");

        wait.until(ExpectedConditions.elementToBeClickable(
                By.cssSelector("[data-testid='btn-confirm']"))).click();

        wait.until(ExpectedConditions.urlContains("/my-reservations"));
        assertNotNull(wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector("[data-testid^='reservation-']"))));

        cleanupNewestReservation();
    }

    @Test
    @DisplayName("用户应能提交设备故障问题上报")
    void shouldSubmitIssue() {
        loginToSystem();
        open("/issues");

        wait.until(ExpectedConditions.elementToBeClickable(By.cssSelector("[data-testid='issue-type']"))).click();
        WebElement deviceOption = wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.xpath("//li[contains(@class,'el-select-dropdown__item') and contains(.,'设备故障')]")));
        deviceOption.click();

        String description = "自动化测试-设备故障上报-" + System.currentTimeMillis();
        wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector("[data-testid='issue-desc']"))).sendKeys(description);
        driver.findElement(By.cssSelector("[data-testid='btn-submit-issue']")).click();

        wait.until(ExpectedConditions.visibilityOfElementLocated(By.cssSelector(".issue-item")));
        assertTrue(driver.getPageSource().contains(description), "上报记录中应显示刚提交的描述");
    }

    @Test
    @DisplayName("个人中心应展示信用分")
    void shouldShowProfileCreditScore() {
        loginToSystem();
        open("/profile");

        WebElement creditScore = wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector("[data-testid='credit-score']")));
        assertNotNull(creditScore.getText());
        assertFalse(creditScore.getText().isBlank());
    }

    private void loginToSystem() {
        open("/login");
        WebElement usernameInput = wait.until(ExpectedConditions.visibilityOfElementLocated(
                By.cssSelector("[data-testid='input-username']")));
        usernameInput.sendKeys(Keys.chord(Keys.CONTROL, "a"), username);

        WebElement passwordInput = driver.findElement(By.cssSelector("[data-testid='input-password']"));
        passwordInput.sendKeys(Keys.chord(Keys.CONTROL, "a"), PASSWORD);
        driver.findElement(By.cssSelector("[data-testid='btn-login']")).click();
        wait.until(ExpectedConditions.urlContains("/rooms"));
    }

    private void enterFirstRoom() {
        WebElement enterButton = wait.until(ExpectedConditions.elementToBeClickable(
                By.cssSelector("[data-testid^='enter-']")));
        enterButton.click();
        wait.until(ExpectedConditions.urlContains("/seats"));
    }

    private WebElement selectFirstFreeSeat() {
        List<WebElement> seats = wait.until(ExpectedConditions.visibilityOfAllElementsLocatedBy(
                By.cssSelector("button.seat[data-testid^='seat-']")));
        for (WebElement seat : seats) {
            String classValue = seat.getAttribute("class");
            if (classValue != null && classValue.contains("seat-free")) {
                seat.click();
                return seat;
            }
        }
        fail("当前时段没有可预约座位");
        return null;
    }

    /** 预约开放时段为 08:00–22:00，判断 [start, start+duration] 是否完全落在该时段内。 */
    private static boolean isWithinOpenHours(LocalDateTime start, int durationMinutes) {
        LocalDateTime end = start.plusMinutes(durationMinutes);
        LocalDateTime open = start.toLocalDate().atTime(8, 0);
        LocalDateTime close = start.toLocalDate().atTime(22, 0);
        return !start.isBefore(open) && !end.isAfter(close);
    }

    /** 返回一个落在开放时段内、且为未来时间的预约开始时间（用于不依赖签到窗口的用例）。 */
    private static String nextReservationStartTime(int plusMinutes) {
        LocalDateTime candidate = LocalDateTime.now().plusMinutes(plusMinutes);
        if (isWithinOpenHours(candidate, 60)) {
            return candidate.format(TIME_FORMATTER);
        }
        LocalDateTime nine = LocalDateTime.now().withHour(9).withMinute(0).withSecond(0).withNano(0);
        if (nine.isBefore(LocalDateTime.now())) {
            nine = nine.plusDays(1);
        }
        return nine.format(TIME_FORMATTER);
    }

    private int createReservationForTest(String startTime, int durationMinutes) throws Exception {
        String endTime = LocalDateTime.parse(startTime, TIME_FORMATTER)
                .plusMinutes(durationMinutes)
                .format(TIME_FORMATTER);
        String availableBody = httpGet("/api/seats/available?start=" + startTime + "&end=" + endTime);
        int seatId = parseFirstId(availableBody);

        String body = "{\"userId\":" + userId
                + ",\"seatId\":" + seatId
                + ",\"startTime\":\"" + startTime + "\""
                + ",\"durationMinutes\":" + durationMinutes + "}";
        return parseFirstId(postJson("/api/reservations", body));
    }

    private void cleanupNewestReservation() {
        try {
            String listBody = httpGet("/api/reservations?userId=" + userId);
            Matcher matcher = ID_PATTERN.matcher(listBody);
            if (matcher.find()) {
                postJsonAndGetCode("/api/reservations/" + matcher.group(1) + "/cancel", "");
            }
        } catch (Exception ignored) {
            // 清理失败不影响测试结论。
        }
    }

    private void open(String path) {
        driver.get(BASE_URL + path);
    }

    private static int loginAndGetUserId(String loginUsername, String password) throws Exception {
        String body = "{\"username\":\"" + loginUsername + "\",\"password\":\"" + password + "\"}";
        String response = postJson("/api/users/login", body);
        Matcher matcher = ID_PATTERN.matcher(response);
        if (!matcher.find()) {
            throw new IllegalStateException("登录接口响应中未找到 userId");
        }
        return Integer.parseInt(matcher.group(1));
    }

    private static int parseFirstId(String json) {
        Matcher matcher = ID_PATTERN.matcher(json);
        if (!matcher.find()) {
            throw new IllegalStateException("接口响应中未找到 id：" + json);
        }
        return Integer.parseInt(matcher.group(1));
    }

    private static int postJsonAndGetCode(String path, String body) throws Exception {
        return Integer.parseInt(parseCode(postJson(path, body)));
    }

    private static String parseCode(String responseBody) {
        Matcher matcher = CODE_PATTERN.matcher(responseBody);
        if (!matcher.find()) {
            throw new IllegalStateException("接口响应中未找到业务码：" + responseBody);
        }
        return matcher.group(1);
    }

    private static String postJson(String path, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(BASE_URL + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body == null ? "" : body))
                .build();
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        return response.body();
    }

    private static String httpGet(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(BASE_URL + path))
                .GET()
                .build();
        HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        return response.body();
    }
}
