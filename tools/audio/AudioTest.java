import com.thelasttrain.audio.Mix;
import com.thelasttrain.audio.RadioFilter;
import com.thelasttrain.audio.TransmissionQueue;

/** Standalone JDK 21 checks. No client, server or Gradle needed. */
public class AudioTest {
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    static double tone(int hz) {
        short[] samples=new short[4800];
        for (int i=0;i<samples.length;i++)
            samples[i]=(short)(Math.sin(2*Math.PI*i*hz/48000)*6000);
        var filter=new RadioFilter();
        double energy=0;
        for (short s:filter.apply(samples)) energy+=(double)s*s;
        return energy;
    }

    public static void main(String[] args) {
        for (int n : new int[]{3,4}) {
            for (int step=0;step<=10000;step++) {
                float x=(n-1)*step/10000f;
                double power=0;
                int active=0;
                for (int i=0;i<n;i++) {
                    float a=Mix.weight(x,i);
                    check(a>=0 && a<=1);
                    if (a>0) active++;
                    power+=a*a;
                }
                check(Math.abs(power-1)<.00001 && active<=2);
            }
        }
        check(Mix.state("music.exploration").equals("explore"));
        check(Mix.state("boss").equals("boss_1"));
        check(Mix.score("boss_1",5150).equals("boss_2"));
        check(Mix.score("suspense",1200).equals("forest"));
        check(Mix.zone(3030,false).equals("toxic"));
        check(Mix.zone(2400,true).equals("lab"));
        check(Mix.zone(5850,false).equals("tunnel"));
        check(Mix.zone(6280,false).equals("sunrise"));
        check(Mix.BAR*50==3750);
        float gain=0;
        for (int i=0;i<75;i++) gain=Mix.approach(gain,.66f,.018f);
        check(gain==.66f);
        for (int i=0;i<75;i++) gain=Mix.approach(gain,0,.018f);
        check(gain==0);
        check(TransmissionQueue.fresh(95,95));
        check(!TransmissionQueue.fresh(94,95));
        check(!TransmissionQueue.fresh(0,95));
        check(Mix.score("boss_1",5710).equals("boss_2"));
        int footsteps=0,creatures=0;
        for (int i=0;i<14;i++) if (Mix.admit("infected.step",footsteps,creatures)) {
            footsteps++;
            creatures++;
        }
        for (int i=0;i<14;i++) if (Mix.admit("infected.attack",footsteps,creatures)) creatures++;
        check(footsteps==4 && creatures==12 && Mix.admit("weapon.pistol_fire",footsteps,creatures));
        var queue=new TransmissionQueue<Integer>();
        for (int i=0;i<100;i++) queue.offer(i,false);
        check(queue.size()==12);
        queue.offer(17,true);
        queue.offer(17,true);
        queue.offer(3,true);
        check(queue.poll()==17 && queue.poll()==3 && queue.poll()==0);
        queue.clear();
        check(queue.poll()==null);
        check(tone(900)>tone(60)*8 && tone(900)>tone(10000)*8);
        System.out.println("PASS: 20,002 equal-power blends, score, zones, fades, priority, queue limit and radio response");
    }
}
