package dev.aether.render;

/** Pure easing functions on a 0..1 timeline. */
public final class Easing {

    private Easing() {
    }

    public static float clamp01(double t) {
        return (float) Math.max(0, Math.min(1, t));
    }

    public static float linear(float t) {
        return clamp01(t);
    }

    public static float outCubic(float t) {
        float x = 1 - clamp01(t);
        return 1 - x * x * x;
    }

    public static float outQuint(float t) {
        float x = 1 - clamp01(t);
        return 1 - x * x * x * x * x;
    }

    public static float outExpo(float t) {
        float x = clamp01(t);
        return x >= 1 ? 1 : (float) (1 - Math.pow(2, -10 * x));
    }

    public static float inOutCubic(float t) {
        float x = clamp01(t);
        return x < 0.5f ? 4 * x * x * x : 1 - (float) Math.pow(-2 * x + 2, 3) / 2;
    }

    public static float outBack(float t) {
        float x = clamp01(t);
        float c1 = 1.70158f;
        float c3 = c1 + 1;
        return 1 + c3 * (float) Math.pow(x - 1, 3) + c1 * (float) Math.pow(x - 1, 2);
    }

    public static float outElastic(float t) {
        float x = clamp01(t);
        if (x == 0 || x == 1) return x;
        float c4 = (2 * (float) Math.PI) / 3;
        return (float) (Math.pow(2, -10 * x) * Math.sin((x * 10 - 0.75) * c4) + 1);
    }

    /** Frame-rate independent exponential approach. */
    public static float approach(float current, float target, float speed, float deltaSeconds) {
        if (speed <= 0) return target;
        float factor = 1 - (float) Math.exp(-speed * Math.max(0, deltaSeconds));
        return current + (target - current) * factor;
    }
}
