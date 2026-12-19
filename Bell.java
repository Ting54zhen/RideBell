package local.ride.bell;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;

final class Bell {
    static final String ALERT="parking6", SERVICE="status6", MT="com.sankuai.meituan";
    static final int STOP=6, INFO=7, TEST=8, LIMIT=9;
    static Intent bike(boolean scan) {
        String path=scan?"scan":"ridingpage";
        return new Intent(Intent.ACTION_VIEW,Uri.parse("imeituan://www.meituan.com/bike/"+path))
                .setPackage(MT).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }
    static void channels(Context c){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(SERVICE,"骑行计时",NotificationManager.IMPORTANCE_LOW));
        NotificationChannel a=new NotificationChannel(ALERT,"停车和到时提醒",NotificationManager.IMPORTANCE_HIGH);
        a.setVibrationPattern(new long[]{0,300,160,350,150,550});
        a.enableVibration(true);
        a.setDescription("停车、步行和第 50、55、58 分钟的提醒");
        nm.createNotificationChannel(a);
    }
    static boolean enabled(Context c) {
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        NotificationChannel ch=nm.getNotificationChannel(ALERT);
        return nm.areNotificationsEnabled() && ch!=null && ch.getImportance()!=NotificationManager.IMPORTANCE_NONE;
    }
    static PendingIntent control(Context c,String action){
        return PendingIntent.getService(c,0,new Intent(c,Ride.class).setAction(action),PendingIntent.FLAG_IMMUTABLE);
    }
    static Notification build(Context c,int kind,String title,String text){
        boolean info=kind==INFO;
        Intent target=bike(false);
        if(target.resolveActivity(c.getPackageManager())==null)target=new Intent(c,Home.class);
        PendingIntent open=PendingIntent.getActivity(c,10,target,PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b=new Notification.Builder(c,info?SERVICE:ALERT)
                .setSmallIcon(R.drawable.notice).setColor(0xff086454)
                .setGroup("local.ride.bell.kind."+kind)
                .setContentTitle(title).setContentText(text).setContentIntent(open)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setCategory(info?Notification.CATEGORY_SERVICE:Notification.CATEGORY_REMINDER)
                .setOngoing(info).setOnlyAlertOnce(info).setAutoCancel(!info);
        if(info){
            if(Build.VERSION.SDK_INT>=31)b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
            b.setShowWhen(true).setUsesChronometer(true)
             .setWhen(System.currentTimeMillis()-Ride.elapsed())
             .addAction(0,"查看状态",PendingIntent.getActivity(c,11,new Intent(c,Home.class),PendingIntent.FLAG_IMMUTABLE));
        }
        if(kind==STOP)b.addAction(0,"还在骑",control(c,"continue"));
        if(kind!=TEST)b.addAction(0,"结束提醒",control(c,"end"));
        else b.setTimeoutAfter(120000);
        return b.build();
    }
    static void notify(Context c,int kind,String title,String text){
        c.getSystemService(NotificationManager.class).notify(kind,build(c,kind,title,text));
    }
    static void test(Context context){
        Context c=context.getApplicationContext();
        PowerManager.WakeLock lock=c.getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"local.ride.bell:preview");
        lock.acquire(16000);
        new Handler(Looper.getMainLooper()).postDelayed(()->{
            try{if(enabled(c))notify(c,TEST,"试铃成功 · 点这里打开单车页","这是一条测试提醒，不会操作订单。");}
            finally{if(lock.isHeld())lock.release();}
        },10000);
    }
}
