package local.ride.bell;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

public final class Home extends Activity {
    static final int INK=0xff123f36, SEA=0xff075848, MUTE=0xff4b675f, PAPER=0xfff2f6f3, GOLD=0xffffdf72, WHITE=0xffffffff;
    final Handler handler=new Handler(Looper.getMainLooper());
    TextView status,details,diagnostics,test;
    View end,scan;
    long testingUntil;
    int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    GradientDrawable fill(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    LinearLayout panel(LinearLayout root,int bg){
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(fill(bg,22));
        box.setPadding(dp(20),dp(16),dp(20),dp(16));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(14);
        root.addView(box,lp);return box;
    }
    TextView label(LinearLayout p,String s,int size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);
        if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        v.setLineSpacing(dp(2),1);
        v.setPadding(0,dp(3),0,dp(3));p.addView(v);return v;
    }
    TextView button(LinearLayout box,String s,int bg,int fg,View.OnClickListener click){
        Button b=new Button(this);b.setAllCaps(false);b.setText(s);b.setTextColor(fg);b.setTextSize(16);
        b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        b.setMinHeight(dp(50));b.setPadding(dp(8),dp(9),dp(8),dp(9));b.setElevation(0);
        b.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x22000000),fill(bg,15),null));
        b.setOnClickListener(click);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(10);
        box.addView(b,lp);return b;
    }
    void show(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);Bell.channels(this);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(PAPER);
        scroll.setOnApplyWindowInsetsListener((v,w)->{
            v.setPadding(0,w.getSystemWindowInsetTop(),0,w.getSystemWindowInsetBottom());return w;
        });
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18),dp(22),dp(18),dp(26));scroll.addView(root);setContentView(scroll);
        label(root,"还车铃",30,INK,true);
        label(root,"下次直接点桌面黄色的「骑车扫码」图标。",15,MUTE,false);
        LinearLayout hero=panel(root,SEA);
        status=label(hero,"",24,WHITE,true);
        details=label(hero,"",14,0xffe0eee7,false);
        scan=button(hero,"骑车扫码",GOLD,INK,v->startActivity(new Intent(this,Scan.class)));
        end=button(hero,"结束提醒",GOLD,INK,v->{
            stopService(new Intent(this,Ride.class));
            show("仅停止提醒，请在美团确认还车");
        });
        button(hero,"直达美团单车页",0xff227362,WHITE,v->{
            try{startActivity(Bell.bike(false));}catch(RuntimeException e){show("请从美团打开单车页");}
        });
        LinearLayout choice=panel(root,WHITE);
        label(choice,"停车后多久提醒",18,INK,true);
        RadioGroup g=new RadioGroup(this);
        boolean fast=Ride.prefs(this).getBoolean("fast",false);
        for(int i:new int[]{30,12}){
            RadioButton b=new RadioButton(this);b.setId(i);b.setTextColor(INK);b.setTextSize(16);
            b.setText(i==30?"少打扰    30 秒":"快提醒    12 秒");b.setMinHeight(dp(46));
            b.setButtonTintList(android.content.res.ColorStateList.valueOf(SEA));g.addView(b);
        }
        g.check(fast?12:30);
        g.setOnCheckedChangeListener((group,id)->{
            Ride.prefs(this).edit().putBoolean("fast",id==12).apply();
            if(Ride.live!=null)show("下次骑行生效");
        });
        choice.addView(g);
        label(choice,"识别骑行后，减速并走 4 步可提前提醒。等红灯时选「还在骑」。",14,MUTE,false);
        LinearLayout setup=panel(root,WHITE);
        label(setup,"提醒检查",18,INK,true);
        diagnostics=label(setup,"",14,MUTE,false);
        test=button(setup,"10 秒后试铃",SEA,WHITE,v->tryBell());
        button(setup,"系统通知设置",PAPER,INK,v->settings());
        ShortcutManager manager=getSystemService(ShortcutManager.class);
        if(manager!=null && manager.isRequestPinShortcutSupported()){
            button(setup,"桌面没有扫码图标？点此添加",PAPER,INK,v->{
                try{
                    ShortcutInfo shortcut=new ShortcutInfo.Builder(this,"ride_scan")
                        .setShortLabel("骑车扫码").setIcon(Icon.createWithResource(this,R.drawable.scan))
                        .setIntent(new Intent(this,Scan.class).setAction(Intent.ACTION_MAIN)).build();
                    if(!manager.requestPinShortcut(shortcut,null))show("请从应用列表拖出「骑车扫码」");
                }catch(RuntimeException e){show("桌面暂不支持添加快捷方式");}
            });
        }
        label(root,"\n提醒从打开扫码页前开始计时，实际费用以美团为准。还车后请确认锁已闭合、订单已结束，再点「结束提醒」。",14,MUTE,false);
        label(root,"0.6.1     ·     不记录路线，不读取其他通知",13,MUTE,false);
    }
    void settings(){
        try{startActivity(new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()).putExtra(Settings.EXTRA_CHANNEL_ID,Bell.ALERT));}
        catch(ActivityNotFoundException e){show("请在系统设置中检查通知");}
    }
    void tryBell(){
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=0){
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},1);return;
        }
        if(!Bell.enabled(this)){settings();return;}
        testingUntil=SystemClock.elapsedRealtime()+10000;
        Bell.test(this);show("可以锁屏，10 秒后检查提醒");
        update();
    }
    @Override public void onRequestPermissionsResult(int code,String[] names,int[] results){
        super.onRequestPermissionsResult(code,names,results);
        if(code==1 && results.length>0 && results[0]==0)tryBell();
        else show("需要开启通知才能试铃");
    }
    void update(){
        Ride service=Ride.live;
        scan.setVisibility(service==null?View.VISIBLE:View.GONE);
        end.setVisibility(service==null?View.GONE:View.VISIBLE);
        long s=Ride.elapsed()/1000;
        status.setText(service==null?"准备出发":"提醒中   "+String.format(java.util.Locale.ROOT,"%02d:%02d",s/60,s%60));
        SharedPreferences prefs=Ride.prefs(this);
        String idle="一次点击，开始计时并打开美团扫码。";
        if(service==null && prefs.getBoolean("active",false))idle="上次提醒可能中断，请核对订单。";
        details.setText(service==null?idle:service.details());
        NotificationManager nm=getSystemService(NotificationManager.class);
        NotificationChannel ch=nm.getNotificationChannel(Bell.ALERT);
        String note=!Bell.enabled(this)?"通知未开启":ch.getImportance()<3?"通知可能被静音，请检查设置":
            nm.getCurrentInterruptionFilter()!=NotificationManager.INTERRUPTION_FILTER_ALL?"勿扰模式可能会静音":"通知已开启";
        if(!ch.shouldVibrate())note+=" · 振动已关闭";
        if(checkSelfPermission(android.Manifest.permission.ACTIVITY_RECOGNITION)!=0)note+="\n未授权身体活动，无法提前用步数提醒。";
        if(service==null && prefs.contains("event"))note+="\n"+prefs.getString("event","");
        diagnostics.setText(note);
        long remaining=testingUntil-SystemClock.elapsedRealtime();
        test.setEnabled(remaining<=0);
        test.setText(remaining>0?((remaining+999)/1000)+" 秒后响铃":"10 秒后试铃");
    }
    final Runnable refresh=new Runnable(){public void run(){update();handler.postDelayed(this,1000);}};
    @Override public void onResume(){super.onResume();refresh.run();}
    @Override public void onPause(){handler.removeCallbacks(refresh);super.onPause();}
}
