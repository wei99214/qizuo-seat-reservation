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
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.Keys;
import org.openqa.selenium.PageLoadStrategy;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.edge.EdgeDriver;
import org.openqa.selenium.edge.EdgeOptions;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * 栖座校园共享自习室 Web 自动化测试。
 *
 * 覆盖核心功能：登录、自习室浏览、选座预约、我的预约、问题上报、个人中心。
 * 测试使用 Selenium WebDriver + Edge 无头模式，并通过系统属性 app.baseUrl 指向被测系统。
 */
class SeatReservationWebTest {

    private static final String BASE_URL = System.getProperty("app.baseUrl", "https://35e58377.r22.cpolar.top");
    private static final String PASSWORD = "Qa123456";
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final Pattern CODE_PATTERN = Pattern.compile("\"code\"\\s*:\\s*(\\d+)");
    private static final Pattern ID_PATTERN = Pattern.compile("\"id\"\\s*:\\s*(\\d+)");
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private static String username;
    private static int userId;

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
    }

    @AfterEach
    void closeBrowser() {
        if (driver != null) {
            driver.quit();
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
        String startTime = LocalDateTime.now().plusMinutes(1).format(TIME_FORMATTER);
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
        String startTime = LocalDateTime.now().plusMinutes(30).format(TIME_FORMATTER);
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
