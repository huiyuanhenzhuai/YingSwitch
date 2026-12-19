package cn.yin.switcher;
import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedInterface.*;
import io.github.libxposed.api.XposedModuleInterface.*;
import java.lang.reflect.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Isolated framework simulator. Not shipped in the APK. */
public final class Api102Test {
    @SuppressWarnings("unchecked")
    static <T> T mock(Class<T> type, InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class[]{type}, handler);
    }
    static void expect(boolean ok) { if(!ok) throw new AssertionError(); }
    static Hooker callback;
    static int registrations;
    static void checkProcess(String name,boolean system,boolean first,String pkg,int count) throws Throwable {
        String target="com.android.systemui";
        registrations=0;callback=null;
        ModeHook entry=new ModeHook();
        HookBuilder builder=mock(HookBuilder.class,(obj,m,a)->{
            if(m.getName().equals("setExceptionMode")){expect(a[0]==ExceptionMode.PROTECTIVE);return obj;}
            if(m.getName().equals("intercept")){registrations++;callback=(Hooker)a[0];return null;}
            throw new AssertionError(m);
        });
        XposedInterface base=mock(XposedInterface.class,(obj,m,a)->{
            if(m.getName().equals("hook")){
                Method h=(Method)a[0];
                expect(h.getName().equals("callApplicationOnCreate")&&h.getDeclaringClass()==android.app.Instrumentation.class);
                return builder;
            }
            throw new AssertionError(m);
        });
        entry.attachFramework(base,()->{});
        entry.onModuleLoaded(mock(ModuleLoadedParam.class,(obj,m,a)->m.getName().equals("isSystemServer")?system:name));
        PackageReadyParam param=mock(PackageReadyParam.class,(obj,m,a)->m.getName().equals("isFirstPackage")?first:pkg);
        entry.onPackageReady(param);entry.onPackageReady(param);
        expect(registrations==count);
        if(count==0)return;
        AtomicInteger proceeded=new AtomicInteger();
        Object marker=new Object();
        Object result=callback.intercept(mock(Chain.class,(obj,m,a)->{
            if(m.getName().equals("proceed")){proceeded.incrementAndGet();return marker;}
            if(m.getName().equals("getArg"))return null;
            throw new AssertionError(m);
        }));
        expect(result==marker&&proceeded.get()==1);
        RuntimeException cause=new RuntimeException();
        try { callback.intercept(mock(Chain.class,(obj,m,a)->{throw cause;}));throw new AssertionError(); }
        catch(RuntimeException e){expect(e==cause);}
    }
    public static void main(String[] args)throws Throwable {
        String target="com.android.systemui";
        checkProcess("system_server",true,true,target,0);
        checkProcess(target+":other",false,true,target,0);
        checkProcess(target,false,false,target,0);
        checkProcess(target,false,true,"com.miui.home",0);
        checkProcess(target,false,true,target,1);
        System.out.println("PASS API 102 entry, scope filters, single registration, call result and error propagation");
    }
}
