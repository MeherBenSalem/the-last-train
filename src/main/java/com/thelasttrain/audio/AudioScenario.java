package com.thelasttrain.audio;

import com.google.gson.JsonObject;
import com.thelasttrain.LastTrain;
import com.thelasttrain.core.ActionRegistry;
import com.thelasttrain.core.MissionContext;
import com.thelasttrain.narrative.RadioLines;
import com.thelasttrain.narrative.RadioPayload;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Dedicated server half of tools/play_test.py audio in its disposable flat test world. */
@EventBusSubscriber(modid=LastTrain.MOD_ID)
final class AudioScenario {
    private static final boolean ON="audio".equals(System.getProperty("lasttrain.scenario"));
    private static final int CYCLES=Integer.getInteger("lasttrain.audio.cycles",3);
    private static int age;
    private static final int PLAYERS=Integer.getInteger("lasttrain.players",1);
    private static long before;

    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.HIGHEST)
    static void before(ServerTickEvent.Pre e) {
        if (ON) before=System.nanoTime();
    }
    private AudioScenario() {}

    @SubscribeEvent static void tick(ServerTickEvent.Post e) {
        if (!ON || !e.getServer().isDedicatedServer()) return;
        var level=e.getServer().overworld();
        var players=level.players();
        if (players.size()<PLAYERS || players.stream().anyMatch(p -> p.tickCount<70)) return;
        LastTrain.LOG.info("AUDIO tickUs={} ms={}",(System.nanoTime()-before)/1000,System.currentTimeMillis());
        int i=age%330, cycle=age/330;
        if (age++==330*CYCLES) {
            LastTrain.LOG.info("SCENARIO finished audio after {} cycles",CYCLES);
            return;
        }
        if (cycle>=CYCLES) return;
        TrainManager manager=TrainManager.get(level);
        if (i==0) {
            Train t=manager.create("proto",85);
            t.setEngine(new Train.Engine() {
                public double acceleration(Train train) { return .004; }
                public double topSpeed(Train train) { return .55; }
            });
            t.setThrottle(.82);
            level.setWeatherParameters(0,400,true,false);
            AudioDirector.music(level,"explore");
        }
        Train t=manager.train();
        if (i==245) {
            manager.remove();
            return;
        }
        if (t==null) return;
        if (i==8) for (var p:players) TrainPhysics.place(p,0,new Vec3(0,1.3,4),t.pose(0).yaw,0);
        t.setValue("0/ignition",1);
        t.setValue("0/throttle",.86f);
        t.setValue("rpm",i%75/75f);
        t.setValue("0/horn",i>=42 && i<66 ? 1 : 0);
        t.setValue("0/boost",i>88 && i<124 ? 1 : 0);
        t.setValue("0/brake",i>135 && i<181 ? 1 : 0);
        t.setValue("temperature",i>109 && i<149 ? .93f : .62f);
        if (i==14) {
            // Simulate a join snapshot with only the second half of an existing line.
            var partial=RadioLines.find("ch1_hello");
            PacketDistributor.sendToPlayersInDimension(level,new RadioPayload(partial.id(),RadioLines.ticks(partial)/2));
        }
        if (i==27) {
            LastTrain.LOG.info("AUDIO send ch6_run ms={}",System.currentTimeMillis());
            var line=RadioLines.find("ch6_run");
            PacketDistributor.sendToPlayersInDimension(level,new RadioPayload(line.id(),RadioLines.ticks(line)));
        }
        if (i==48 || i==127) {
            var params=new JsonObject();
            params.addProperty("state",i==48 ? "combat" : "boss");
            ActionRegistry.run("set_music",new MissionContext(level,7,"audio"),params);
        }
        if (i==110) AudioDirector.stinger(level,"reveal");
        if (i==185) for (var p:players) TrainPhysics.place(p,0,new Vec3(0,4.7,0),t.pose(0).yaw,0);
    }
}
