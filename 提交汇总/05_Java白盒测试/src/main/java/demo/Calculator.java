package demo;

/**
 * 计算器示例类，提供基础算术运算。
 *
 * @author 吴大炜
 */
public class Calculator {

    /**
     * 两数相加。
     *
     * @param a 加数
     * @param b 被加数
     * @return 两数之和
     */
    public int add(int a, int b) {
        return a + b;
    }

    /**
     * 返回两个整数中的较大值。
     *
     * @param a 第一个整数
     * @param b 第二个整数
     * @return 较大值，相等时返回 a
     */
    public int max(int a, int b) {
        if (a >= b) {
            return a;
        }
        return b;
    }

    /**
     * 两数相除。
     *
     * @param a 被除数
     * @param b 除数
     * @return 商
     * @throws IllegalArgumentException 除数为 0 时抛出
     */
    public int divide(int a, int b) {
        if (b == 0) {
            throw new IllegalArgumentException("除数不能为0");
        }
        return a / b;
    }
}
