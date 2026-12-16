package dev.borzux.lab;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import java.util.LinkedHashMap;

/** Navigation belongs to the Android host, including before boot and after guest shutdown. */
final class WorkspaceView extends LinearLayout {
    interface Commands {
        void visit(String target);
        void fullscreen();
        String queue();
        void nextReview();
        void recover(String pkg,boolean repair);
        void finishSelection();
        void meters(float net,float cpu,float ram,float disk);
        String summary();
        String version();
        String report();
        void copy();
        void bootGuest();
        void shutdown();
        void wallpaper();
    }
    final FrameLayout stage;
    private final Commands cmd;
    private final LinearLayout panel, navigation;
    private final ScrollView sheet;
    private final TextView metric, reportBody,copyBar;
    private final HorizontalScrollView carousel;
    private final LinkedHashMap<String,Bitmap> recent=new LinkedHashMap<>();
    private String current="Home";
    private long previousTotal, previousIdle;
    private String cpu="Sampling…", ram="Sampling…",disk="Sampling…",network="Sampling…",procs="";
    private boolean metricPage(String name){return name.equals("System")||name.equals("Network")||name.equals("CPU")||name.equals("RAM")||name.equals("Disk");}
    private final float[][] history=new float[4][72];
    private int samples;
    private long netBytes=-1,diskBytes=-1,previousTime;
    private Chart chart;
    private final class Chart extends View {
        private final android.graphics.Paint pen=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final int series;
        Chart(int series){super(WorkspaceView.this.getContext());this.series=series;
            setContentDescription(new String[]{"CPU activity","Memory use","Network traffic rate","Disk traffic rate"}[series]);}
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight()-d(5);pen.setColor(0xff454351);pen.setStrokeWidth(d(1));c.drawLine(0,h,w,h,pen);
            int n=Math.min(samples,72);if(n<2)return;float peak=series<2?100:1;
            for(float f:history[series])peak=Math.max(peak,f);
            pen.setColor(series<2?0xffba9bff:0xff59c9ad);pen.setStrokeWidth(d(2));
            float oldX=0,oldY=0;
            for(int i=0;i<n;i++){float x=w*(72-n+i)/71f,y=h-h*history[series][(samples-n+i)%72]/peak;
                if(i>0)c.drawLine(oldX,oldY,x,y,pen);oldX=x;oldY=y;}
        }
    }
    boolean wantsMetrics(){return monitor!=null || isShown()&&(metricPage(current)||current.equals("Desktop")||current.equals("Apps"));}
    void metrics(org.json.JSONObject data){
        if(!data.has("cpuTotal"))return;
        long total=data.optLong("cpuTotal"),idle=data.optLong("cpuIdle"),delta=total-previousTotal;
        String percent=previousTotal>0&&delta>0?(100*(delta-(idle-previousIdle))/delta)+"% busy":"Sampling";
        float busy=delta>0&&previousTotal>0?Math.max(0,Math.min(100,100f*(delta-idle+previousIdle)/delta)):0;
        previousTotal=total;previousIdle=idle;
        cpu=percent+"   ·   load "+data.optString("load");
        org.json.JSONObject m=data.optJSONObject("memory");
        if(m!=null)ram=(m.optLong("MemTotal")-m.optLong("MemAvailable"))/1024+" MiB used of "+m.optLong("MemTotal")/1024+" MiB   ·   swap "+m.optLong("SwapTotal")/1024+" MiB";
        disk=data.optString("disk");network=data.optString("net");
        cpu=data.optInt("cpuCount")+" CPUs   ·   "+cpu;
        memoryRows=data.optJSONArray("processes");cpuRows=data.optJSONArray("cpuProcesses");
        if(m!=null)ram+="   ·   "+m.optLong("MemAvailable")/1024+" MiB available";
        long now=SystemClock.elapsedRealtime(),n=data.optLong("netBytes"),b=data.optLong("diskBytes"),dt=Math.max(1,now-previousTime);
        int pos=samples%72;history[0][pos]=busy;
        history[1][pos]=m==null?0:100f*(m.optLong("MemTotal")-m.optLong("MemAvailable"))/Math.max(1,m.optLong("MemTotal"));
        history[2][pos]=netBytes<0?0:Math.max(0,n-netBytes)*1000f/dt;
        history[3][pos]=diskBytes<0?0:Math.max(0,b-diskBytes)*1000f/dt;
        float peak=1024;
        for(float rate:history[2])peak=Math.max(peak,rate);
        cmd.meters(netBytes<0?-1:100*history[2][pos]/peak,percent.equals("Sampling")?-1:busy,
                m==null?-1:history[1][pos],data.optInt("diskPercent",-1));
        previousTime=now;netBytes=n;diskBytes=b;samples++;
        network+=String.format(java.util.Locale.getDefault(),"   ·   %.1f KiB/s total",history[2][pos]/1024f);
        disk+=String.format(java.util.Locale.getDefault(),"   ·   %.1f KiB/s I/O",history[3][pos]/1024f);
        if(monitor!=null)refreshMonitor();
        if(chart!=null)chart.invalidate();tick();
    }
    private android.app.AlertDialog monitor;
    private LinearLayout processTable;
    private TextView monitorValue;
    private String monitorName;
    private org.json.JSONArray memoryRows,cpuRows;
    private void monitorRow(String name,String pid,String value,boolean heading){
        LinearLayout row=new LinearLayout(getContext());processTable.addView(row);
        int i=0;
        for(String cell:new String[]{name,pid,value}){
            TextView t=label(cell,heading?13:15);t.setSingleLine();t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            if(i>0)t.setGravity(Gravity.END);if(heading)t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setPadding(0,d(5),d(4),d(5));row.addView(t,new LinearLayout.LayoutParams(0,-2,new float[]{.49f,.2f,.31f}[i++]));
        }
    }
    private void refreshMonitor(){
        boolean memory=monitorName.equals("RAM"),processor=monitorName.equals("CPU");
        monitorValue.setText(memory?ram:processor?cpu:monitorName.equals("Disk")?disk:network);
        processTable.removeAllViews();
        if(!memory&&!processor)return;
        monitorRow("Process","PID",memory?"Memory":"CPU",true);
        org.json.JSONArray rows=memory?memoryRows:cpuRows;
        if(rows==null)return;
        for(int i=0;i<rows.length();i++){
            org.json.JSONArray row=rows.optJSONArray(i);if(row==null)continue;
            String value=String.format(java.util.Locale.getDefault(),memory?"%.1f MiB":"%.1f%%",
                    row.optDouble(2)/(memory?1024:1));
            monitorRow(row.optString(0),row.optString(1),value,false);
        }
    }
    private void openMonitor(String name){
        if(monitor!=null)monitor.dismiss();
        monitorName=name;
        LinearLayout box=column();box.setPadding(d(18),d(8),d(18),0);
        monitorValue=label("",16);box.addView(monitorValue);
        chart=new Chart(name.equals("RAM")?1:name.equals("Network")?2:name.equals("Disk")?3:0);
        box.addView(chart,new LinearLayout.LayoutParams(-1,d(48)));
        ScrollView scroll=new ScrollView(getContext());processTable=column();scroll.addView(processTable);
        box.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        monitor=new android.app.AlertDialog.Builder(getContext()).setTitle(name).setView(box)
                .setPositiveButton("Close",null).create();
        monitor.setOnDismissListener(dialog->{monitor=null;chart=null;});
        refreshMonitor();Glass.show(monitor);
        Window window=monitor.getWindow();
        if(window!=null){window.setDimAmount(.28f);window.setLayout((int)(getWidth()*.89f),(int)(getHeight()*.6f));}
    }
    private String reading(){
        switch(current){
            case "CPU":return cpu+"\n\nProcesses · PID · resident memory\n"+procs;
            case "RAM":return ram+"\n\nProcesses · PID · resident memory\n"+procs;
            case "Disk":return "/data    "+disk;
            case "Network":return "eth0    "+network;
            default:return "CPU   "+cpu+"\n\nMemory   "+ram+"\n\nDisk   "+disk+"\n\nNetwork   "+network+"\n\n"+procs;
        }
    }
    private float downX,downY;
    private long downAt;
    WorkspaceView(Context c, FrameLayout stage, Commands cmd){
        super(c);this.cmd=cmd;this.stage=stage;setOrientation(VERTICAL);setBackgroundColor(0xff100f19);
        setOnApplyWindowInsetsListener((v,i)->{setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
            i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i.consumeSystemWindowInsets();});
        navigation=new LinearLayout(c);addView(navigation);
        for(String name:new String[]{"Home","Desktop","Full screen"}){
            TextView t=button(name,()->{if(name.equals("Full screen"))cmd.fullscreen();else cmd.visit(name);});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,d(44),1);lp.setMargins(d(3),d(4),d(3),d(4));navigation.addView(t,lp);
        }
        addView(stage,new LinearLayout.LayoutParams(-1,0,1));
        sheet=new ScrollView(c);sheet.setFillViewport(true);sheet.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff372e49,0xff1a2035,0xff101523}));
        panel=column();panel.setPadding(d(18),d(12),d(18),d(18));sheet.addView(panel);stage.addView(sheet);
        metric=label("",15);reportBody=label("",14);reportBody.setTypeface(Typeface.MONOSPACE);reportBody.setTextIsSelectable(true);
        carousel=new HorizontalScrollView(c);carousel.setFillViewport(true);carousel.setBackgroundColor(0xed171723);
        stage.addView(carousel);carousel.setVisibility(GONE);
        copyBar=button("Copy diagnostics",cmd::copy);addView(copyBar,new LinearLayout.LayoutParams(-1,d(44)));copyBar.setVisibility(GONE);
        FrameLayout grip=new FrameLayout(c);grip.setContentDescription("Applications and recent windows");
        addView(grip,new LinearLayout.LayoutParams(-1,d(32)));View line=new View(c);line.setBackground(surface(0xffeeeeff,4));
        grip.addView(line,new FrameLayout.LayoutParams(d(80),d(4),Gravity.CENTER));
        grip.setOnClickListener(v->cmd.visit("Apps"));
        grip.setOnTouchListener((v,e)->{
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:downX=e.getRawX();downY=e.getRawY();downAt=e.getEventTime();return true;
                case MotionEvent.ACTION_UP:
                    float dx=e.getRawX()-downX,dy=e.getRawY()-downY;
                    if(Math.abs(dx)>d(35)&&Math.abs(dx)>Math.abs(dy)){cycle(dx<0?1:-1);return true;}
                    if(dy < -d(16)){
                        if(e.getEventTime()-downAt>=420)recents();else cmd.visit("Apps");
                    }else if(Math.abs(dy)<d(8)&&Math.abs(dx)<d(8))v.performClick();
                    return true;
                default:return true;
            }
        });
    }
    private int d(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable surface(int color,int r){GradientDrawable g=new GradientDrawable();if(r<=4)g.setColor(color);
        else{g.setOrientation(GradientDrawable.Orientation.TL_BR);g.setColors(new int[]{0xbb494159,color&0xbfffffff,0xc41c2134});g.setStroke(d(1),0x637b709b);}g.setCornerRadius(d(r));return g;}
    private LinearLayout column(){LinearLayout box=new LinearLayout(getContext());box.setOrientation(VERTICAL);return box;}
    private TextView label(String name,int size){TextView t=new TextView(getContext());t.setText(name);t.setTextSize(size);t.setTextColor(0xffeeeafa);return t;}
    private TextView button(String name,Runnable action){TextView t=label(name,15);t.setGravity(Gravity.CENTER);t.setBackground(surface(0xff302a42,18));t.setOnClickListener(v->action.run());return t;}
    private void action(LinearLayout box,String name,Runnable run){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,d(46));lp.topMargin=d(6);box.addView(button(name,run),lp);}
    private LinearLayout card(String title){LinearLayout b=column();b.setPadding(d(16),d(12),d(16),d(14));b.setBackground(surface(0xff232333,22));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=d(12);panel.addView(b,lp);
        TextView t=label(title,20);t.setPadding(0,0,0,d(8));b.addView(t);return b;}
    private void brand(LinearLayout box){
        ImageView logo=new ImageView(getContext());logo.setImageDrawable(getContext().getApplicationInfo().loadIcon(getContext().getPackageManager()));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(d(82),d(82));lp.gravity=Gravity.CENTER;lp.topMargin=d(12);box.addView(logo,lp);
        for(String s:new String[]{"Borzux OS","Beyond the Kernel"}){TextView t=label(s,s.equals("Borzux OS")?28:16);t.setGravity(Gravity.CENTER);box.addView(t);}
    }
    private void remember(){
        if(!recent.containsKey(current)||carousel.getVisibility()==VISIBLE||stage.getWidth()==0||stage.getHeight()==0)return;
        // A small snapshot keeps the preview soft while limiting memory per window.
        Bitmap b=Bitmap.createBitmap(72,Math.max(1,Math.min(180,72*stage.getHeight()/stage.getWidth())),Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(b);canvas.scale((float)b.getWidth()/stage.getWidth(),(float)b.getHeight()/stage.getHeight());
        stage.draw(canvas);recent.put(current,b);
    }
    void enter(String name,boolean overlay){
        cmd.finishSelection();remember();chart=null;current=name;copyBar.setVisibility(name.equals("System")?VISIBLE:GONE);
        if(!name.equals("Home")&&!name.equals("Desktop")&&!name.equals("Apps")&&!recent.containsKey(name))recent.put(name,null);
        carousel.setVisibility(GONE);sheet.setVisibility(overlay?VISIBLE:GONE);if(overlay){sheet.bringToFront();panel.removeAllViews();sheet.scrollTo(0,0);}
    }
    String current(){return current;}
    void track(String name){if(!recent.containsKey(name))recent.put(name,null);}
    void forget(String name){recent.remove(name);}
    void clearWindows(){cmd.meters(-1,-1,-1,-1);samples=0;netBytes=diskBytes=-1;for(float[] row:history)java.util.Arrays.fill(row,0);previousTotal=previousIdle=0;cpu=ram=disk=network="Offline";procs="";recent.clear();carousel.setVisibility(GONE);}
    boolean closeRecents(){if(carousel.getVisibility()!=VISIBLE)return false;carousel.setVisibility(GONE);return true;}
    private void cycle(int dir){
        ArrayList<String> order=new ArrayList<>(recent.keySet());if(order.isEmpty())return;
        int i=order.indexOf(current);
        cmd.visit(order.get(i<0?(dir>0?0:order.size()-1):Math.floorMod(i+dir,order.size())));
    }
    private void recents(){
        cmd.finishSelection();remember();carousel.removeAllViews();LinearLayout cards=new LinearLayout(getContext());cards.setGravity(Gravity.CENTER);
        if(recent.isEmpty())cards.addView(label("No open windows",18));
        for(String name:recent.keySet()){
            LinearLayout card=column();card.setPadding(d(10),d(16),d(10),d(16));cards.addView(card,new LinearLayout.LayoutParams(Math.max(d(160),stage.getWidth()*2/3),-2));
            card.addView(label(name,19));ImageView preview=new ImageView(getContext());preview.setBackground(surface(0xff252637,20));preview.setClipToOutline(true);
            preview.setScaleType(ImageView.ScaleType.FIT_CENTER);preview.setImageBitmap(recent.get(name));card.addView(preview,new LinearLayout.LayoutParams(-1,Math.max(d(90),stage.getHeight()/2)));
            card.setOnClickListener(v->cmd.visit(name));card.setContentDescription("Return to "+name);
        }
        LinearLayout outer=column();outer.setGravity(Gravity.CENTER);
        outer.addView(cards);
        TextView clear=button("Clear history",()->{recent.clear();carousel.setVisibility(GONE);cmd.visit("Desktop");});
        outer.addView(clear,new LinearLayout.LayoutParams(d(130),d(44)));
        carousel.addView(outer);carousel.setVisibility(VISIBLE);carousel.bringToFront();
    }
    void settingsForm(ScrollView form,Runnable apply){
        enter("Settings",true);LinearLayout b=card("Machine settings");
        View controls=form.getChildAt(0);form.removeView(controls);b.addView(controls);
        action(b,"Apply",apply);
    }
    void showRunningSettings(String config){
        enter("Settings",true);LinearLayout b=card("Machine settings");b.addView(label(config,17));
        b.addView(label("Shut down Debian to change machine resources.",15));action(b,"Clean shutdown Linux",cmd::shutdown);
    }
    void quickMenu(boolean full,boolean running,Runnable power,Runnable tools){
        enter("Controls",true);TextClock clock=new TextClock(getContext());
        clock.setFormat24Hour("HH:mm   EEE, MMM d");clock.setFormat12Hour("h:mm   EEE, MMM d");clock.setTextSize(25);clock.setTextColor(-1);panel.addView(clock);
        panel.addView(label(cmd.summary(),15));LinearLayout b=card("Quick settings");
        tiles(b,new String[]{"Wallpaper",full?"Exit full screen":"Full screen"},new Runnable[]{cmd::wallpaper,cmd::fullscreen});
        tiles(b,new String[]{"Network","CPU","RAM","Disk"},new Runnable[]{()->cmd.visit("Network"),()->cmd.visit("CPU"),()->cmd.visit("RAM"),()->cmd.visit("Disk")});
        tiles(b,new String[]{"System","Settings","Docs"},new Runnable[]{()->cmd.visit("System"),()->cmd.visit("Settings"),()->cmd.visit("Docs")});
        if(running)tiles(b,new String[]{"Terminal tools","Power"},new Runnable[]{tools,power});
    }
    private void tiles(LinearLayout b,String[] labels,Runnable[] actions){
        LinearLayout row=new LinearLayout(getContext());b.addView(row);
        for(int i=0;i<labels.length;i++){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,d(60),1);
            lp.setMargins(d(2),d(4),d(2),0);row.addView(button(labels[i],actions[i]),lp);}
    }
    private void guide(String title,String body){TextView text=label(body,16);text.setLineSpacing(d(3),1f);card(title).addView(text);}
    private void overview(){LinearLayout s=card("Session");s.addView(label(cmd.summary(),16));}
    void display(String name,boolean running){
        if(metricPage(name)&&!name.equals("System")){openMonitor(name);return;}
        enter(name,true);
        // Detach reusable live labels from the old card before rendering a new page.
        detach(metric);detach(reportBody);
        if(name.equals("Home")){
            brand(panel);LinearLayout machine=card("Memory & performance");machine.addView(metric);metric.setText(cmd.summary());
            action(machine,"Machine settings",()->cmd.visit("Settings"));
            LinearLayout session=card("Debian session");
            action(session,running?"Return to desktop":"Boot Linux desktop",()->{if(running)cmd.visit("Desktop");else cmd.bootGuest();});
            if(running)action(session,"Clean shutdown Linux",cmd::shutdown);
            LinearLayout tools=card("Applications & diagnostics");action(tools,"App catalog",()->cmd.visit("Apps"));action(tools,"System overview",()->cmd.visit("System"));
            LinearLayout identity=card("Appearance & identity");action(identity,"Wallpaper",cmd::wallpaper);action(identity,"About Borzux OS",()->cmd.visit("About"));
        }else if(name.equals("About")){
            brand(panel);LinearLayout b=card("About Borzux OS");((TextView)b.getChildAt(0)).setGravity(Gravity.CENTER);
            for(String s:new String[]{cmd.version(),"Debian ARM64","In loving memory of my brother.","Created by Madshei","Powered by Unkernel"}){
                TextView t=label(s,16);t.setGravity(Gravity.CENTER);t.setPadding(0,d(6),0,d(6));b.addView(t);}
            action(b,"Close",()->cmd.visit("Home"));
        }else if(name.equals("Docs")){
            guide("Start a session","Open Home to choose the machine settings, then boot Debian. The console shows startup progress. If your Linux account has a password, enter it at the login prompt. Classic console lets you continue in the shell.");
            guide("Desktop and windows","Tap a folder to see related apps. Swipe up from the bottom handle to browse all apps. Swipe up slowly for recent windows, or swipe sideways along the handle to switch between them. Tap the exposed wallpaper to close the app drawer.");
            guide("Find and install apps","Search by app name or use Installed and Available. Select an available app to review its Debian package and confirm installation. Keep guest networking enabled for downloads. If prompted, use your Debian account password.");
            guide("Terminal and clipboard","Tap the terminal to type. Hold a word and drag the selection handles, then choose Copy. Paste inserts clipboard text at the cursor. In Nano, Ctrl+O followed by Enter saves the file and Ctrl+X exits.");
            guide("CPU, memory and disk","Tap an indicator for a detailed reading. CPU shows busy time, memory shows the share in use, and disk shows how full /data is. Network activity is relative to recent traffic. Machine settings apply on the next boot.");
            guide("Files and clean shutdown","Keep work in your Linux home directory. Run df -h /data to check available space. Save your documents before choosing Clean shutdown Linux from Home. Wait for Powered off before closing the app.");
            guide("Troubleshooting","If a package download stalls, check Network and the install status. For a boot or display problem, open System and tap Copy diagnostics. Include what you tapped, what appeared and the time of the problem with the report.");
        }else if(name.equals("Install")){
            LinearLayout b=card("Downloads & installations");
            LinearLayout row=new LinearLayout(getContext());row.setGravity(Gravity.CENTER_VERTICAL);b.addView(row);
            ImageView icon=new ImageView(getContext());icon.setImageResource(R.drawable.bx_apps);row.addView(icon,new LinearLayout.LayoutParams(d(48),d(48)));
            LinearLayout labels=column();labels.setPadding(d(14),0,0,0);row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
            installTitle=label(packageName,22);labels.addView(installTitle);labels.addView(metric);
            installPercent=label("",30);row.addView(installPercent);
            installProgress=new ProgressBar(getContext(),null,android.R.attr.progressBarStyleHorizontal);
            LinearLayout.LayoutParams track=new LinearLayout.LayoutParams(-1,d(6));track.topMargin=d(16);b.addView(installProgress,track);
            installDetails=label("",13);installDetails.setTypeface(Typeface.MONOSPACE);installDetails.setTextIsSelectable(true);installDetails.setVisibility(GONE);
            action(b,"Technical details",()->installDetails.setVisibility(installDetails.getVisibility()==VISIBLE?GONE:VISIBLE));b.addView(installDetails);
            queueBox=card("Waiting for review");queueLabel=label("",15);queueBox.addView(queueLabel);
            action(queueBox,"Review next package",cmd::nextReview);
            historyBox=card("Transaction history");refreshInstall();renderHistory();
        }else{
            overview();LinearLayout resources=card(name.equals("System")?"Guest resources":name);
            chart=new Chart(name.equals("RAM")?1:name.equals("Network")?2:name.equals("Disk")?3:0);
            resources.addView(chart,new LinearLayout.LayoutParams(-1,d(54)));resources.addView(metric);metric.setText(reading());
            if(name.equals("System")){LinearLayout b=card("Boot & diagnostics");b.addView(reportBody);reportBody.setText(cmd.report());}
        }
    }
    private static void detach(View v){if(v.getParent() instanceof ViewGroup)((ViewGroup)v.getParent()).removeView(v);}
    private ProgressBar installProgress;
    private TextView installDetails,installTitle,installPercent;
    private LinearLayout historyBox,queueBox;
    private TextView queueLabel;
    private String packageName="Debian packages",packageLog="",packagePhase="",packageDetail="",install="No package operation";
    private int packagePercent=-1;
    private org.json.JSONArray historyItems=new org.json.JSONArray();
    void installName(String name){packageName=name;packageLog="";packageDetail="";packagePercent=-1;packagePhase="";}
    void installStatus(String message){install=message;if(current.equals("Install"))refreshInstall();}
    void transactions(org.json.JSONArray records){
        if(records==null)return;
        historyItems=records;
        org.json.JSONObject latest=records.optJSONObject(0);
        if(latest!=null && !install.equals("Checking Debian package lists")){
            packagePhase=latest.optString("phase");packageLog=latest.optString("log");
            packagePercent=latest.optInt("percent",-1);
            if(packagePhase.equals("Completed"))packagePercent=100;
            if(packagePhase.equals("Failed"))packagePercent=-1;
            packageName=latest.optString("package");
            packageDetail=latest.optString("detail","");
            if(latest.has("totalBytes")){
                String bytes=android.text.format.Formatter.formatFileSize(getContext(),latest.optLong("completedBytes"))+" / "+
                        android.text.format.Formatter.formatFileSize(getContext(),latest.optLong("totalBytes"))+" in completed archives";
                if(packagePhase.equals("Downloading") && latest.optLong("averageBps")>0)
                    bytes+="   ·   "+android.text.format.Formatter.formatFileSize(getContext(),latest.optLong("averageBps"))+"/s average";
                packageDetail=bytes+(packageDetail.isEmpty()?"":"\n"+packageDetail);
            }
        }
        if(current.equals("Install")){refreshInstall();renderHistory();}
    }
    private void renderHistory(){
        if(historyBox==null)return;
        String queue=cmd.queue();queueLabel.setText(queue);queueBox.setVisibility(queue.isEmpty()?GONE:VISIBLE);
        while(historyBox.getChildCount()>1)historyBox.removeViewAt(1);
        for(int i=0;i<historyItems.length();i++){
            org.json.JSONObject t=historyItems.optJSONObject(i);if(t==null)continue;
            TextView item=label(t.optString("package")+"   ·   "+t.optString("phase"),15);
            item.setPadding(0,d(6),0,d(6));historyBox.addView(item);
            String error=t.optString("error");if(!error.isEmpty()){
                historyBox.addView(label(error,13));
                String pkg=t.optString("package");
                action(historyBox,"Review retry",()->cmd.recover(pkg,false));
                action(historyBox,"Repair configuration…",()->Glass.show(new android.app.AlertDialog.Builder(getContext())
                    .setTitle("Repair Debian packages?").setMessage("Configure all unpacked packages, then check dependencies and audit the package database.")
                    .setPositiveButton("Authorize repair",(dialog,which)->cmd.recover(pkg,true)).setNegativeButton("Cancel",null)));
            }
        }
        if(historyItems.length()==0)historyBox.addView(label("No recorded transactions",15));
    }
    private void refreshInstall(){
        if(installTitle==null)return;
        String phase=packagePhase.isEmpty()?install:packagePhase;
        int color=phase.equals("Completed")?0xff38d9a9:phase.equals("Failed")?0xffff7979:
                phase.equals("Downloading")?0xffffad66:phase.equals("Installing")?0xff4ccbff:0xffb48cff;
        installTitle.setText(packageName);metric.setText(packageDetail.isEmpty()?phase:phase+"\n"+packageDetail);
        installPercent.setText(packagePercent<0?"":packagePercent+"%");installPercent.setTextColor(color);
        installDetails.setText(packageLog);
        installProgress.setVisibility(phase.equals("No package operation")||phase.equals("Failed")?GONE:VISIBLE);
        installProgress.setIndeterminate(packagePercent<0);
        android.content.res.ColorStateList tint=android.content.res.ColorStateList.valueOf(color);
        installProgress.setIndeterminateTintList(tint);installProgress.setProgressTintList(tint);
        if(packagePercent>=0)installProgress.setProgress(packagePercent,true);
    }
    void tick(){if(sheet.getVisibility()!=VISIBLE)return;if(metricPage(current)){metric.setText(reading());if(current.equals("System"))reportBody.setText(cmd.report());}else if(current.equals("Home"))metric.setText(cmd.summary());}
}
