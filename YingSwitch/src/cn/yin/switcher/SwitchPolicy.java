package cn.yin.switcher;

/** All decisions are event-driven. No polling, wake lock or daemon. */
final class SwitchPolicy {
    static int fromUiMode(int uiMode){
        switch(uiMode&0x30){case 0x10:return 0; case 0x20:return 1; default:return -1;}
    }
    static int resolveMode(int sent,int global,int local){
        if(sent==0||sent==1)return sent;
        if(global==0||global==1)return global;
        return local==0||local==1?local:-1;
    }
    static boolean newMode(int previous,int next){
        return (next==0x10||next==0x20)&&previous!=next;
    }
    static boolean apply(boolean manual,boolean enabled,String saved,String next) {
        return manual||(enabled&&!next.equals(saved));
    }
    static boolean component(boolean manual,String saved,String next) {
        return !"-".equals(next)&&(manual||!next.equals(saved));
    }
    static String token(int mode,String wallpaper,String icon){
        return mode+"/"+wallpaper+"/"+icon;
    }
    static boolean canRestore(String actual,String baseline,String owned,String pending){
        return actual.equals(baseline)||actual.equals(owned)||actual.equals(pending);
    }
}
