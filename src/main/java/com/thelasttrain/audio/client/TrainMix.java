package com.thelasttrain.audio.client;

import com.thelasttrain.train.client.ClientTrain;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import static com.thelasttrain.audio.Mix.*;
import static com.thelasttrain.audio.client.AudioClient.*;
import static com.thelasttrain.configuration.VolumeChannel.*;

final class TrainMix {
    private static final String[] ENGINES={"engine_idle","engine_low","engine_mid","engine_high"};
    private static final String[] WHEELS={"wheels_slow","wheels_mid","wheels_fast"};
    private static final Vec3 ENGINE=new Vec3(0,2.4,-2);
    private static final Vec3 STACK=new Vec3(-1.5,5.4,-1.7);
    private static final Vec3 AXLE=new Vec3(0,.18,4.8);
    private static final Vec3 ROOF=new Vec3(0,4.3,0);
    private static final Vec3 HORN=new Vec3(0,4.6,6.7);
    private static final Vec3 DASH=new Vec3(-1,2.35,7);
    private int hornTicks, previous=-1;
    private float rpm;

    void reset() { hornTicks=0; previous=-1; rpm=0; }

    void update(ClientTrain t,Minecraft mc) {
        Vec3 ears=mc.gameRenderer.getMainCamera().getPosition();
        int riding=t.carriageAt(ears.add(0,-1.5,0),previous,.14);
        previous=riding;
        int nearest=0;
        for (int i=1;i<t.carriages();i++)
            if (t.pose(i).origin().distanceToSqr(ears)<t.pose(nearest).origin().distanceToSqr(ears)) nearest=i;
        int car=riding<0 ? nearest : riding;
        Vec3 inside=t.pose(car).toLocal(ears);
        boolean covered=riding>=0 && inside.y<4.32 && Math.abs(inside.x)<2.28 && Math.abs(inside.z)<7.95;
        boolean open=t.isOpen(car,"door_left") || t.isOpen(car,"door_right") || t.isOpen(car,"window_l0")
                || t.isOpen(car,"window_r0") || t.isOpen(car,"windscreen");
        boolean cabin=covered && !open;
        double s=riding>=0 ? t.s()-8-car*17 : t.route().nearest(ears,t.s(),240);
        boolean tunnel=s>=5850 && s<6280;
        float speed=(float)(20*Math.abs(t.speed()));
        float motion=clip(speed/2.2);
        float rain=tunnel ? 0 : mc.level.getRainLevel(1);
        String zone=zone(s,ears.y<t.pose(car).y-3);
        layer("ambient."+zone,AMBIENCE,-1,Vec3.ZERO,1,cabin ? .28f : .62f,1,.016f);
        if (covered) {
            layer("amb.rain_roof",AMBIENCE,car,ROOF,14,.51f*rain,1,.033f);
            layer("train.interior_hum",TRAIN,car,Vec3.ZERO,16,.17f+.09f*motion,1,.024f);
        } else if (rain>.01f) {
            layer("ambient.rain_heavy",AMBIENCE,-1,Vec3.ZERO,1,.37f*rain,1,.019f);
        }
        layer("amb.wind_window",AMBIENCE,car,ROOF,23,clip(speed/13)*(cabin ? .09f : .44f),.77f+speed*.024f,.035f);

        float traction=clip(t.value("0/throttle"));
        boolean running=t.value("0/ignition")>.5 || t.value("rpm")>.015;
        rpm=approach(rpm,clip(t.value("rpm",running ? .12f+.83f*traction : 0)),.034f);
        float spin=clip((rpm-.11)/.89);
        float load=clip(traction-speed/17+.18);
        float body=(cabin ? .38f : covered ? .47f : .63f)*(tunnel ? 1.23f : 1);
        if (running) {
            for (int i=0;i<ENGINES.length;i++)
                machine(ENGINES[i],cabin,0,ENGINE,76,body*weight(spin*3,i),.96f+.07f*spin);
            machine("turbo",cabin,0,STACK,48,.29f*spin*load,.78f+.42f*spin);
            machine("engine_strain",false,0,ENGINE,48,body*.46f*load*spin,1);
            machine("engine_damaged",false,0,ENGINE,50,body*.69f*clip(Math.max(
                    t.value("0/engine_panel/fault"),1-t.value("0/hull",1))),.94f);
        }
        for (int i=0;i<WHEELS.length;i++)
            machine(WHEELS[i],cabin,car,AXLE,32,weight(clip((speed-1.5)/10)*2,i)*motion*body,.83f+speed*.028f);
        float brake=Math.max(t.value("0/ebrake"),t.value("0/brake"));
        machine("brake_squeal",cabin,car,AXLE,39,motion*brake*body,.84f+speed*.019f);
        float heat=t.value("temperature");
        machine("overheat_alarm",false,0,DASH,64,heat>=.8f ? .52f : 0,1);
        machine("steam_hiss",false,1,new Vec3(1.8,2,-2),30,
                .38f*Math.max(clip((heat-.76)/.22),t.value("1/cooling_manifold/fault")),1);
        machine("fuel_leak_spray",false,1,new Vec3(-1.5,1,-1),24,.26f*t.value("1/fuel_line/fault"),1);
        boolean boost=t.value("0/boost")>0;
        // Mechanical Feedback owns both boost transients.
        if (boost) machine("boost_loop",false,1,ENGINE,64,.46f,1);
        if (t.value("0/horn")>.5) {
            if (++hornTicks==1) oneShot("train.horn_start",TRAIN,0,HORN,.86f);
            if (hornTicks>=7) machine("horn_loop",cabin,0,HORN,135,cabin ? .64f : .91f,1);
        } else if (hornTicks>0) {
            oneShot("train.horn_end",TRAIN,0,HORN,cabin ? .52f : .81f);
            hornTicks=0;
        }
    }

    private static void machine(String id,boolean muffled,int car,Vec3 local,float range,float gain,float pitch) {
        layer((muffled ? "train.cab_" : "train.")+id,TRAIN,car,local,range,gain,pitch,
                id.equals("horn_loop") ? .25f : .065f);
    }
}
