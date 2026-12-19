package cn.yin.switcher;
import android.content.*;
import java.io.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
final class Bridge {
    private static final ScheduledThreadPoolExecutor timer=new ScheduledThreadPoolExecutor(1);
    static{timer.setRemoveOnCancelPolicy(true);timer.setKeepAliveTime(10,TimeUnit.SECONDS);timer.allowCoreThreadTimeOut(true);}
    static File backup(Context c){return new File(c.getFilesDir(),"original.icons");}
    static void stop(DataOutputStream out)throws IOException{out.writeByte(0);out.flush();}
    static String read(DataInputStream in)throws IOException{
        String m=in.readUTF();if(m.startsWith("!"))throw new IOException(m.substring(1));return m;
    }
    private static Process open(Context c,boolean inspect)throws IOException{
        String apk=c.getApplicationInfo().sourceDir;
        if(!apk.startsWith("/data/app/")||!apk.endsWith("/base.apk")||!apk.matches("[a-zA-Z0-9_/~.+=-]+"))
            throw new IOException("不支持此安装位置");
        Process process;
        try{process=new ProcessBuilder("su","-c","CLASSPATH='"+apk+"' /system/bin/app_process /system/bin cn.yin.switcher.RootTheme"+(inspect?" inspect":"")).start();}
        catch(IOException e){throw new IOException("无法执行 su，请检查 KernelSU 中银彩随光的超级用户授权");}
        return process;
    }
    static String inspect(Context c)throws Exception{
        if(android.os.Process.myUid()>=100000)throw new IOException("请使用手机主用户");
        Process process=open(c,true);
        ScheduledFuture<?> deadline=timer.schedule(()->process.destroyForcibly(),30,TimeUnit.SECONDS);
        try(DataInputStream from=new DataInputStream(new BufferedInputStream(process.getInputStream()))){
            if(from.readInt()!=RootTheme.MAGIC)throw new IOException("Root 通道不可用");
            String actual=read(from),meta=read(from);
            SharedPreferences p=Engine.prefs(c);
            String name=Pack.EMPTY.equals(actual)?"没有独立图标包":"未识别的图标包";
            if(actual.equals(Pack.GRAPHITE))name=Choices.LABEL[3];
            else if(actual.equals(Pack.SILVER))name=Choices.LABEL[1];
            else for(int i:new int[]{1,3})if(actual.equals(p.getString("hash"+i,"")))name=p.getString("file"+i,name);
            return "系统图标文件\n"+name+"\n\n"+meta+"\n\n商店可能保留上次手动应用的记录，名称相同也不代表内容完全相同。本次核对不修改任何记录。";
        }catch(EOFException e){throw new IOException("未获得 Root，无法读取");}
        finally{deadline.cancel(false);if(!process.waitFor(2,TimeUnit.SECONDS))process.destroy();}
    }
    static boolean icons(Context c,File icons,boolean undo,String key)throws Exception{
        SharedPreferences p=Engine.prefs(c);
        String saved=p.getString("original",null);
        if(undo&&saved==null)throw new IOException("还没有备份");
        if(android.os.Process.myUid()>=100000)throw new IOException("仅支持手机主用户");
        File restore=backup(c);
        if(saved!=null&&!Pack.EMPTY.equals(saved)&&(!restore.isFile()||!saved.equals(Pack.sha(restore))))
            throw new IOException("原图标备份校验失败，已停止");
        if(undo)icons=Pack.EMPTY.equals(saved)?null:restore;
        String next=icons==null?Pack.EMPTY:Pack.sha(icons);
        // Built-ins are validated at build time. Imported archives pass Pack.validate before their SHA is saved.
        if(!undo && !next.equals(Pack.expectedIconHash(key)))
            throw new IOException("图标校验失败，请重新选择或清除缓存");
        Process process=open(c,false);
        AtomicBoolean expired=new AtomicBoolean();
        ScheduledFuture<?> deadline=timer.schedule(()->{expired.set(true);process.destroyForcibly();},40,TimeUnit.SECONDS);
        Thread errors=new Thread(()->{try(InputStream in=process.getErrorStream()){Pack.copy(in,null,1024*1024);}catch(Exception ignored){}},"YinRootLog");
        errors.setDaemon(true);errors.start();
        try(DataInputStream from=new DataInputStream(new BufferedInputStream(process.getInputStream()));
            DataOutputStream to=new DataOutputStream(new BufferedOutputStream(process.getOutputStream()))){
            if(from.readInt()!=RootTheme.MAGIC)throw new IOException("Root 通道不可用");
            String current=read(from);
            if(!current.matches("[0-9a-f]{64}|-"))throw new IOException("图标摘要无效");
            if(undo&&!SwitchPolicy.canRestore(current,saved,p.getString("owned",""),p.getString("pending",""))){
                stop(to);throw new IOException("图标已在其他地方更改，为避免覆盖已停止恢复");
            }
            if(current.equals(next)){
                stop(to);
                if(undo)forget(p,restore);
                return false;
            }
            if(!undo && saved==null){
                to.writeByte(1);to.flush();
                long length=from.readLong();
                File staging=File.createTempFile("original",null,c.getFilesDir());
                try{
                    try(FileOutputStream f=new FileOutputStream(staging)){Pack.exact(from,f,length);f.getFD().sync();}
                    if(length==0?!Pack.EMPTY.equals(current):!Pack.sha(staging).equals(current))throw new IOException("备份校验失败");
                    Pack.move(staging,restore);
                    if(!p.edit().putString("original",current).commit())throw new IOException("无法保存备份记录");
                }finally{staging.delete();}
            }
            if(!undo&&!p.edit().putString("pending",next).commit())throw new IOException("无法记录此次切换");
            to.writeByte(2);to.writeUTF(next);to.writeLong(icons==null?0:icons.length());
            if(icons!=null)try(InputStream file=new FileInputStream(icons)){Pack.copy(file,to,Pack.LIMIT);}
            to.flush();
            if(!"OK".equals(read(from)))throw new IOException("系统未确认完成");
            if(undo)forget(p,restore);else p.edit().putString("owned",next).remove("pending").commit();
            return true;
        }catch(EOFException e){throw new IOException(expired.get()?"图标服务响应超时":p.getBoolean("rootOK",false)?"图标服务启动失败，请点 Root 重新检测":"请在 KernelSU 给银彩随光授权");}
        finally{
            deadline.cancel(false);
            if(!process.waitFor(2,TimeUnit.SECONDS))process.destroy();
        }
    }
    private static void forget(SharedPreferences p,File f){
        if(p.edit().remove("original").remove("owned").remove("pending").remove("iconDone").remove("last").commit())f.delete();
    }
}
