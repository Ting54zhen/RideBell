package local.ride.bell;

public class Stops {
    static int passed;
    static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        System.out.println("OK " + (++passed) + " " + name);
    }
    static void speed(Motion m,int from,int to,float speed){
        for(int s=from;s<=to;s++)m.sample(s*1000L,speed);
    }
    public static void main(String[] args){
        Motion m=new Motion(12);
        speed(m,0,25,2.5f);
        speed(m,26,38,0.2f);
        check(m.ready(38000),"a slow 9 km/h ride followed by a stop without walking");
        m=new Motion();
        speed(m,0,30,3.9f);
        speed(m,31,32,1.2f);
        for(int n=0;n<4;n++)m.walk(31700L+n*600);
        check(m.ready(33700),"four steps after slowing down despite losing GPS");
        m=new Motion();
        speed(m,0,45,0);
        check(!m.ready(45000),"standing near the bike while scanning stays quiet");
        for(int s=46;s<100;s++)m.sample(s*1000L,s%6==0?3f:0);
        speed(m,100,130,0);
        check(!m.ready(130000),"isolated GPS spikes are not a ride");
        m=new Motion(12);
        speed(m,0,20,4);
        speed(m,21,31,0);
        check(!m.ready(31000),"no alert at a ten second stop");
        m.sample(32000,1.04f);
        m.sample(33000,0.2f);
        check(m.ready(33000),"one jitter sample does not lose a stationary interval");
        m=new Motion();
        speed(m,0,20,4);speed(m,21,50,0.1f);
        check(!m.ready(50000),"default quiet mode ignores stops shorter than 30s");
        m.sample(51000,0.1f);
        check(m.ready(51000),"default quiet mode prompts after 30s");
        check(m.poll(51000)==Motion.Event.STILL, "stationary notification sent");
        speed(m,52,60,0.1f);
        check(m.poll(60000)==Motion.Event.NONE, "no immediate repeated alert");
        speed(m,61,64,3.3f);
        check(m.poll(64000)==Motion.Event.RESUMED,"riding again clears alert");
        speed(m,65,95,0.2f);
        check(m.poll(95000)==Motion.Event.STILL,"another stop prompts again");
        check(m.poll(141000)==Motion.Event.REPEAT,"one reminder after 45 seconds");
        check(m.poll(196000)==Motion.Event.NONE,"no unbounded nagging");
        m=new Motion();
        speed(m,0,10,3);
        check(m.poll(20000)==Motion.Event.NONE,"tunnel does not immediately imply a stop");
        check(m.poll(45000)==Motion.Event.WEAK,"loss after riding gives a distinct signal warning");
        for (long t=46000;t<=48000;t+=500)m.walk(t);
        check(m.poll(48000)==Motion.Event.WALK,"steps still work after a signal warning");
        m.snooze(48000);
        check(m.poll(94000)==Motion.Event.NONE,"still riding dismisses the reminder");
        m=new Motion();
        check(m.poll(80000)==Motion.Event.WEAK,"explain an unavailable GPS at startup once");
        for(long t=83000;t<85000;t+=500)m.walk(t);
        check(m.poll(85000)==Motion.Event.WALK,"four steps with a missing GPS after startup");
        check(Motion.minuteAlert(49*60000L,0)==0,"no early membership warning");
        int last=0;
        for(int t:new int[]{50,55,58}){
            last=Motion.minuteAlert(t*60000L,last);
            check(last==t && Motion.minuteAlert(t*60000L+1,last)==0,"minute "+t+" fires once");
        }
        m=new Motion();
        speed(m,0,80,1.9f);
        speed(m,81,84,1.1f);
        for(int i=0;i<4;i++)m.walk(81000+650*i);
        check(m.poll(84000)==Motion.Event.WALK,"very slow cycling followed by walking is not lost");
    }
}
