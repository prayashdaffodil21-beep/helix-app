package com.helix.app.gesture;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class GestureEngine {
    static final float SWIPE_MIN_TRAVEL = 0.14f;
    static final long SWIPE_WINDOW_MS = 520;
    static final boolean FRONT_CAMERA = true;

    public static class Pt {
        public final float x, y;
        public Pt(float x, float y) { this.x = x; this.y = y; }
    }

    public enum Swipe { LEFT, RIGHT, UP, DOWN }

    public enum Gesture {
        NONE, FIST, OPEN_PALM, POINT, TWO_UP, THREE_UP,
        THUMBS_UP, THUMBS_DOWN, SHAKA, ROCK, L_SHAPE,
        PINCH_INDEX, PINCH_MIDDLE, PINCH_RING, PINCH_PINKY
    }

    public interface Actions {
        void lock(); void wake(); void home(); void back(); void recents();
        void notifications(); void tap();
        void swipe(Swipe dir);
        void swipe(Swipe dir, Pt handPosition);
        void launch(String pkg);
        void volumeUp(); void volumeDown(); void screenshot(); void playPause();
    }

    public static class AppMap {
        private final SharedPreferences sp;
        public AppMap(Context c) {
            sp = c.getSharedPreferences("helix_apps", Context.MODE_PRIVATE);
        }
        public String get(Gesture g) { return sp.getString(g.name(), null); }
        public void set(Gesture g, String pkg) {
            if (pkg == null) sp.edit().remove(g.name()).apply();
            else sp.edit().putString(g.name(), pkg).apply();
        }
    }

    private static float d(Pt a, Pt b) {
        return (float)Math.hypot(a.x-b.x, a.y-b.y);
    }

    // Compare fingertip extension against its middle joint relative to the wrist.
    private static boolean ext(List<Pt> p, int tip, int pip) {
        return d(p.get(tip), p.get(0)) > d(p.get(pip), p.get(0)) * 1.12f;
    }

    public static Gesture classify(List<Pt> p) {
        if (p == null || p.size() < 21) return Gesture.NONE;
        float palm = d(p.get(0), p.get(9));
        if (palm < 0.0001f) return Gesture.NONE;

        boolean idx = ext(p,8,6), mid = ext(p,12,10);
        boolean ring = ext(p,16,14), pnk = ext(p,20,18);
        boolean thumb = d(p.get(4),p.get(17)) > d(p.get(3),p.get(17))*1.12f;
        boolean[] f = {idx,mid,ring,pnk};
        int n=0; for(boolean b:f) if(b)n++;

        int[] tips={8,12,16,20};
        int best=0; float bd=Float.MAX_VALUE;
        for(int i=0;i<4;i++){ float dd=d(p.get(4),p.get(tips[i])); if(dd<bd){bd=dd;best=i;} }
        int othersUp=0;
        for(int i=0;i<4;i++) if(i!=best && f[i]) othersUp++;

        // Pinches are tested first; each finger has a slightly different threshold.
        float pinchLimit = best == 0 ? 0.25f : 0.23f;
        if (bd < palm*pinchLimit && (best==0 || othersUp>=1)) {
            return new Gesture[]{Gesture.PINCH_INDEX,Gesture.PINCH_MIDDLE,
                    Gesture.PINCH_RING,Gesture.PINCH_PINKY}[best];
        }

        if (n==0 && thumb && p.get(4).y < p.get(2).y-palm*0.25f) return Gesture.THUMBS_UP;
        if (n==0 && thumb && p.get(4).y > p.get(2).y+palm*0.25f) return Gesture.THUMBS_DOWN;
        if (n==0) return Gesture.FIST;
        if (idx && mid && ring && pnk) return Gesture.OPEN_PALM;
        if (n==1 && idx && thumb) return Gesture.L_SHAPE;
        if (n==1 && idx) return Gesture.POINT;
        if (n==2 && idx && pnk && !mid) return Gesture.ROCK;
        if (n==2 && idx && mid && !ring && !pnk) return Gesture.TWO_UP;
        if (n==3 && idx && mid && ring && !pnk) return Gesture.THREE_UP;
        if (n==1 && pnk && thumb) return Gesture.SHAKA;
        return Gesture.NONE;
    }

    public static class SwipeDetector {
        private static class Sample {
            final long t; final float x,y;
            Sample(long t,float x,float y){this.t=t;this.x=x;this.y=y;}
        }
        private final ArrayDeque<Sample> samples=new ArrayDeque<>();
        private final boolean frontCamera;
        public SwipeDetector(boolean frontCamera){this.frontCamera=frontCamera;}
        public void reset(){samples.clear();}
        public Swipe update(long t,Pt c){
            if(c==null)return null;
            samples.addLast(new Sample(t,c.x,c.y));
            while(!samples.isEmpty() && t-samples.peekFirst().t>SWIPE_WINDOW_MS) samples.removeFirst();
            if(samples.size()<4)return null;
            Sample first=samples.peekFirst(), last=samples.peekLast();
            float dx=(last.x-first.x)*(frontCamera?-1f:1f), dy=last.y-first.y;
            float ax=Math.abs(dx), ay=Math.abs(dy);
            Swipe result=null;
            if(ax>SWIPE_MIN_TRAVEL && ax>ay*1.25f) result=dx>0?Swipe.RIGHT:Swipe.LEFT;
            else if(ay>SWIPE_MIN_TRAVEL && ay>ax*1.25f) result=dy>0?Swipe.DOWN:Swipe.UP;
            if(result!=null) samples.clear();
            return result;
        }
    }

    public static class Controller {
        private final Actions act; private final AppMap apps;
        private Gesture cur=Gesture.NONE;
        private long since=0,lastAction=0,volumeLastStep=0;
        private boolean fired=false;
        private final SwipeDetector swipes=new SwipeDetector(FRONT_CAMERA);
        private final Map<Gesture,Long> holdMs=new EnumMap<>(Gesture.class);
        private Gesture stableCandidate=Gesture.NONE;
        private int stableFrames=0;
        private long candidateSince=0;

        public Controller(Actions act,AppMap apps){
            this.act=act; this.apps=apps;
            holdMs.put(Gesture.FIST,850L);
            holdMs.put(Gesture.OPEN_PALM,1000L);
            holdMs.put(Gesture.TWO_UP,520L); holdMs.put(Gesture.THREE_UP,520L);
            holdMs.put(Gesture.THUMBS_UP,520L); holdMs.put(Gesture.THUMBS_DOWN,250L);
            holdMs.put(Gesture.SHAKA,600L); holdMs.put(Gesture.ROCK,250L);
            holdMs.put(Gesture.L_SHAPE,800L); holdMs.put(Gesture.POINT,650L);
            holdMs.put(Gesture.PINCH_INDEX,120L);
            holdMs.put(Gesture.PINCH_MIDDLE,300L);
            holdMs.put(Gesture.PINCH_RING,300L);
            holdMs.put(Gesture.PINCH_PINKY,300L);
        }

        public void onFrame(long t,List<Pt> lm){
            if(lm==null || lm.size()<21){
                cur=Gesture.NONE; fired=false; stableCandidate=Gesture.NONE;
                stableFrames=0; swipes.reset(); return;
            }
            Gesture raw=classify(lm);
            if(raw==stableCandidate) stableFrames++;
            else { stableCandidate=raw; stableFrames=1; candidateSince=t; }
            // Require a short stable run before changing active gesture.
            if(stableFrames<3 || t-candidateSince<65) return;
            Gesture g=stableCandidate;

            if(g!=cur){cur=g;since=t;fired=false;volumeLastStep=0;swipes.reset();return;}

            // Curl-to-scroll: move a closed fist. A stationary fist locks only after a longer hold.
            if(g==Gesture.FIST){
                Swipe direction=swipes.update(t,lm.get(9));
                if(direction!=null && t-lastAction>420){
                    act.swipe(direction,lm.get(9)); lastAction=t; fired=true;
                    swipes.reset(); return;
                }
            } else swipes.reset();

            // App assignments take priority for any configurable gesture, enabling many shortcuts.
            if(g!=Gesture.NONE && g!=Gesture.PINCH_INDEX){
                String assigned=apps.get(g);
                if(assigned!=null){
                    if(!fired && t-since>=320 && t-lastAction>500){
                        fired=true; lastAction=t; act.launch(assigned);
                    }
                    return; // An assigned app fully replaces the default command.
                }
            }

            if(g==Gesture.ROCK || g==Gesture.THUMBS_DOWN){
                if(t-since>=250 && (volumeLastStep==0 || t-volumeLastStep>=230)){
                    if(g==Gesture.ROCK)act.volumeUp();else act.volumeDown();
                    volumeLastStep=t;
                }
                return;
            }
            Long need=holdMs.get(g);
            if(need==null || fired || t-since<need || t-lastAction<420)return;
            fired=true; lastAction=t;
            switch(g){
                case FIST: act.lock(); break;
                case OPEN_PALM: act.wake(); break;
                case TWO_UP: act.home(); break;
                case THREE_UP: act.recents(); break;
                case THUMBS_UP: act.back(); break;
                case THUMBS_DOWN: act.volumeDown(); break;
                case SHAKA: act.notifications(); break;
                case ROCK: act.volumeUp(); break;
                case L_SHAPE: act.screenshot(); break;
                case POINT: act.playPause(); break;
                case PINCH_INDEX: act.tap(); break;
                case PINCH_MIDDLE: case PINCH_RING: case PINCH_PINKY:
                    String pkg=apps.get(g); if(pkg!=null)act.launch(pkg); break;
                default: break;
            }
        }
    }
}
