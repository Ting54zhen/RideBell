package local.ride.bell;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.location.LocationManager;
import android.os.*;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.*;

public class Scan extends Activity {
    private final Handler h=new Handler(Looper.getMainLooper());
    private boolean asked, waiting, shown, startedHere, resumed;
    private int attempts;
    private TextView label;
    public void onCreate(Bundle b){
        super.onCreate(b);
        Bell.channels(this);
        label=new TextView(this);
        label.setBackgroundColor(0xfff2f7f4);
        label.setTextColor(0xff06483b);
        label.setTextSize(20);
        label.setGravity(Gravity.CENTER);
        label.setText("正在启动骑行提醒…");
        setContentView(label);
    }
    @Override protected void onResume(){
        super.onResume();resumed=true;h.post(this::begin);
    }
    @Override protected void onPause(){resumed=false;super.onPause();}
    @Override protected void onDestroy(){h.removeCallbacksAndMessages(null);super.onDestroy();}
    private void fail(String why,String setting){
        if(shown)return;
        shown=true;
        new AlertDialog.Builder(this).setTitle("提醒尚未启动").setMessage(why)
            .setPositiveButton("去设置",(d,w)->{
                Intent i=new Intent(setting);
                if(Settings.ACTION_APPLICATION_DETAILS_SETTINGS.equals(setting))
                    i.setData(android.net.Uri.parse("package:"+getPackageName()));
                else if(Settings.ACTION_APP_NOTIFICATION_SETTINGS.equals(setting))
                    i.putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName());
                try{startActivity(i);}catch(ActivityNotFoundException ignored){}
                finish();
            }).setNegativeButton("返回",(d,w)->finish()).setOnCancelListener(d->finish()).show();
    }
    private void begin(){
        if(!resumed || isFinishing() || waiting || shown)return;
        if(Bell.bike(true).resolveActivity(getPackageManager())==null &&
                Bell.bike(false).resolveActivity(getPackageManager())==null){
            Toast.makeText(this,"未找到美团单车入口，请先检查美团 App",1).show();
            finish();return;
        }
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=0){
            ask(1,Manifest.permission.POST_NOTIFICATIONS);return;
        }
        if(!Bell.enabled(this)){
            fail("请开启还车铃通知和停车提醒。",Settings.ACTION_APP_NOTIFICATION_SETTINGS);return;
        }
        if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=0){
            ask(2,Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION);return;
        }
        if(!getSystemService(LocationManager.class).isProviderEnabled(LocationManager.GPS_PROVIDER)){
            fail("需要系统定位来判断停车。开启后请再点骑车扫码。",Settings.ACTION_LOCATION_SOURCE_SETTINGS);return;
        }
        if(!asked && !Ride.prefs(this).getBoolean("stepsAsked",false)
                && checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION)!=0){
            asked=true;
            Ride.prefs(this).edit().putBoolean("stepsAsked",true).apply();
            ask(3,Manifest.permission.ACTIVITY_RECOGNITION);return;
        }
        if(Ride.live!=null){
            if(!startedHere)Toast.makeText(this,"提醒已在运行，沿用原计时",0).show();
            launch();return;
        }
        if(!startedHere){
            startedHere=true;
            try{Ride.begin(this);}catch(RuntimeException e){
                fail("无法启动定位服务，请检查位置权限和系统限制。",Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                return;
            }
        }
        if(++attempts>70){
            stopService(new Intent(this,Ride.class));
            fail("启动超时，请检查精确位置和应用权限。",Settings.ACTION_APPLICATION_DETAILS_SETTINGS);return;
        }
        h.postDelayed(this::begin,70);
    }
    private void ask(int code,String... names){
        waiting=true;
        label.setText(code==1?"允许通知，停车时才能提醒你":code==2?"使用精确位置判断骑行速度\n不会保存路线":"允许身体活动后可检测下车步行\n拒绝也能按停车时长提醒");
        requestPermissions(names,code);
    }
    @Override public void onRequestPermissionsResult(int code,String[] names,int[] results){
        super.onRequestPermissionsResult(code,names,results);
        waiting=false;
        if(code==1 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=0){
            fail("请允许发送还车提醒。",Settings.ACTION_APP_NOTIFICATION_SETTINGS);return;
        }
        if(code==2 && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=0){
            fail("请允许使用期间的精确位置。无需始终允许。",Settings.ACTION_APPLICATION_DETAILS_SETTINGS);return;
        }
        h.post(this::begin);
    }
    private void launch(){
        shown=true;
        try{startActivity(Bell.bike(true));}
        catch(ActivityNotFoundException|SecurityException e){
            try{startActivity(Bell.bike(false));Toast.makeText(this,"请在美团单车页点扫码用车",1).show();}
            catch(ActivityNotFoundException|SecurityException ex){
                if(startedHere)stopService(new Intent(this,Ride.class));
                Toast.makeText(this,"美团单车页暂时无法打开，请检查美团版本",1).show();
            }
        }
        finish();
    }
}
