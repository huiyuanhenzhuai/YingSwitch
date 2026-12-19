package cn.yin.switcher;
import android.app.Service;
import android.content.*;
import android.os.*;

/** Bound only during a mode update. No started service, foreground notification or polling. */
public final class ModeService extends Service {
    private Messenger endpoint;
    @Override public IBinder onBind(Intent intent){
        if(endpoint==null)endpoint=new Messenger(new Handler(Looper.getMainLooper(),this::receive));
        return endpoint.getBinder();
    }
    boolean receive(Message request){
        // Only the main-user SystemUI UID on the supported device, plus a signature permission on the service.
        if(request.sendingUid!=1000||request.what!=ModeLink.REQUEST||request.arg2<102||
                (request.arg1!=0&&request.arg1!=1)||request.replyTo==null)return true;
        final Messenger client=request.replyTo;
        Context c=getApplicationContext();
        SharedPreferences p=Engine.prefs(c);
        long now=System.currentTimeMillis();
        final int m=request.arg1;
        p.edit().putInt("runtimeApi",request.arg2).putInt("observer",5).putLong("heartbeat",now)
          .putBoolean("watching",request.getData().getBoolean("watch")).putLong("signalAt",now)
          .putString("transport","短时连接").putInt("signalMode",m).apply();
        Engine.reconcile(c,m,"自动",()->{
            // 0 disabled, 1 complete, 2 partial or failed, 3 superseded by a newer mode.
            int state=!p.getBoolean("enabled",false)?0:Engine.latest.get()!=m?3:
                p.getString("last","").startsWith(m+"/")&&!p.getBoolean("interrupted",false)?1:2;
            p.edit().putLong("receiptAt",System.currentTimeMillis()).putInt("receipt",state).apply();
            try{client.send(Message.obtain(null,ModeLink.RECEIPT,m,state));}catch(RemoteException ignored){}
        });
        return true;
    }
}
