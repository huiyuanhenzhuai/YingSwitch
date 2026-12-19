package cn.yin.switcher;
import android.content.*;
import android.os.SystemClock;
import java.io.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Ask the user's superuser manager in the foreground. Never change its policy. */
final class RootAccess {
    static final AtomicBoolean checking=new AtomicBoolean();
    static volatile long lastCheck=-1;
    static final String MANAGER="me.weishu.kernelsu";
    interface Probe { boolean verify() throws Exception; }
    static Probe probe=RootAccess::verify;
    static boolean verify()throws Exception{
        Process process=new ProcessBuilder("su","-c","id -u").start();
        try {
            process.getOutputStream().close();
            if(!process.waitFor(18,TimeUnit.SECONDS))throw new TimeoutException();
            if(process.exitValue()!=0)return false;
            try(BufferedReader br=new BufferedReader(new InputStreamReader(process.getInputStream()))){
                return "0".equals(br.readLine());
            }
        }finally{
            if(process.isAlive())process.destroyForcibly();
            try{process.getErrorStream().close();process.getInputStream().close();}catch(IOException ignored){}
        }
    }
    static boolean wanted(Context c){
        return Choices.selected(c,1)!=Choices.OFF||Choices.selected(c,3)!=Choices.OFF;
    }
    static void request(Context c,boolean force){
        if(android.os.Process.myUid()>=100000)return;
        SharedPreferences p=Engine.prefs(c);
        long now=SystemClock.elapsedRealtime();
        if(!force&&(!wanted(c)||(lastCheck>=0&&now-lastCheck<(p.getBoolean("rootOK",false)?600000L:15000L))))return;
        if(!checking.compareAndSet(false,true))return;
        Thread worker=new Thread(()->{
            boolean granted=false;
            String detail="请在 KernelSU 的超级用户中允许银彩随光";
            try{granted=probe.verify();}catch(TimeoutException e){detail="授权超时，点此重试";}
            catch(Exception e){detail="未能使用 su，请检查 KernelSU 授权和临时 Root";}
            lastCheck=SystemClock.elapsedRealtime();
            checking.set(false);
            p.edit().putBoolean("rootOK",granted).putString("rootNote",granted?"已获 UID 0":detail)
                .putLong("rootTest",System.currentTimeMillis()).apply();
            if(granted&&p.getBoolean("awaitRoot",false)&&p.getBoolean("enabled",false)){
                Engine.io.execute(()->Engine.sync(c,false));
            }
        },"YinRootCheck");
        worker.setDaemon(true);worker.start();
    }
}
