package local.ride.bell;

import android.app.*;
import android.content.*;
import android.hardware.*;
import android.location.*;
import android.os.*;

public final class Ride extends Service implements LocationListener, SensorEventListener {
    static Ride live;
    static long elapsed(){return live==null?0:SystemClock.elapsedRealtime()-live.start;}
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("ride6",MODE_PRIVATE);}
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final AlarmManager.OnAlarmListener backup=this::evaluate;
    private Motion motion;
    private long start, lastStatus=-10000, heldUntil, lastCounter=-1;
    private int lastLimit, delay;
    private boolean stepsEnabled, tracking, stopping;
    private NotificationManager nm;
    private LocationManager gps;
    private SensorManager sensors;
    private PowerManager.WakeLock cpu;
    private AlarmManager alarms;
    private String sensorLabel="未启用计步";
    private String lastEvent="提醒已开始";
    public IBinder onBind(Intent i){return null;}

    static void begin(Context c){
        c.startForegroundService(new Intent(c,Ride.class).setAction("begin"));
    }
    private void record(String text){
        long s=elapsed()/1000;
        lastEvent=(s/60)+" 分 "+(s%60)+" 秒 · "+text;
        prefs(this).edit().putString("event",lastEvent).apply();
    }
    public int onStartCommand(Intent intent,int flags,int id){
        String action=intent==null?"end":intent.getAction();
        if(!"begin".equals(action)){
            if(live==this && "continue".equals(action)){
                motion.snooze(elapsed());
                nm.cancel(Bell.STOP);
                record("已选择还在骑，继续计时");
            }else stopSelf();
            return START_NOT_STICKY;
        }
        if(live!=null)return START_NOT_STICKY;
        start=SystemClock.elapsedRealtime();
        delay=prefs(this).getBoolean("fast",false)?12:30;
        motion=new Motion(delay);
        nm=getSystemService(NotificationManager.class);
        gps=getSystemService(LocationManager.class);
        sensors=getSystemService(SensorManager.class);
        alarms=getSystemService(AlarmManager.class);
        Bell.channels(this);
        try {
            live=this;
            startForeground(Bell.INFO,Bell.build(this,Bell.INFO,"骑行提醒已开启","正在获取速度 · 点此进入单车页"));
            gps.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000L,0f,this);
            tracking=true;
        }catch(RuntimeException e){
            prefs(this).edit().putString("event","定位未启动，请检查精确位置和系统定位开关").apply();
            live=null;stopSelf();return START_NOT_STICKY;
        }
        cpu=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"local.ride.bell:stop");
        cpu.setReferenceCounted(false);
        keepAwake(85000);
        stepsEnabled=enableSteps();
        record("开始计时 · "+sensorLabel);
        prefs(this).edit().putBoolean("active",true).apply();
        schedule(50);
        handler.post(loop);
        return START_NOT_STICKY;
    }
    private boolean enableSteps(){
        if(checkSelfPermission(android.Manifest.permission.ACTIVITY_RECOGNITION)!=0)return false;
        for(int type:new int[]{Sensor.TYPE_STEP_DETECTOR,Sensor.TYPE_STEP_COUNTER}){
            Sensor sensor=sensors.getDefaultSensor(type,true);
            if(sensor==null)sensor=sensors.getDefaultSensor(type);
            try{
                if(sensor!=null && sensors.registerListener(this,sensor,SensorManager.SENSOR_DELAY_NORMAL,0)){
                    sensorLabel=type==Sensor.TYPE_STEP_DETECTOR?"步行检测已开":"累计计步已开";
                    return true;
                }
            }catch(SecurityException ignored){}
        }
        return false;
    }
    // This phone's step sensors do not wake the CPU. Renew only with motion evidence.
    private void keepAwake(long ms){
        long t=elapsed();
        if(cpu==null || stopping || t>=5400000)return;
        long end=Math.min(t+ms,5400000);
        if(cpu.isHeld() && end-heldUntil<10000)return;
        if(cpu.isHeld())cpu.release();
        cpu.acquire(Math.max(1,end-t));
        heldUntil=end;
    }
    private void schedule(int minute){
        try{
            alarms.setExact(AlarmManager.ELAPSED_REALTIME_WAKEUP,start+minute*60000L,
                    "RideBell:limit",backup,handler);
        }catch(RuntimeException ignored){/* the foreground timer remains active */}
    }
    @Override public void onLocationChanged(Location l){
        long t=l.getElapsedRealtimeNanos()/1000000L-start;
        if(stopping || live!=this || t<0 || elapsed()-t>8000 || !l.hasSpeed()
                || !l.hasAccuracy() || l.getAccuracy()>45
                || (l.hasSpeedAccuracy() && l.getSpeedAccuracyMetersPerSecond()>2.5f))return;
        motion.sample(t,l.getSpeed());
        if(motion.recentlyMoving(t))keepAwake(55000);
        evaluate();
    }
    @Override public void onProviderDisabled(String s){record("定位关闭，计时继续");}
    @Override public void onProviderEnabled(String s){}
    @Override public void onStatusChanged(String s,int status,Bundle b){}
    @Override public void onSensorChanged(SensorEvent e){
        if(live!=this || stopping)return;
        long t=e.timestamp/1000000L-start;
        if(t<0 || elapsed()-t>8000)return;
        if(e.sensor.getType()==Sensor.TYPE_STEP_COUNTER){
            long current=(long)e.values[0],delta=lastCounter<0?0:current-lastCounter;
            lastCounter=current;
            if(delta<=0)return;
            for(long k=Math.min(delta,4)-1;k>=0;k--)motion.walk(t-k*450);
        }else motion.walk(t);
        if(motion.seenRide())keepAwake(10000);
        evaluate();
    }
    @Override public void onAccuracyChanged(Sensor s,int accuracy){}
    String status(){
        long t=elapsed();
        if(motion.poor(t))return t<15000?"正在获取骑行速度":"速度信号较弱 · 计时继续";
        if(!motion.seenRide())return "等待骑行 · 计时已开始";
        if(motion.steps(t)>0)return "检测到步行 · "+motion.steps(t)+" 步";
        int rest=motion.stillSeconds(t);
        if(rest>0)return "低速停留 "+rest+" 秒";
        return "已识别骑行";
    }
    String details(){
        return status()+"\n"+sensorLabel+" · "+delay+" 秒停车提醒\n"+lastEvent;
    }
    private void alert(int id,String title,String body){
        record(title);
        Bell.notify(this,id,title,body);
    }
    private void evaluate(){
        if(stopping || live!=this)return;
        long t=elapsed();
        if(t>=5400000L){stopping=true;stopSelf();return;}
        int minute=Motion.minuteAlert(t,lastLimit);
        if(minute>0){
            lastLimit=minute;
            schedule(minute==50?55:minute==55?58:90);
            alert(Bell.LIMIT,"已计时 "+(t/60000)+" 分钟，记得还车","从提醒启动时算起，以美团为准。安全停稳后点此查看。");
        }
        Motion.Event event=motion.poll(t);
        switch(event){
            case WALK:
            case STILL:
                keepAwake(51000);
                alert(Bell.STOP,event==Motion.Event.WALK?"检测到步行，记得还车":"已停留约 "+delay+" 秒，记得还车",
                        "点这里打开美团单车页，确认车锁和订单。临时停车可选「还在骑」。");
                break;
            case REPEAT:
                alert(Bell.STOP,"车锁和订单都确认了吗？","点这里查看美团单车。还车后点「结束提醒」。");
                break;
            case RESUMED:
                nm.cancel(Bell.STOP);
                record("继续骑行，已恢复停车判断");
                break;
            case WEAK:
                alert(Bell.STOP,"速度信号不足，停车提醒可能延迟",stepsEnabled?
                        "计时和计步仍在运行。停好车后点此查看。":"仅能依靠计时提醒。停好车后点此查看。");
                break;
            default:break;
        }
        if(t-lastStatus>=10000 || event!=Motion.Event.NONE){
            lastStatus=t;
            Bell.notify(this,Bell.INFO,"还车铃 · 正在计时",status()+" · 点此打开单车页");
        }
    }
    private final Runnable loop=new Runnable(){public void run(){
        evaluate();
        if(!stopping && live==Ride.this)handler.postDelayed(this,1000);
    }};
    @Override public void onDestroy(){
        stopping=true;
        handler.removeCallbacksAndMessages(null);
        if(alarms!=null)alarms.cancel(backup);
        if(cpu!=null && cpu.isHeld())cpu.release();
        if(sensors!=null)sensors.unregisterListener(this);
        if(tracking)try{gps.removeUpdates(this);}catch(SecurityException ignored){}
        if(nm!=null){nm.cancel(Bell.STOP);nm.cancel(Bell.LIMIT);}
        if(live==this){
            prefs(this).edit().putBoolean("active",false).putString("event","上次提醒已结束 · "+lastEvent).apply();
            live=null;
        }
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
