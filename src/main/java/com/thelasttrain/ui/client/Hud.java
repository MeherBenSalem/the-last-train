package com.thelasttrain.ui.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.cinematics.client.Studio;
import com.thelasttrain.cinematics.client.Viewfinder;
import com.thelasttrain.combat.Downed;
import com.thelasttrain.configuration.ClientSettings;
import com.thelasttrain.configuration.HudVisibility;
import com.thelasttrain.missions.client.MissionClient;
import com.thelasttrain.narrative.client.RadioClient;
import com.thelasttrain.train.client.ClientTrain;
import java.util.Set;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ToastAddEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.util.TriState;

/**
 * The adventure's HUD. It takes over from the vanilla one while an adventure or a train is present, and shows each element only while
 * it matters. {@link #hidden()} removes every trace of it, including names and outlines in the world, for thumbnails.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
public final class Hud {
    private static final ResourceLocation LAYER = LastTrain.id("hud");
    private static final ResourceLocation BLACKOUT = LastTrain.id("blackout");
    /** Vanilla layers this HUD replaces. */
    private static final Set<ResourceLocation> REPLACED = Set.of(VanillaGuiLayers.CROSSHAIR, VanillaGuiLayers.HOTBAR, VanillaGuiLayers.JUMP_METER,
        VanillaGuiLayers.EXPERIENCE_BAR, VanillaGuiLayers.EXPERIENCE_LEVEL, VanillaGuiLayers.PLAYER_HEALTH, VanillaGuiLayers.ARMOR_LEVEL,
        VanillaGuiLayers.FOOD_LEVEL, VanillaGuiLayers.VEHICLE_HEALTH, VanillaGuiLayers.AIR_LEVEL, VanillaGuiLayers.SELECTED_ITEM_NAME,
        VanillaGuiLayers.EFFECTS, VanillaGuiLayers.SCOREBOARD_SIDEBAR, VanillaGuiLayers.TITLE, VanillaGuiLayers.OVERLAY_MESSAGE);
    /** While building in creative mode the ordinary controls stay. */
    private static final Set<ResourceLocation> BUILDER = Set.of(VanillaGuiLayers.CROSSHAIR, VanillaGuiLayers.HOTBAR, VanillaGuiLayers.SELECTED_ITEM_NAME,
        VanillaGuiLayers.OVERLAY_MESSAGE);
    /** What a camera operator still needs between takes. */
    private static final Set<ResourceLocation> OPERATOR = Set.of(VanillaGuiLayers.CHAT, VanillaGuiLayers.DEBUG_OVERLAY, VanillaGuiLayers.TAB_LIST);

    private static boolean hidden;
    private static boolean wasActive;
    private static long lastNanos;
    private static float dt;
    private static float story = 1;

    private Hud() {}

    // ------------------------------------------------------------------ questions

    /** True while this HUD stands in for the vanilla one. */
    public static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && !mc.player.isSpectator() && !Studio.active() && (MissionClient.objectives().active() || ClientTrain.get() != null);
    }

    /** True while everything is hidden for a clean picture, by our key or by F1. Modules that draw in the world for guidance should respect it. */
    public static boolean hidden() {
        return hidden || Minecraft.getInstance().options.hideGui;
    }

    public static void setHidden(boolean value) {
        hidden = value;
    }

    /** True while names, outlines and messages must stay out of the picture: hidden, or seen by the recording camera. */
    private static boolean bare() {
        return hidden() || Studio.active();
    }

    static float dt() {
        return dt;
    }

    static float story() {
        return story;
    }

    static Canvas canvas(GuiGraphics g) {
        // In small windows Minecraft's scale would push the crew list into the instruments: the layout needs 580 units side by side.
        var window = Minecraft.getInstance().getWindow();
        float room = window.getWidth() / 580F / (float) window.getGuiScale();
        return new Canvas(g, ClientSettings.hudScale() * Math.min(1, room));
    }

    static int margin(Canvas c) {
        return Math.max(c.u(11), Math.round(c.h * 0.026F));
    }

    // ------------------------------------------------------------------ drawing

    private static HudFrame frame(Canvas c, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        boolean peek = mc.options.keyPlayerList.isDown() && mc.screen == null;
        return new HudFrame(c, mc, p, ClientTrain.get(), dt, Util.getMillis() / 1000.0, delta.getGameTimeDeltaPartialTick(true),
            ClientSettings.hudVisibility() == HudVisibility.MINIMAL, peek, story, margin(c), new HudFrame.Bottom());
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        long nanos = Util.getNanos();
        dt = Math.min(0.1F, (nanos - lastNanos) / 1.0E9F);
        lastNanos = nanos;
        double now = Util.getMillis() / 1000.0;
        story = Math.min(Math.min(CardLayer.story(now), MorseLayer.story(now)), StatisticsLayer.story());
        Zones.next();
        if (Studio.active() && !Studio.overlays()) {
            return;
        }
        // Our own panels have room for themselves, unless they are about the interface.
        if (mc.screen instanceof PanelScreen panel && !panel.showsHud()) {
            return;
        }
        try (Canvas c = canvas(g)) {
            HudFrame f = frame(c, delta);
            boolean full = ClientSettings.hudVisibility() != HudVisibility.HIDDEN;
            if (active()) {
                boolean builder = mc.player.isCreative();
                Downed.State state = Downed.state(mc.player);
                boolean down = state.down();
                if (!builder) {
                    VitalsPanel.vignette(f, down);
                    DownedOverlay.shade(f, down, state.revive());
                }
                if (full) {
                    NameTags.render(f);
                    if (!down) { // somebody on the floor cannot go anywhere
                        MarkerLayer.render(f);
                        CrewPanel.markers(f);
                    }
                    ObjectivePanel.render(f);
                    TrainPanel.render(f);
                    if (!builder) {
                        int top = VitalsPanel.health(f);
                        CrewPanel.render(f, top);
                        if (!down) {
                            VitalsPanel.hotbar(f);
                            VitalsPanel.equipment(f);
                        }
                        PromptPanel.render(f, down);
                    }
                    CabPanel.render(f);
                } else if (!builder) {
                    VitalsPanel.hotbar(f); // choosing an item blind would be no fun
                }
                DownedOverlay.render(f, state.revive());
            }
            NoteLayer.render(f);
            CardLayer.chapter(f);
            MorseLayer.render(f);
            SubtitlePanel.render(f);
            StatisticsLayer.render(f, Keys.STATISTICS.getTranslatedKeyMessage().getString().toUpperCase(java.util.Locale.ROOT));
        }
    }

    private static void renderBlackout(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.level != null && CardLayer.blackoutActive() && (!Studio.active() || Studio.overlays())) {
            try (Canvas c = canvas(g)) {
                CardLayer.blackout(frame(c, delta));
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void layer(RenderGuiLayerEvent.Pre event) {
        ResourceLocation id = event.getName();
        // Weather and grading effects belong to the picture, everything else is interface.
        boolean picture = id.equals(VanillaGuiLayers.CAMERA_OVERLAYS) || id.equals(BLACKOUT) || id.getNamespace().equals(LastTrain.MOD_ID)
            && id.getPath().startsWith("fx");
        if (hidden()) {
            event.setCanceled(!picture);
        } else if (Studio.active()) {
            event.setCanceled(!(picture || id.equals(LAYER) || id.equals(Viewfinder.LAYER) || OPERATOR.contains(id) && !Studio.clean()));
        } else if (active() && REPLACED.contains(id) && !(Minecraft.getInstance().player.isCreative() && BUILDER.contains(id))) {
            event.setCanceled(true);
        }
    }

    // ------------------------------------------------------------------ the clean picture

    @SubscribeEvent
    static void names(RenderNameTagEvent event) {
        if (bare() || active() && event.getEntity() instanceof Player) { // NameTags draws them
            event.setCanRender(TriState.FALSE);
        }
    }

    @SubscribeEvent
    static void outline(RenderHighlightEvent.Block event) {
        if (bare() || active() && !Minecraft.getInstance().player.isCreative()) {
            event.setCanceled(true);
        }
    }

    /** The held item goes too, as it does with F1. */
    @SubscribeEvent
    static void hand(RenderHandEvent event) {
        if (hidden()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void toast(ToastAddEvent event) {
        if (bare() || active()) {
            event.setCanceled(true);
        }
    }

    /** Chat starts above the crew list, and above the radio where it would reach it, instead of running through them. */
    @SubscribeEvent
    static void chat(CustomizeGuiOverlayEvent.Chat event) {
        if (active() && !Minecraft.getInstance().player.isCreative()) {
            ChatComponent chat = Minecraft.getInstance().gui.getChat();
            float height = event.getWindow().getGuiScaledHeight();
            float right = (chat.getWidth() + 12F) / event.getWindow().getGuiScaledWidth();
            float top = Math.min(CrewPanel.top(), 1 - SubtitlePanel.reserved(right)) * height - 6;
            event.setPosY(Math.min(event.getPosY(), (int) top));
        }
    }

    // ------------------------------------------------------------------ input and messages

    @SubscribeEvent
    static void keys(ClientTickEvent.Post event) {
        boolean on = active();
        if (on && !wasActive) {
            Minecraft.getInstance().getToasts().clear(); // left over from joining
        }
        wasActive = on;
        while (Keys.HIDE.consumeClick()) {
            hidden = !hidden;
            Minecraft.getInstance().getToasts().clear(); // drawn apart from the interface
        }
        while (Keys.STATISTICS.consumeClick()) {
            StatisticsLayer.toggle();
        }
        while (Keys.SETTINGS.consumeClick()) {
            Minecraft.getInstance().setScreen(new SettingsScreen(null));
        }
    }

    /** The settings are also one click away from the pause menu. */
    @SubscribeEvent
    static void pauseMenu(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof PauseScreen pause && pause.showsPauseMenu()) {
            Component text = Component.translatable("settings.lasttrain.open");
            int width = Minecraft.getInstance().font.width(text) + 20;
            event.addListener(Button.builder(text, b -> Minecraft.getInstance().setScreen(new SettingsScreen(pause)))
                .bounds(pause.width - width - 8, 8, width, 20).build());
        }
    }

    /** Refusals such as "You need a spare fuse" arrive as action bar messages. */
    @SubscribeEvent
    static void actionBar(ClientChatReceivedEvent.System event) {
        if (event.isOverlay() && active() && !Minecraft.getInstance().player.isCreative()) {
            PromptPanel.hint(event.getMessage(), 2.4F);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void leave(ClientPlayerNetworkEvent.LoggingOut event) {
        ObjectivePanel.clear();
        CrewPanel.clear();
        NameTags.clear();
        TrainPanel.clear();
        PromptPanel.clear();
        VitalsPanel.clear();
        SubtitlePanel.clear();
        CardLayer.clear();
        MorseLayer.clear();
        NoteLayer.clear();
        DownedOverlay.clear();
        BossBars.clear();
        StatisticsLayer.clear();
        hidden = false;
    }

    @EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    static final class Setup {
        private Setup() {}

        @SubscribeEvent
        static void layers(RegisterGuiLayersEvent event) {
            event.registerBelow(VanillaGuiLayers.CHAT, LAYER, Hud::render);
            event.registerAboveAll(BLACKOUT, Hud::renderBlackout);
        }

        @SubscribeEvent
        static void reload(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener) manager -> Type.clear());
        }

        @SubscribeEvent
        static void listen(FMLClientSetupEvent event) {
            event.enqueueWork(() -> {
                MissionClient.onCard(CardLayer::show);
                MissionClient.onHint(p -> PromptPanel.hint(p.text(), p.ticks() / 20F));
                MissionClient.onStats(StatisticsLayer::show);
                RadioClient.onLine(SubtitlePanel::play);
                ModList.get().getModContainerById(LastTrain.MOD_ID).ifPresent(m ->
                    m.registerExtensionPoint(IConfigScreenFactory.class, (container, parent) -> new SettingsScreen(parent)));
            });
        }
    }
}
