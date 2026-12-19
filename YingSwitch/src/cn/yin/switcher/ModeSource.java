package cn.yin.switcher;
import android.content.Context;
import android.content.res.Resources;
import android.database.ContentObserver;
import android.os.Handler;
import android.provider.Settings;

/** HyperOS 4 publishes the actual appearance separately from the automatic schedule. */
final class ModeSource {
    static final String KEY="dark_mode_enable";
    static int system(Context c) {
        try {
            int value=Settings.System.getInt(c.getContentResolver(),KEY,-1);
            if(value==0||value==1)return value;
        }catch(RuntimeException ignored){}
        return -1;
    }
    static int current(Context c){
        return SwitchPolicy.resolveMode(system(c),
            SwitchPolicy.fromUiMode(Resources.getSystem().getConfiguration().uiMode),
            SwitchPolicy.fromUiMode(c.getResources().getConfiguration().uiMode));
    }
    static ContentObserver watch(Context c,Handler handler,Runnable event) {
        ContentObserver observer=new ContentObserver(handler) {
            @Override public void onChange(boolean selfChange){
                try{event.run();}catch(Throwable ignored){}
            }
        };
        try {
            c.getContentResolver().registerContentObserver(Settings.System.getUriFor(KEY),false,observer);
            return observer;
        }catch(RuntimeException e){return null;}
    }
}
