package com.thelasttrain.creatures.train;

import com.thelasttrain.creatures.train.TrainNav.Go;
import com.thelasttrain.creatures.train.TrainNav.Link;
import com.thelasttrain.creatures.train.TrainNav.Node;
import java.util.Arrays;
import java.util.function.Predicate;
import javax.annotation.Nullable;

/**
 * The way to one goal from everywhere on the train. All creatures after the same player share one field, so a crowd costs no more than a
 * single creature: each just looks up its next link.
 */
public final class TrainField {
    /**
     * What a kind of creature can do.
     *
     * @param climbsHull may cross the bare sides of the train
     * @param doorEffort extra cost of a closed door, in blocks walked
     * @param windowEffort extra cost of an unbroken window
     */
    public record Traits(boolean climbsHull, float doorEffort, float windowEffort) {}

    public static final float UNREACHABLE = Float.MAX_VALUE;

    private final TrainNav nav;
    private final Traits traits;
    private final Predicate<String> open;
    private final float[] cost;
    private final Link[] next;
    private int[] heap = new int[256];
    private final int[] heapAt;
    private int heapSize;
    private Node goal;

    public TrainField(TrainNav nav, Traits traits, Predicate<String> open) {
        this.nav = nav;
        this.traits = traits;
        this.open = open;
        this.cost = new float[nav.size()];
        this.next = new Link[nav.size()];
        this.heapAt = new int[nav.size()];
    }

    public TrainNav nav() {
        return nav;
    }

    public Node goal() {
        return goal;
    }

    /** Works out the whole field afresh (Dijkstra from the goal). */
    public TrainField toward(Node to) {
        goal = to;
        Arrays.fill(cost, UNREACHABLE);
        Arrays.fill(next, null);
        Arrays.fill(heapAt, -1);
        heapSize = 0;
        cost[to.id] = 0;
        push(to.id);
        while (heapSize > 0) {
            int id = pop();
            for (Link l : nav.node(id).in) {
                float c = price(l);
                if (c < UNREACHABLE && cost[id] + c < cost[l.from()]) {
                    cost[l.from()] = cost[id] + c;
                    next[l.from()] = l;
                    push(l.from());
                }
            }
        }
        return this;
    }

    private float price(Link l) {
        if (!traits.climbsHull && (l.go() == Go.HULL || l.go() == Go.OVER_EDGE)) {
            return UNREACHABLE;
        }
        if (l.part() == null || open.test(l.part())) {
            return l.cost();
        }
        if (!Parts.breakable(l.part())) {
            return UNREACHABLE;
        }
        return l.cost() + (Parts.window(l.part()) ? traits.windowEffort : traits.doorEffort);
    }

    public float cost(Node n) {
        return cost[n.id];
    }

    /** The link to take from here, or null at the goal and where there is no way. */
    @Nullable
    public Link next(Node n) {
        return next[n.id];
    }

    // A binary heap of node ids ordered by cost, with positions so that entries can be raised.

    private void push(int id) {
        int i = heapAt[id];
        if (i < 0) {
            if (heapSize == heap.length) {
                heap = Arrays.copyOf(heap, heap.length * 2);
            }
            i = heapSize++;
        }
        while (i > 0) {
            int up = (i - 1) >> 1;
            if (cost[heap[up]] <= cost[id]) {
                break;
            }
            set(i, heap[up]);
            i = up;
        }
        set(i, id);
    }

    private int pop() {
        int top = heap[0];
        heapAt[top] = -1;
        int last = heap[--heapSize];
        if (heapSize > 0) {
            int i = 0;
            while (true) {
                int kid = i * 2 + 1;
                if (kid >= heapSize) {
                    break;
                }
                if (kid + 1 < heapSize && cost[heap[kid + 1]] < cost[heap[kid]]) {
                    kid++;
                }
                if (cost[heap[kid]] >= cost[last]) {
                    break;
                }
                set(i, heap[kid]);
                i = kid;
            }
            set(i, last);
        }
        return top;
    }

    private void set(int i, int id) {
        heap[i] = id;
        heapAt[id] = i;
    }
}
