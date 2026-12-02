package cn.swust.cqa.demo;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/**
 * 应用启动类测试，验证 main 方法可正常启动 Spring 上下文。
 *
 * @author 吴大炜
 */
class DemoApplicationTest {

    @Test
    @DisplayName("main 方法可正常启动应用")
    void mainStartsApplication() {
        assertDoesNotThrow(() -> DemoApplication.main(new String[]{
                "--spring.main.web-application-type=none",
                "--server.port=0"
        }));
    }
}
