package com.thelasttrain.cinematics.client;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thelasttrain.LastTrain;
import com.thelasttrain.core.Anchors;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** Places to film from: those built into the map (*.cam_*), and the operator's own, saved in lasttrain/camera_bookmarks.json. */
final class Bookmarks {
    record Bookmark(String name, int frame, Vec3 pos, float yaw, float pitch, float roll, float fov) {}

    private static List<Bookmark> own;

    private Bookmarks() {}

    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("lasttrain").resolve("camera_bookmarks.json");
    }

    static List<Bookmark> own() {
        if (own == null) {
            own = new ArrayList<>();
            if (Files.exists(file())) {
                try {
                    for (var e : JsonParser.parseString(Files.readString(file())).getAsJsonArray()) {
                        JsonObject o = e.getAsJsonObject();
                        JsonArray p = o.getAsJsonArray("pos");
                        own.add(new Bookmark(o.get("name").getAsString(), o.get("frame").getAsInt(),
                            new Vec3(p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble()), o.get("yaw").getAsFloat(),
                            o.get("pitch").getAsFloat(), o.get("roll").getAsFloat(), o.get("fov").getAsFloat()));
                    }
                } catch (IOException | RuntimeException e) {
                    LastTrain.LOG.error("Could not read {}", file(), e);
                }
            }
        }
        return own;
    }

    private static void save() {
        JsonArray all = new JsonArray();
        for (Bookmark b : own()) {
            JsonObject o = new JsonObject();
            o.addProperty("name", b.name);
            o.addProperty("frame", b.frame);
            JsonArray p = new JsonArray();
            p.add(b.pos.x);
            p.add(b.pos.y);
            p.add(b.pos.z);
            o.add("pos", p);
            o.addProperty("yaw", b.yaw);
            o.addProperty("pitch", b.pitch);
            o.addProperty("roll", b.roll);
            o.addProperty("fov", b.fov);
            all.add(o);
        }
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), new GsonBuilder().setPrettyPrinting().create().toJson(all));
        } catch (IOException e) {
            LastTrain.LOG.error("Could not write {}", file(), e);
        }
    }

    static void addHere() {
        CameraPath.Key k = CameraRig.key(0);
        int n = 1;
        while (exists("view_" + n)) {
            n++;
        }
        own().add(new Bookmark("view_" + n, CameraRig.frame(), k.pos(), k.yaw(), k.pitch(), k.roll(), k.fov()));
        save();
    }

    private static boolean exists(String name) {
        return own().stream().anyMatch(b -> b.name.equals(name));
    }

    static void remove(Bookmark b) {
        own().remove(b);
        save();
    }

    static List<Anchors.Anchor> built() {
        return Anchors.all().stream().filter(a -> a.name().contains(".cam_")).toList();
    }

    /** False when the bookmark belongs to a carriage and there is no train. */
    static boolean go(Bookmark b) {
        if (!CameraRig.available(b.frame)) {
            return false;
        }
        PathPlayer.stop();
        CameraRig.setAim(null);
        CameraRig.jump(b.frame, b.pos, b.yaw, b.pitch, b.roll, b.fov);
        return true;
    }

    /** Looks from a map anchor in the direction it faces. Anchors that are not camera places are seen from head height. */
    static boolean go(String anchor) {
        if (!Anchors.exists(anchor)) {
            return false;
        }
        Anchors.Anchor a = Anchors.get(anchor);
        PathPlayer.stop();
        CameraRig.setAim(null);
        CameraRig.jump(CameraRig.WORLD, a.name().contains(".cam_") ? a.pos() : a.pos().add(0, 1.62, 0), a.yaw(), 0, 0, CameraRig.NORMAL_FOV);
        return true;
    }
}
