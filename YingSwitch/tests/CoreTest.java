package cn.yin.switcher;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.nio.file.*;

public final class CoreTest{
    static int checks=0;
    static void expect(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;}
    static void reject(File f,String name)throws Exception{
        boolean failed=false;try{Pack.validate(f);}catch(IOException ok){failed=true;}
        expect(failed,name);
    }
    static void zip(File f,String n,byte[] bytes)throws IOException{
        try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(f))){
            z.putNextEntry(new ZipEntry(n));z.write(bytes);z.closeEntry();
        }
    }
    public static void main(String[] args)throws Exception{
        expect(SwitchPolicy.fromUiMode(0x21)==1,"night with type");
        expect(SwitchPolicy.fromUiMode(0x12)==0,"day with type");
        expect(SwitchPolicy.fromUiMode(0x00)==-1,"unknown");
        expect(SwitchPolicy.resolveMode(1,0,0)==1,"use explicit system mode");
        expect(SwitchPolicy.resolveMode(0,1,1)==0,"use explicit light");
        expect(SwitchPolicy.resolveMode(-1,1,0)==1,"fallback global");
        expect(SwitchPolicy.resolveMode(-1,-1,0)==0,"fallback app");
        expect(SwitchPolicy.resolveMode(-1,-1,-1)==-1,"defer unknown");
        int sent=0,mode=16;
        for(int i=0;i<10000;i++){int current=i<4000||i>8100?16:32;
            if(SwitchPolicy.newMode(mode,current)){mode=current;sent++;}}
        expect(sent==2,"mode duplicates");
        expect(!SwitchPolicy.newMode(16,0),"unknown config");
        String current=SwitchPolicy.token(0,"wall","icons");
        expect(!SwitchPolicy.apply(false,true,current,current),"duplicate");
        expect(!SwitchPolicy.apply(false,false,"x",current),"opt out");
        expect(SwitchPolicy.apply(true,false,current,current),"manual");
        expect(SwitchPolicy.apply(false,true,"x",current),"auto");
        expect(!SwitchPolicy.component(false,"same","same"),"no IO for same component");
        expect(!SwitchPolicy.component(true,"x","-"),"hold");
        expect(SwitchPolicy.component(false,"a","b"),"selected item changed");
        expect(!SwitchPolicy.canRestore("outside","old","written","pending"),"avoid overwriting external theme");
        expect(SwitchPolicy.canRestore("written","old","written","pending"),"rollback");
        expect(SwitchPolicy.canRestore("pending","old","written","pending"),"interrupted swap");
        System.out.println("10000 configuration events, observed mode changes "+sent);
        File tmp=Files.createTempDirectory("yin-check-").toFile();
        File z=new File(tmp,"test.mtz"),dst=new File(tmp,"extracted");
        for(String name:new String[]{"silver.zip","graphite.zip"}){
            File pack=new File("assets",name);
            int images=Pack.validate(pack);
            expect(Pack.sha(pack).equals(Pack.expectedIconHash(name)),"bundled pack SHA-256");
            expect(Pack.sha(pack).equals(Pack.expectedIconHash(Pack.sha(pack))),"imported digest");
            expect(images==460,"resource count");
            System.out.println(name+" "+images+" drawable entries validated");
            zip(z,"icons",Files.readAllBytes(pack.toPath()));Pack.extract(z,dst);
            expect(Pack.sha(pack).equals(Pack.sha(dst)),"MTZ roundtrip");
            Pack.extract(pack,dst);expect(Pack.sha(pack).equals(Pack.sha(dst)),"direct zip");
        }
        zip(z,"../icons",new byte[4]);reject(z,"bad path");
        zip(z,"res/drawable-xxhdpi/other.dex",new byte[10]);reject(z,"bad type");
        zip(z,"description.xml",new byte[1]);reject(z,"no icons");
        try(ZipOutputStream zo=new ZipOutputStream(new FileOutputStream(z))){
            for(String s:new String[]{"a.png","A.png"}){
                zo.putNextEntry(new ZipEntry("res/drawable-xxhdpi/"+s));zo.write(1);zo.closeEntry();
            }
        }
        reject(z,"duplicate");
        boolean shortRead=false;
        try{Pack.exact(new ByteArrayInputStream(new byte[8]),new ByteArrayOutputStream(),9);}catch(EOFException e){shortRead=true;}
        expect(shortRead,"partial backup");
        Properties props=new Properties();
        props.setProperty("theme_runtime_name-icons","炫黑银彩");props.setProperty("theme_runtime_name-wallpaper","NULL_PLACE_HOLDER");
        props.setProperty("theme_runtime_rights_path-icons","must-not-export");
        ByteArrayOutputStream stream=new ByteArrayOutputStream();
        props.store(stream,null);
        String label=StoreRecord.describe(new ByteArrayInputStream(stream.toByteArray()));
        expect(label.contains("炫黑银彩")&&!label.contains("must-not-export")&&!label.contains("NULL_PLACE_HOLDER"),"read-only metadata projection");
        dst.delete();z.delete();tmp.delete();
        System.out.println("PASS "+checks);
    }
}
