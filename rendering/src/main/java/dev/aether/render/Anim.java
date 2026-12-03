package dev.aether.render;

/** Frame-rate independent animated value used by hover, press and panel transitions. */
public final class Anim {

    private float value;
    private float target;
    private float speed = 14f;

    public Anim() {
        this(0f);
    }

    public Anim(float initial) {
        this.value = initial;
        this.target = initial;
    }

    public Anim speed(float speed) {
        this.speed = speed;
        return this;
    }

    public void set(float target) {
        this.target = target;
    }

    public void snap(float value) {
        this.value = value;
        this.target = value;
    }

    public float target() {
        return target;
    }

    public float get() {
        return value;
    }

    public boolean settled() {
        return Math.abs(target - value) < 0.0005f;
    }

    public float update(float deltaSeconds) {
        value = Easing.approach(value, target, speed, deltaSeconds);
        if (Math.abs(target - value) < 0.0005f) value = target;
        return value;
    }
}
