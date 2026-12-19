package local.ride.bell;

/** No coordinates. Elapsed time in milliseconds and speed in m/s. */
final class Motion {
    private final int stopDelay;
    private long previous=-1, stopped=-1, lastStill=-1;
    private long movingMs, slowMovingMs;
    private boolean riding;
    private long alertAt=-1, recoveryMs;
    private boolean repeated;
    private long weakAt=-1;
    enum Event { NONE, STILL, WALK, RESUMED, REPEAT, WEAK }
    Event poll(long now){
        if (alertAt>=0){
            if (recoveryMs>=4000){
                alertAt=-1;
                return Event.RESUMED;
            }
            if(!repeated && now-alertAt>=45000 && now-lastFast>=4000){
                repeated=true;
                return Event.REPEAT;
            }
            return Event.NONE;
        }
        if (!ready(now)){
            if ((riding || now>=75000) && now-previous>=35000 && (weakAt<0 || (previous>weakAt && now-weakAt>=180000))){
                weakAt=now;
                return Event.WEAK;
            }
            return Event.NONE;
        }
        alertAt=now;
        repeated=false;
        recoveryMs=0;
        return walking(now) ? Event.WALK : Event.STILL;
    }
    private int steps;
    private long lastStep=-1, lastFast=-1;

    void walk(long t){
        if (lastStep>=0 && t-lastStep<260) return;
        if (lastStep<0 || t-lastStep>2400) steps=0;
        if (t<=lastFast) return;
        lastStep=t;
        steps++;
    }

    Motion(){this(30);}
    Motion(int seconds){stopDelay=seconds*1000;}

    static int minuteAlert(long t,int last) {
        int min=(int)(t/60000L);
        int due=min>=58?58:min>=55?55:min>=50?50:0;
        return due>last?due:0;
    }
    void snooze(long now){
        alertAt=now;
        repeated=true;
        recoveryMs=0;
    }
    boolean poor(long t){return previous<0 || t-previous>7000;}
    boolean seenRide(){return riding;}
    int steps(long t){return t-lastStep>2400?0:steps;}
    int stillSeconds(long t){return stopped<0||poor(t)?0:(int)((t-stopped)/1000);}
    boolean recentlyMoving(long t){return lastFast>=0 && t-lastFast<12000;}

    void sample(long t, float speed) {
        if (t<=previous || !Float.isFinite(speed) || speed<0 || speed>30) return;
        long gap = previous<0 ? 0 : t-previous;
        if (gap>6000) {stopped=-1; movingMs=0;slowMovingMs=0;}
        previous=t;
        // Allow a slow ride with no footfalls. A brisk walk should not qualify on its own.
        boolean rolling=speed>=1.65f && (lastStep<0 || t-lastStep>3000);
        slowMovingMs=rolling?Math.min(22000,slowMovingMs+Math.min(gap,2000)):0;
        boolean moving=speed>=2.15f || slowMovingMs>=22000;
        if (alertAt>=0) recoveryMs=moving && gap<=6000 ? recoveryMs+Math.min(gap,2000) : 0;
        if (moving) {
            if(slowMovingMs>=22000)riding=true;
            steps=0;
            lastFast=t;
            movingMs=Math.min(8000,movingMs+Math.min(gap,2000));
            if(movingMs>=7500) riding=true;
        } else movingMs=Math.max(0,movingMs-gap);
        if (riding && speed<=0.8f) {
            lastStill=t;
            if (stopped<0) stopped=t;
        } else if (speed>=1.6f || t-lastStill>2400) stopped=-1;
    }
    boolean walking(long now){
        return (riding || (now>=75000 && poor(now))) && steps>=4 && now-lastStep<=5000 && now-lastFast>=2000;
    }
    boolean ready(long now){
        if (walking(now)) return true;
        return stopped>=0 && now-stopped>=stopDelay && lastStill==previous && now-previous<=5000;
    }
}
