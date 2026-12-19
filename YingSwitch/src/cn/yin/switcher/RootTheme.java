package cn.yin.switcher;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;
import android.system.ErrnoException;
import java.io.*;
import java.util.*;
import java.lang.reflect.*;

/**
 * Single-purpose helper run outside System UI. Accepts bytes, never a path or a shell
 * command. Only the active icon component is replaceable. Original bytes are sent to
 * the ordinary app and the app must acknowledge a verified backup before any writes.
 */
public final class RootTheme {
    static final File DIR=new File("/data/system/theme"),TARGET=new File(DIR,"icons");
    static final String LABEL="security.selinux";
    static final int MAGIC=0x59494e31;
    static final class Change {
        final Class<?> miui=Class.forName("android.content.res.MiuiConfiguration");
        final Method notify=miui.getMethod("sendThemeConfigurationChangeMsg",long.class);
        final Method getExtra=miui.getMethod("getExtraConfig",android.content.res.Configuration.class);
        final Field revision=miui.getField("themeChanged");
        final Field flags=miui.getField("themeChangedFlags");
        final Object am=Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null);
        final Method configuration=Class.forName("android.app.IActivityManager").getMethod("getConfiguration");
        final long mask=miui.getField("THEME_FLAG_ICON").getLong(null);
        Change()throws Exception{
            if(mask!=8L||read()==null)throw new IOException("此系统的图标接口不兼容");
        }
        Object read()throws Exception{return getExtra.invoke(null,configuration.invoke(am));}
        void publish()throws Exception{
            int old=revision.getInt(read());
            // Let the framework invalidate its own icon memory cache. Do not purge shared disk caches.
            notify.invoke(null,mask);
            for(int i=0;i<16;i++){
                Object info=read();
                if(revision.getInt(info)!=old && (flags.getLong(info)&mask)!=0)return;
                Thread.sleep(100);
            }
            throw new IOException("系统没有确认图标刷新");
        }
    }
    static StructStat stat()throws Exception{
        StructStat st;
        try{st=Os.lstat(TARGET.getPath());}
        catch(ErrnoException e){if(e.errno==OsConstants.ENOENT)return null;throw e;}
        if(!OsConstants.S_ISREG(st.st_mode)||st.st_uid!=6101||st.st_gid!=6101||st.st_size>Pack.LIMIT||st.st_size==0)
            throw new IOException("当前图标不是普通小米主题文件，已停止");
        return st;
    }
    static String current()throws Exception{return stat()==null?Pack.EMPTY:Pack.sha(TARGET);}
    static void swap(StructStat old,String before,String after,File stage)throws Exception{
        Change change=new Change();
        String path=TARGET.getPath();
        if(stage!=null){
            byte[] expected=Os.getxattr(old==null?DIR.getPath():path,LABEL);
            String st=stage.getPath();
            Os.chown(st,6101,6101);
            Os.chmod(st,old==null?0755:(old.st_mode&0777));
            if(!Arrays.equals(Os.getxattr(st,LABEL),expected))Os.setxattr(st,LABEL,expected,0);
            if(!Arrays.equals(Os.getxattr(st,LABEL),expected)||!Pack.sha(stage).equals(after))
                throw new IOException("图标权限或校验不一致");
        }
        if(!before.equals(current()))throw new IOException("主题已发生变化，请重试");
        File guard=new File(DIR,".yin-undo-"+UUID.randomUUID());
        boolean swapped=false,committed=false;
        if(old!=null)Os.link(path,guard.getPath());
        try{
            if(stage==null)Os.remove(path);else Os.rename(stage.getPath(),path);
            swapped=true;
            if(!after.equals(current()))throw new IOException("替换后的图标未通过校验");
            change.publish();
            committed=true;
        }catch(Exception e){
            if(swapped){
                if(!after.equals(current()))throw new IOException("检测到并发更改，请从备份恢复");
                if(old==null)Os.remove(path);else Os.rename(guard.getPath(),path);
                if(!before.equals(current()))throw new IOException("请检查原图标备份");
                try{change.publish();}catch(Exception ignored){}
                throw new IOException("刷新失败，已回退图标文件。"+message(e));
            }
            throw e;
        }finally{
            if(old!=null&&(committed||!swapped))guard.delete();
        }
    }
    static String message(Throwable t){
        if(t instanceof InvocationTargetException&&t.getCause()!=null)t=t.getCause();
        String s=t.getMessage();if(s==null)s=t.getClass().getSimpleName();
        return s.substring(0,Math.min(170,s.length()));
    }
    private static String inspect() {
        try{
            File record=new File(DIR,".runtime/runtime_data.properties");
            if(!record.equals(record.getCanonicalFile())||!OsConstants.S_ISREG(Os.lstat(record.getPath()).st_mode))return "未找到商店记录";
            try(InputStream s=new FileInputStream(record)){return StoreRecord.describe(s);}
        }catch(Exception e){return "商店记录暂不可读，无法判断商店状态";}
    }
    public static void main(String[] args) {
        File stage=null;
        DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(FileDescriptor.out)));
        DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(FileDescriptor.in)));
        try{
            out.writeInt(MAGIC);
            if(Os.getuid()!=0)throw new IOException("未授予 Root");
            StructStat dir=Os.lstat(DIR.getPath());
            if(!OsConstants.S_ISDIR(dir.st_mode)||dir.st_uid!=6101||!DIR.equals(DIR.getCanonicalFile()))
                throw new IOException("非预期的主题目录");
            StructStat old=stat();
            String before=current();
            out.writeUTF(before);
            if(args.length!=0){if(args.length==1&&"inspect".equals(args[0]))out.writeUTF(inspect());out.flush();return;}
            out.flush();
            int cmd=in.readUnsignedByte();
            if(cmd==1){
                out.writeLong(old==null?0:old.st_size);
                if(old!=null)try(InputStream src=new FileInputStream(TARGET)){Pack.exact(src,out,old.st_size);}
                out.flush();cmd=in.readUnsignedByte();
            }
            if(cmd==0)return;
            if(cmd!=2)throw new IOException("无效请求");
            String after=in.readUTF();long size=in.readLong();
            if(size>0){
                if(size>Pack.LIMIT||!after.matches("[0-9a-f]{64}"))throw new IOException("图标大小或摘要异常");
                stage=File.createTempFile(".yin-",".tmp",DIR);
                try(FileOutputStream file=new FileOutputStream(stage)){Pack.exact(in,file,size);file.getFD().sync();}
                if(!Pack.sha(stage).equals(after))throw new IOException("传输校验失败");
            }else if(size!=0||!Pack.EMPTY.equals(after))throw new IOException("空图标请求无效");
            if(!after.equals(before))swap(old,before,after,stage);
            out.writeUTF("OK");out.flush();
        }catch(Throwable e){
            try{out.writeUTF("!"+message(e));out.flush();}catch(Throwable ignored){}
        }finally{if(stage!=null)stage.delete();}
    }
}
