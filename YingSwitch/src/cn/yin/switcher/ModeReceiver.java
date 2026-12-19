package cn.yin.switcher;
import android.content.*;
public final class ModeReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent i){
        if(i==null)return;
        boolean change="cn.yin.switcher.MODE".equals(i.getAction());
        if(!change&&!"cn.yin.switcher.HELLO".equals(i.getAction()))return;
        Context c=context.getApplicationContext();
        int api=i.getIntExtra("api",0);
        if(api<102)return;
        int target=i.getIntExtra("mode",-1);
        if(target!=0&&target!=1)target=ModeSource.current(c);
        SharedPreferences p=Engine.prefs(c);
        SharedPreferences.Editor edit=p.edit().putInt("runtimeApi",api).putLong("heartbeat",System.currentTimeMillis())
            .putInt("observer",i.getIntExtra("observer",2)).putBoolean("watching",i.getBooleanExtra("watching",false));
        if(change)edit.putLong("signalAt",System.currentTimeMillis()).putInt("signalMode",target).putString("transport","兼容广播");
        else if(i.getIntExtra("observer",2)>=4)edit.putInt("delivery",i.getIntExtra("delivery",-1));
        edit.apply();
        if(!p.getBoolean("enabled",false)||target<0)return;
        PendingResult result=goAsync();
        Engine.reconcile(c,target,change?"系统界面":"返回核对",result==null?null:result::finish);
    }
}
