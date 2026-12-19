package cn.yin.switcher;
import android.app.Application;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;

/** Lightweight fallback while the app process is alive, including during an upgrade. */
public final class YinApplication extends Application {
    private Handler handler;
    private android.database.ContentObserver subscription;
    private int seen=-1;
    private final Runnable reconcile=()->{
        if(!Engine.prefs(this).getBoolean("enabled",false))return;
        int next=ModeSource.current(this);
        if(next>=0&&next!=seen){
            seen=next;
            Engine.reconcile(this,next,"本地监听",null);
        }
    };
    void schedule(){
        if(handler==null||!Engine.prefs(this).getBoolean("enabled",false))return;
        handler.removeCallbacks(reconcile);handler.postDelayed(reconcile,480);
    }
    @Override public void onCreate(){
        super.onCreate();
        handler=new Handler(Looper.getMainLooper());
        seen=ModeSource.current(this);
        subscription=ModeSource.watch(this,handler,this::schedule);
    }
    @Override public void onConfigurationChanged(Configuration config){
        super.onConfigurationChanged(config);
        if(SwitchPolicy.fromUiMode(config.uiMode)!=seen)schedule();
    }
}
