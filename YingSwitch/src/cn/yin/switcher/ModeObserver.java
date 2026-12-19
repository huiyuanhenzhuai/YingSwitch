package cn.yin.switcher;
import android.app.Application;
import android.content.*;
import android.content.res.Configuration;
import android.os.*;

final class ModeObserver {
    static final String ID="cn.yin.switcher";
    static void startBackground(Application app,int api){
        HandlerThread thread=new HandlerThread("YinModeEvents",android.os.Process.THREAD_PRIORITY_BACKGROUND){
            @Override protected void onLooperPrepared(){
                try{ModeObserver.start(app,api);}catch(Throwable e){android.util.Log.w("YinSwitch","Observer unavailable",e);quitSafely();}
            }
        };
        thread.start();
    }
    static Observer start(Application app,int api) {
        Observer watch=new Observer(app,api);
        app.registerComponentCallbacks(watch);
        watch.subscription=ModeSource.watch(app,watch.handler,()->watch.schedule(90));
        IntentFilter ping=new IntentFilter(ID+".PING");
        ping.addAction(IslandHint.ACTION);
        try{
            if(Build.VERSION.SDK_INT>=33)app.registerReceiver(watch,ping,ID+".QUERY",watch.handler,Context.RECEIVER_EXPORTED);
            else app.registerReceiver(watch,ping,ID+".QUERY",watch.handler);
        }catch(Throwable failure){android.util.Log.w("YinSwitch","Connection check unavailable",failure);}
        IntentFilter system=new IntentFilter(Intent.ACTION_USER_UNLOCKED);
        system.addAction(Intent.ACTION_CONFIGURATION_CHANGED);
        try{
            if(Build.VERSION.SDK_INT>=33)app.registerReceiver(watch,system,null,watch.handler,Context.RECEIVER_NOT_EXPORTED);
            else app.registerReceiver(watch,system,null,watch.handler);
        }catch(Throwable failure){android.util.Log.w("YinSwitch","Using configuration callbacks",failure);}
        watch.schedule(1000);
        return watch;
    }
    static final class Observer extends BroadcastReceiver implements ComponentCallbacks {
        final Application app;
        final Handler handler;
        final int api;
        android.database.ContentObserver subscription;
        volatile int requested=-1;
        int confirmed=-1;
        int lastResult=-1;
        ModeLink active;
        int attempts;
        final Runnable update=()->signal(false);
        final Runnable retry=()->{
            try{if(requested>=0)dispatch(requested);}catch(Throwable ignored){}
        };
        Observer(Application app,int api){
            this.app=app;this.api=api;
            handler=new Handler(Looper.myLooper()!=null?Looper.myLooper():Looper.getMainLooper());
        }
        void schedule(long ms) {
            try{handler.removeCallbacks(update);handler.postDelayed(update,ms);}catch(Throwable ignored){}
        }
        void broadcast(boolean hello,int mode){
            try{
                Intent i=new Intent(ID+(hello?".HELLO":".MODE"))
                    .putExtra("api",api).putExtra("mode",mode).putExtra("observer",5)
                    .putExtra("watching",subscription!=null).putExtra("delivery",lastResult)
                    .setClassName(ID,ID+".ModeReceiver");
                app.sendBroadcast(i);
            }catch(Throwable ignored){}
        }
        void dispatch(int mode){
            attempts++;
            active=new ModeLink(app,handler,mode,api,subscription!=null,(link,status)->{
                if(active!=link||mode!=requested)return;
                active=null;lastResult=status;
                if(status>=0){
                    if(status==1)confirmed=mode;
                    return;
                }
                if(attempts<2){handler.postDelayed(retry,650);return;}
                android.util.Log.w("YinSwitch","No service receipt, trying compatibility broadcast");
                broadcast(false,mode);
            });
            active.begin();
        }
        void signal(boolean heartbeat) {
            try{
                UserManager um=app.getSystemService(UserManager.class);
                if(um==null||!um.isUserUnlocked()||!android.os.Process.myUserHandle().equals(UserHandle.getUserHandleForUid(0)))return;
                int next=ModeSource.current(app);
                if(heartbeat){broadcast(true,next);return;}
                if(next<0||next==requested)return;
                handler.removeCallbacks(retry);
                if(active!=null)active.cancel();
                requested=next;attempts=0;lastResult=-1;
                dispatch(next);
            }catch(Throwable e){android.util.Log.w("YinSwitch","Mode dispatch failed",e);}
        }
        @Override public void onReceive(Context c,Intent i){
            try{
                if(i==null)return;
                if(IslandHint.ACTION.equals(i.getAction())){
                    long age=SystemClock.elapsedRealtime()-i.getLongExtra("when",-10000);
                    if(age>=0&&age<2500)IslandHint.show(app,i.getIntExtra("mode",-1));
                    return;
                }
                if((ID+".PING").equals(i.getAction()))signal(true);
                else schedule(120);
            }catch(Throwable ignored){}
        }
        @Override public void onConfigurationChanged(Configuration c){
            try{if(SwitchPolicy.fromUiMode(c.uiMode)!=requested)schedule(120);}catch(Throwable ignored){}
        }
        @Override public void onLowMemory(){}
    }
}
