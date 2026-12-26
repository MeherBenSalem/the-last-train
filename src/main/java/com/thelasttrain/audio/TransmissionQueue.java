package com.thelasttrain.audio;

import java.util.ArrayDeque;

/** Client safety net for simultaneous arrivals. Never preempt a line without a server cut. */
public final class TransmissionQueue<T> {
    private final ArrayDeque<T> urgent=new ArrayDeque<>(), normal=new ArrayDeque<>();
    private static final int LIMIT=12;

    /** Login snapshots can describe a caption already in progress. Never rewind it. */
    public static boolean fresh(int remaining,int full) {
        return full>0 && remaining>=full;
    }

    public void offer(T line,boolean priority) {
        if (urgent.contains(line)) return;
        if (priority) normal.remove(line);
        else if (normal.contains(line)) return;
        if (size()>=LIMIT) {
            if (!priority || normal.isEmpty()) return;
            normal.removeLast();
        }
        (priority ? urgent : normal).addLast(line);
    }

    public T poll() { return urgent.isEmpty() ? normal.pollFirst() : urgent.pollFirst(); }
    public int size() { return urgent.size()+normal.size(); }
    public void clear() { urgent.clear(); normal.clear(); }
}
