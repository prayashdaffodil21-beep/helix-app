package com.helix.app.gesture;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class GestureEngine {

    // ---------------- Tuning (change these if gestures feel too hard/easy) ----------------
    static final float SWIPE_MIN_TRAVEL = 0.12f;   // hand travel (fraction of camera frame) for a sweep
    static final long SWIPE_WINDOW_MS = 600;       // a sweep must finish within this time
    static final boolean FRONT_CAMERA = true;      // set false if left/right are reversed
    static final float STILL_MAX = 0.07f;          // hand may drift this much while holding a pose
    static final long CIRCLE_WINDOW_MS = 1600;     // a circle must be drawn within this time
    static final float CIRCLE_MIN_RADIUS = 0.03f;  // smallest circle (fraction of frame)
    static final double CIRCLE_MIN_ANGLE = 5.0;    // radians turned (about 290 degrees)

    public static class Pt {
        public final float x, y;

        public Pt(float x, float y) {
            this.x = x;
            this.y = y;
        }
    }

    public enum Swipe {
        LEFT, RIGHT, UP, DOWN
    }

    public enum Gesture {
        NONE, FIST, OPEN_PALM, POINT, TWO_UP, THREE_UP,
        THUMBS_UP, THUMBS_DOWN, SHAKA, ROCK, L_SHAPE,
        PINCH_INDEX, PINCH_MIDDLE, PINCH_RING, PINCH_PINKY
    }

    public interface Actions {
        void lock();
        void wake();
        void home();
        void back();
        void recents();
        void notifications();
        void tap();
        void swipe(Swipe dir);
        void launch(String pkg);
        void volumeUp();
        void volumeDown();
        void screenshot();
        void playPause();
        void nextTrack();
        void prevTrack();
        void quickSettings();
        void flashlight();
    }

    /** Called every time a gesture triggers an action (used for vibration + notification text). */
    public interface Listener {
        void onGesture(String label);
    }

    public static class AppMap {

        private final SharedPreferences sp;

        public AppMap(Context c) {
            sp = c.getSharedPreferences(
                "helix_apps", Context.MODE_PRIVATE
            );
        }

        public String get(Gesture g) {
            return sp.getString(g.name(), null);
        }

        public void set(Gesture g, String pkg) {
            sp.edit().putString(g.name(), pkg).apply();
        }
    }

    private static float d(Pt a, Pt b) {
        return (float) Math.hypot(
            a.x - b.x, a.y - b.y
        );
    }

    private static boolean ext(
        List<Pt> p, int tip, int pip
    ) {
        return d(p.get(tip), p.get(0)) >
            d(p.get(pip), p.get(0)) * 1.1f;
    }

    public static Gesture classify(List<Pt> p) {

        if (p == null || p.size() < 21)
            return Gesture.NONE;

        float palm = d(p.get(0), p.get(9));

        if (palm < 1e-4f)
            return Gesture.NONE;

        boolean idx = ext(p, 8, 6);
        boolean mid = ext(p, 12, 10);
        boolean ring = ext(p, 16, 14);
        boolean pnk = ext(p, 20, 18);

        boolean thumb =
            d(p.get(4), p.get(17)) >
            d(p.get(3), p.get(17)) * 1.1f;

        boolean[] f = {idx, mid, ring, pnk};

        int n = 0;

        for (boolean b : f) {
            if (b) n++;
        }

        int[] tips = {8, 12, 16, 20};

        int best = 0;
        float bd = Float.MAX_VALUE;

        for (int i = 0; i < 4; i++) {
            float dd = d(p.get(4), p.get(tips[i]));

            if (dd < bd) {
                bd = dd;
                best = i;
            }
        }

        int othersUp = 0;

        for (int i = 0; i < 4; i++) {
            if (i != best && f[i])
                othersUp++;
        }

        if (bd < palm * 0.28f && othersUp >= 1) {
            Gesture[] pg = {
                Gesture.PINCH_INDEX,
                Gesture.PINCH_MIDDLE,
                Gesture.PINCH_RING,
                Gesture.PINCH_PINKY
            };

            return pg[best];
        }

        if (n == 0 && thumb &&
            p.get(4).y < p.get(2).y - palm * 0.3f)
            return Gesture.THUMBS_UP;

        if (n == 0 && thumb &&
            p.get(4).y > p.get(2).y + palm * 0.3f)
            return Gesture.THUMBS_DOWN;

        if (n == 0)
            return Gesture.FIST;

        if (n >= 3 && idx && mid && ring && pnk)
            return Gesture.OPEN_PALM;

        if (n == 1 && idx && thumb)
            return Gesture.L_SHAPE;

        if (n == 1 && idx)
            return Gesture.POINT;

        if (n == 2 && idx && pnk)
            return Gesture.ROCK;

        if (n == 2 && idx && mid)
            return Gesture.TWO_UP;

        if (n == 3 && idx && mid && ring)
            return Gesture.THREE_UP;

        if (n == 1 && pnk && thumb)
            return Gesture.SHAKA;

        return Gesture.NONE;
    }

    /** Detects a fast hand sweep in four directions. */
    public static class SwipeDetector {

        private static class S {
            final long t;
            final float x, y;

            S(long t, float x, float y) {
                this.t = t;
                this.x = x;
                this.y = y;
            }
        }

        private final ArrayDeque<S> buf =
            new ArrayDeque<>();

        private final boolean frontCamera;

        public SwipeDetector(boolean frontCamera) {
            this.frontCamera = frontCamera;
        }

        public void reset() {
            buf.clear();
        }

        public Swipe update(long t, Pt c) {

            buf.addLast(new S(t, c.x, c.y));

            while (!buf.isEmpty() &&
                t - buf.peekFirst().t > SWIPE_WINDOW_MS) {
                buf.removeFirst();
            }

            if (buf.size() < 3)
                return null;

            float dx =
                (buf.peekLast().x - buf.peekFirst().x) *
                (frontCamera ? -1f : 1f);

            float dy =
                buf.peekLast().y - buf.peekFirst().y;

            float ax = Math.abs(dx);
            float ay = Math.abs(dy);

            Swipe result = null;

            if (ax > SWIPE_MIN_TRAVEL && ax > ay * 1.3f)
                result = dx > 0 ? Swipe.RIGHT : Swipe.LEFT;

            else if (ay > SWIPE_MIN_TRAVEL && ay > ax * 1.3f)
                result = dy > 0 ? Swipe.DOWN : Swipe.UP;

            if (result != null)
                buf.clear();

            return result;
        }
    }

    /** Detects a circle drawn in the air. Returns +1 clockwise, -1 counter-clockwise, 0 none. */
    public static class CircleDetector {

        private final ArrayDeque<double[]> buf =
            new ArrayDeque<>();

        private final boolean frontCamera;

        public CircleDetector(boolean frontCamera) {
            this.frontCamera = frontCamera;
        }

        public void reset() {
            buf.clear();
        }

        public int update(long t, Pt c) {

            buf.addLast(new double[]{t, c.x, c.y});

            while (!buf.isEmpty() &&
                t - (long) buf.peekFirst()[0] > CIRCLE_WINDOW_MS) {
                buf.removeFirst();
            }

            int n = buf.size();

            if (n < 6)
                return 0;

            double mx = 0, my = 0;

            for (double[] p : buf) {
                mx += frontCamera ? -p[1] : p[1];
                my += p[2];
            }

            mx /= n;
            my /= n;

            double sumR = 0;
            double minR = Double.MAX_VALUE;
            double total = 0;
            double prev = 0;
            boolean first = true;

            for (double[] p : buf) {
                double dx = (frontCamera ? -p[1] : p[1]) - mx;
                double dy = p[2] - my;
                double r = Math.hypot(dx, dy);

                sumR += r;
                minR = Math.min(minR, r);

                double a = Math.atan2(dy, dx);

                if (!first) {
                    double da = a - prev;

                    while (da > Math.PI) da -= 2 * Math.PI;
                    while (da < -Math.PI) da += 2 * Math.PI;

                    total += da;
                }

                prev = a;
                first = false;
            }

            double meanR = sumR / n;

            if (meanR < CIRCLE_MIN_RADIUS || minR < meanR * 0.4)
                return 0;

            if (total >= CIRCLE_MIN_ANGLE) {
                buf.clear();
                return 1;
            }

            if (total <= -CIRCLE_MIN_ANGLE) {
                buf.clear();
                return -1;
            }

            return 0;
        }
    }

    public static class Controller {

        private final Actions act;
        private final AppMap apps;
        private Listener listener;

        private Gesture cur = Gesture.NONE;

        private long since = 0;
        private long lastAction = 0;
        private long lastPalm = 0;
        private long lastTwo = 0;
        private long lastPoint = 0;

        private float anchorX = 0;
        private float anchorY = 0;

        private boolean fired = false;

        private final SwipeDetector palmSwipes =
            new SwipeDetector(FRONT_CAMERA);

        private final SwipeDetector twoSwipes =
            new SwipeDetector(FRONT_CAMERA);

        private final CircleDetector circle =
            new CircleDetector(FRONT_CAMERA);

        private final Map<Gesture, Long> holdMs =
            new EnumMap<>(Gesture.class);

        public Controller(Actions act, AppMap apps) {

            this.act = act;
            this.apps = apps;

            holdMs.put(Gesture.FIST, 600L);
            holdMs.put(Gesture.OPEN_PALM, 1200L);
            holdMs.put(Gesture.TWO_UP, 500L);
            holdMs.put(Gesture.THREE_UP, 500L);
            holdMs.put(Gesture.THUMBS_UP, 500L);
            holdMs.put(Gesture.THUMBS_DOWN, 500L);
            holdMs.put(Gesture.SHAKA, 600L);
            holdMs.put(Gesture.ROCK, 500L);
            holdMs.put(Gesture.L_SHAPE, 1000L);
            holdMs.put(Gesture.POINT, 500L);

            holdMs.put(Gesture.PINCH_INDEX, 100L);
            holdMs.put(Gesture.PINCH_MIDDLE, 250L);
            holdMs.put(Gesture.PINCH_RING, 250L);
            holdMs.put(Gesture.PINCH_PINKY, 250L);
        }

        public void setListener(Listener l) {
            this.listener = l;
        }

        public void reset() {
            cur = Gesture.NONE;
            fired = false;
            palmSwipes.reset();
            twoSwipes.reset();
            circle.reset();
        }

        private void emit(String label) {
            if (listener != null)
                listener.onGesture(label);
        }

        private static boolean needsStill(Gesture g) {
            return g != Gesture.OPEN_PALM &&
                g != Gesture.PINCH_INDEX &&
                g != Gesture.PINCH_MIDDLE &&
                g != Gesture.PINCH_RING &&
                g != Gesture.PINCH_PINKY;
        }

        public void onFrame(long t, List<Pt> lm) {

            if (lm == null || lm.size() < 21) {
                reset();
                return;
            }

            Gesture g = classify(lm);
            Pt c = lm.get(9);

            // 1) Open-palm sweep: swipe on screen
            if (g == Gesture.OPEN_PALM) {

                lastPalm = t;

                Swipe s = palmSwipes.update(t, c);

                if (s != null) {
                    if (t - lastAction > 500) {
                        act.swipe(s);
                        emit("Swipe " + s.name().toLowerCase());
                        lastAction = t;
                        fired = true;
                    }
                    return;
                }

            } else if (t - lastPalm > 400) {
                palmSwipes.reset();
            }

            // 2) Two-finger sweep: left/right = previous/next track, up/down = volume
            if (g == Gesture.TWO_UP) {

                lastTwo = t;

                Swipe s = twoSwipes.update(t, c);

                if (s != null) {
                    if (t - lastAction > 500) {
                        switch (s) {
                            case LEFT:
                                act.prevTrack();
                                emit("Previous track");
                                break;
                            case RIGHT:
                                act.nextTrack();
                                emit("Next track");
                                break;
                            case UP:
                                act.volumeUp();
                                emit("Volume up");
                                break;
                            default:
                                act.volumeDown();
                                emit("Volume down");
                                break;
                        }
                        lastAction = t;
                        fired = true;
                    }
                    return;
                }

            } else if (t - lastTwo > 400) {
                twoSwipes.reset();
            }

            // 3) Index finger drawing a circle: clockwise = quick settings, counter-clockwise = flashlight
            if (g == Gesture.POINT) {

                lastPoint = t;

                int dir = circle.update(t, lm.get(8));

                if (dir != 0) {
                    if (t - lastAction > 800) {
                        if (dir > 0) {
                            act.quickSettings();
                            emit("Circle: quick settings");
                        } else {
                            act.flashlight();
                            emit("Circle: flashlight");
                        }
                        lastAction = t;
                        fired = true;
                    }
                    return;
                }

            } else if (t - lastPoint > 400) {
                circle.reset();
            }

            // 4) Hold-still poses
            if (g != cur) {
                cur = g;
                since = t;
                fired = false;
                anchorX = c.x;
                anchorY = c.y;
                return;
            }

            Long need = holdMs.get(g);

            if (need == null)
                return;

            if (!fired && needsStill(g) &&
                Math.hypot(c.x - anchorX, c.y - anchorY) > STILL_MAX) {
                since = t;
                anchorX = c.x;
                anchorY = c.y;
                return;
            }

            if (fired ||
                t - since < need ||
                t - lastAction < 550) {
                return;
            }

            fired = true;
            lastAction = t;

            switch (g) {

                case FIST:
                    act.lock();
                    emit("Fist: lock");
                    break;

                case OPEN_PALM:
                    act.wake();
                    emit("Palm: wake");
                    break;

                case TWO_UP:
                    act.home();
                    emit("Two fingers: home");
                    break;

                case THREE_UP:
                    act.recents();
                    emit("Three fingers: recents");
                    break;

                case THUMBS_UP:
                    act.back();
                    emit("Thumbs up: back");
                    break;

                case THUMBS_DOWN:
                    act.volumeDown();
                    emit("Thumbs down: volume down");
                    break;

                case SHAKA:
                    act.notifications();
                    emit("Shaka: notifications");
                    break;

                case ROCK:
                    act.volumeUp();
                    emit("Rock: volume up");
                    break;

                case L_SHAPE:
                    act.screenshot();
                    emit("L shape: screenshot");
                    break;

                case POINT:
                    act.playPause();
                    emit("Point: play/pause");
                    break;

                case PINCH_INDEX:
                    act.tap();
                    emit("Pinch: tap");
                    break;

                case PINCH_MIDDLE:
                case PINCH_RING:
                case PINCH_PINKY: {

                    String pkg = apps.get(g);

                    if (pkg != null) {
                        act.launch(pkg);
                        emit("Pinch: open app");
                    }

                    break;
                }

                default:
                    break;
            }
        }
    }
}
