package TV737.hypixelkb;

public final class MathUtil {
    private MathUtil() {}

    public static int floor(double value) {
        int i = (int) value;
        return value < i ? i - 1 : i;
    }
}