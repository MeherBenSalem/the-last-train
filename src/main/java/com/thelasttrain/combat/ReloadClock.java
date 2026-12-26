package com.thelasttrain.combat;

/** Steps of one reload. The server and the player who reloads each run one, so the hands and the rounds agree. */
public final class ReloadClock {
    public enum Step {
        NONE,
        /** The next shell goes in: the hand starts its movement. */
        SHELL,
        /** The rounds now count as loaded: the whole magazine, or one shell. */
        INSERT,
        /** The last shell is in and the hands return. */
        CLOSE,
        DONE
    }

    private final Tuning.Gun gun;
    /** The weapon was empty, so the slide, bolt or pump has to be worked at the end. */
    public final boolean empty;
    private final int shells;
    private final int length;
    private int tick;

    /** @param rounds how many rounds will go in: what is missing, or what is left if that is less */
    public ReloadClock(Tuning.Gun gun, boolean empty, int rounds) {
        this.gun = gun;
        this.empty = empty;
        shells = gun.shellTicks() > 0 ? rounds : 0;
        length = shells > 0 ? gun.reloadTicks() * 2 + shells * gun.shellTicks() : empty ? gun.emptyReloadTicks() : gun.reloadTicks();
    }

    public boolean oneByOne() {
        return shells > 0;
    }

    public int remaining() {
        return length - tick;
    }

    public Step advance() {
        int t = tick++;
        if (t >= length) {
            return Step.DONE;
        }
        if (shells == 0) {
            return t == gun.insertTick() ? Step.INSERT : Step.NONE;
        }
        int into = t - gun.reloadTicks();
        if (into < 0) {
            return Step.NONE;
        }
        if (into >= shells * gun.shellTicks()) {
            return into == shells * gun.shellTicks() ? Step.CLOSE : Step.NONE;
        }
        int part = into % gun.shellTicks();
        return part == 0 ? Step.SHELL : part == gun.insertTick() ? Step.INSERT : Step.NONE;
    }
}
