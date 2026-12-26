package com.thelasttrain.cinematics.client;

import javax.annotation.Nullable;

/** Runs the camera along the path that is being edited, and records live movement into it. */
final class PathPlayer {
    /** Seconds between two keyframes of a recorded movement. */
    private static final float SAMPLE = 0.2F;

    static CameraPath path = new CameraPath("path_1");
    /** The keyframe being edited, -1 while there is none. */
    static int selected = -1;
    private static boolean playing;
    private static float time;
    @Nullable
    private static CameraPath recording;
    private static float recorded;

    private PathPlayer() {}

    static boolean playing() {
        return playing;
    }

    static boolean recording() {
        return recording != null;
    }

    static float time() {
        return recording != null ? recorded : time;
    }

    /** Starts from the first keyframe. False when there is nothing to play, or the train it belongs to is not there. */
    static boolean play(float partial) {
        stopRecording();
        if (path.keys.size() < 2 || !CameraRig.available(path.frame)) {
            return false;
        }
        playing = true;
        time = 0;
        CameraRig.setAim(null);
        show(path.at(0), partial);
        return true;
    }

    static void stop() {
        playing = false;
        stopRecording();
    }

    static void open(CameraPath next) {
        stop();
        path = next;
        selected = next.keys.isEmpty() ? -1 : 0;
        time = 0;
    }

    private static void show(CameraPath.Key k, float partial) {
        CameraRig.jump(path.frame, k);
        if (path.aim >= 0) {
            CameraRig.face(new CameraRig.Aim(path.aim, -1), partial);
        }
    }

    /** Advances playback by real seconds. Returns true while the path moves the camera. */
    static boolean update(float dt, float partial) {
        if (!playing) {
            return false;
        }
        if (!CameraRig.available(path.frame)) {
            stop();
            return false;
        }
        time = Math.min(path.length(), time + dt * (path.gameTime ? Studio.worldSpeed() : 1));
        show(path.at(time), partial);
        playing = time < path.length();
        return true;
    }

    // ------------------------------------------------------------------ keyframes

    /** Adds the current view at the end. The first one decides the path's frame of reference. False when that frame is gone. */
    static boolean addKey(float partial) {
        if (path.keys.isEmpty()) {
            path.frame = CameraRig.frame();
        } else if (!CameraRig.available(path.frame)) {
            return false;
        } else {
            CameraRig.setFrame(path.frame, partial);
        }
        float at = 0;
        if (!path.keys.isEmpty()) {
            CameraPath.Key last = path.keys.get(path.keys.size() - 1);
            double distance = last.pos().distanceTo(CameraRig.key(0).pos());
            at = last.time() + Math.clamp(Math.round(distance / Math.max(1, CameraRig.speed * 0.6) * 2) / 2F, 1.5F, 12F);
        }
        selected = path.add(CameraRig.key(at));
        return true;
    }

    /** Gives the selected keyframe the current view and keeps its time and easing. */
    static void replaceKey(float partial) {
        if (selected >= 0 && selected < path.keys.size() && CameraRig.available(path.frame)) {
            CameraRig.setFrame(path.frame, partial);
            CameraPath.Key old = path.keys.get(selected);
            path.replace(selected, CameraRig.key(old.time()).with(old.ease()));
        }
    }

    static void removeKey() {
        if (selected >= 0 && selected < path.keys.size()) {
            path.remove(selected);
            selected = Math.min(selected, path.keys.size() - 1);
        }
    }

    /** Chooses a keyframe and shows its view. */
    static void select(int i, float partial) {
        if (i >= 0 && i < path.keys.size()) {
            stop();
            selected = i;
            time = path.keys.get(i).time();
            if (CameraRig.available(path.frame)) {
                CameraRig.setAim(null);
                show(path.keys.get(i), partial);
            }
        }
    }

    // ------------------------------------------------------------------ live recording

    static void startRecording() {
        stop();
        recording = new CameraPath(Studio.freshName("take"));
        recording.frame = CameraRig.frame();
        recorded = 0;
        recording.keys.add(CameraRig.key(0));
    }

    static void stopRecording() {
        if (recording == null) {
            return;
        }
        CameraPath done = recording;
        recording = null;
        if (recorded > done.length() + CameraPath.SHORTEST) {
            done.add(CameraRig.key(recorded));
        }
        if (done.keys.size() > 1) {
            path = done;
            selected = 0;
            time = 0;
        }
    }

    static void sample(float dt) {
        if (recording == null) {
            return;
        }
        if (CameraRig.frame() != recording.frame) {
            stopRecording(); // a movement belongs to one frame of reference
            return;
        }
        recorded += dt;
        if (recorded - recording.length() >= SAMPLE) {
            recording.add(CameraRig.key(recorded));
        }
    }
}
