package com.helix.app.gesture;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class GestureEngine {

    static final float SWIPE_MIN_TRAVEL = 0.12f;
    static final long SWIPE_WINDOW_MS = 600;
    static final boolean FRONT_CAMERA = true;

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

        // Index-thumb pinch is the primary tap gesture. Detect it even
        // when the remaining fingers are curled, so a natural pinch works.
        if (best == 0 && bd < palm * 0.30f)
            return Gesture.PINCH_INDEX;

        // Other finger pinches remain app-launch shortcuts and require
        // at least one other finger to be extended to reduce false taps.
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

    public static class Controller {

        private final Actions act;
        private final AppMap apps;

        private Gesture cur = Gesture.NONE;

        private long since = 0;
        private long lastAction = 0;
        private boolean fired = false;
        private long volumeLastStep = 0;

        private final SwipeDetector swipes =
            new SwipeDetector(FRONT_CAMERA);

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

        public void onFrame(long t, List<Pt> lm) {

            if (lm == null || lm.size() < 21) {
                cur = Gesture.NONE;
                fired = false;
                swipes.reset();
                return;
            }

            Gesture g = classify(lm);

            // Curl-to-scroll mode: make a fist (curl fingers in), then
            // move the curled hand left/right/up/down. One swipe is sent
            // per curl so normal gestures are not repeatedly triggered.
            // Opening the hand releases the mode.
            if (g == Gesture.FIST) {
                Swipe direction = swipes.update(t, lm.get(9));
                if (direction != null && !fired && t - lastAction > 550) {
                    act.swipe(direction);
                    lastAction = t;
                    fired = true;
                    return;
                }
            } else {
                swipes.reset();
            }

            if (g != cur) {
                cur = g;
                since = t;
                fired = false;
                volumeLastStep = 0;
                return;
            }

            // Hold ROCK for volume up or THUMBS_DOWN for volume down.
            // Start quickly, then repeat at a controlled rate while held.
            if (g == Gesture.ROCK || g == Gesture.THUMBS_DOWN) {
                if (t - since >= 250 &&
                    (volumeLastStep == 0 || t - volumeLastStep >= 180)) {
                    if (g == Gesture.ROCK) act.volumeUp();
                    else act.volumeDown();
                    volumeLastStep = t;
                }
                return;
            }

            Long need = holdMs.get(g);

            if (need == null || fired ||
                t - since < need ||
                t - lastAction < 550) {
                return;
            }

            fired = true;
            lastAction = t;

            switch (g) {

                case FIST:
                    act.lock();
                    break;

                case OPEN_PALM:
                    act.wake();
                    break;

                case TWO_UP:
                    act.home();
                    break;

                case THREE_UP:
                    act.recents();
                    break;

                case THUMBS_UP:
                    act.back();
                    break;

                case THUMBS_DOWN:
                    act.volumeDown();
                    break;

                case SHAKA:
                    act.notifications();
                    break;

                case ROCK:
                    act.volumeUp();
                    break;

                case L_SHAPE:
                    act.screenshot();
                    break;

                case POINT:
                    act.playPause();
                    break;

                case PINCH_INDEX:
                    act.tap();
                    break;

                case PINCH_MIDDLE:
                case PINCH_RING:
                case PINCH_PINKY: {

                    String pkg = apps.get(g);

                    if (pkg != null)
                        act.launch(pkg);

                    break;
                }

                default:
                    break;
            }
        }
    }
}
