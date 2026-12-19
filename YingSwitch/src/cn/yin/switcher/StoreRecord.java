package cn.yin.switcher;
import java.io.*;
import java.util.Properties;

/** Projection of local store metadata only. Never copy product IDs, rights or paths. */
final class StoreRecord {
    static String label(Properties p,String component){
        String s=p.getProperty("theme_runtime_name-"+component,"").replaceAll("[\\p{Cntrl}\\p{Cf}]"," ").trim();
        if(s.isEmpty()||"NULL_PLACE_HOLDER".equals(s))return "没有可识别的名称";
        return s.substring(0,Math.min(96,s.length()));
    }
    static String describe(InputStream in)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        Pack.copy(in,bytes,1024*1024);
        Properties p=new Properties();
        p.load(new ByteArrayInputStream(bytes.toByteArray()));
        return "商店图标记录\n"+label(p,"icons")+"\n\n商店壁纸记录\n"+label(p,"wallpaper");
    }
}
