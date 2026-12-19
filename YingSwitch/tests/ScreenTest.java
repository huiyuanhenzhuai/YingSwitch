package cn.yin.switcher;
import android.content.*;
import android.content.pm.*;
import android.app.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Future;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=37)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class ScreenTest {
    @Before public void prepare(){ RootAccess.lastCheck=-1;RootAccess.probe=()->false; Engine.latest.set(-1); }
    @Test public void metadata() throws Exception {
        Application app=RuntimeEnvironment.getApplication();
        PackageManager pm=app.getPackageManager();
        ApplicationInfo info=pm.getApplicationInfo("cn.yin.switcher",PackageManager.GET_META_DATA);
        System.out.println("SDK "+Build.VERSION.SDK_INT+" Module "+info.loadLabel(pm)+" desc "+info.loadDescription(pm));
        assertEquals("银彩随光",info.loadLabel(pm).toString());
        assertNotNull(info.loadIcon(pm));
        Intent i=new Intent(Intent.ACTION_MAIN).setPackage("cn.yin.switcher").addCategory("de.robv.android.xposed.category.MODULE_SETTINGS");
        assertNotNull(pm.resolveActivity(i,PackageManager.MATCH_DEFAULT_ONLY));
        ActivityInfo entry=pm.resolveActivity(i,PackageManager.MATCH_DEFAULT_ONLY).activityInfo;
        assertEquals(0,entry.flags&ActivityInfo.FLAG_EXCLUDE_FROM_RECENTS);
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TASK,entry.launchMode);
        assertNull(pm.getLaunchIntentForPackage("cn.yin.switcher"));
        if(Boolean.getBoolean("modern"))assertNotNull(info.loadDescription(pm));
    }
    @Test public void launch() throws Exception {checkStart();}
    @Test @Config(qualifiers="zh-rCN-night") public void launchDark() throws Exception {checkStart();}
    private void idle(long ms)throws Exception{
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(ms,TimeUnit.MILLISECONDS);
        Engine.io.submit(()->{}).get(15,TimeUnit.SECONDS);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
    }
    private void waitForProbe()throws Exception{
        for(int i=0;i<80&&RootAccess.checking.get();i++)Thread.sleep(10);
        assertFalse(RootAccess.checking.get());idle(1);
    }
    @Test public void foregroundRootAndReturn()throws Exception{
        Application app=RuntimeEnvironment.getApplication();
        SharedPreferences p=Engine.prefs(app);
        java.util.concurrent.atomic.AtomicInteger checks=new java.util.concurrent.atomic.AtomicInteger();
        RootAccess.probe=()->{checks.incrementAndGet();return false;};
        try(ActivityController<SettingsActivity> ctl=Robolectric.buildActivity(SettingsActivity.class).setup()){
            waitForProbe();assertEquals(1,checks.get());assertFalse(p.getBoolean("rootOK",true));
            ctl.pause().stop().restart().start().resume();waitForProbe();assertEquals(1,checks.get());
            RootAccess.probe=()->{checks.incrementAndGet();return true;};
            RootAccess.request(app,true);waitForProbe();assertEquals(2,checks.get());
            assertTrue(p.getBoolean("rootOK",false));assertFalse(p.contains("original"));
        }
    }
    @Test public void receiverAndWallWithoutRoot()throws Exception{
        Application app=RuntimeEnvironment.getApplication();
        SharedPreferences p=Engine.prefs(app);
        p.edit().putBoolean("enabled",true).putBoolean("rootOK",false).putInt("sel0",1).putInt("sel2",0).commit();
        org.robolectric.shadows.ShadowWallpaperManager wm=Shadows.shadowOf(app.getSystemService(WallpaperManager.class));
        wm.setIsSetWallpaperAllowed(true);wm.setIsWallpaperSupported(true);
        ModeReceiver receiver=new ModeReceiver();
        Intent event=new Intent("cn.yin.switcher.MODE").putExtra("api",102).putExtra("observer",3).putExtra("mode",0);
        receiver.onReceive(app,event);idle(1);
        assertEquals(p.getString("status",""),"black.png",p.getString("wallDone",""));
        assertTrue(p.getBoolean("awaitRoot",false));assertFalse(p.contains("iconDone"));
        long time=p.getLong("finished",0);assertTrue(time>0);
        receiver.onReceive(app,event);idle(1);assertEquals(time,p.getLong("finished",0));
        event.putExtra("mode",1);receiver.onReceive(app,event);idle(1);
        assertEquals("blue.png",p.getString("wallDone",""));assertEquals(1,p.getInt("handledMode",-1));
        p.edit().putBoolean("enabled",false).commit();
        receiver.onReceive(app,event.putExtra("mode",0));idle(1);
        assertEquals("blue.png",p.getString("wallDone",""));assertEquals(0,Engine.busy.get());
    }
    private java.util.ArrayList<Integer> fakePeer(Application app,boolean receipt){
        java.util.ArrayList<Integer> signals=new java.util.ArrayList<>();
        Messenger service=new Messenger(new Handler(Looper.getMainLooper(),m->{
            assertEquals(ModeLink.REQUEST,m.what);
            signals.add(m.arg1);
            if(receipt)try{m.replyTo.send(Message.obtain(null,ModeLink.RECEIPT,m.arg1,1));}catch(Exception e){throw new AssertionError(e);}
            return true;
        }));
        Shadows.shadowOf(app).setComponentNameAndServiceForBindService(new ComponentName(app,ModeService.class),service.getBinder());
        return signals;
    }
    @Test public void observesRealSettingChange()throws Exception{
        Application app=RuntimeEnvironment.getApplication();
        android.provider.Settings.System.putInt(app.getContentResolver(),ModeSource.KEY,1);
        java.util.List<Integer> signals=fakePeer(app,true);ModeObserver.Observer watcher=ModeObserver.start(app,102);idle(1300);
        android.provider.Settings.System.putInt(app.getContentResolver(),ModeSource.KEY,0);idle(200);
        assertEquals(java.util.Arrays.asList(1,0),signals);
        assertEquals(0,watcher.confirmed);assertNull(watcher.active);
        assertTrue(Shadows.shadowOf(app).getBoundServiceConnections().isEmpty());
        assertFalse(Engine.prefs(app).contains("wallDone"));
    }
    @Test public void noPeriodicModeSignals()throws Exception{
        java.util.concurrent.atomic.AtomicInteger probes=new java.util.concurrent.atomic.AtomicInteger();
        RootAccess.probe=()->{probes.incrementAndGet();return false;};
        Application app=RuntimeEnvironment.getApplication();
        android.provider.Settings.System.putInt(app.getContentResolver(),ModeSource.KEY,0);
        java.util.List<Integer> sent=fakePeer(app,true);ModeObserver.Observer observer=new ModeObserver.Observer(app,102);
        observer.signal(false);
        for(int i=0;i<1000;i++)observer.onReceive(app,new Intent(Intent.ACTION_CONFIGURATION_CHANGED));
        idle(250);
        android.provider.Settings.System.putInt(app.getContentResolver(),ModeSource.KEY,1);
        for(int i=0;i<1000;i++)observer.onReceive(app,new Intent(Intent.ACTION_CONFIGURATION_CHANGED));
        idle(250);
        assertEquals(java.util.Arrays.asList(0,1),sent);
        idle(TimeUnit.HOURS.toMillis(6));
        assertEquals(2,sent.size());assertNull(observer.active);
        assertEquals(0,probes.get());
        assertFalse(Engine.prefs(app).contains("wallDone"));
    }
    @Test public void timeoutIsBounded()throws Exception{
        Application app=RuntimeEnvironment.getApplication();
        java.util.List<Integer> signals=fakePeer(app,false);
        ModeObserver.Observer watch=new ModeObserver.Observer(app,102);
        watch.signal(false);idle(50);
        assertNotNull(watch.active);assertEquals(-1,watch.confirmed);
        idle(28000);idle(100000);
        assertEquals(2,signals.size());assertNull(watch.active);
        assertEquals(-1,watch.confirmed);
        assertTrue(Shadows.shadowOf(app).getBoundServiceConnections().isEmpty());
    }
    @Test public void serviceResultAndPermission()throws Exception{
        Application app=RuntimeEnvironment.getApplication();
        ServiceInfo info=app.getPackageManager().getServiceInfo(new ComponentName(app,ModeService.class),0);
        assertEquals("android.permission.STATUS_BAR_SERVICE",info.permission);
        ModeService endpoint=Robolectric.buildService(ModeService.class).create().get();
        SharedPreferences p=Engine.prefs(app);
        p.edit().putBoolean("enabled",true).putInt("sel0",-1).putInt("sel1",-1).commit();
        int[] ack={-1};
        Message event=Message.obtain(null,ModeLink.REQUEST,0,102);
        event.replyTo=new Messenger(new Handler(Looper.getMainLooper(),r->{ack[0]=r.arg2;return true;}));
        event.sendingUid=19321;endpoint.receive(event);idle(5);
        assertEquals(-1,ack[0]);assertFalse(p.contains("signalAt"));
        event.sendingUid=1000;endpoint.receive(event);idle(5);idle(5);
        assertEquals(1,ack[0]);assertEquals(0,p.getInt("handledMode",-1));
        assertEquals(1,p.getInt("receipt",-1));
    }
    @Test public void lockWallpaperIsolation()throws Exception{
        Application app=RuntimeEnvironment.getApplication();
        SharedPreferences p=Engine.prefs(app);
        assertEquals(Choices.OFF,Choices.selected(app,4));assertEquals(Choices.OFF,Choices.selected(app,5));
        assertTrue(Choices.image(4)&&Choices.image(5));assertFalse(Choices.image(3));
        p.edit().putBoolean("enabled",true).putBoolean("wallsOnly",true).putInt("sel0",-1).putInt("sel2",-1)
            .putInt("sel4",0).putInt("sel5",1).commit();
        WallpaperManager wm=app.getSystemService(WallpaperManager.class);
        Shadows.shadowOf(wm).setIsSetWallpaperAllowed(true);Shadows.shadowOf(wm).setIsWallpaperSupported(true);
        int original=wm.getWallpaperId(WallpaperManager.FLAG_SYSTEM);
        Engine.reconcile(app,0,"light",null);idle(10);
        assertEquals(p.getString("status",""),"blue.png",p.getString("lockDone",""));
        assertTrue(p.getInt("lockId",0)>0);assertFalse(p.contains("wallDone"));assertFalse(p.contains("iconDone"));
        assertEquals(original,wm.getWallpaperId(WallpaperManager.FLAG_SYSTEM));
        Engine.reconcile(app,1,"dark",null);idle(10);
        assertEquals("black.png",p.getString("lockDone",""));assertFalse(p.getBoolean("awaitRoot",false));
        assertEquals(original,wm.getWallpaperId(WallpaperManager.FLAG_SYSTEM));
        p.edit().putInt("sel4",-1).putInt("sel0",1).commit();
        int previous=wm.getWallpaperId(WallpaperManager.FLAG_LOCK);
        Engine.reconcile(app,0,"home",null);idle(10);
        assertEquals("black.png",p.getString("wallDone",""));assertEquals(previous,wm.getWallpaperId(WallpaperManager.FLAG_LOCK));
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void renderBothHints()throws Exception{
        android.graphics.Bitmap buffer=android.graphics.Bitmap.createBitmap(620,380,android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas=new android.graphics.Canvas(buffer);
        canvas.drawColor(0xffe6ebf0);
        android.graphics.Paint shade=new android.graphics.Paint();
        shade.setColor(0xff34363e);canvas.drawRect(0,190,620,380,shade);
        for(int i=0;i<2;i++){
            int y=i*190;
            IslandHint.Pill pill=new IslandHint.Pill(i==1,3.75f);
            pill.setBounds(111,y+39,509,y+152);pill.draw(canvas);
            assertEquals(android.graphics.Color.BLACK,buffer.getPixel(310,y+96));
            assertEquals(android.graphics.Color.BLACK,buffer.getPixel(310,y+66));
        }
        try(java.io.FileOutputStream out=new java.io.FileOutputStream(new java.io.File(System.getProperty("java.io.tmpdir"),"island.png"))){
            assertTrue(buffer.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out));
        }
    }
    @Test public void smallHintAndTimeout()throws Exception{
        android.graphics.Rect r=IslandHint.bounds(1440,146,3.75f,new android.graphics.Rect(668,16,772,120));
        assertEquals(398,r.width());assertEquals(720,r.centerX());assertTrue(r.top>=0&&r.bottom<=146);
        assertTrue(IslandHint.bounds(1440,0,3.75f,null).isEmpty());
        try(ActivityController<SettingsActivity> ctl=Robolectric.buildActivity(SettingsActivity.class).setup()){
            SettingsActivity act=ctl.get();View host=act.getWindow().getDecorView();
            assertTrue(IslandHint.attach(host,0));assertTrue(IslandHint.visible());
            idle(2999);assertTrue(IslandHint.visible());
            idle(1);assertFalse(IslandHint.visible());
            assertTrue(IslandHint.attach(host,1));idle(1200);
            assertTrue(IslandHint.attach(host,0));idle(1900);assertTrue(IslandHint.visible());
            idle(1100);assertFalse(IslandHint.visible());
        }
    }
    private int hints(Application app){
        int count=0;
        for(Intent i:Shadows.shadowOf(app).getBroadcastIntents())if(IslandHint.ACTION.equals(i.getAction())){
            assertEquals("com.android.systemui",i.getPackage());count++;
        }
        return count;
    }
    @Test public void noFalseSuccessOrRepeatedHint()throws Exception{
        Application app=RuntimeEnvironment.getApplication();
        SharedPreferences p=Engine.prefs(app);
        p.edit().putBoolean("enabled",true).putBoolean("rootOK",false).commit();
        org.robolectric.shadows.ShadowWallpaperManager wm=Shadows.shadowOf(app.getSystemService(WallpaperManager.class));
        wm.setIsSetWallpaperAllowed(true);wm.setIsWallpaperSupported(true);
        Engine.reconcile(app,0,"partial",null);idle(10);assertEquals(0,hints(app));
        p.edit().putBoolean("wallsOnly",true).commit();
        Engine.reconcile(app,1,"success",null);idle(10);assertEquals(1,hints(app));
        Engine.reconcile(app,1,"duplicate",null);idle(10);assertEquals(1,hints(app));
        p.edit().putBoolean("island",false).commit();
        Engine.reconcile(app,0,"opt-out",null);idle(10);assertEquals(1,hints(app));
    }
    @Test public void localFallback()throws Exception{
        Application app=RuntimeEnvironment.getApplication();
        SharedPreferences p=Engine.prefs(app);
        assertTrue(app instanceof YinApplication);
        int target=ModeSource.current(app)==1?0:1;
        p.edit().putBoolean("enabled",true).putInt("sel0",-1).putInt("sel1",-1).putInt("sel2",-1).putInt("sel3",-1).commit();
        android.provider.Settings.System.putInt(app.getContentResolver(),ModeSource.KEY,target);idle(650);
        assertEquals(target,p.getInt("handledMode",-1));assertEquals(0,Engine.busy.get());
    }
    private void checkStart() throws Exception{
        Intent i=new Intent(Intent.ACTION_MAIN).setClassName("cn.yin.switcher","cn.yin.switcher.SettingsActivity").addCategory("de.robv.android.xposed.category.MODULE_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try(ActivityController<SettingsActivity> ctl=Robolectric.buildActivity(SettingsActivity.class,i).setup()){
            SettingsActivity act=ctl.get();assertFalse(act.isFinishing());
            Future<?> f=Engine.io.submit(()->{});f.get(18,TimeUnit.SECONDS);
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(3,TimeUnit.SECONDS);
            assertFalse(Engine.prefs(act).getBoolean("enabled",false));
            java.lang.reflect.Field field=act.getClass().getDeclaredField("slots");field.setAccessible(true);
            View[] cards=(View[])field.get(act);
            assertEquals(6,cards.length);
            for(View card:cards){assertNotNull(card);assertTrue(card.isEnabled());}
            java.lang.reflect.Field boxes=act.getClass().getDeclaredField("boxes");boxes.setAccessible(true);
            for(FrameLayout box:(FrameLayout[])boxes.get(act)){assertTrue(box.getChildCount()>0);}
            ctl.pause().stop().restart().start().resume();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertFalse(ctl.get().isFinishing());
            ctl.recreate();Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertFalse(ctl.get().isFinishing());
        }
    }
}
