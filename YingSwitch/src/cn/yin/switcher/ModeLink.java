package cn.yin.switcher;
import android.content.*;
import android.os.*;

/** One finite bind per event. All calls run on the observer looper, not the gesture/UI thread. */
final class ModeLink implements ServiceConnection {
    static final int REQUEST=0x5949, RECEIPT=0x594a;
    interface Completion {void done(ModeLink link,int status);}
    private final Context app;
    private final Handler handler;
    private final int mode,api;
    private final boolean watching;
    private final Completion callback;
    private boolean closed,attempted,sent;
    private final Runnable timeout=()->close(-1);
    ModeLink(Context c,Handler h,int m,int a,boolean w,Completion done){
        app=c;handler=h;mode=m;api=a;watching=w;callback=done;
    }
    void begin(){
        try{
            Intent i=new Intent().setClassName("cn.yin.switcher","cn.yin.switcher.ModeService");
            attempted=true;
            handler.postDelayed(timeout,2500);
            boolean accepted=app.bindService(i,Context.BIND_AUTO_CREATE|Context.BIND_NOT_FOREGROUND,
                    command->handler.post(command),this);
            if(!accepted)close(-1);
        }catch(Throwable failure){close(-1);}
    }
    @Override public void onServiceConnected(ComponentName name,IBinder binder){
        if(closed||sent)return;
        try{
            sent=true;
            Message request=Message.obtain(null,REQUEST,mode,api);
            request.getData().putBoolean("watch",watching);
            request.replyTo=new Messenger(new Handler(handler.getLooper(),m->{
                if(m.what==RECEIPT && m.arg1==mode && m.arg2>=0 && m.arg2<=3)close(m.arg2);
                return true;
            }));
            handler.removeCallbacks(timeout);handler.postDelayed(timeout,12000);
            new Messenger(binder).send(request);
        }catch(Throwable failure){close(-1);}
    }
    @Override public void onServiceDisconnected(ComponentName name){close(-1);}
    @Override public void onNullBinding(ComponentName name){close(-1);}
    @Override public void onBindingDied(ComponentName name){close(-1);}
    void cancel(){close(-2);}
    private void close(int status){
        if(closed)return;
        closed=true;handler.removeCallbacks(timeout);
        if(attempted)try{app.unbindService(this);}catch(Throwable ignored){}
        if(status!=-2)try{callback.done(this,status);}catch(Throwable ignored){}
    }
}
