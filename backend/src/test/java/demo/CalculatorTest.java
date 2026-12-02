package demo;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.mockito.Mockito;

/**
 * Calculator 单元测试，覆盖加法、取大值和除法的正常与异常分支。
 *
 * @author 吴大炜
 */
class CalculatorTest {

    private final Calculator calculator = new Calculator();

    @ParameterizedTest(name = "add({0}, {1}) == {2}")
    @CsvSource({"2,3,5", "-2,3,1", "0,0,0", "600000,400000,1000000"})
    @DisplayName("参数化测试：多组数据验证加法")
    void addReturnsSum(int a, int b, int expected) {
        int actual = calculator.add(a, b);
        assertAll(
                () -> assertEquals(expected, actual),
                () -> assertEquals(expected, calculator.add(b, a))
        );
    }

    @Test
    @DisplayName("正负相加结果为负")
    void addPositiveAndNegativeReturnsNegative() {
        assertEquals(-5, calculator.add(2, -7));
    }

    @Test
    @DisplayName("第一个数大于等于第二个数时返回第一个数")
    void maxReturnsFirstWhenGreaterOrEqual() {
        assertAll(
                () -> assertEquals(9, calculator.max(9, 3)),
                () -> assertEquals(5, calculator.max(5, 5))
        );
    }

    @Test
    @DisplayName("第二个数更大时返回第二个数")
    void maxReturnsSecondWhenGreater() {
        assertEquals(8, calculator.max(2, 8));
    }

    @Test
    @DisplayName("整数除法返回商")
    void divideReturnsQuotient() {
        int actual = calculator.divide(7, 2);
        assertEquals(3, actual);
        assertTrue(actual > 0, "两个正数相除，商应为正数");
    }

    @Test
    @DisplayName("除数为0时抛出非法参数异常")
    void divideByZeroThrows() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> calculator.divide(1, 0));
        assertNotNull(ex.getMessage(), "异常信息不应为空");
        assertEquals("除数不能为0", ex.getMessage());
    }

    @Test
    @DisplayName("Mock 插桩：加法调用按桩值返回并被验证")
    void addWithMockedCalculatorUsesStubbedValue() {
        Calculator mockedCalculator = Mockito.mock(Calculator.class);
        Mockito.when(mockedCalculator.add(1, 2)).thenReturn(3);

        int actual = mockedCalculator.add(1, 2);

        assertEquals(3, actual);
        Mockito.verify(mockedCalculator).add(1, 2);
    }
}
