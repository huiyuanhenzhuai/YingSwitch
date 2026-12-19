package cn.yin.switcher;
import android.app.WallpaperManager;
import android.content.*;
import java.io.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

final class Engine {
    static final ExecutorService io=new ThreadPoolExecutor(0,1,15,TimeUnit.SECONDS,new LinkedBlockingQueue<Runnable>());
    static final AtomicInteger busy=new AtomicInteger();
    static final AtomicInteger latest=new AtomicInteger(-1);
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("settings",Context.MODE_PRIVATE);}
    static int mode(Context c){return ModeSource.current(c);}
    static String name(int mode){return mode==1?"深色":mode==0?"浅色":"未识别";}
    static void report(Context c,String m){
        prefs(c).edit().putString("status",m).putLong("updated",System.currentTimeMillis()).commit();
    }
    static String error(Throwable t){
        String s=t.getMessage();
        if(t instanceof java.util.zip.ZipException)return "图标包无法读取，请选择完整的 MTZ 文件";
        if(s==null||s.trim().isEmpty())return t.getClass().getSimpleName();
        return s.substring(0,Math.min(s.length(),135));
    }
    static void reconcile(Context c,int next,String source,Runnable finish){
        if(next<0||next>1||!prefs(c).getBoolean("enabled",false)){
            if(finish!=null)finish.run();return;
        }
        latest.set(next);
        io.execute(()->{
            try{
                SharedPreferences p=prefs(c);
                if(next!=latest.get()||!p.getBoolean("enabled",false))return;
                if(p.getInt("handledMode",-1)==next && !p.getBoolean("interrupted",false))return;
                apply(c,false,next,source);
            }finally{if(finish!=null)finish.run();}
        });
    }
    static void sync(Context c,boolean manual){
        int next=mode(c);
        latest.set(next);apply(c,manual,next,manual?"手动":"自动");
    }
    static boolean stale(SharedPreferences p,int m,boolean manual){
        return m!=latest.get()||(!manual&&!p.getBoolean("enabled",false));
    }
    static void setImage(Context c,SharedPreferences p,int slot,String key,boolean lock,int mode,boolean manual)throws Exception{
        File wall=Choices.content(c,slot);
        if(wall==null||!key.equals(Choices.key(c,slot)))throw new IOException("壁纸选择已变化");
        if(Choices.selected(c,slot)==Choices.CUSTOM&&!Pack.sha(wall).equals(key))throw new IOException("壁纸校验失败，请重新选择");
        WallpaperManager wm=c.getSystemService(WallpaperManager.class);
        if(wm==null||!wm.isWallpaperSupported()||!wm.isSetWallpaperAllowed())throw new IOException("系统未允许设置壁纸");
        if(stale(p,mode,manual))throw new IOException("模式已变化");
        int which=lock?WallpaperManager.FLAG_LOCK:WallpaperManager.FLAG_SYSTEM;
        try(FileInputStream in=new FileInputStream(wall)){
            int id=wm.setStream(in,null,false,which);
            if(id<=0)throw new IOException("系统没有返回壁纸编号");
            p.edit().putString(lock?"lockDone":"wallDone",key).putInt(lock?"lockId":"wallId",id).commit();
        }
    }
    private static void apply(Context c,boolean manual,int m,String source){
        SharedPreferences p=prefs(c);
        if(!manual&&!p.getBoolean("enabled",false))return;
        if(m<0){report(c,"未获取系统模式，稍后再试");return;}
        int slot=m*2;
        String wallKey=Choices.key(c,slot),iconKey=Choices.key(c,slot+1);
        String lockKey=Choices.key(c,4+m);
        boolean skipIcons=!manual&&p.getBoolean("wallsOnly",false);
        if(skipIcons)iconKey="-";
        String token=SwitchPolicy.token(m,wallKey,iconKey)+"/"+lockKey;
        long began=android.os.SystemClock.elapsedRealtime();
        if(!SwitchPolicy.apply(manual,p.getBoolean("enabled",false),p.getString("last",""),token)){
            p.edit().putInt("handledMode",m).putBoolean("interrupted",false).apply();return;
        }
        busy.incrementAndGet();
        try{
            if(android.os.Process.myUid()>=100000)throw new IOException("请在手机主用户中使用");
            boolean needWall=SwitchPolicy.component(manual,p.getString("wallDone",""),wallKey);
            boolean needLock=SwitchPolicy.component(manual,p.getString("lockDone",""),lockKey);
            boolean needIcon=SwitchPolicy.component(manual,p.getString("iconDone",""),iconKey);
            String prefix=source+" · "+name(m)+"模式";
            p.edit().remove("last").putBoolean("interrupted",true).putLong("started",System.currentTimeMillis()).commit();
            boolean complete=true;
            boolean iconReplaced=false;
            StringBuilder details=new StringBuilder(prefix);
            if(needWall){
                try{setImage(c,p,slot,wallKey,false,m,manual);details.append(" · 已设置桌面壁纸");}
                catch(Exception e){complete=false;details.append(" · 桌面失败，").append(error(e));}
            }
            if(stale(p,m,manual))return;
            if(needLock){
                try{setImage(c,p,4+m,lockKey,true,m,manual);details.append(" · 已设置锁屏壁纸");}
                catch(Exception e){complete=false;details.append(" · 锁屏失败，").append(error(e));}
            }
            if(stale(p,m,manual))return;
            if(needIcon){
                if(!p.getBoolean("rootOK",false)){
                    p.edit().putBoolean("awaitRoot",true).commit();
                    if(!p.getBoolean("rootOK",false)){
                        complete=false;
                        details.append(" · 图标等待 Root 授权");
                    }
                }
                if(p.getBoolean("rootOK",false)){
                    p.edit().putBoolean("awaitRoot",false).apply();
                    try{
                        File icons=Choices.content(c,slot+1);
                        if(icons==null||!iconKey.equals(Choices.key(c,slot+1)))throw new IOException("图标选择已变化");
                        if(stale(p,m,manual))return;
                        // Avoid publishing a second theme configuration in the middle of the system animation.
                        if(!manual){
                            long gap=600-(android.os.SystemClock.elapsedRealtime()-began);
                            if(gap>0)Thread.sleep(gap);
                            if(stale(p,m,false)||p.getBoolean("wallsOnly",false))return;
                        }
                        boolean changed=Bridge.icons(c,icons,false,iconKey);
                        iconReplaced=changed;
                        p.edit().putString("iconDone",iconKey).commit();
                        details.append(changed?" · 已更换图标":" · 图标文件已一致");
                    }catch(Exception e){
                        complete=false;details.append(" · 图标失败，").append(error(e));
                    }
                }
            }else p.edit().putBoolean("awaitRoot",false).apply();
            if(!needWall&&!needLock&&!needIcon)details.append(" · 保持当前搭配");
            if(stale(p,m,manual))return;
            SharedPreferences.Editor end=p.edit().putInt("handledMode",m).putBoolean("interrupted",false);
            if(complete)end.putString("last",token);
            end.commit();
            report(c,details.toString());
            if(complete&&(needWall||needLock||iconReplaced)&&p.getBoolean("island",true)&&!stale(p,m,manual))
                IslandHint.send(c,m);
        }catch(Exception e){report(c,"未完成同步。"+error(e));}
        finally{
            busy.decrementAndGet();
            p.edit().putLong("finished",android.os.SystemClock.elapsedRealtimeNanos()).apply();
        }
    }
    static void restore(Context c){
        prefs(c).edit().putBoolean("enabled",false).putBoolean("awaitRoot",false).remove("handledMode").commit();
        try{Bridge.icons(c,null,true,null);report(c,"已恢复原图标，自动切换已关闭");}
        catch(Exception e){report(c,"未恢复图标。"+error(e));}
    }
}
