package cn.yin.switcher;

import android.app.Application;
import android.app.Instrumentation;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedInterface;
import java.util.concurrent.atomic.AtomicBoolean;

/** libxposed 102 entry. Only the first package of the SystemUI process is eligible. */
public final class ModeHook extends XposedModule {
    private static final String SYSTEM_UI="com.android.systemui";
    private static final String TAG="YinSwitch";
    private final AtomicBoolean installed=new AtomicBoolean();
    private final AtomicBoolean started=new AtomicBoolean();
    private volatile int runtimeApi;

    @Override public void onModuleLoaded(ModuleLoadedParam param) {
        try {
            if(param.isSystemServer() || !SYSTEM_UI.equals(param.getProcessName()))return;
            int api=getApiVersion();
            if(api>=XposedInterface.API_102)runtimeApi=api;
        }catch(Throwable failure){warn("module load",failure);}
    }

    @Override public void onPackageReady(PackageReadyParam param) {
        try {
            if(runtimeApi==0 || !param.isFirstPackage() || !SYSTEM_UI.equals(param.getPackageName())
                    || !installed.compareAndSet(false,true))return;
            // Public Android entry point. Always preserve the host call and its exceptions.
            hook(Instrumentation.class.getMethod("callApplicationOnCreate",Application.class))
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(chain -> {
                        Object result=chain.proceed();
                        try {
                            Application app=(Application)chain.getArg(0);
                            if(app!=null && SYSTEM_UI.equals(app.getPackageName()) && started.compareAndSet(false,true)){
                                int api=runtimeApi;
                                new Handler(Looper.getMainLooper()).post(()->{
                                    try{ModeObserver.startBackground(app,api);}
                                    catch(Throwable failure){warn("observer startup",failure);}
                                });
                            }
                        } catch(Throwable failure){warn("application ready",failure);}
                        return result;
                    });
        }catch(Throwable failure){warn("hook registration",failure);}
    }

    private static void warn(String stage,Throwable failure) {
        try {Log.w(TAG,"API 102: "+stage,failure);} catch(Throwable ignored){}
    }
}
