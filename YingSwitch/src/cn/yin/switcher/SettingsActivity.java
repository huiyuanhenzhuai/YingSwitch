package cn.yin.switcher;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

public final class SettingsActivity extends Activity {
    private static final String[] kinds={"桌面壁纸","锁屏壁纸","图标包"};
    private static final int[][] layout={{0,4,1},{2,5,3}};
    private CheckBox wallsOnly,island;
    private final TextView[] labels=new TextView[6];
    private final LinearLayout[] slots=new LinearLayout[6];
    private final FrameLayout[] boxes=new FrameLayout[6];
    private final int[] version=new int[6];
    private TextView status,badge,sync,undo,modeTip,active,rootState,eventInfo;
    private ScrollView scroll;
    private boolean fromManager;
    private Switch auto;
    private int bg,card,ink,muted,highlight,shade;
    private boolean dark,running,painting;
    private long opened;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener=(p,key)->ui.post(()->{if(!isDestroyed())update();});
    private int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    private LinearLayout box(int dir){
        LinearLayout l=new LinearLayout(this);l.setOrientation(dir);l.setGravity(Gravity.CENTER_VERTICAL);return l;
    }
    private void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    private TextView txt(String t,int size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(t);v.setTextSize(TypedValue.COMPLEX_UNIT_SP,size);v.setTextColor(color);
        v.setIncludeFontPadding(false);v.setLineSpacing(dp(2),1);
        v.setTypeface(Typeface.create("sans-serif"+(bold?"-medium":""),Typeface.NORMAL));return v;
    }
    private LinearLayout.LayoutParams lp(int w,int h){return new LinearLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h));}
    private void place(LinearLayout parent,View item,int top){
        LinearLayout.LayoutParams params=lp(-1,-2);params.topMargin=dp(top);parent.addView(item,params);
    }
    private void flex(LinearLayout parent,View item,int height){
        LinearLayout.LayoutParams params=lp(0,height);params.weight=1;parent.addView(item,params);
    }
    private void gap(LinearLayout l,int n){l.addView(new Space(this),lp(n,1));}
    private void press(View v,int color,int r){
        v.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x243a5066),shape(color,r),null));
        v.setFocusable(true);
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        prefs=Engine.prefs(this);dark=Engine.mode(this)==1;
        bg=dark?0xff0f1013:0xfff1f3f6;card=dark?0xff202126:0xffffffff;
        ink=dark?0xfff4f4f6:0xff18191c;muted=dark?0xffb0b2bd:0xff606572;
        shade=dark?0xff34363e:0xffe6ebf0;highlight=dark?0xffff8290:0xffbd1730;
        Window win=getWindow();win.setStatusBarColor(Color.TRANSPARENT);win.setNavigationBarColor(bg);
        win.setDecorFitsSystemWindows(false);
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(bg);
        scroll.setOnApplyWindowInsetsListener((v,i)->{Insets s=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(s.left,s.top,s.right,s.bottom);return i;});
        LinearLayout root=box(LinearLayout.VERTICAL);root.setGravity(Gravity.TOP);root.setPadding(dp(18),dp(17),dp(18),dp(28));
        scroll.addView(root,new ScrollView.LayoutParams(-1,-2));setContentView(scroll);
        // PhoneWindow requires its DecorView before getInsetsController on Android 17.
        WindowInsetsController controller=win.getInsetsController();
        if(controller!=null){
            int bars=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            controller.setSystemBarsAppearance(dark?0:bars,bars);
        }
        LinearLayout heading=box(0);ImageView mark=new ImageView(this);mark.setImageResource(cn.yin.switcher.R.drawable.mark);heading.addView(mark,lp(40,40));gap(heading,10);
        flex(heading,txt("银彩随光",25,ink,true),-2);
        badge=txt("检测中",12,muted,true);pad(badge,10,6);heading.addView(badge);
        place(root,heading,0);
        LinearLayout enable=box(0);pad(enable,16,15);press(enable,card,19);
        LinearLayout left=box(1);left.setGravity(Gravity.START);left.addView(txt("跟随系统切换",17,ink,true));
        modeTip=txt("",12,muted,false);place(left,modeTip,6);flex(enable,left,-2);
        auto=new Switch(this);auto.setContentDescription("跟随系统切换");
        auto.setOnCheckedChangeListener((btn,on)->{if(painting)return;enableFollow(on);});
        enable.addView(auto);enable.setOnClickListener(v->auto.toggle());place(root,enable,22);
        rootState=txt("",13,ink,true);pad(rootState,16,12);press(rootState,card,16);
        rootState.setOnClickListener(v->rootOptions());place(root,rootState,8);
        for(int mode=0;mode<2;mode++){
            LinearLayout header=box(0);
            header.addView(txt(mode==0?"浅色模式":"深色模式",17,ink,true));
            if((dark?1:0)==mode){gap(header,9);active=txt("当前",11,highlight,true);active.setBackground(shape(dark?0xff42262d:0xffffe7eb,9));pad(active,8,3);header.addView(active);}
            place(root,header,21);
            LinearLayout pair=box(0);
            for(int k=0;k<3;k++){
                final int id=layout[mode][k];
                if(k!=0)gap(pair,8);
                LinearLayout tile=slots[id]=box(1);tile.setGravity(Gravity.START);pad(tile,8,10);press(tile,card,19);
                FrameLayout preview=boxes[id]=new FrameLayout(this);
                preview.setBackground(shape(shade,12));preview.setClipToOutline(true);tile.addView(preview,lp(-1,92));
                LinearLayout row=box(0);flex(row,txt(kinds[k],14,ink,true),-2);
                row.addView(txt("›",22,muted,false));place(tile,row,7);
                TextView caption=labels[id]=txt("",12,muted,false);caption.setSingleLine(true);caption.setEllipsize(TextUtils.TruncateAt.MIDDLE);
                place(tile,caption,3);
                tile.setOnClickListener(v->select(id));flex(pair,tile,-2);
            }
            place(root,pair,9);
        }
        wallsOnly=new CheckBox(this);
        wallsOnly.setText("仅自动切换壁纸，图标改为手动同步");
        wallsOnly.setTextColor(ink);wallsOnly.setTextSize(13);
        wallsOnly.setOnCheckedChangeListener((btn,on)->{
            if(painting)return;
            prefs.edit().putBoolean("wallsOnly",on).remove("last").putBoolean("awaitRoot",false).apply();
            toast(on?"自动切换时不刷新图标":"已恢复图标自动切换");
        });
        place(root,wallsOnly,8);
        LinearLayout notice=box(0);
        island=new CheckBox(this);
        island.setText("切换后显示 3 秒灵动岛提示");
        island.setTextColor(ink);island.setTextSize(13);
        island.setOnCheckedChangeListener((btn,on)->{if(!painting)prefs.edit().putBoolean("island",on).apply();});
        flex(notice,island,-2);
        TextView demo=txt("预览",13,highlight,true);pad(demo,13,9);press(demo,card,15);
        demo.setOnClickListener(v->{
            int m=Engine.mode(this);
            if(prefs.getInt("observer",0)>=5&&prefs.getLong("heartbeat",0)>=opened)IslandHint.send(this,m);
            else IslandHint.attach(getWindow().getDecorView(),m);
        });
        notice.addView(demo);place(root,notice,0);
        LinearLayout actions=box(0);
        sync=txt("立即同步",16,dark?0xff16181b:0xffffffff,true);sync.setGravity(Gravity.CENTER);press(sync,ink,16);
        sync.setOnClickListener(v->applyNow(false));flex(actions,sync,51);
        undo=txt("恢复原图标",15,ink,true);undo.setGravity(Gravity.CENTER);press(undo,card,16);undo.setOnClickListener(v->restore());
        gap(actions,10);flex(actions,undo,51);place(root,actions,8);
        status=txt("",13,muted,false);status.setTextIsSelectable(true);place(root,status,14);
        eventInfo=txt("",12,muted,false);place(root,eventInfo,6);
        TextView note=txt("锁屏默认保持当前。选择静态锁屏图可能替换现有画报。更换图标需要 Root，首次替换前会备份。",12,muted,false);
        note.setLineSpacing(dp(4),1);place(root,note,11);
        TextView check=txt("主题商店核对   ›",14,highlight,true);check.setPadding(0,dp(10),0,dp(8));check.setOnClickListener(v->inspect());place(root,check,5);
        TextView help=txt("设置与恢复说明   ›",14,highlight,true);help.setPadding(0,dp(9),0,dp(12));help.setOnClickListener(v->help());place(root,help,4);
        for(int i=0;i<6;i++)load(i);
        if(b!=null){
            fromManager=b.getBoolean("manager",false);
            int y=b.getInt("scroll",0);scroll.post(()->scroll.scrollTo(0,y));
        }
        update();
    }
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);b.putInt("scroll",scroll.getScrollY());b.putBoolean("manager",fromManager);
    }
    void rootOptions(){
        new AlertDialog.Builder(this).setTitle("图标权限").setMessage(
            "银彩随光会在前台用 su 核对权限。KernelSU 如果没有弹窗，请在「超级用户」中搜索银彩随光（cn.yin.switcher），由你决定是否授权。返回后会重新检测。仅切换壁纸无需 Root。")
          .setPositiveButton("重新检测",(d,w)->{RootAccess.request(getApplicationContext(),true);update();})
          .setNeutralButton("打开 KernelSU",(d,w)->{
              try{
                  Intent i=getPackageManager().getLaunchIntentForPackage(RootAccess.MANAGER);
                  if(i==null)throw new ActivityNotFoundException();
                  fromManager=true;startActivity(i);
              }catch(Exception e){fromManager=false;toast("请手动打开 KernelSU → 超级用户");}
          }).setNegativeButton("取消",null).show();
    }
    void showRecentTask(){
        try{
            ActivityManager am=getSystemService(ActivityManager.class);
            if(am==null)return;
            for(ActivityManager.AppTask task:am.getAppTasks()){
                ActivityManager.RecentTaskInfo info=task.getTaskInfo();
                if(info.taskId==getTaskId()&&info.baseActivity!=null&&getPackageName().equals(info.baseActivity.getPackageName())
                        &&info.baseIntent!=null&&(info.baseIntent.getFlags()&Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)!=0)
                    task.setExcludeFromRecents(false);
            }
        }catch(RuntimeException ignored){}
    }
    void inspect(){
        if(running)return;
        new AlertDialog.Builder(this).setTitle("核对商店记录").setMessage("通过 Root 只读核对当前图标文件和商店保存的图标、壁纸名称。不会更新商店记录。").setNegativeButton("取消",null).setPositiveButton("只读核对",(d,w)->{
            running=true;update();Context c=getApplicationContext();
            Engine.io.execute(()->{
                String detail;
                try{detail=Bridge.inspect(c);}catch(Exception e){detail=Engine.error(e);}
                final String message=detail;
                ui.post(()->{if(isDestroyed()||isFinishing())return;running=false;update();
                    new AlertDialog.Builder(this).setTitle("核对结果").setMessage(message).setPositiveButton("关闭",null).show();
                });
            });
        }).show();
    }
    void help(){
        new AlertDialog.Builder(this).setTitle("如何使用").setMessage(
            "需要支持现代 API 102 的 LSPosed。启用本模块后，作用域只选「系统界面」（com.android.systemui），再重新加载系统界面让模块生效。请先保存正在编辑的内容。\n\n"+
            "从 LSPosed 的模块设置进入这里。连接正常后，点卡片选择壁纸和图标。Root 行可以单独检查授权。先点「立即同步」检查效果，再开启自动切换。\n\n"+
            "完整重启会使临时 Root 失效。重新加载 KernelSU 和 LSPosed 后，再确认连接并同步一次。\n\n"+
            "模块不改主题商店的已应用记录。手动从商店应用主题可能改变桌面效果，届时可用立即同步重新应用。\n\n"+
            "关闭开关会保留当前外观。卸载或清除数据前，请先恢复原图标。原壁纸需自行重新选择。桌面单独保存的快捷方式可能仍显示旧图。仅导入自己信任的文件。")
            .setPositiveButton("知道了",null).show();
    }
    @Override protected void onResume(){
        super.onResume();opened=System.currentTimeMillis();prefs.registerOnSharedPreferenceChangeListener(listener);
        showRecentTask();
        Context c=getApplicationContext();
        RootAccess.request(c,fromManager);fromManager=false;
        long session=opened;
        ui.postDelayed(()->{
            if(!isDestroyed()&&opened==session&&prefs.getBoolean("enabled",false))
                Engine.reconcile(c,Engine.mode(c),"返回核对",null);
        },650);
        try{sendBroadcast(new Intent("cn.yin.switcher.PING").setPackage("com.android.systemui"));}catch(Exception ignored){}
        update();ui.postDelayed(()->{if(!isDestroyed())update();},2300);
    }
    @Override protected void onPause(){prefs.unregisterOnSharedPreferenceChangeListener(listener);super.onPause();}
    @Override protected void onDestroy(){ui.removeCallbacksAndMessages(null);super.onDestroy();}
    void update(){
        if(prefs==null||auto==null)return;
        painting=true;auto.setChecked(prefs.getBoolean("enabled",false));wallsOnly.setChecked(prefs.getBoolean("wallsOnly",false));island.setChecked(prefs.getBoolean("island",true));painting=false;
        boolean online=opened>0&&prefs.getLong("heartbeat",0)>=opened;
        badge.setText(online?"API "+prefs.getInt("runtimeApi",0)+" · 已连接":(opened==0||System.currentTimeMillis()-opened<2100?"检测中":"未连接"));
        badge.setTextColor(online?(dark?0xff91dfc2:0xff10604a):muted);
        badge.setBackground(shape(online?(dark?0xff183c34:0xffd8f3e7):shade,15));
        modeTip.setText(online?"系统当前为"+Engine.name(Engine.mode(this))+"模式":"检查 API 102 和「系统界面」作用域");
        boolean granted=prefs.getBoolean("rootOK",false);
        boolean checking=RootAccess.checking.get();
        rootState.setText(checking?"Root  ·  正在检查授权…":granted?"Root  ·  已授权，点此管理  ›":
                !RootAccess.wanted(this)?"Root  ·  当前仅切壁纸，无需授权  ›":"Root  ·  "+prefs.getString("rootNote","点此检测授权")+"  ›");
        rootState.setTextColor(checking?muted:granted?(dark?0xff91dfc2:0xff10604a):RootAccess.wanted(this)?highlight:muted);
        long when=prefs.getLong("signalAt",0);
        String event=when==0?"等待系统模式通知":new SimpleDateFormat("HH:mm:ss",Locale.CHINA).format(new Date(when))+"  收到"+Engine.name(prefs.getInt("signalMode",-1))+"通知";
        if(online&&prefs.getInt("observer",2)<5)event="旧版监听器仍在运行，系统界面重新加载后启用短时连接";
        else if(online){
            String transport=prefs.getString("transport","监听已就绪");
            event=transport+" · "+event;
            if(when>0 && prefs.getLong("receiptAt",0)>=when && "短时连接".equals(transport)){
                int result=prefs.getInt("receipt",0);
                event+=result==1?" · 已完成":result==2?" · 部分未完成":result==3?" · 模式已更新":" · 自动已关";
            }
        }
        eventInfo.setText(event);
        boolean occupied=running||Engine.busy.get()>0;
        sync.setEnabled(!occupied);sync.setText(occupied?"处理中…":"立即同步");
        auto.setEnabled(!occupied);wallsOnly.setEnabled(!occupied);
        boolean has=prefs.contains("original");
        undo.setEnabled(has&&!occupied);undo.setAlpha(has?1f:.46f);
        for(int i=0;i<6;i++){labels[i].setText(Choices.title(this,i));slots[i].setEnabled(!occupied);}
        long time=prefs.getLong("updated",0);
        status.setText(time==0?"v1.3.0 · API 102 · 尚未应用":new SimpleDateFormat("HH:mm",Locale.CHINA).format(new Date(time))+"   "+prefs.getString("status",""));
    }
    void load(int slot){
        final int request=++version[slot];
        Context c=getApplicationContext();
        Engine.io.execute(()->{
            try{
                Bitmap[] all=Choices.previews(c,slot);
                ui.post(()->{
                    if(isDestroyed()||version[slot]!=request)return;
                    FrameLayout target=boxes[slot];target.removeAllViews();
                    if(all.length==0){TextView v=txt("保持当前",14,muted,false);v.setGravity(Gravity.CENTER);target.addView(v);return;}
                    if(Choices.image(slot)){
                        ImageView v=new ImageView(this);v.setScaleType(ImageView.ScaleType.CENTER_CROP);v.setImageBitmap(all[0]);target.addView(v,new FrameLayout.LayoutParams(-1,-1));
                    }else{
                        LinearLayout grid=box(1);grid.setGravity(Gravity.CENTER);
                        for(int row=0;row<2;row++){
                            LinearLayout line=box(0);line.setGravity(Gravity.CENTER);
                            for(int col=0;col<2;col++){
                                int j=row*2+col;if(j>=all.length)break;
                                ImageView v=new ImageView(this);v.setImageBitmap(all[j]);pad(v,3,3);line.addView(v,lp(37,37));
                            }
                            grid.addView(line);
                        }
                        target.addView(grid,new FrameLayout.LayoutParams(-1,-1));
                    }
                });
            }catch(Exception ignored){}
        });
    }
    void select(int slot){
        String[] list={Choices.image(slot)?"从手机选择图片":"从手机选择 MTZ 或 icons",Choices.LABEL[Choices.kind(slot)],Choices.LABEL[Choices.kind(slot)+2],"保持当前，不切换"};
        new AlertDialog.Builder(this).setTitle((slot==0||slot==1||slot==4?"浅色 · ":"深色 · ")+kinds[slot>=4?1:Choices.image(slot)?0:2]).setItems(list,(dlg,which)->{
            if(which==0){
                Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(Choices.image(slot)?"image/*":"*/*");
                try{startActivityForResult(pick,130+slot);}catch(Exception e){toast("请先启用系统文件选择器");}
            }else{
                prefs.edit().putInt("sel"+slot,which==3?Choices.OFF:which-1).apply();
                load(slot);update();toast("已保存，点立即同步或等系统切换");
            }
        }).setNegativeButton("取消",null).show();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request<130||request>135||result!=RESULT_OK||data==null||data.getData()==null)return;
        int slot=request-130; Uri uri=data.getData(); Context c=getApplicationContext();
        runWork(()->{Choices.importFile(c,slot,uri);},slot);
    }
    void enableFollow(boolean on){
        if(!on){prefs.edit().putBoolean("enabled",false).apply();update();return;}
        painting=true;auto.setChecked(false);painting=false;
        if(opened==0||prefs.getLong("heartbeat",0)<opened){
            new AlertDialog.Builder(this).setTitle("未检测到系统界面").setMessage("请在 LSPosed 中启用银彩随光，作用域勾选系统界面，重新加载后再开启。也可以先手动同步。").setPositiveButton("知道了",null).show();return;
        }
        new AlertDialog.Builder(this).setTitle("开启自动切换").setMessage("立即应用当前模式的搭配，之后跟随系统。权限不足时先切换桌面壁纸。首次更换图标前会备份。若选过锁屏图片，会应用该静态壁纸。").setPositiveButton("开启",(d,w)->{
            prefs.edit().putBoolean("enabled",true).apply();applyNow(true);
        }).setNegativeButton("取消",null).show();
    }
    void applyNow(boolean autoMode){
        Context c=getApplicationContext();
        if(RootAccess.wanted(c)&&!prefs.getBoolean("rootOK",false))RootAccess.request(c,true);
        runWork(()->Engine.sync(c,!autoMode),-1);
    }
    void restore(){
        new AlertDialog.Builder(this).setTitle("恢复原图标").setMessage("关闭自动切换，恢复首次替换前的图标。当前壁纸保持不变。")
                .setPositiveButton("恢复",(d,w)->{Context c=getApplicationContext();runWork(()->Engine.restore(c),-1);})
                .setNegativeButton("取消",null).show();
    }
    interface Task{void run()throws Exception;}
    void runWork(Task task,int slot){
        if(running)return;running=true;update();Context c=getApplicationContext();
        Engine.io.execute(()->{
            boolean ok=true;
            try{task.run();}catch(Exception e){ok=false;Engine.report(c,"操作失败。"+Engine.error(e));}
            final boolean done=ok;
            ui.post(()->{if(isDestroyed())return;running=false;update();if(slot>=0&&done){load(slot);toast("已保存，点立即同步或等系统切换");}});
        });
    }
    void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
}
