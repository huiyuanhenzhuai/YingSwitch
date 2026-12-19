package cn.yin.switcher;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.security.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;

final class Pack {
    static final int LIMIT=80*1024*1024;
    static final String EMPTY="-";
    static final String GRAPHITE="63745f41bb71e27101e5251d7fc83ed8d32c2abd2b874b9e7106866adff8d24a";
    static final String SILVER="bdb51dd1873572625dedb50dff05c9875ae621cbdb5fea5cd6fe477f1ceaf6c9";
    static String expectedIconHash(String key){
        if("graphite.zip".equals(key))return GRAPHITE;
        if("silver.zip".equals(key))return SILVER;
        return key;
    }
    static long copy(InputStream in,OutputStream out,long max) throws IOException {
        return copy(in,out,max,new byte[65536]);
    }
    private static long copy(InputStream in,OutputStream out,long max,byte[] buf)throws IOException{
        long n=0; int a;
        while((a=in.read(buf))!=-1) {
            if((n+=a)>max)throw new IOException("文件过大");
            if(out!=null)out.write(buf,0,a);
        }
        return n;
    }
    static void exact(InputStream in, OutputStream out,long n)throws IOException{
        if(n<0||n>LIMIT)throw new IOException("文件长度异常");
        byte[] b=new byte[65536];
        while(n>0){int k=in.read(b,0,(int)Math.min(b.length,n)); if(k<0)throw new EOFException("文件不完整");out.write(b,0,k);n-=k;}
    }
    static String sha(File f)throws IOException{
        if(!f.isFile())throw new IOException("文件不存在");
        try{
            MessageDigest d=MessageDigest.getInstance("SHA-256");
            try(InputStream s=new DigestInputStream(new BufferedInputStream(new FileInputStream(f)),d)){copy(s,null,LIMIT);}
            StringBuilder sb=new StringBuilder();for(byte b:d.digest())sb.append(Integer.toHexString((b&255)|256).substring(1));
            return sb.toString();
        }catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    static void extract(File src,File dst)throws IOException {
        try(ZipFile z=new ZipFile(src)){
            ZipEntry nested=z.getEntry("icons");
            if(nested==null && z.getEntry("description.xml")!=null)throw new IOException("此主题没有独立图标组件");
            try(InputStream in=nested==null?new FileInputStream(src):z.getInputStream(nested);
                FileOutputStream out=new FileOutputStream(dst)){
                copy(in,out,LIMIT);out.getFD().sync();
            }
        }
        validate(dst);
    }
    static int validate(File f)throws IOException{
        if(f.length()>LIMIT)throw new IOException("图标包超过 80 MB");
        int images=0;long sum=0;
        try(ZipFile zip=new ZipFile(f)){
            Set<String> names=new HashSet<>();
            byte[] scratch=new byte[32768];
            Enumeration<? extends ZipEntry> it=zip.entries();
            while(it.hasMoreElements()){
                ZipEntry e=it.nextElement();String name=e.getName(),s=name.toLowerCase(Locale.ROOT);
                if(name.length()>420||s.contains("..")||s.startsWith("/")||s.contains("\\")||s.indexOf(0)>=0||
                        !names.add(s)||names.size()>20000)throw new IOException("图标包路径或数量异常");
                if(e.isDirectory())continue;
                boolean xml=s.endsWith(".xml"),img=s.endsWith(".png")||s.endsWith(".webp")||s.endsWith(".jpg")||s.endsWith(".jpeg");
                if(!xml&&!img&&!s.endsWith(".json")&&!s.endsWith(".txt")&&!s.equals("description")&&!s.endsWith(".9.qmg"))
                    throw new IOException("不支持含其他组件或脚本的图标包");
                if(e.getSize()<0 || e.getSize()>12L*1024*1024 || (sum+=e.getSize())>256L*1024*1024)throw new IOException("图标解压体积超限");
                CRC32 crc=new CRC32();
                try(InputStream in=new CheckedInputStream(zip.getInputStream(e),crc)){
                    ByteArrayOutputStream data=xml?new ByteArrayOutputStream():null;
                    if(copy(in,data,xml?1048576:e.getSize(),scratch)!=e.getSize()||crc.getValue()!=e.getCrc())throw new IOException("图标校验失败");
                    if(xml){
                        String x=new String(data.toByteArray(),StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
                        if(x.contains("<!doctype")||x.contains("<intentcommand")||x.contains("<methodcommand")||
                            x.contains("<fieldcommand")||x.contains("<externcommand")||x.contains("<filecommand")||x.contains("<webview"))
                            throw new IOException("图标包含不受支持的外部操作");
                    }
                }
                if(s.startsWith("res/drawable")&&img)images++;
            }
        }
        if(images<1)throw new IOException("找不到小米主题图标，请选 MTZ 或 icons 组件");
        return images;
    }
    static void move(File a,File b)throws IOException{
        Files.move(a.toPath(),b.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
    }
}
