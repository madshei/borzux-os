package dev.borzux.lab;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ActivityManager;
import android.os.Debug;
import java.nio.channels.FileLock;
import android.os.Bundle;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import com.caoccao.javet.enums.V8AwaitMode;
import com.caoccao.javet.interop.NodeRuntime;
import com.caoccao.javet.interop.V8Host;
import java.io.*;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONObject;

public final class MainActivity extends Activity {
    private final ArrayBlockingQueue<String> input = new ArrayBlockingQueue<>(512);
    private final AtomicBoolean painting = new AtomicBoolean();
    private volatile boolean stopping;
    private Thread worker;
    private TextView status, usage;
    private Button floatingDiag;
    private int screenHeight=800;
    private volatile boolean keyboardReady;
    private final ArrayBlockingQueue<String> keyBatches=new ArrayBlockingQueue<>(64);
    private AlertDialog keyDialog;
    private final java.util.ArrayDeque<String[]> windowQueue=new java.util.ArrayDeque<>();
    private boolean managedDisplay;
    private org.json.JSONArray guestWindows=new org.json.JSONArray();
    private long nextWindowCheck;
    private static String wireHex(String value){
        byte[] bytes=value.getBytes(java.nio.charset.StandardCharsets.UTF_8);StringBuilder out=new StringBuilder(bytes.length*2);
        for(byte b:bytes)out.append("0123456789abcdef".charAt((b&255)>>4)).append("0123456789abcdef".charAt(b&15));
        return out.toString();
    }
    private void windowCommand(String op,String arg,int page){
        if(!shellReady||windowQueue.size()>=16){Toast.makeText(this,"Window input busy",Toast.LENGTH_SHORT).show();return;}
        if(arg.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>1800){Toast.makeText(this,"Input is too long for one operation",Toast.LENGTH_SHORT).show();return;}
        windowQueue.add(new String[]{op,wireHex(arg),String.valueOf(page)});dispatchRequest();
    }
    private void launchWindow(String app,String path){
        if(!shellReady)return;
        windowCommand("xlaunch",app+(path.isEmpty()?"":"\0"+path),screenHeight);
    }
    private void windowControls(){
        java.util.ArrayList<String> labels=new java.util.ArrayList<>();
        org.json.JSONArray windows=guestWindows;
        for(int i=0;i<windows.length();i++){
            JSONObject row=windows.optJSONObject(i);labels.add(row.optString("title")+"  ·  "+row.optString("id"));
        }
        labels.add("Copy Linux clipboard");labels.add("Paste Android text");labels.add("Compatibility keys");
        Glass.show(new AlertDialog.Builder(this).setTitle("Graphical session").setItems(labels.toArray(new String[0]),(d,n)->{
            if(n<windows.length()){
                JSONObject window=windows.optJSONObject(n);String id=window.optString("id");
                Glass.show(new AlertDialog.Builder(this).setTitle(window.optString("title")).setItems(new String[]{"Focus","Close window"},(a,item)->windowCommand(item==0?"xfocus":"xclose",id,0)));
            }else if(n==windows.length())windowCommand("xcopy","",0);
            else if(n==windows.length()+1){
                android.content.ClipData clip=getSystemService(android.content.ClipboardManager.class).getPrimaryClip();
                if(clip!=null && clip.getItemCount()>0 && clip.getItemAt(0).getText()!=null)windowCommand("xkey",clip.getItemAt(0).getText().toString(),0);
            }else keyboard();
        }).setNegativeButton("Dismiss",null));
    }
    private void postKeys(String text){
        if((!keyboardReady&&!managedDisplay)||!activeFrame){
            Toast.makeText(this,"Wait for the X11 window",Toast.LENGTH_SHORT).show();return;
        }
        boolean valid=!text.isEmpty() && text.length()<=192;
        for(int i=0;valid && i<text.length();i++){
            char ch=text.charAt(i);
            valid=(ch>=32&&ch<=126)||"\n\t\b\001\003\023\032\033\030\017".indexOf(ch)>=0;
        }
        if(!valid){
            Toast.makeText(this,"Use English keys, up to 192 characters",Toast.LENGTH_SHORT).show();return;
        }
        if(managedDisplay){windowCommand("xkey",text,0);if(keyDialog!=null)keyDialog.dismiss();return;}
        if(keyBatches.remainingCapacity()*6<text.length()){
            Toast.makeText(this,"Wait for previous input",Toast.LENGTH_SHORT).show();return;
        }
        for(int i=0;i<text.length();i+=6)keyBatches.offer(text.substring(i,Math.min(text.length(),i+6)));
        if(keyDialog!=null)keyDialog.dismiss();
    }
    private void keyboard(){
        if(keyDialog!=null&&keyDialog.isShowing())return;
        LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(13),dp(10),dp(13),dp(8));
        EditText text=new EditText(this);
        text.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        text.setSingleLine();text.setHint("English text · no passwords");
        text.setSaveEnabled(false);text.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        text.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE|android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        Glass.field(text);form.addView(text);
        text.setOnEditorActionListener((v,a,e)->{postKeys(text.getText().toString());return true;});
        LinearLayout line1=new LinearLayout(this);form.addView(line1);
        button(line1,"Type",()->postKeys(text.getText().toString()));
        button(line1,"Enter",()->postKeys(text.getText().toString()+"\n"));
        button(line1,"⌫",()->postKeys("\b"));
        LinearLayout line2=new LinearLayout(this);form.addView(line2);
        button(line2,"Tab",()->postKeys("\t"));
        button(line2,"Esc",()->postKeys("\033"));
        button(line2,"Ctrl+C",()->postKeys("\003"));
        LinearLayout line3=new LinearLayout(this);form.addView(line3);
        button(line3,"Ctrl+S",()->postKeys("\023"));
        button(line3,"Ctrl+A",()->postKeys("\001"));
        button(line3,"Ctrl+Z",()->postKeys("\032"));
        LinearLayout line4=new LinearLayout(this);form.addView(line4);
        button(line4,"Ctrl+O",()->postKeys("\017"));
        button(line4,"Ctrl+X",()->postKeys("\030"));
        ScrollView keysPanel=new ScrollView(this);keysPanel.addView(form);
        keyDialog=new AlertDialog.Builder(this).setTitle("X11 keyboard").setView(keysPanel)
            .setNegativeButton("Cancel",null).create();
        keyDialog.setOnDismissListener(d->{text.setText("");keyDialog=null;});
        keyDialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        Glass.show(keyDialog);text.requestFocus();
    }
    private void immersive(boolean enabled){
        if(android.os.Build.VERSION.SDK_INT<30){
            getWindow().getDecorView().setSystemUiVisibility(enabled?
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION:0);
            return;
        }
        WindowInsetsController c=getWindow().getInsetsController();
        if(c==null)return;
        if(enabled){
            c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            c.hide(WindowInsets.Type.systemBars());
        }else c.show(WindowInsets.Type.systemBars());
    }

    private long bootAt, lastFrame, painted, droppedTaps;
    private volatile long sampledAt, stoppedAt;
    private volatile String runtimeReport="No sample yet", phase="Idle", failure="none";
    private String bootConfig="Not booted";
    private static long nowMs(){return android.os.SystemClock.elapsedRealtime();}
    private String config(){
        return cpuCount+" CPUs / "+memory+" MiB / "+diskGiB+" GiB / "+(online?"direct":"offline");
    }
    private String diagnosticText(){
        ActivityManager.MemoryInfo ram=new ActivityManager.MemoryInfo();
        getSystemService(ActivityManager.class).getMemoryInfo(ram);
        long now=nowMs(), sample=sampledAt, stopTime=stoppedAt;
        String version="unknown";
        try{version=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}
        catch(android.content.pm.PackageManager.NameNotFoundException ignored){}
        String report="Borzux OS diagnostics / "+java.time.Instant.now()
            +"\n"+version+" / "+getString(R.string.diag_build)
            +"\n"+getPackageName()
            +"\n\n== Android\n"+android.os.Build.MANUFACTURER+" "+android.os.Build.MODEL
            +" / Android "+android.os.Build.VERSION.RELEASE+" API "+android.os.Build.VERSION.SDK_INT
            +" / "+android.os.Build.SUPPORTED_ABIS[0]
            +"\nHost CPUs "+Runtime.getRuntime().availableProcessors()
            +" / available RAM "+(ram.availMem>>20)+" of "+(ram.totalMem>>20)+" MiB / low="+ram.lowMemory
            +"\nStorage available "+(getNoBackupFilesDir().getUsableSpace()>>20)+" MiB"
            +"\nWindow "+getWindow().getDecorView().getWidth()+"x"+getWindow().getDecorView().getHeight()
            +" / density "+getResources().getDisplayMetrics().densityDpi+" dpi"
            +"\n\n== Session\nState "+status.getText()+" / phase "+phase
            +"\nSelected "+config()+"\nLast boot "+bootConfig
            +"\nElapsed "+(bootAt==0?"n/a":((stopTime==0?now:stopTime)-bootAt)+" ms")
            +" / last sample "+(sample==0?"none":Math.max(0,now-sample)+" ms ago")
            +"\nError "+failure+"\n"+runtimeReport
            +"\n\n== Android renderer\nDesktop visible="+(desktop.getVisibility()==View.VISIBLE)
            +" / attached="+activeFrame+" / paints="+painted
            +"\nLast paint "+(lastFrame==0?"none":(now-lastFrame)+" ms ago")
            +" / queued taps="+taps.size()+" / dropped="+droppedTaps
            +"\nConsole pending="+painting.get()+" / frame pending="+drawing.get();
        return report;
    }
    private void diagnostics(){
        String report=diagnosticText();
        TextView body=line(report,13,0xffe6f4ff);
        body.setPadding(dp(18),dp(10),dp(18),dp(12));body.setTypeface(Typeface.MONOSPACE);
        body.setTextIsSelectable(true);body.setSaveEnabled(false);
        ScrollView view=new ScrollView(this);view.addView(body);
        Glass.show(new AlertDialog.Builder(this).setTitle("Diagnostics").setView(view)
            .setNegativeButton("Close",null).setNeutralButton("Refresh",(d,w)->diagnostics())
            .setPositiveButton("Copy",(d,w)->{
                try{
                    getSystemService(android.content.ClipboardManager.class).setPrimaryClip(
                        android.content.ClipData.newPlainText("Borzux diagnostics",report));
                    Toast.makeText(this,"Report copied",Toast.LENGTH_SHORT).show();
                }catch(RuntimeException denied){
                    Toast.makeText(this,"Clipboard unavailable",Toast.LENGTH_LONG).show();
                }
            }));
    }
    private Button resources, tools, deskButton;
    private ImageView desktop;
    private final ArrayBlockingQueue<Integer> taps=new ArrayBlockingQueue<>(8);
    private volatile boolean activeFrame, foreground;
    private final AtomicBoolean drawing=new AtomicBoolean();
    private android.graphics.Bitmap frameBitmap;
    private int cpuCount=1, diskGiB=4;
    private boolean online;
    private final Integer[] disks={4,8,16};
    private final Integer[] cpuChoices={1,2,4,6,8};
    private final Integer[] sizes={256,384,512,768,1024,1536,2048};
    private volatile boolean syncRequested;
    private int memory;
    private NativeTerminal terminal;
    private DesktopHome home;
    private WorkspaceView workspace;
    private long nextMetrics;
    private boolean bootToDesktop,classicLogin;
    private volatile int challenge;
    private final java.util.concurrent.ConcurrentLinkedQueue<String[]> loginInput=new java.util.concurrent.ConcurrentLinkedQueue<>();
    private AlertDialog loginDialog;
    private void loginPrompt(String request){
        int space=request.indexOf(' ');if(space<1||worker==null)return;
        challenge=Integer.parseInt(request.substring(0,space));final int id=challenge;
        if(classicLogin)return;
        String account=request.substring(space+1);
        LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.setPadding(dp(20),dp(10),dp(20),dp(10));
        form.addView(line("Beyond the Kernel",16,0xffcfbaff));
        form.addView(line("Username   "+account,18,0xfff0ecff));
        EditText password=new EditText(this);password.setSaveEnabled(false);password.setSingleLine(true);password.setHint("Linux password");
        password.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        password.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);Glass.field(password);form.addView(password);
        loginDialog=new AlertDialog.Builder(this).setIcon(getApplicationInfo().icon).setTitle("Borzux OS").setView(form)
            .setCancelable(false).setPositiveButton("Login",(d,w)->{
                String value=password.getText().toString();password.setText("");
                if(value.indexOf('\r')<0&&value.indexOf('\n')<0)loginInput.offer(new String[]{String.valueOf(id),value+"\r"});
            }).setNegativeButton("Use classic console",(d,w)->{
                password.setText("");classicLogin=true;bootToDesktop=false;visit("Console");
            }).create();
        Glass.show(loginDialog);
    }
    private String appVersion(){
        try{return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}
        catch(android.content.pm.PackageManager.NameNotFoundException e){return "Borzux Native";}
    }
    private void copyReport(){
        getSystemService(android.content.ClipboardManager.class).setPrimaryClip(
            android.content.ClipData.newPlainText("Borzux diagnostics",diagnosticText()));
        Toast.makeText(this,"Report copied",Toast.LENGTH_SHORT).show();
    }
    private void visit(String page){
        if(page.equals("Desktop")||page.equals("Apps")){
            if(bootAt==0&&worker==null&&page.equals("Desktop")){bootFromHome();return;}
            
            showHome();if(page.equals("Apps")){workspace.enter("Apps",false);home.drawer(false);}return;
        }
        if(page.equals("Console")){
            if(worker==null){Toast.makeText(this,"Boot Debian from Home",Toast.LENGTH_SHORT).show();return;}
            workspace.enter("Console",false);desktop.setVisibility(View.GONE);openTab(4);return;
        }
        if(page.equals("Install")&&deferredPlan!=null){showHome();return;}
        if(page.equals("Controls")){quick();return;}
        if(page.equals("X11")){if(activeFrame)showDesktop();else visit("Desktop");return;}
        getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(terminal.getWindowToken(),0);
        if(page.equals("Settings")){
            settings();return;
        }
        workspace.display(page,worker!=null);
    }
    private void bootFromHome(){
        if(worker!=null){visit("Desktop");return;}
        workspace.enter("Console",false);home.setVisibility(View.GONE);desktop.setVisibility(View.GONE);
        boot();bootToDesktop=worker!=null;
        if(!bootToDesktop)Toast.makeText(this,status.getText(),Toast.LENGTH_LONG).show();
    }
    private void chooseWallpaper(){
        Glass.show(new AlertDialog.Builder(this).setTitle("Wallpaper")
            .setItems(new String[]{"Rotate built-in wallpapers","Switch built-in wallpaper","Choose photo"},(d,i)->{
                if(i==0){home.rotateWallpapers();return;}
                if(i==1){home.toggleWallpaper();return;}
                android.content.Intent pick=new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
                pick.addCategory(android.content.Intent.CATEGORY_OPENABLE);pick.setType("image/*");startActivityForResult(pick,731);
            }));
    }
    private Button start,stop;
    private LinearLayout bootBar;
    private boolean full=true;
    private JSONObject deferredPlan;
    private String pendingAction="",packageAction="",queuedAction="",queuedArg="";
    private final ArrayBlockingQueue<String> desktopRequests=new ArrayBlockingQueue<>(4);
    private int queuedPage;

    private volatile boolean shellReady,atPrompt;
    private int columns,rows;
    private void type(String s){
        if(!shellReady&&classicLogin&&challenge!=0&&worker!=null){
            loginInput.offer(new String[]{String.valueOf(challenge),s});return;
        }
        if(!shellReady || worker==null || stopping)return;
        if(!input.offer(s))Toast.makeText(this,"Input queue is full",Toast.LENGTH_SHORT).show();
        else atPrompt=false;
    }
    private void prepare(String cmd){if(idle()){type(cmd);terminal.requestFocus();}}
    private boolean idle(){
        if(shellReady && atPrompt && input.isEmpty() && (!activeFrame||managedDisplay))return true;
        Toast.makeText(this,"Return to an empty shell prompt first",Toast.LENGTH_SHORT).show();return false;
    }
    private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private TextView line(String message,int size,int color){
        TextView t=new TextView(this); t.setText(message); t.setTextSize(size); t.setTextColor(color);return t;
    }
    private Button button(LinearLayout row,String label,Runnable action){
        Button b=new Button(this);b.setText(label);b.setAllCaps(false);
        Glass.button(b,label.equals("Boot")||label.equals("Send")||label.equals("Desktop"));
        b.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(48),1);
        lp.setMargins(dp(3),dp(3),dp(3),dp(3));row.addView(b,lp);return b;
    }
    private void controls(boolean running){
        deskButton.setEnabled(running);resources.setEnabled(!running);tools.setEnabled(true);start.setEnabled(!running);stop.setEnabled(running);bootBar.setVisibility(running?View.GONE:View.VISIBLE);status.setVisibility(running?View.GONE:View.VISIBLE);terminal.setEnabled(running);
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);
        layout.setBackgroundColor(0xff000000);
        LinearLayout heading=new LinearLayout(this);
        heading.setPadding(dp(6),0,dp(6),0);heading.setGravity(Gravity.CENTER_VERTICAL);
        deskButton=button(heading,"‹  Home",this::desktopMenu);
        TextView headingText=line("Terminal",17,0xffeeeaff);headingText.setGravity(Gravity.CENTER);
        heading.addView(headingText,new LinearLayout.LayoutParams(0,-2,2f));
        tools=button(heading,"⋮",this::quick);
        deskButton.setVisibility(View.GONE);tools.setVisibility(View.GONE);
        layout.addView(heading,new LinearLayout.LayoutParams(-1,dp(48)));
        resources=new Button(this);
        int selected=getPreferences(MODE_PRIVATE).getInt("ramIndex",2);
        memory=sizes[selected>=0 && selected<sizes.length?selected:2];
        int preferred=getPreferences(MODE_PRIVATE).getInt("cpus",1);
        for(int n:cpuChoices)if(n==preferred&&n<=Runtime.getRuntime().availableProcessors())cpuCount=n;
        diskGiB=getPreferences(MODE_PRIVATE).getInt("diskGiB",4);
        online=getPreferences(MODE_PRIVATE).getBoolean("directNetwork",true);
        resourceSummary();
        usage=line("",12,0xffdeedff);
        status=line("Boot Debian to open a terminal",16,0xffabf6ff);
        status.setGravity(Gravity.CENTER);layout.addView(status);
        terminal=new NativeTerminal(this,this::type);
        layout.addView(terminal,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout keys=new LinearLayout(this);
        keys.setOrientation(LinearLayout.VERTICAL);
        keys.setBackgroundColor(0xff000000);
        layout.addView(keys,new LinearLayout.LayoutParams(-1,-2));
        String[][] labels={{"ESC","/","−","HOME","↑","END","PGUP"},{"⇥","CTRL","ALT","←","↓","→","PGDN"}};
        String[][] codes={{"\033","/","-","\033[H","\033[A","\033[F","\033[5~"},{"\t","","","\033[D","\033[B","\033[C","\033[6~"}};
        TextView[] modifiers=new TextView[2];
        for(int r=0;r<labels.length;r++){
            LinearLayout rowKeys=new LinearLayout(this);
            keys.addView(rowKeys,new LinearLayout.LayoutParams(-1,dp(38)));
            for(int i=0;i<labels[r].length;i++){
                String label=labels[r][i],code=codes[r][i];
                TextView key=line(label,14,0xffeeeeee);
                key.setGravity(Gravity.CENTER);key.setFocusable(false);
                key.setContentDescription(label.equals("⇥")?"Tab":label);
                if(label.equals("CTRL")||label.equals("ALT")){
                    boolean ctrl=label.equals("CTRL");modifiers[ctrl?0:1]=key;
                    key.setOnClickListener(v->terminal.modifier(ctrl));
                }else key.setOnClickListener(v->terminal.extra(code));
                rowKeys.addView(key,new LinearLayout.LayoutParams(0,-1,1));
            }
        }
        terminal.modifierChanged=()->{
            modifiers[0].setTextColor(terminal.ctrl()?0xff74ded6:0xffeeeeee);
            modifiers[1].setTextColor(terminal.alt()?0xff74ded6:0xffeeeeee);
        };
        keys.setVisibility(View.GONE);
        layout.setOnApplyWindowInsetsListener((v,insets)->{
            v.post(()->placeKeys(layout,keys));return insets;
        });
        layout.getViewTreeObserver().addOnGlobalLayoutListener(()->placeKeys(layout,keys));
        LinearLayout buttons=new LinearLayout(this);bootBar=buttons;layout.addView(buttons);
        start=button(buttons,"Boot",this::boot);
        stop=button(buttons,"Power",this::power);
        FrameLayout root=new FrameLayout(this);
        root.addView(layout);
        desktop=new GraphicalDisplay(this, new GraphicalDisplay.Input(){
            public boolean active(){return managedDisplay;}
            public void send(String operation,String value){windowCommand(operation,value,0);}
        });
        desktop.setContentDescription("Linux desktop. Back returns to console.");
        desktop.setBackgroundColor(0xff081023);
        desktop.setScaleType(ImageView.ScaleType.FIT_CENTER);
        desktop.setVisibility(View.GONE);
        desktop.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;
        });
        desktop.setOnTouchListener((v,e)->{
            if(e.getActionMasked()==MotionEvent.ACTION_UP){
                float[] xy={e.getX()-v.getPaddingLeft(),e.getY()-v.getPaddingTop()};
                android.graphics.Matrix inverse=new android.graphics.Matrix();
                if(desktop.getImageMatrix().invert(inverse)){
                    inverse.mapPoints(xy);
                    if(xy[0]>=0&&xy[0]<480&&xy[1]>=0&&xy[1]<screenHeight){
                        if(managedDisplay){desktop.requestFocus();windowCommand("xtap",(int)xy[0]+","+(int)xy[1],0);return true;}
                        if(keyboardReady&&xy[1]>=screenHeight-80&&xy[0]>=166&&xy[0]<323){
                            keyboard();return true;
                        }
                        if(!taps.offer((int)xy[1]*480+(int)xy[0]))droppedTaps++;
                    }
                }
                v.performClick();
            }
            return true;
        });
        root.addView(desktop,new FrameLayout.LayoutParams(-1,-1));
        home=new DesktopHome(this,new DesktopHome.Actions(){
            public void request(String op,String arg,int page){requestGuest(op,arg,page);}
            public void terminal(String cmd){openTab(4);if(!cmd.isEmpty()&&idle())type(cmd+"\r");}
            public void window(String app,String path){launchWindow(app,path);}
            public void session(){windowCommand("xsession","",screenHeight);}
            public void quick(){MainActivity.this.quick();}
            public void visit(String page){MainActivity.this.visit(page);}
        });
        root.addView(home,new FrameLayout.LayoutParams(-1,-1));
        home.setVisibility(View.GONE);
        floatingDiag=new Button(this);Glass.button(floatingDiag,false);
        floatingDiag.setText("Diag");floatingDiag.setAllCaps(false);floatingDiag.setTextSize(12);
        floatingDiag.setContentDescription("Diagnostics");floatingDiag.setPadding(0,0,0,0);
        floatingDiag.setVisibility(View.GONE);floatingDiag.setOnClickListener(v->{if(managedDisplay){desktop.requestFocus();getSystemService(android.view.inputmethod.InputMethodManager.class).showSoftInput(desktop,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);}else diagnostics();});
        floatingDiag.setOnLongClickListener(v->{if(managedDisplay)windowControls();else keyboard();return true;});
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(dp(62),dp(48),Gravity.TOP|Gravity.END);
        floatingDiag.setOnApplyWindowInsetsListener((v,i)->{
            boolean bottom=(((FrameLayout.LayoutParams)v.getLayoutParams()).gravity&Gravity.VERTICAL_GRAVITY_MASK)==Gravity.BOTTOM;
            v.setTranslationY(bottom?-i.getSystemWindowInsetBottom():i.getSystemWindowInsetTop());return i;
        });
        root.addView(floatingDiag,lp);
        workspace=new WorkspaceView(this,root,new WorkspaceView.Commands(){
            public void visit(String page){MainActivity.this.visit(page);}
            public void finishSelection(){terminal.finishSelection();}
            public void meters(float net,float cpu,float ram,float disk){home.meters(net,cpu,ram,disk);}
            public String queue(){return home.queueText();}
            public void nextReview(){home.nextReview();}
            public void recover(String pkg,boolean repair){home.recover(pkg,repair);}
            public void fullscreen(){full=!full;immersive(full);if(workspace.current().equals("Controls"))quick();}
            public String summary(){return phase+"   ·   "+config();}
            public String version(){return appVersion();}
            public String report(){return diagnosticText();}
            public void copy(){copyReport();}
            public void bootGuest(){bootFromHome();}
            public void shutdown(){power();}
            public void wallpaper(){chooseWallpaper();}
        });
        controls(false);setContentView(workspace);visit("Home");
        root.post(new Runnable(){public void run(){
            if(isDestroyed())return;dispatchRequest();root.postDelayed(this,250);
        }});
    }
    private void placeKeys(View layout,View keys){
        WindowInsets in=layout.getRootWindowInsets();
        if(in==null)return;
        android.graphics.Rect visible=new android.graphics.Rect();layout.getWindowVisibleDisplayFrame(visible);
        int[] location=new int[2];layout.getLocationOnScreen(location);
        int rootBottom=location[1]+layout.getHeight();
        int obscured=Math.max(0,rootBottom-visible.bottom);
        int full=getWindow().getDecorView().getHeight();
        if(android.os.Build.VERSION.SDK_INT>=30)
            full=getWindowManager().getCurrentWindowMetrics().getBounds().height();
        int nav=in.getStableInsetBottom();
        boolean keyboard=full-visible.bottom-nav>dp(90);
        int bottom=keyboard?obscured:Math.min(nav,obscured);
        if(android.os.Build.VERSION.SDK_INT>=30){
            keyboard|=in.isVisible(WindowInsets.Type.ime());
            int inset=in.getInsets(WindowInsets.Type.ime()).bottom;
            // adjustResize can have already removed part or all of the IME.
            if(keyboard)bottom=Math.max(bottom,Math.max(0,rootBottom-(full-inset)));
        }
        int show=keyboard&&worker!=null?View.VISIBLE:View.GONE;
        if(keys.getVisibility()!=show){keys.setVisibility(show);if(show==View.GONE)terminal.clearModifiers();}
        int top=Math.max(0,in.getSystemWindowInsetTop()-location[1]);
        if(layout.getPaddingTop()!=top||layout.getPaddingBottom()!=bottom||
           layout.getPaddingLeft()!=in.getSystemWindowInsetLeft()||layout.getPaddingRight()!=in.getSystemWindowInsetRight())
            layout.setPadding(in.getSystemWindowInsetLeft(),top,in.getSystemWindowInsetRight(),bottom);
    }
    private void showDesktop(){
        getSystemService(android.view.inputmethod.InputMethodManager.class)
            .hideSoftInputFromWindow(terminal.getWindowToken(),0);
        terminal.clearFocus();home.setVisibility(View.GONE);
        workspace.enter("X11",false);immersive(true);desktop.setVisibility(View.VISIBLE);floatingDiag.setVisibility(View.VISIBLE);
    }
    private void desktopMenu(){
        if(activeFrame&&!managedDisplay){showDesktop();return;}
        if(!shellReady)return;
        if(getPreferences(MODE_PRIVATE).getBoolean("desktopStarted",false)){showHome();return;}
        Glass.show(new AlertDialog.Builder(this).setTitle("Start Linux desktop?")
            .setMessage("Open the desktop for this Debian account.")
            .setPositiveButton("Start",(d,w)->{
                getPreferences(MODE_PRIVATE).edit().putBoolean("desktopStarted",true).apply();
                showHome();
            }).setNegativeButton("Cancel",null));
    }
    private void showHome(){
        getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(terminal.getWindowToken(),0);
        workspace.enter("Desktop",false);desktop.setVisibility(View.GONE);
        immersive(full);home.setVisibility(View.VISIBLE);home.machine(cpuCount,memory,shellReady,phase);
        if(deferredPlan!=null){
            try{home.response("plan",deferredPlan);}catch(org.json.JSONException e){home.status("Invalid install plan");}
            deferredPlan=null;home.activity("");
        }
        floatingDiag.setVisibility(View.GONE);
    }
    private void openTab(int tab){
        if(tab==4){if(!workspace.current().equals("Console"))workspace.enter("Console",false);desktop.setVisibility(View.GONE);home.setVisibility(View.GONE);floatingDiag.setVisibility(View.GONE);immersive(false);terminal.requestFocus();return;}
        if(!idle())return;
        type("sudo -n cat /dev/wdc | /usr/bin/perl - "+screenHeight+" "+tab+"\r");
        home.setVisibility(View.GONE);floatingDiag.setVisibility(View.GONE);immersive(false);
    }
    private void quick(){
        workspace.quickMenu(full,worker!=null,this::power,()->{visit("Console");if(shellReady)toolsMenu();});
    }
    @Override protected void onActivityResult(int request,int result,android.content.Intent data){
        super.onActivityResult(request,result,data);
        if(request==731&&result==RESULT_OK&&data!=null&&data.getData()!=null){
            try{
                android.net.Uri uri=data.getData();
                getContentResolver().takePersistableUriPermission(uri,android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                getPreferences(MODE_PRIVATE).edit().putString("photo",uri.toString()).apply();home.wallpaper();
            }catch(SecurityException ex){Toast.makeText(this,"Photo access unavailable",Toast.LENGTH_SHORT).show();}
        }
    }
    private void requestGuest(String op,String arg,int page){
        if(!op.matches("apps|files|plan|install|repair")||!arg.matches("[0-9a-f]*"))return;
        if(op.equals("plan")||op.equals("install")||op.equals("repair")){
            if(!packageAction.isEmpty()){home.status("Package operation in progress");return;}
            if(dispatchDesktop(op,arg,page)){
                packageAction=op;String step=op.equals("plan")?"Checking Debian package lists":op.equals("repair")?"Repairing configuration":"Installing Debian package";
                home.activity(step);workspace.installName(home.packageName());workspace.installStatus(step);workspace.track("Install");if(!op.equals("plan"))visit("Install");
            }
            return;
        }
        queuedAction=op;queuedArg=arg;queuedPage=page;dispatchRequest();
    }
    private boolean dispatchDesktop(String op,String arg,int page){
        String cmd="bx.task("+JSONObject.quote(op)+","+JSONObject.quote(arg)+","+page+")";
        return shellReady&&desktopRequests.offer(cmd);
    }
    private void dispatchRequest(){
        if(!pendingAction.isEmpty()||!shellReady)return;
        if(!windowQueue.isEmpty()){
            String[] op=windowQueue.peek();
            if(dispatchDesktop(op[0],op[1],Integer.parseInt(op[2]))){windowQueue.remove();pendingAction=op[0];}
            return;
        }
        if(workspace.current().equals("Install")&&queuedAction.isEmpty()&&nowMs()>=nextMetrics){
            nextMetrics=nowMs()+1800;
            if(dispatchDesktop("progress","",0))pendingAction="progress";return;
        }
        if(workspace.wantsMetrics()&&queuedAction.isEmpty()&&nowMs()>=nextMetrics){
            nextMetrics=nowMs()+2500;
            if(dispatchDesktop("metrics","",0))pendingAction="metrics";
            return;
        }
        if(managedDisplay&&queuedAction.isEmpty()&&nowMs()>=nextWindowCheck){
            nextWindowCheck=nowMs()+2500;
            if(dispatchDesktop("xlist","",0))pendingAction="xlist";
            return;
        }
        if(!queuedAction.isEmpty()&&pendingAction.isEmpty()&&dispatchDesktop(queuedAction,queuedArg,queuedPage)){
            pendingAction=queuedAction;queuedAction="";
        }
    }
    private void desktopReply(String value){
        try{
            JSONObject message=new JSONObject(value);
            String action=message.getString("op");
            if(action.equals(packageAction)){
                packageAction="";home.activity("");
                JSONObject data=message.getJSONObject("data");workspace.installStatus(data.optInt("authorize")==1?"Debian authorization required":data.optString("error",
                    action.equals("repair")?"Repair completed":action.equals("install")?"Installation complete":data.optString("plan","Review installation")));
            }
            else if(action.equals(pendingAction)){pendingAction="";}
            else return;
            if(action.equals("progress")){
                workspace.transactions(message.getJSONObject("data").optJSONArray("history"));
                dispatchRequest();return;
            }
            if(action.equals("metrics")){workspace.metrics(message.getJSONObject("data"));dispatchRequest();return;}
            if(action.startsWith("x")){
                JSONObject data=message.getJSONObject("data");String error=data.optString("error");
                if(!error.isEmpty()){
                    Toast.makeText(this,error,Toast.LENGTH_LONG).show();
                    if(action.equals("xlist")){managedDisplay=false;floatingDiag.setText("Diag");}
                }else if(action.equals("xcopy")){
                    getSystemService(android.content.ClipboardManager.class).setPrimaryClip(android.content.ClipData.newPlainText("Linux clipboard",data.getString("clipboard")));
                }else if(action.equals("xlaunch")||action.equals("xsession")){
                    managedDisplay=true;
                    floatingDiag.setText("IME");floatingDiag.setContentDescription("Keyboard. Hold for windows, clipboard and compatibility keys");showDesktop();desktop.requestFocus();
                }else if(data.has("windows")){
                    guestWindows=data.getJSONArray("windows");
                }
                dispatchRequest();return;
            }
            if(action.equals("plan")&&(!workspace.current().equals("Apps")&&!workspace.current().equals("Desktop")&&!workspace.current().equals("Install"))){
                deferredPlan=message.getJSONObject("data");home.activity("Review install on Desktop");return;
            }
            if(!(action.equals("files")&&queuedAction.equals("files")))home.response(action,message.getJSONObject("data"));
        }catch(Exception e){home.status("Could not read desktop reply");}
        dispatchRequest();
    }
    private void frame(String data){
        if(data.equals("-")){
            immersive(false);desktop.setVisibility(View.GONE);floatingDiag.setVisibility(View.GONE);activeFrame=false;taps.clear();keyBatches.clear();keyboardReady=false;if(keyDialog!=null)keyDialog.dismiss();return;
        }
        byte[] rgba=android.util.Base64.decode(data,android.util.Base64.NO_WRAP);
        if(rgba.length!=480*screenHeight*4)return;
        if(frameBitmap==null||frameBitmap.getHeight()!=screenHeight){
            frameBitmap=android.graphics.Bitmap.createBitmap(480,screenHeight,android.graphics.Bitmap.Config.ARGB_8888);
            frameBitmap.setDensity(android.graphics.Bitmap.DENSITY_NONE);
        }
        frameBitmap.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(rgba));
        painted++;lastFrame=nowMs();desktop.setImageBitmap(frameBitmap);
        ((android.graphics.drawable.BitmapDrawable)desktop.getDrawable()).setFilterBitmap(true);
        if(!activeFrame){activeFrame=true;if(!managedDisplay&&!pendingAction.equals("xlaunch"))showDesktop();}
    }
    private void account(boolean create){
        EditText name=new EditText(this);
        name.setSingleLine();Glass.field(name);name.setHint("Linux username");
        Glass.show(new AlertDialog.Builder(this).setTitle(create?"New local user":"Open secondary shell")
            .setMessage(create?"Creates a home and a locked account without sudo. Review in the console and press Enter.":"Uses primary sudo access. Type exit to return. This is not a password login.")
            .setView(name).setNegativeButton("Cancel",null).setPositiveButton("Prepare",(d,w)->{
                String user=name.getText().toString();
                if(!user.matches("[a-z][a-z0-9_-]{0,30}")||user.equals("root")){
                    Toast.makeText(this,"Clear the console input and use a valid lowercase username",Toast.LENGTH_LONG).show();return;
                }
                String cmd=create?"sudo -n /usr/sbin/adduser --disabled-password --gecos '' "+user:
                    "borzux-users --list | awk '$1 == \""+user+"\" && $2 > 1000 {ok=1} END {exit !ok}' && sudo -n -iu "+user;
                prepare(cmd);
            }));
    }
    private File image(){return new File(getNoBackupFilesDir(),"data.ext4");}
    private void resourceSummary(){
        if(image().exists())diskGiB=(int)(image().length()>>30);
        resources.setText(cpuCount+" CPU  ·  "+memory+" MiB  ·  "+diskGiB+" GiB  ·  "+(online?"Online":"Offline")+"  ▾");
    }
    private Spinner pick(LinearLayout panel,String label,Integer[] choices,int value){
        panel.addView(line(label,14,0xffb8eaff));
        Spinner spinner=new Spinner(this);
        spinner.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,choices));
        spinner.setSelection(Math.max(0,java.util.Arrays.asList(choices).indexOf(value)));
        Glass.field(spinner);panel.addView(spinner);return spinner;
    }
    private void settings(){
        if(worker!=null){workspace.showRunningSettings(bootConfig);return;}
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20),dp(10),dp(20),dp(10));
        ScrollView container=new ScrollView(this);container.addView(panel);
        int max=Runtime.getRuntime().availableProcessors(),count=1;
        while(count<cpuChoices.length && cpuChoices[count]<=max)count++;
        Spinner processors=pick(panel,"Virtual CPUs",java.util.Arrays.copyOf(cpuChoices,count),cpuCount);
        TextView amount=line("Memory   ·   "+memory+" MiB",15,0xffb8eaff);
        amount.setPadding(0,dp(9),0,0);panel.addView(amount);
        Glass.Slider ram=new Glass.Slider(this,sizes,memory,amount);
        panel.addView(ram,new LinearLayout.LayoutParams(-1,dp(58)));
        boolean existing=image().exists();
        Spinner capacity=pick(panel,existing?"Existing EXT4 disk (GiB)":"New sparse EXT4 disk (GiB)",disks,diskGiB);
        capacity.setEnabled(!existing);
        Switch network=new Switch(this);network.setText("Direct network access");network.setMinimumHeight(dp(52));network.setChecked(online);
        panel.addView(network);
        panel.addView(line("Linux apps can use Android network routes, including reachable LAN devices. Enable only for trusted workloads. On by default. Your choice is saved.",13,0xffdeedff));
        workspace.settingsForm(container,()->{
            memory=sizes[ram.getProgress()];cpuCount=(Integer)processors.getSelectedItem();
            if(!existing)diskGiB=(Integer)capacity.getSelectedItem();
            online=network.isChecked();
            getPreferences(MODE_PRIVATE).edit().putBoolean("directNetwork",online).putInt("ramIndex",ram.getProgress())
                .putInt("cpus",cpuCount).putInt("diskGiB",diskGiB).apply();
            resourceSummary();status.setText("Settings ready for next boot");visit("Home");
        });
    }
    private void toolsMenu(){
        String[] titles={"CPU and memory","Disk usage","Network and DNS","HTTPS check","Update APT lists","Install hello","Check APT sources","List Linux users","Create locked account","Open secondary shell"};
        String[] commands={"nproc; cat /sys/devices/system/cpu/online; free -h","df -h /data /","cat /proc/net/route; getent ahostsv4 deb.debian.org","curl -fsSI --max-time 20 https://deb.debian.org/debian/","sudo -n apt-get update","sudo -n apt-get install hello","cat /etc/apt/sources.list","borzux-users --list"};
        Glass.show(new AlertDialog.Builder(this).setTitle("Prepare command • review before Enter")
            .setItems(titles,(d,i)->{
                if(!online && i>=2 && i<=5){Toast.makeText(this,"Enable network before boot",Toast.LENGTH_LONG).show();return;}
                if(!idle())return;
                if(i>=8){account(i==8);return;}
                prepare(commands[i]);
            }));
    }
    private void power(){
        if(activeFrame&&!managedDisplay){showDesktop();Toast.makeText(this,"Tap Terminal in the dock first",Toast.LENGTH_LONG).show();return;}
        Glass.show(new AlertDialog.Builder(this).setTitle("Shut down Debian?")
            .setMessage("Return to an idle shell first. Power off sends sync && sudo -n poweroff. Wait for clean shutdown before leaving. Sync alone keeps Linux running.")
            .setNegativeButton("Cancel",null)
            .setNeutralButton("Sync",(d,w)->syncRequested=true)
            .setPositiveButton("Power off",(d,w)->{
                if(!packageAction.isEmpty()){Toast.makeText(this,"Finish the package operation before shutdown",Toast.LENGTH_SHORT).show();return;}
                if(worker!=null && input.isEmpty()&&atPrompt)input.offer("sync && sudo -n poweroff\r");
                else Toast.makeText(this,"Wait for the console",Toast.LENGTH_SHORT).show();
            }));
    }
    @Override public void onBackPressed(){
        if(workspace.closeRecents())return;
        if(workspace.current().equals("Home")){super.onBackPressed();return;}
        if(workspace.current().equals("About")){visit("Home");return;}
        if(!workspace.current().equals("Desktop")&&!workspace.current().equals("X11")){visit(worker==null&&bootAt==0?"Home":"Desktop");return;}
        if(home.getVisibility()==View.VISIBLE){if(!home.goUp())visit("Home");return;}
        if(desktop.getVisibility()==View.VISIBLE){immersive(false);desktop.setVisibility(View.GONE);floatingDiag.setVisibility(View.GONE);return;}
        if(worker!=null){desktopMenu();return;}
        super.onBackPressed();
    }
    @Override protected void onPause(){keyBatches.clear();foreground=false;syncRequested=true;super.onPause();}
    @Override protected void onResume(){super.onResume();foreground=true;}
    private String script() throws IOException{
        try(BufferedReader in=new BufferedReader(new InputStreamReader(getAssets().open("host.cjs"),"UTF-8"))){
            StringBuilder b=new StringBuilder();String l;
            while((l=in.readLine())!=null)b.append(l).append('\n');
            return b.toString();
        }
    }
    private void unpack(File dir,String name)throws IOException{
        File dest=new File(dir,name),tmp=new File(dir,name+".part");
        try(InputStream in=getAssets().open(name);FileOutputStream out=new FileOutputStream(tmp)){
            byte[] buf=new byte[131072];int n;
            while((n=in.read(buf))!=-1){if(stopping)throw new InterruptedIOException();out.write(buf,0,n);}
        }finally{if(stopping)tmp.delete();}
        if(!tmp.renameTo(dest))throw new IOException("Unable to stage "+name);
    }
    private void boot(){
        if(worker!=null)return;
        resourceSummary();
        if(cpuCount>1 && memory<512){status.setText("Choose at least 512 MiB for SMP");return;}
        ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();
        getSystemService(ActivityManager.class).getMemoryInfo(info);
        if(info.lowMemory || info.availMem-info.threshold < (memory+192L+48L*(cpuCount-1))*1048576){
            status.setText("Low Android memory • Choose a smaller preset");return;
        }
        getPreferences(MODE_PRIVATE).edit().putInt("ramIndex",java.util.Arrays.asList(sizes).indexOf(memory)).putInt("cpus",cpuCount).apply();
        View decor=getWindow().getDecorView();
        int shortSide=Math.max(1,Math.min(decor.getWidth(),decor.getHeight()));
        int longSide=Math.max(decor.getWidth(),decor.getHeight());
        screenHeight=Math.min(1120,Math.max(800,Math.round(480f*longSide/shortSide)));
        bootAt=nowMs();bootConfig=config();sampledAt=stoppedAt=lastFrame=painted=droppedTaps=0;
        runtimeReport="No sample yet";phase="stage assets";failure="none";
        classicLogin=false;challenge=0;loginInput.clear();syncRequested=false;stopping=false;input.clear();shellReady=false;atPrompt=false;columns=Math.max(16,terminal.getVisibleColumns());rows=Math.max(5,terminal.getVisibleRows());controls(true);terminal.display("\033c");status.setText("Preparing local image…");
        status.setVisibility(View.VISIBLE);worker=new Thread(this::runGuest,"BorzuxNode");worker.start();
    }
    private void runGuest(){
        String end="Stopped";
        File dir=getNoBackupFilesDir();
        try(RandomAccessFile lock=new RandomAccessFile(new File(dir,"guest.lock"),"rw");
            FileLock held=lock.getChannel().tryLock()){
            if(held==null)throw new IOException("Disk already in use");
            unpack(dir,cpuCount>1?"smp.wasm":"kernel.wasm");
            if(cpuCount>1)unpack(dir,"cpu.cjs");
            if(!image().exists() && diskGiB!=4)unpack(dir,"data"+diskGiB+".bin");
            unpack(dir,"debian.erofs");unpack(dir,"desktop.bin");
            runOnUiThread(()->status.setText("Starting Node / V8…"));
            phase="Node startup";
            try(NodeRuntime node=V8Host.getNodeInstance().createV8Runtime()){
                try{
                    node.getExecutor(script()).executeVoid();
                    phase="Kernel startup";
                    node.getExecutor("globalThis.borzuxSession=borzuxEngine.start(\"v8-wasm\",{directory:"+JSONObject.quote(dir.getAbsolutePath())+",memoryMiB:"+memory+",cpus:"+cpuCount+",online:"+online+",diskGiB:"+diskGiB+",height:"+screenHeight+",columns:"+columns+",rows:"+rows+"})").executeVoid();
                    long next=0,nextKey=0,measure=0,lastCpu=android.os.Process.getElapsedCpuTime(),lastWall=android.os.SystemClock.elapsedRealtime();boolean shown=false;String lastLogin="";
                    while(!stopping){
                        if(syncRequested){syncRequested=false;node.getExecutor("bx.sync()").executeVoid();}
                        Integer point=taps.poll();
                        if(point!=null&&activeFrame)node.getExecutor("bx.tap("+(point%480)+","+(point/480)+")").executeVoid();
                        String task=desktopRequests.poll();
                        if(task!=null && !node.getExecutor(task).executeBoolean())
                            runOnUiThread(()->home.status("Desktop request unavailable"));
                        String[] answer=loginInput.poll();
                        if(answer!=null)node.getExecutor("bx.loginInput("+answer[0]+","+JSONObject.quote(answer[1])+")").executeBoolean();
                        String s=input.poll();
                        if(s!=null)node.getExecutor("bx.send("+JSONObject.quote(s)+")").executeVoid();
                        node.await(V8AwaitMode.RunNoWait);
                        long now=android.os.SystemClock.elapsedRealtime();
                        if(now>=nextKey && keyboardReady&&!keyBatches.isEmpty()){
                            String part=keyBatches.poll();
                            if(part!=null)node.getExecutor("bx.keys("+JSONObject.quote(part)+")").executeBoolean();
                            nextKey=now+260;
                        }
                        if(now>=next && !painting.get()){
                            boolean open=node.getExecutor("bx.keyboard").executeBoolean();
                            if(!open&&keyboardReady){
                                keyBatches.clear();
                                runOnUiThread(()->{if(keyDialog!=null)keyDialog.dismiss();});
                            }
                            if(keyboardReady!=open)runOnUiThread(()->{
                                FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)floatingDiag.getLayoutParams();
                                lp.gravity=open?Gravity.BOTTOM|Gravity.START:Gravity.TOP|Gravity.END;
                                floatingDiag.setLayoutParams(lp);
                                floatingDiag.requestApplyInsets();
                            });
                            keyboardReady=open;
                            next=now+65;
                            if(foreground&&!drawing.get()){
                                String pixels=node.getExecutor("bx.frame()").executeString();
                                if(!pixels.isEmpty()&&(!pixels.equals("-")||activeFrame)){
                                    drawing.set(true);
                                    runOnUiThread(()->{try{frame(pixels);}finally{drawing.set(false);}});
                                }
                            }
                            String resultJson=node.getExecutor("bx.taskReply()").executeString();
                            if(!resultJson.isEmpty())runOnUiThread(()->desktopReply(resultJson));
                            String chunk=node.getExecutor("bx.drain()").executeString();
                            if(!shown){
                                String req=node.getExecutor("bx.login").executeString();
                                if(!req.isEmpty()&&!req.equals(lastLogin)){lastLogin=req;runOnUiThread(()->loginPrompt(req));}
                            }
                            shellReady=node.getExecutor("bx.ttyReady").executeBoolean();
                            atPrompt=shellReady && input.isEmpty() && node.getExecutor("bx.idle").executeBoolean();
                            if(!shown && node.getExecutor("bx.ttyReady").executeBoolean()){
                                phase="Session ready";shown=true;
                                runOnUiThread(()->{status.setText("Debian session • "+memory+" MiB");status.setVisibility(View.GONE);
                                    if(bootToDesktop){bootToDesktop=false;if(workspace.current().equals("Console"))showHome();}
                                });
                            }
                            boolean ended=node.getExecutor("bx.ended").executeBoolean();
                            if(now>=measure||ended){
                                measure=now+2000;
                                long cpu=android.os.Process.getElapsedCpuTime();
                                long pct=100*(cpu-lastCpu)/Math.max(1,now-lastWall);
                                lastWall=now;lastCpu=cpu;
                                String details=node.getExecutor("bx.info()").executeString();
                                long blocks=android.system.Os.stat(image().getAbsolutePath()).st_blocks;
                                long pss=Debug.getPss()/1024;
                                boolean failed=node.getExecutor("bx.failed").executeBoolean();
                                try{
                                    runtimeReport=node.getExecutor("bx.diagnostics()").executeString()
                                        +"\nApp CPU "+pct+"% / PSS "+pss+" MiB / disk allocated "+(blocks/2048)+" MiB";
                                    sampledAt=nowMs();
                                }catch(Exception err){failure="Sampling "+err.getClass().getSimpleName();}
                                if(failed)failure="Disk I/O";
                                runOnUiThread(()->{
                                    usage.setText(details+"\nApp CPU "+pct+"% · PSS "+pss+" MiB · Disk "+(blocks/2048)+" MiB");
                                    workspace.tick();if(failed)status.setText("Disk error • Check free space");else if(!shellReady)status.setText(phase);
                                });
                            }
                            if(!chunk.isEmpty()){
                                painting.set(true);
                                runOnUiThread(()->{
                                    try{terminal.display(chunk);}
                                    finally{painting.set(false);}
                                });
                            }
                            if(ended){
                                phase="Exited";
                                end=node.getExecutor("bx.clean").executeBoolean()?"Clean shutdown":"Guest ended • Check disk";
                                break;
                            }
                        }
                        Thread.sleep(3);
                    }
                    if(stopping){
                        node.getExecutor("globalThis.saved=false; bx.prepareExit()").executeVoid();
                        long limit=android.os.SystemClock.elapsedRealtime()+3500;
                        while(android.os.SystemClock.elapsedRealtime()<limit){
                            node.await(V8AwaitMode.RunNoWait);
                            if(node.getExecutor("globalThis.saved").executeBoolean())break;
                            Thread.sleep(8);
                        }
                    }
                    node.getExecutor("bx.stop()").executeVoid();
                    node.await(V8AwaitMode.RunNoWait);
                }finally{node.setStopping(true);}
            }
        }catch(Throwable e){
            if(!stopping){
                failure=e.getClass().getSimpleName()+" during "+phase;
                for(StackTraceElement f:e.getStackTrace()){
                    if(f.getClassName().equals(MainActivity.class.getName())){
                        failure+=" at "+f.getMethodName()+" line "+f.getLineNumber();break;
                    }
                }
                end="Boot failed";String msg=e.toString();runOnUiThread(()->terminal.display("\n"+msg+"\n"));}
        }finally{
            stoppedAt=nowMs();String result=end;
            runOnUiThread(()->{worker=null;challenge=0;loginInput.clear();if(loginDialog!=null)loginDialog.dismiss();managedDisplay=false;guestWindows=new org.json.JSONArray();windowQueue.clear();floatingDiag.setText("Diag");pendingAction=queuedAction=packageAction="";deferredPlan=null;desktopRequests.clear();
                bootToDesktop=false;shellReady=false;home.activity("");workspace.clearWindows();frame("-");resourceSummary();
                controls(false);status.setText(result);phase=result.equals("Clean shutdown")?"Powered off":result;
                if(!isFinishing()&&!isDestroyed())showHome();});
        }
    }
    @Override protected void onDestroy(){stopping=true;terminal.finish();super.onDestroy();}
}
