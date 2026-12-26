package com.thelasttrain.rendering.train.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.thelasttrain.LastTrain;
import com.thelasttrain.rendering.train.ArtScenario;
import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.client.ClientTrain;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/** Client half of the picture session: holds the camera at each shot's place in the carriage and saves one picture per shot. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
final class ArtProbe {
    private static final boolean ON = "trainart".equals(System.getProperty("lasttrain.bot"));
    private static int shot;
    private static long since;
    private static boolean taken;

    private ArtProbe() {}

    private static Vec3 vec(JsonObject o, String key) {
        JsonArray a = o.getAsJsonArray(key);
        return new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void before(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        ClientTrain t = ClientTrain.get();
        LocalPlayer p = mc.player;
        if (!ON || t == null || p == null || mc.level == null) {
            return;
        }
        mc.mouseHandler.releaseMouse();
        mc.options.hideGui = true;
        mc.options.pauseOnLostFocus = false;
        int now = Math.round(t.value(ArtScenario.SHOT, 0));
        if (now == 0) {
            return;
        }
        if (now != shot) {
            shot = now;
            since = mc.level.getGameTime();
            taken = false;
        }
        JsonArray shots = ArtScenario.script().getAsJsonArray("shots");
        JsonObject o = shots.get(Math.min(shot, shots.size()) - 1).getAsJsonObject();
        mc.options.fov().set(o.has("fov") ? o.get("fov").getAsInt() : 70);
        CarriagePose pose = t.framePose(o.has("c") ? o.get("c").getAsInt() : 0, event.getPartialTick().getGameTimeDeltaPartialTick(true));
        Vec3 eye = pose.toWorld(vec(o, "cam"));
        Vec3 d = pose.toWorld(vec(o, "look")).subtract(eye);
        p.setPos(eye.x, eye.y - p.getEyeHeight(), eye.z);
        p.setDeltaMovement(Vec3.ZERO);
        p.xo = p.xOld = p.getX();
        p.yo = p.yOld = p.getY();
        p.zo = p.zOld = p.getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        p.setYRot(yaw);
        p.setXRot(pitch);
        p.yRotO = yaw;
        p.xRotO = pitch;
        p.yHeadRot = p.yHeadRotO = yaw;
    }

    @SubscribeEvent
    static void after(RenderFrameEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!ON || shot == 0 || taken || mc.level == null) {
            return;
        }
        JsonArray shots = ArtScenario.script().getAsJsonArray("shots");
        JsonObject o = shots.get(Math.min(shot, shots.size()) - 1).getAsJsonObject();
        int wait = o.has("wait") ? o.get("wait").getAsInt() : 40;
        long gone = mc.level.getGameTime() - since;
        if (gone >= wait - 8 + (shot == 1 || o.has("route") ? 150 : 0) + (o.has("s") && shot > 1 && !o.has("route") ? 55 : 0)) {
            taken = true;
            Screenshot.grab(mc.gameDirectory, "art_" + o.get("name").getAsString() + ".png", mc.getMainRenderTarget(), m -> {});
            LastTrain.LOG.info("TRAINART shot {} at {} fps", o.get("name").getAsString(), mc.getFps());
        }
    }
}
