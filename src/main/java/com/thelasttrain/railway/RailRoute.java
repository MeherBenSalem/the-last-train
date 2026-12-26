package com.thelasttrain.railway;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** An immutable, arc-length sampled railway line. Identical on client and server because both read it from the jar. */
public final class RailRoute {
    private static final Map<String, RailRoute> CACHE = new ConcurrentHashMap<>();

    private final String id;
    private final double spacing;
    private final double[] x;
    private final double[] y;
    private final double[] z;

    private RailRoute(String id, double spacing, double[] x, double[] y, double[] z) {
        this.id = id;
        this.spacing = spacing;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public static RailRoute get(String id) {
        return CACHE.computeIfAbsent(id, RailRoute::load);
    }

    public static boolean exists(String id) {
        return RailRoute.class.getResource("/lasttrain/route/" + id + ".json") != null;
    }

    private static RailRoute load(String id) {
        try (InputStream in = RailRoute.class.getResourceAsStream("/lasttrain/route/" + id + ".json")) {
            if (in == null) {
                throw new IllegalStateException("Unknown railway route: " + id);
            }
            JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray samples = json.getAsJsonArray("samples");
            int n = samples.size() / 3;
            double[] x = new double[n];
            double[] y = new double[n];
            double[] z = new double[n];
            for (int i = 0; i < n; i++) {
                x[i] = samples.get(i * 3).getAsDouble();
                y[i] = samples.get(i * 3 + 1).getAsDouble();
                z[i] = samples.get(i * 3 + 2).getAsDouble();
            }
            return new RailRoute(id, json.get("spacing").getAsDouble(), x, y, z);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public String id() {
        return id;
    }

    public double length() {
        return (x.length - 1) * spacing;
    }

    /** Top of rail at arc length {@code s}. Beyond either end the line continues straight. */
    public Vec3 position(double s) {
        double t = s / spacing;
        int last = x.length - 1;
        if (t <= 0) {
            return new Vec3(x[0] + (x[1] - x[0]) * t, y[0] + (y[1] - y[0]) * t, z[0] + (z[1] - z[0]) * t);
        }
        if (t >= last) {
            double e = t - last;
            return new Vec3(
                x[last] + (x[last] - x[last - 1]) * e, y[last] + (y[last] - y[last - 1]) * e, z[last] + (z[last] - z[last - 1]) * e);
        }
        int i = (int) t;
        double f = t - i;
        int a = Math.max(i - 1, 0);
        int c = Math.min(i + 1, last);
        int d = Math.min(i + 2, last);
        return new Vec3(hermite(x[a], x[i], x[c], x[d], f), hermite(y[a], y[i], y[c], y[d], f), hermite(z[a], z[i], z[c], z[d], f));
    }

    private static double hermite(double p0, double p1, double p2, double p3, double t) {
        return 0.5 * (2 * p1 + (p2 - p0) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t + (3 * p1 - p0 - 3 * p2 + p3) * t * t * t);
    }

    public Vec3 tangent(double s) {
        return position(s + 0.25).subtract(position(s - 0.25)).normalize();
    }

    /** A place beside the line: {@code side} blocks to the left (negative right) and {@code dy} above the rail top. */
    public Vec3 pointAt(double s, double side, double dy) {
        Vec3 t = tangent(s);
        double h = Math.sqrt(t.x * t.x + t.z * t.z);
        return position(s).add(t.z / h * side, dy, -t.x / h * side);
    }

    /** Arc length of the point on the line nearest to {@code p}, searching {@code range} blocks around {@code hint}. */
    public double nearest(Vec3 p, double hint, double range) {
        int from = Mth.clamp((int) ((hint - range) / spacing), 0, x.length - 1);
        int to = Mth.clamp((int) ((hint + range) / spacing), 0, x.length - 1);
        int best = from;
        double bestD = Double.MAX_VALUE;
        for (int i = from; i <= to; i++) {
            double dx = x[i] - p.x;
            double dz = z[i] - p.z;
            double d = dx * dx + dz * dz;
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        double s = best * spacing;
        Vec3 dir = tangent(s);
        return s + p.subtract(position(s)).dot(dir);
    }

    public double nearest(Vec3 p) {
        return nearest(p, length() / 2, length());
    }
}
