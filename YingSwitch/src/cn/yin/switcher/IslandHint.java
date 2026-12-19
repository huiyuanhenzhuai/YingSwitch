package cn.yin.switcher;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.*;
import android.view.*;
import android.view.inspector.WindowInspector;
import java.util.List;

/** A drawable in an existing status-bar overlay. No window, view input channel or touch listener. */
final class IslandHint {
    static final String ACTION="cn.yin.switcher.PILL";
    static final int DURATION=3000;
    private static Pill current;
    private static View host;
    private static final Handler ui=new Handler(Looper.getMainLooper());
    private static final Runnable remove=IslandHint::dismiss;
    static void send(Context app,int mode){
        if(mode!=0&&mode!=1)return;
        try{
            app.sendBroadcast(new Intent(ACTION).setPackage("com.android.systemui")
                    .putExtra("mode",mode).putExtra("when",SystemClock.elapsedRealtime()));
        }catch(RuntimeException ignored){}
    }
    static void show(Context c,int mode){
        if(mode!=0&&mode!=1)return;
        ui.post(()->{
            try{
                PowerManager power=c.getSystemService(PowerManager.class);
                if(power==null||!power.isInteractive()||c.getResources().getConfiguration().orientation==Configuration.ORIENTATION_LANDSCAPE)return;
                List<View> roots=WindowInspector.getGlobalWindowViews();
                for(View view:roots){
                    if(!view.isAttachedToWindow()||!view.isShown()||view.getWindowVisibility()!=View.VISIBLE
                            ||view.getDisplay()==null||view.getDisplay().getDisplayId()!=Display.DEFAULT_DISPLAY)continue;
                    if(!(view.getLayoutParams() instanceof WindowManager.LayoutParams))continue;
                    WindowManager.LayoutParams p=(WindowManager.LayoutParams)view.getLayoutParams();
                    if(p.type!=WindowManager.LayoutParams.TYPE_STATUS_BAR)continue;
                    if(attach(view,mode))return;
                }
            }catch(Throwable ignored){dismiss();}
        });
    }
    static Rect bounds(int width,int height,float density,Rect hole){
        if(width<155*density||height<20*density)return new Rect();
        int h=Math.min(Math.round(30*density),height);
        int w=Math.round(106*density);
        int center=width/2;
        int y=Math.min(height/2,Math.round(18*density));
        if(hole!=null&&!hole.isEmpty()&&Math.abs(hole.centerX()-center)<width/6){
            center=hole.centerX();y=hole.centerY();
            w=Math.max(w,Math.min(Math.round(119*density),hole.width()+Math.round(72*density)));
        }
        int left=Math.max(0,Math.min(width-w,center-w/2));
        int top=Math.max(0,Math.min(height-h,y-h/2));
        return new Rect(left,top,left+w,top+h);
    }
    static boolean attach(View root,int mode){
        try{
            WindowInsets insets=root.getRootWindowInsets();
            DisplayCutout cut=insets==null?null:insets.getDisplayCutout();
            Rect hole=cut==null?null:cut.getBoundingRectTop();
            float d=root.getResources().getDisplayMetrics().density;
            Rect area=bounds(root.getWidth(),root.getHeight(),d,hole);
            if(area.isEmpty())return false;
            dismiss();
            Pill pill=new Pill(mode==1,d);
            pill.setBounds(area);
            current=pill;host=root;
            root.getOverlay().add(pill);
            ui.postDelayed(remove,DURATION);
            return true;
        }catch(Throwable ignored){dismiss();return false;}
    }
    static boolean visible(){return current!=null;}
    static void dismiss(){
        ui.removeCallbacks(remove);
        try{if(host!=null&&current!=null)host.getOverlay().remove(current);}
        catch(Throwable ignored){}finally{host=null;current=null;}
    }
    static final class Pill extends Drawable {
        final boolean night;
        final float dp;
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Pill(boolean night,float density){
            this.night=night;dp=density;
            paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setStrokeCap(Paint.Cap.ROUND);
        }
        @Override public void draw(Canvas canvas){
            Rect rect=getBounds();
            float cy=rect.exactCenterY(),h=rect.height(),u=Math.min(dp,h/27f);
            float x=rect.left+20*dp;
            paint.setStyle(Paint.Style.FILL);paint.setColor(Color.BLACK);
            canvas.drawRoundRect(rect.left,rect.top,rect.right,rect.bottom,h/2,h/2,paint);
            if(night){
                paint.setColor(0xffbccfff);
                canvas.drawCircle(x,cy,7.1f*u,paint);
                paint.setColor(Color.BLACK);
                canvas.drawCircle(x+3.45f*u,cy-2.95f*u,6.45f*u,paint);
                paint.setColor(0xffdee9ff);canvas.drawCircle(x+5.4f*u,cy-4.9f*u,1.05f*u,paint);
            }else{
                paint.setColor(0xffffcd65);canvas.drawCircle(x,cy,4.35f*u,paint);
                paint.setStrokeWidth(1.35f*u);
                for(int k=0;k<8;k++){
                    float a=(float)Math.cos(k*Math.PI/4)*u,b=(float)Math.sin(k*Math.PI/4)*u;
                    canvas.drawLine(x+a*6,cy+b*6,x+a*7.7f,cy+b*7.7f,paint);
                }
            }
            paint.setColor(0xfff6f7fa);paint.setTextSize(12.1f*u);
            float base=cy-(paint.ascent()+paint.descent())*.5f;
            canvas.drawText(night?"深色":"浅色",rect.right-22*dp,base,paint);
        }
        @Override public void setAlpha(int alpha){}
        @Override public void setColorFilter(ColorFilter filter){}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
}
