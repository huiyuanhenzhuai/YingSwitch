package cn.yin.switcher;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.database.Cursor;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.zip.*;

final class Choices {
    static final int OFF=-1, CUSTOM=2;
    static final String[] ASSET={"blue.png","silver.zip","black.png","graphite.zip"};
    static final String[] LABEL={"钛蓝弧光 · 立体版","银底浅色版","黑银弧光","炫黑银彩 · 黑底版"};
    // Slots 0..3 retain their old preference keys and filenames. 4/5 are lock wallpapers.
    static boolean image(int slot){return slot==0||slot==2||slot==4||slot==5;}
    static int kind(int slot){return image(slot)?0:1;}
    static int selected(Context c,int slot){return Engine.prefs(c).getInt("sel"+slot,slot>=4?OFF:slot/2);}
    static String title(Context c,int slot){
        int choice=selected(c,slot);
        if(choice==OFF)return "保持当前";
        if(choice==CUSTOM)return Engine.prefs(c).getString("file"+slot,"本地文件");
        return LABEL[choice*2+kind(slot)];
    }
    static String key(Context c,int slot){
        int i=selected(c,slot);
        return i==OFF?"-":i==CUSTOM?Engine.prefs(c).getString("hash"+slot,"?"):ASSET[i*2+kind(slot)];
    }
    static File custom(Context c,int slot){return new File(c.getFilesDir(),"chosen-"+slot);}
    static File content(Context c,int slot)throws IOException{
        int select=selected(c,slot);
        if(select==OFF)return null;
        if(select==CUSTOM){
            File f=custom(c,slot);
            if(!f.isFile())throw new IOException("请重新选择本地文件");return f;
        }
        String asset=ASSET[select*2+kind(slot)];
        File out=new File(c.getCacheDir(),"v1-"+asset);
        if(!out.exists()){
            File tmp=File.createTempFile("builtin",null,c.getCacheDir());
            try{
                try(InputStream in=c.getAssets().open(asset);FileOutputStream os=new FileOutputStream(tmp)){
                    Pack.copy(in,os,Pack.LIMIT);os.getFD().sync();
                }
                Pack.move(tmp,out);
            }finally{tmp.delete();}
        }
        return out;
    }
    static void importFile(Context c,int slot,Uri uri)throws Exception{
        if(!"content".equals(uri.getScheme()))throw new IOException("请通过系统文件选择器打开");
        String label=null;
        try(Cursor cur=c.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(cur!=null&&cur.moveToFirst())label=cur.getString(0);
        }catch(Exception ignored){}
        if(label==null||label.trim().isEmpty())label="本地文件";
        label=label.replaceAll("[\\p{Cntrl}]"," ").trim();
        if(label.length()>128)label=label.substring(0,128);
        File tmp=File.createTempFile("picked",null,c.getFilesDir()),dst=File.createTempFile("checked",null,c.getFilesDir());
        try{
            try(InputStream in=c.getContentResolver().openInputStream(uri);FileOutputStream out=new FileOutputStream(tmp)){
                if(in==null)throw new IOException("文件无法打开");Pack.copy(in,out,image(slot)?Pack.LIMIT:256L*1024*1024);out.getFD().sync();
            }
            if(image(slot)){
                BitmapFactory.Options op=new BitmapFactory.Options();op.inJustDecodeBounds=true;
                BitmapFactory.decodeFile(tmp.getPath(),op);
                if(op.outWidth<1||op.outHeight<1||(long)op.outWidth*op.outHeight>64000000L)throw new IOException("图片格式或分辨率不支持");
                if(sample(tmp,300)==null)throw new IOException("图片无法解码");
                Pack.move(tmp,dst);
            }else Pack.extract(tmp,dst);
            String digest=Pack.sha(dst);
            Pack.move(dst,custom(c,slot));
            Engine.prefs(c).edit().putString("file"+slot,label).putString("hash"+slot,digest)
                    .putInt("sel"+slot,CUSTOM).commit();
        }finally{tmp.delete();dst.delete();}
    }
    static Bitmap sample(File f,int px){
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(f.getPath(),o);o.inJustDecodeBounds=false;o.inSampleSize=1;
        while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>px*2)o.inSampleSize*=2;
        return BitmapFactory.decodeFile(f.getPath(),o);
    }
    static Bitmap[] previews(Context c,int slot)throws IOException{
        File f=content(c,slot);
        if(f==null)return new Bitmap[0];
        if(image(slot))return new Bitmap[]{sample(f,400)};
        try(ZipFile zip=new ZipFile(f)){
            java.util.LinkedHashSet<String> ks=new java.util.LinkedHashSet<>();
            for(String s:new String[]{"com.miui.gallery","com.android.settings","com.android.browser","com.android.camera"}){
                String k="res/drawable-xxhdpi/"+s+".png";if(zip.getEntry(k)!=null)ks.add(k);
            }
            java.util.Enumeration<? extends ZipEntry> it=zip.entries();
            while(ks.size()<4&&it.hasMoreElements()){
                String k=it.nextElement().getName();
                if(k.startsWith("res/drawable")&&k.endsWith(".png")&&!k.contains("/icon_"))ks.add(k);
            }
            Bitmap[] result=new Bitmap[ks.size()];int i=0;
            for(String k:ks){
                BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
                try(InputStream in=zip.getInputStream(zip.getEntry(k))){BitmapFactory.decodeStream(in,null,o);}
                o.inJustDecodeBounds=false;o.inSampleSize=1;
                while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>220)o.inSampleSize*=2;
                try(InputStream in=zip.getInputStream(zip.getEntry(k))){result[i++]=BitmapFactory.decodeStream(in,null,o);}
            }
            return result;
        }
    }
}
