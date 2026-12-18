package dev.borzux.lab;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Debug;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import com.caoccao.javet.enums.V8AwaitMode;
import com.caoccao.javet.interop.NodeRuntime;
import dev.borzux.engine.AndroidEngineGate;
import com.caoccao.javet.interop.V8Host;
import java.io.*;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONObject;

/** Native terminal host only. No Linux display, desktop or application drawer. */
public final class MainActivity extends Activity {
    private final ArrayBlockingQueue<String> input=new ArrayBlockingQueue<>(512);
    private final ArrayBlockingQueue<String[]> login=new ArrayBlockingQueue<>(16);
    private final AtomicBoolean painting=new AtomicBoolean(),powerRequested=new AtomicBoolean();
    private final ArrayBlockingQueue<String> terminalReplies=new ArrayBlockingQueue<>(64);
    private volatile boolean stopping,syncRequested,shellReady,atPrompt;
    private Thread worker;
    private NativeTerminal terminal;
    private TextView status,usage;
    private Button start,stop,resources,distrosButton;
    private JSONObject catalog;
    private String importing;
    private boolean importingBusy;
    private LinearLayout home,library,transferPanel;
    private ProgressBar transferProgress;
    private TextView transferText,transferPercent,transferMetrics;
    private Button transferPause,transferCancel,transferDismiss;
    private LinearLayout transferActions;
    private final java.util.Map<String,LinearLayout> distroCards=new java.util.HashMap<>();
    private String transferId="",transferMessage="";
    private int transferValue;
    private boolean transferFinished;
    private volatile boolean pauseDownload,cancelDownload;
    private volatile java.net.HttpURLConnection activeDownload;
    private boolean libraryOpen;
    private AlertDialog loginDialog;
    private final Integer[] sizes={256,384,512,768,1024,1536,2048},cpus={1,2,4,6,8},disks={4,8,16};
    private int memory=512,cpuCount=1,diskGiB=4,columns,rows;
    private boolean online;
    private int jitCost=0;
    private boolean instructionProfile=false;
    private String distro="";
    private static final String[] DISTROS={"debian","alpine","kali","ubuntu","archlinux","fedora","void"};
    private static final int[] DISTRO_ICONS={R.drawable.distro_debian,R.drawable.distro_alpinelinux,R.drawable.distro_kalilinux,R.drawable.distro_ubuntu,R.drawable.distro_archlinux,R.drawable.distro_fedora,R.drawable.distro_void};
    private static final int[] DISTRO_COLORS={0xffe64c78,0xff79c9f0,0xff76b6f9,0xffe95420,0xff1793d1,0xff51a2da,0xff478061};
    private static final String[] DISTRO_PM={"APT","APK","APT","APT","Pacman","DNF","XBPS"};
    private static final String[] DISTRO_LABELS={"Debian","Alpine Linux","Kali Linux","Ubuntu","Arch Linux Minimal","Fedora Minimal","Void Linux"};
    private File image(String id){return new File(getNoBackupFilesDir(),id.equals("debian")?"data.ext4":"data-"+id+".ext4");}
    private volatile String report="Not booted",phase="Idle";
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private File image(){return image(distro);}
    private TextView text(String value,int size){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(0xffe6f4ff);return t;}
    private Button button(LinearLayout row,String title,Runnable run){
        Button b=new Button(this);styleButton(b,title);b.setOnClickListener(v->run.run());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(44),1);lp.setMargins(dp(4),dp(3),dp(4),dp(3));row.addView(b,lp);return b;
    }
    private void type(String s){
        if(!shellReady||worker==null||stopping)return;
        if(!input.offer(s))Toast.makeText(this,"Input queue full",Toast.LENGTH_SHORT).show();
        else atPrompt=false;
    }
    private void terminalReply(String s){if(worker!=null&&!stopping)terminalReplies.offer(s);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        try(InputStream in=getAssets().open("distro-catalog.json")){ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] buffer=new byte[4096];int n;while((n=in.read(buffer))!=-1){if(bytes.size()+n>65536)throw new IOException("Catalog too large");bytes.write(buffer,0,n);}catalog=new JSONObject(new String(bytes.toByteArray(),java.nio.charset.StandardCharsets.UTF_8));}catch(Exception e){catalog=new JSONObject();}
        if(state!=null)importing=state.getString("importing");
        android.content.SharedPreferences pref=getPreferences(MODE_PRIVATE);
        int i=pref.getInt("ramIndex",2);memory=sizes[i>=0&&i<sizes.length?i:2];
        int preferred=pref.getInt("cpus",1);
        for(int n:cpus)if(n==preferred&&n<=Runtime.getRuntime().availableProcessors())cpuCount=n;
        diskGiB=pref.getInt("diskGiB",4);if(!java.util.Arrays.asList(disks).contains(diskGiB))diskGiB=4;
        online=pref.getBoolean("directNetwork",true);
        String saved=pref.getString("distro","");distro=installed(saved)?saved:firstInstalled();
        LinearLayout root=new LinearLayout(this);home=root;root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(0xff000000);
        LinearLayout brand=new LinearLayout(this);brand.setGravity(Gravity.CENTER_VERTICAL);brand.setPadding(dp(14),dp(12),dp(14),dp(8));root.addView(brand);
        ImageView mark=new ImageView(this);mark.setImageResource(R.drawable.borzux_logo);mark.setScaleType(ImageView.ScaleType.FIT_CENTER);brand.addView(mark,new LinearLayout.LayoutParams(dp(38),dp(38)));
        TextView heading=text("Borzux HyperEngine",20);heading.setTypeface(Typeface.DEFAULT,Typeface.BOLD);heading.setPadding(dp(10),0,0,0);brand.addView(heading);
        LinearLayout controls=new LinearLayout(this);root.addView(controls);
        LinearLayout distroControls=new LinearLayout(this);root.addView(distroControls);distrosButton=button(distroControls,"Distributions",this::distributions);
        start=button(controls,"Boot",this::boot);stop=button(controls,"Power",this::power);
        resources=button(controls,"Settings",this::settings);button(controls,"Diag",this::diagnostics);
        status=text(distro.isEmpty()?"Install a distribution to begin":"Ready to boot "+distro,14);root.addView(status);
        usage=text("",12);root.addView(usage);
        terminal=new NativeTerminal(this,this::type,this::terminalReply);
        root.addView(terminal,new LinearLayout.LayoutParams(-1,0,1));
        String[][] labels={{"ESC","/","-","HOME","↑","END","PGUP"},{"TAB","CTRL","ALT","←","↓","→","PGDN"}};
        String[][] codes={{"\033","/","-","\033[H","\033[A","\033[F","\033[5~"},{"\t","","","\033[D","\033[B","\033[C","\033[6~"}};
        TextView[] mods=new TextView[2];
        for(int r=0;r<labels.length;r++){
            LinearLayout row=new LinearLayout(this);root.addView(row,new LinearLayout.LayoutParams(-1,dp(38)));
            for(int c=0;c<labels[r].length;c++){
                String label=labels[r][c],code=codes[r][c];TextView key=text(label,13);
                key.setGravity(Gravity.CENTER);key.setFocusable(false);
                if(label.equals("CTRL")||label.equals("ALT")){
                    boolean ctrl=label.equals("CTRL");mods[ctrl?0:1]=key;key.setOnClickListener(v->terminal.modifier(ctrl));
                }else key.setOnClickListener(v->terminal.extra(code));
                row.addView(key,new LinearLayout.LayoutParams(0,-1,1));
            }
        }
        terminal.modifierChanged=()->{mods[0].setTextColor(terminal.ctrl()?0xff74ded6:0xffe6f4ff);mods[1].setTextColor(terminal.alt()?0xff74ded6:0xffe6f4ff);};
        setContentView(root);controls(false);summary();
        if(distro.isEmpty())distributions();
    }
    private void controls(boolean running){
        start.setEnabled(!running&&!importingBusy&&installed(distro));start.setVisibility(distro.isEmpty()?View.GONE:View.VISIBLE);distrosButton.setEnabled(!running);resources.setEnabled(!running&&!importingBusy&&installed(distro));stop.setEnabled(running);terminal.setEnabled(running);
    }
    private void summary(){
        if(distro.isEmpty()){usage.setText("No distribution installed");return;}
        if(image().exists())diskGiB=(int)(image().length()>>30);
        usage.setText(distro+" / "+cpuCount+" CPU / "+memory+" MiB / "+diskGiB+" GiB / "+(online?"Online":"Offline"));
    }
    private Spinner pick(LinearLayout panel,String label,Integer[] choices,int value){
        panel.addView(text(label,14));Spinner s=new Spinner(this);
        s.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,choices));
        s.setSelection(Math.max(0,java.util.Arrays.asList(choices).indexOf(value)));panel.addView(s);return s;
    }
    private void settings(){
        if(worker!=null||importingBusy||!installed(distro))return;
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(16),dp(8),dp(16),dp(8));
        panel.addView(text("Machine · "+label(distro),16));
        int max=Runtime.getRuntime().availableProcessors(),count=1;while(count<cpus.length&&cpus[count]<=max)count++;
        Spinner c=pick(panel,"Virtual CPUs",java.util.Arrays.copyOf(cpus,count),cpuCount);
        Spinner m=pick(panel,"Memory (MiB)",sizes,memory);
        Spinner d=pick(panel,"Data disk (GiB; existing disks preserved)",disks,diskGiB);
        d.setEnabled(!image().exists());
        Switch net=new Switch(this);net.setText("Direct network (including reachable LAN)");net.setChecked(online);panel.addView(net);
        panel.addView(text("Experimental JIT cost (UP only; resets on app restart)",14));
        Spinner cost=new Spinner(this);cost.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Auto","Normal cost (1)","High cost (2)"}));cost.setSelection(jitCost);panel.addView(cost);
        Switch profile=new Switch(this);profile.setText("Guest instruction profiling (experimental)");profile.setChecked(instructionProfile);panel.addView(profile);
        ScrollView settingsScroll=new ScrollView(this);settingsScroll.addView(panel);
        new AlertDialog.Builder(this).setTitle("Machine settings").setView(settingsScroll).setNegativeButton("Cancel",null).setPositiveButton("Save",(dlg,w)->{
            cpuCount=(Integer)c.getSelectedItem();memory=(Integer)m.getSelectedItem();if(!image().exists())diskGiB=(Integer)d.getSelectedItem();online=net.isChecked();jitCost=cpuCount==1?cost.getSelectedItemPosition():0;instructionProfile=profile.isChecked();
            getPreferences(MODE_PRIVATE).edit().putInt("cpus",cpuCount).putInt("ramIndex",java.util.Arrays.asList(sizes).indexOf(memory)).putInt("diskGiB",diskGiB).putBoolean("directNetwork",online).putString("distro",distro).apply();summary();status.setText("Ready to boot "+distro);
        }).show();
    }
    private boolean installed(String id){JSONObject e=catalog==null?null:catalog.optJSONObject(id);return e!=null&&rootfs(id).isFile()&&rootfs(id).length()==e.optLong("bytes");}
    private String firstInstalled(){for(String id:DISTROS)if(installed(id))return id;return "";}
    private String label(String id){int i=java.util.Arrays.asList(DISTROS).indexOf(id);return i<0?"No distribution":DISTRO_LABELS[i];}
    private File rootfs(String id){return new File(getNoBackupFilesDir(),id+".erofs");}
    private JSONObject entry(String id)throws IOException{
        JSONObject e=catalog.optJSONObject(id);if(e==null)throw new IOException("Missing image catalog");return e;
    }
    private void verifyImage(File f,String id)throws Exception{
        JSONObject e=entry(id);
        if(f.length()!=e.getLong("bytes"))throw new IOException("Image size mismatch; import the current distribution");
        java.security.MessageDigest md=java.security.MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(f)){byte[] b=new byte[131072];int n;while((n=in.read(b))!=-1)md.update(b,0,n);}
        if(!hex(md.digest()).equals(e.getString("sha256")))throw new IOException("Image checksum mismatch; import the current distribution");
    }
    private static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte v:b)s.append(String.format(java.util.Locale.ROOT,"%02x",v&255));return s.toString();}
    private android.graphics.drawable.GradientDrawable surface(int color,int radius){
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(color);bg.setCornerRadius(dp(radius));return bg;
    }
    private android.graphics.drawable.GradientDrawable glass(int accent){
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR,new int[]{0xff18232e,0xff0c1118});bg.setCornerRadius(dp(18));bg.setStroke(dp(1),(accent&0x00ffffff)|0x44000000);return bg;
    }
    private void styleButton(Button b,String title){
        b.setText(title);b.setAllCaps(false);b.setTextSize(13);b.setTextColor(0xffd5efff);b.setMinHeight(0);b.setMinimumHeight(0);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(9),0,dp(9),0);
        android.graphics.drawable.StateListDrawable bg=new android.graphics.drawable.StateListDrawable();
        bg.addState(new int[]{-android.R.attr.state_enabled},surface(0xff15191e,12));
        bg.addState(new int[]{android.R.attr.state_focused},surface(0xff295b79,12));
        bg.addState(new int[]{android.R.attr.state_pressed},surface(0xff295b79,12));
        bg.addState(new int[]{},glass(0xff6694b6));b.setBackground(bg);
    }
    private Button compact(LinearLayout row,String label,Runnable action){
        Button b=new Button(this);styleButton(b,label);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(44));lp.setMargins(dp(4),dp(2),dp(4),dp(2));row.addView(b,lp);b.setOnClickListener(v->action.run());return b;
    }
    private void returnHome(){if(libraryOpen){setContentView(home);libraryOpen=false;controls(worker!=null);}}
    private void closeLibrary(){if(firstInstalled().isEmpty()){if(!importingBusy)finish();return;}returnHome();}
    private void distributions(){
        if(worker!=null)return;
        if(libraryOpen)return;
        libraryOpen=true;
        library=new LinearLayout(this);library.setOrientation(LinearLayout.VERTICAL);library.setBackgroundColor(0xff000000);library.setPadding(dp(18),dp(16),dp(18),dp(14));
        LinearLayout identity=new LinearLayout(this);identity.setGravity(Gravity.CENTER_VERTICAL);library.addView(identity);
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.borzux_logo);logo.setScaleType(ImageView.ScaleType.FIT_CENTER);identity.addView(logo,new LinearLayout.LayoutParams(dp(32),dp(32)));
        TextView wordmark=text("BORZUX  /  HYPERENGINE",11);wordmark.setLetterSpacing(0.13f);wordmark.setTextColor(0xff8ea8bf);wordmark.setPadding(dp(9),0,0,0);identity.addView(wordmark);
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);library.addView(top);
        if(!firstInstalled().isEmpty())compact(top,"‹",this::closeLibrary);
        TextView title=text("Distributions",28);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);top.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView sub=text(firstInstalled().isEmpty()?"Install your first Linux environment":"Manage and launch Linux environments",13);sub.setTextColor(0xff91a4b8);sub.setPadding(0,dp(3),0,dp(10));library.addView(sub);
        ScrollView scroll=new ScrollView(this);library.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);scroll.addView(list);distroCards.clear();transferPanel=null;
        for(int i=0;i<DISTROS.length;i++){
            String id=DISTROS[i];JSONObject e=catalog.optJSONObject(id);if(e==null)continue;
            LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setBackground(glass(DISTRO_COLORS[i]));
            LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.setMargins(0,dp(8),0,0);list.addView(card,rp);distroCards.put(id,card);
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(12),dp(12),dp(8),dp(12));card.addView(row);
            ImageView icon=new ImageView(this);icon.setImageResource(DISTRO_ICONS[i]);icon.setScaleType(ImageView.ScaleType.FIT_CENTER);icon.setPadding(dp(7),dp(7),dp(7),dp(7));icon.setBackground(surface(0xff202c38,14));LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(dp(50),dp(50));ip.setMargins(0,0,dp(12),0);row.addView(icon,ip);
            LinearLayout details=new LinearLayout(this);details.setOrientation(LinearLayout.VERTICAL);row.addView(details,new LinearLayout.LayoutParams(0,-2,1));
            TextView name=text(DISTRO_LABELS[i],17);name.setTypeface(Typeface.DEFAULT,Typeface.BOLD);details.addView(name);
            TextView meta=text(String.format(java.util.Locale.ROOT,"ARM64 · %s · %.2f MB",DISTRO_PM[i],e.optLong("downloadBytes")/1000000.0),12);meta.setTextColor(0xff95adc1);details.addView(meta);
            TextView diskSize=text(String.format(java.util.Locale.ROOT,"%.2f MB on disk",e.optLong("bytes")/1000000.0),11);diskSize.setTextColor(0xffa3b6c8);details.addView(diskSize);
            boolean present=installed(id);
            Button action=compact(row,present?"Boot":"Download",()->{if(importingBusy)return;if(present){selectDistro(id);returnHome();terminal.post(this::boot);}else downloadImage(id);});
            action.setContentDescription(present?"Boot "+DISTRO_LABELS[i]:"Download "+DISTRO_LABELS[i]);action.setTextColor(DISTRO_COLORS[i]);
            if(present){TextView state=text(id.equals(distro)?"Installed · selected":"Installed",11);state.setTextColor(0xff74ded6);details.addView(state);compact(row,"Select",()->{if(!importingBusy){selectDistro(id);returnHome();}});}
            row.setOnLongClickListener(v->{if(!importingBusy)chooseImage(id);return true;});
        }
        compact(library,"Import local image",()->{if(!importingBusy)new AlertDialog.Builder(this).setTitle("Import distribution").setItems(DISTRO_LABELS,(d,i)->chooseImage(DISTROS[i])).show();});
        setContentView(library);
        if(!transferId.isEmpty()&&!transferMessage.isEmpty())renderTransfer();
    }
    private void renderTransfer(){
        if(!libraryOpen)return;
        LinearLayout card=distroCards.get(transferId);
        if(card==null)return;
        if(transferPanel==null||transferPanel.getParent()!=card){
            if(transferPanel!=null&&transferPanel.getParent() instanceof android.view.ViewGroup)((android.view.ViewGroup)transferPanel.getParent()).removeView(transferPanel);
            transferPanel=new LinearLayout(this);transferPanel.setOrientation(LinearLayout.VERTICAL);transferPanel.setPadding(dp(12),dp(10),dp(12),dp(12));
            LinearLayout.LayoutParams panelParams=new LinearLayout.LayoutParams(-1,-2);panelParams.setMargins(dp(10),0,dp(10),dp(10));card.addView(transferPanel,panelParams);
            int index=java.util.Arrays.asList(DISTROS).indexOf(transferId);int accent=index<0?0xff83d7f0:DISTRO_COLORS[index];
            transferPanel.setBackground(glass(accent));
            LinearLayout titleRow=new LinearLayout(this);titleRow.setGravity(Gravity.CENTER_VERTICAL);transferPanel.addView(titleRow);
            transferText=text("",13);transferText.setTypeface(Typeface.DEFAULT,Typeface.BOLD);titleRow.addView(transferText,new LinearLayout.LayoutParams(0,-2,1));
            transferPercent=text("",23);transferPercent.setTypeface(Typeface.DEFAULT,Typeface.BOLD);transferPercent.setTextColor(accent);titleRow.addView(transferPercent);
            transferProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);transferProgress.setMax(1000);transferProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
            transferProgress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff293744));
            LinearLayout.LayoutParams barParams=new LinearLayout.LayoutParams(-1,dp(12));barParams.setMargins(0,dp(8),0,dp(8));transferPanel.addView(transferProgress,barParams);
            transferMetrics=text("",12);transferMetrics.setTextColor(0xffa3b6c8);transferPanel.addView(transferMetrics);
            transferActions=new LinearLayout(this);transferActions.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);transferPanel.addView(transferActions);
            transferPause=compact(transferActions,"Pause",()->{pauseDownload=!pauseDownload;if(pauseDownload&&activeDownload!=null)activeDownload.disconnect();renderTransfer();});
            transferCancel=compact(transferActions,"Cancel",()->{cancelDownload=true;pauseDownload=false;if(activeDownload!=null)activeDownload.disconnect();renderTransfer();});
            transferDismiss=compact(transferActions,"Dismiss",()->{card.removeView(transferPanel);transferPanel=null;transferId="";transferMessage="";});
        }
        String message=transferMessage;
        boolean downloading=message.contains(" MB/s"),paused=message.startsWith("Paused"),extracting=message.startsWith("Extracting"),verifying=message.startsWith("Verifying");
        String phase=transferFinished?(transferValue==1000?"Installed":"Stopped"):cancelDownload?"Cancelling…":paused||pauseDownload?"Paused":downloading?"Downloading":extracting?"Installing":verifying?"Verifying":message.startsWith("Connecting")?"Connecting":"Importing";
        transferText.setText(phase);
        transferPercent.setText(String.format(java.util.Locale.ROOT,"%.0f%%",transferValue/10.0));
        transferProgress.setProgress(transferValue);
        String metrics=message;
        if(downloading){
            String[] parts=message.split(" · ");
            if(parts.length==4){
                metrics=parts[2]+"  ·  "+parts[3];
                try{double speed=Double.parseDouble(parts[3].replace(" MB/s",""));JSONObject e=catalog.optJSONObject(transferId);if(speed>0&&e!=null){long seconds=(long)Math.ceil(e.optLong("downloadBytes")*(1-transferValue/1000.0)/1000000.0/speed);metrics+="\nETA "+(seconds>=60?seconds/60+"m "+seconds%60+"s":seconds+"s");}}catch(Exception ignored){}
            }
        }else if(transferFinished&&transferValue==1000)metrics=label(transferId)+" is ready to boot";
        transferMetrics.setText(metrics);
        transferPause.setText(pauseDownload?"Resume":"Pause");transferPause.setVisibility(!transferFinished&&!extracting&&!verifying&&message.startsWith("Verifying and importing")==false?View.VISIBLE:View.GONE);transferPause.setEnabled(!cancelDownload);
        transferCancel.setVisibility(!transferFinished&&!message.startsWith("Verifying and importing")?View.VISIBLE:View.GONE);transferCancel.setEnabled(!cancelDownload);
        transferDismiss.setVisibility(transferFinished?View.VISIBLE:View.GONE);
    }
    private void progress(String message,int value){
        runOnUiThread(()->{if(isDestroyed())return;status.setText(message);transferMessage=message;transferValue=Math.max(0,Math.min(1000,value));transferFinished=!importingBusy;renderTransfer();});
    }
    private void selectDistro(String id){if(!installed(id))return;distro=id;getPreferences(MODE_PRIVATE).edit().putString("distro",id).apply();summary();controls(worker!=null);status.setText("Ready to boot "+label(id));}
    private void downloadImage(String id){
        if(worker!=null||importingBusy)return;
        importingBusy=true;transferId=id;transferFinished=false;transferMessage="";transferValue=0;pauseDownload=false;cancelDownload=false;controls(false);
        progress("Connecting to "+id+"…",0);
        new Thread(()->{
            File dir=getNoBackupFilesDir(),zip=new File(dir,id+".zip.download"),tmp=new File(dir,id+".erofs.download");
            String message="Image installed";boolean ok=false;
            try(GuestLease held=GuestLease.acquire(dir)){
                try {
                JSONObject e=entry(id);long size=e.getLong("downloadBytes"),raw=e.getLong("bytes");
                if(dir.getUsableSpace()<size+raw)throw new IOException("Insufficient storage");
                java.net.URL url=new java.net.URL(e.getString("url"));
                if(!"https".equals(url.getProtocol())||!"github.com".equals(url.getHost()))throw new IOException("Invalid download source");
                if(zip.length()>size)zip.delete();
                while(zip.length()<size){
                    if(cancelDownload)throw new InterruptedIOException("Cancelled");
                    if(pauseDownload){progress("Paused · "+id,(int)(1000*zip.length()/size));Thread.sleep(250);continue;}
                    long offset=zip.length(),startTime=android.os.SystemClock.elapsedRealtime();
                    java.net.HttpURLConnection conn=(java.net.HttpURLConnection)url.openConnection();activeDownload=conn;
                    try{
                        conn.setConnectTimeout(20000);conn.setReadTimeout(30000);conn.setRequestProperty("Accept-Encoding","identity");
                        if(offset>0)conn.setRequestProperty("Range","bytes="+offset+"-");
                        int code=conn.getResponseCode();
                        if(code==200)offset=0;
                        else if(code!=206||offset==0||!String.valueOf(conn.getHeaderField("Content-Range")).startsWith("bytes "+offset+"-"))throw new IOException("Unexpected HTTP "+code);
                        long total=offset,last=0;
                        try(InputStream in=conn.getInputStream();FileOutputStream out=new FileOutputStream(zip,offset>0)){
                            byte[] buf=new byte[131072];int n;
                            while(!pauseDownload&&!cancelDownload&&(n=in.read(buf))!=-1){
                                total+=n;if(total>size)throw new IOException("Download too large");out.write(buf,0,n);
                                long now=android.os.SystemClock.elapsedRealtime();
                                if(now-last>500){last=now;double speed=(total-offset)/Math.max(1.0,(now-startTime)/1000.0);progress(String.format(java.util.Locale.ROOT,"%s · %.1f%% · %.1f / %.1f MB · %.2f MB/s",id,100.0*total/size,total/1000000.0,size/1000000.0,speed/1000000.0),(int)(1000*total/size));}
                            }out.getFD().sync();
                        }
                        if(!pauseDownload&&!cancelDownload&&zip.length()!=size)throw new IOException("Incomplete download; tap download to resume");
                    }catch(IOException ex){if(!pauseDownload&&!cancelDownload)throw ex;}finally{activeDownload=null;conn.disconnect();}
                }
                if(cancelDownload)throw new InterruptedIOException("Cancelled");
                progress("Verifying compressed image…",1000);
                java.security.MessageDigest md=java.security.MessageDigest.getInstance("SHA-256");
                try(InputStream in=new FileInputStream(zip)){byte[] buf=new byte[131072];int n;while((n=in.read(buf))!=-1){if(cancelDownload)throw new InterruptedIOException("Cancelled");md.update(buf,0,n);}}
                if(!hex(md.digest()).equals(e.getString("downloadSha256"))){zip.delete();throw new IOException("Archive checksum mismatch");}
                progress("Extracting "+id+"…",0);
                try(java.util.zip.ZipInputStream in=new java.util.zip.ZipInputStream(new FileInputStream(zip));FileOutputStream out=new FileOutputStream(tmp)){
                    java.util.zip.ZipEntry item=in.getNextEntry();if(item==null||item.isDirectory()||!item.getName().equals(id+".erofs"))throw new IOException("Unexpected archive member");
                    byte[] buf=new byte[131072];int n;long total=0,last=0;while((n=in.read(buf))!=-1){if(cancelDownload)throw new InterruptedIOException("Cancelled");total+=n;if(total>raw)throw new IOException("Image too large");out.write(buf,0,n);long now=android.os.SystemClock.elapsedRealtime();if(now-last>500){last=now;progress("Extracting "+id+" · "+100*total/raw+"%",(int)(1000*total/raw));}}
                    if(total!=raw||in.getNextEntry()!=null)throw new IOException("Invalid archive");out.getFD().sync();
                }
                progress("Verifying installed image…",1000);verifyImage(tmp,id);
                if(cancelDownload)throw new InterruptedIOException("Cancelled");
                android.system.Os.rename(tmp.getAbsolutePath(),rootfs(id).getAbsolutePath());ok=true;zip.delete();
                } finally {tmp.delete();if(cancelDownload)zip.delete();}
            }catch(Exception e){message="Download stopped: "+e.getMessage();}
            final String resultText=message;final boolean installed=ok;
            runOnUiThread(()->{importingBusy=false;if(!isDestroyed()){controls(false);transferFinished=true;transferMessage=resultText;transferValue=installed?1000:0;if(installed){selectDistro(id);if(libraryOpen){returnHome();distributions();}}progress(resultText,installed?1000:0);}});
        },"BorzuxImageDownload").start();
    }
    private void chooseImage(String id){
        importing=id;
        android.content.Intent intent=new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);intent.setType("*/*");
        startActivityForResult(intent,701);
    }
    @Override protected void onSaveInstanceState(Bundle out){out.putString("importing",importing);super.onSaveInstanceState(out);}
    @Override protected void onActivityResult(int request,int result,android.content.Intent data){
        super.onActivityResult(request,result,data);
        if(request!=701||result!=RESULT_OK||data==null||data.getData()==null||importing==null)return;
        final String id=importing;final android.net.Uri uri=data.getData();importing=null;
        if(worker!=null||importingBusy)return;
        importingBusy=true;transferId=id;transferFinished=false;transferMessage="";transferValue=0;controls(false);resources.setEnabled(false);progress("Verifying and importing "+id+"…",0);
        new Thread(()->{
            File dir=getNoBackupFilesDir(),tmp=new File(dir,id+".erofs.import");
            String message="Image installed";boolean ok=false;
            try(GuestLease held=GuestLease.acquire(dir)){
                try {
                JSONObject e=entry(id);long size=e.getLong("bytes"),total=0;
                if(dir.getUsableSpace()<size)throw new IOException("Insufficient storage");
                try(InputStream in=getContentResolver().openInputStream(uri);FileOutputStream out=new FileOutputStream(tmp)){
                    if(in==null)throw new IOException("Unable to open image");
                    byte[] b=new byte[131072];int n;
                    while((n=in.read(b))!=-1){total+=n;if(total>size)throw new IOException("Image too large");out.write(b,0,n);}
                    out.getFD().sync();
                }
                verifyImage(tmp,id);
                android.system.Os.rename(tmp.getAbsolutePath(),rootfs(id).getAbsolutePath());ok=true;
                } finally {tmp.delete();}
            }catch(Exception e){message="Import failed: "+e.getMessage();}
            final String resultText=message;final boolean installed=ok;
            runOnUiThread(()->{importingBusy=false;if(!isDestroyed()){controls(false);transferFinished=true;transferMessage=resultText;transferValue=installed?1000:0;if(installed){selectDistro(id);if(libraryOpen){returnHome();distributions();}}progress(resultText,installed?1000:0);}});
        },"BorzuxImageImport").start();
    }
    private String lastMemoryGuard="Not evaluated";
    private void diagnostics(){
        String s="Borzux HyperEngine / "+java.time.Instant.now()+"\n"+getString(R.string.diag_build)+"\n"+android.os.Build.MODEL+" / "+android.os.Build.VERSION.RELEASE+"\n"+phase+"\n"+report+"\nMemory guard (last boot): "+lastMemoryGuard;
        TextView body=text(s,13);body.setTypeface(Typeface.MONOSPACE);body.setTextIsSelectable(true);body.setPadding(dp(12),dp(8),dp(12),dp(8));
        ScrollView scroll=new ScrollView(this);scroll.addView(body);
        new AlertDialog.Builder(this).setTitle("Diagnostics").setView(scroll).setNegativeButton("Close",null).setNeutralButton("Refresh",(d,w)->diagnostics()).setPositiveButton("Copy",(d,w)->getSystemService(android.content.ClipboardManager.class).setPrimaryClip(android.content.ClipData.newPlainText("Borzux diagnostics",s))).show();
    }
    private void loginPrompt(String request){
        int space=request.indexOf(' ');if(space<1||worker==null||isFinishing()||isDestroyed())return;
        if(loginDialog!=null)loginDialog.dismiss();
        String id=request.substring(0,space);
        EditText password=new EditText(this);password.setSaveEnabled(false);password.setSingleLine(true);password.setHint("Linux password");
        password.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        password.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        loginDialog=new AlertDialog.Builder(this).setTitle("Linux login: "+request.substring(space+1)).setView(password).setCancelable(false)
            .setPositiveButton("Login",(d,w)->{String value=password.getText().toString();password.setText("");if(value.indexOf('\r')<0&&value.indexOf('\n')<0)login.offer(new String[]{id,value+"\r"});})
            .setNegativeButton("Stop",(d,w)->stopping=true).create();loginDialog.show();
    }
    private void power(){
        new AlertDialog.Builder(this).setTitle("Power off "+distro+"?").setMessage("Return to an empty shell prompt first. Wait for clean shutdown.")
            .setNegativeButton("Cancel",null).setNeutralButton("Sync",(d,w)->syncRequested=true)
            .setPositiveButton("Power off",(d,w)->{if(worker!=null&&!stopping)powerRequested.set(true);}).show();
    }
    private String script()throws IOException{
        try(BufferedReader in=new BufferedReader(new InputStreamReader(getAssets().open("host.cjs"),"UTF-8"))){
            StringBuilder b=new StringBuilder();String l;while((l=in.readLine())!=null)b.append(l).append('\n');return b.toString();
        }
    }
    private void unpack(File dir,String name)throws IOException{
        File dest=new File(dir,name),tmp=new File(dir,name+".part");
        try(InputStream in=getAssets().open(name);FileOutputStream out=new FileOutputStream(tmp)){
            byte[] buf=new byte[131072];int n;while((n=in.read(buf))!=-1){if(stopping)throw new InterruptedIOException();out.write(buf,0,n);}
        }finally{if(stopping)tmp.delete();}
        if(!tmp.renameTo(dest))throw new IOException("Unable to stage "+name);
    }
    private void boot(){
        if(worker!=null||importingBusy)return;summary();
        if(!installed(distro)){distributions();return;}
        if(cpuCount>1&&memory<512){status.setText("SMP needs at least 512 MiB");return;}
        ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();getSystemService(ActivityManager.class).getMemoryInfo(info);
        MemoryGuard.Decision decision=MemoryGuard.evaluate(info.availMem,info.threshold,info.lowMemory,memory,cpuCount);
        lastMemoryGuard=decision.describe()+" / totalMiB="+info.totalMem/1048576+" / at="+java.time.Instant.now();
        if(!decision.allowed){status.setText("Low Android memory; choose smaller preset ("+decision.reason+")");return;}
        stopping=false;syncRequested=false;shellReady=false;atPrompt=false;input.clear();login.clear();terminalReplies.clear();powerRequested.set(false);
        columns=Math.max(16,terminal.getVisibleColumns());rows=Math.max(5,terminal.getVisibleRows());
        terminal.display("\033c");controls(true);phase="Staging";status.setText("Preparing local image…");
        worker=new Thread(this::runGuest,"BorzuxNode");worker.start();
    }
    // The production app registers WASM only. Development executables remain
    // isolated in the separate offline probe, never attached to user disks.
    private static final AndroidEngineGate ENGINE_GATE =
        new AndroidEngineGate(AndroidEngineGate.Mode.PRODUCTION_WASM_ONLY);
    private void runGuest(){
        AndroidEngineGate.Lease admission=null;
        boolean runtimeAttempted=false, terminationConfirmed=false, guestEnded=false;
        String result="Stopped; check disk";File dir=getNoBackupFilesDir();
        try(GuestLease held=GuestLease.acquire(dir)){
            admission=ENGINE_GATE.acquire("v8-wasm",false,online);
            try {
            unpack(dir,cpuCount>1?"smp.wasm":"kernel.wasm");if(cpuCount>1)unpack(dir,"cpu.cjs");
            if(!image().exists()&&diskGiB!=4)unpack(dir,"data"+diskGiB+".bin");
            phase="Verifying distribution";verifyImage(rootfs(distro),distro);if(distro.equals("debian"))unpack(dir,"shell.bin");
            phase="Node startup";
            runtimeAttempted=true;
            try(NodeRuntime node=V8Host.getNodeInstance().createV8Runtime()){
                try{
                    node.getExecutor(script()).executeVoid();phase="Kernel startup";
                    node.getExecutor("globalThis.borzuxSession=borzuxEngine.start("+JSONObject.quote(admission.engine())+",{directory:"+JSONObject.quote(dir.getAbsolutePath())+",memoryMiB:"+memory+",cpus:"+cpuCount+",online:"+online+",diskGiB:"+diskGiB+",distro:"+JSONObject.quote(distro)+",columns:"+columns+",rows:"+rows+",jitCost:"+jitCost+",instructionProfile:"+instructionProfile+"})").executeVoid();
                    long next=0,measure=0,lastCpu=android.os.Process.getElapsedCpuTime(),lastWall=android.os.SystemClock.elapsedRealtime();String lastLogin="";
                    while(!stopping){
                        if(syncRequested){syncRequested=false;node.getExecutor("borzuxSession.sync()").executeVoid();}
                        String[] answer=login.poll();if(answer!=null)node.getExecutor("borzuxSession.loginInput("+answer[0]+","+JSONObject.quote(answer[1])+")").executeBoolean();
                        String reply=terminalReplies.poll();if(reply!=null)node.getExecutor("borzuxSession.terminalReply("+JSONObject.quote(reply)+")").executeVoid();
                        String s=input.poll();if(s!=null)node.getExecutor("borzuxSession.send("+JSONObject.quote(s)+")").executeVoid();
                        if(powerRequested.getAndSet(false)){
                            boolean accepted=input.isEmpty()&&node.getExecutor("borzuxSession.requestPoweroff()").executeBoolean();
                            if(accepted){atPrompt=false;runOnUiThread(()->status.setText("Waiting for clean shutdown…"));}
                            else runOnUiThread(()->Toast.makeText(this,"Finish the current command or press Ctrl+C to return to the shell prompt",Toast.LENGTH_LONG).show());
                        }
                        node.await(V8AwaitMode.RunNoWait);long now=android.os.SystemClock.elapsedRealtime();
                        if(now>=next&&!painting.get()){
                            next=now+50;
                            String chunk=node.getExecutor("borzuxSession.read()").executeString();
                            String req=node.getExecutor("borzuxSession.consoleState().login").executeString();
                            if(!req.isEmpty()&&!req.equals(lastLogin)){lastLogin=req;runOnUiThread(()->loginPrompt(req));}
                            boolean wasReady=shellReady;shellReady=node.getExecutor("borzuxSession.consoleState().ready").executeBoolean();
                            atPrompt=shellReady&&input.isEmpty()&&node.getExecutor("borzuxSession.consoleState().idle").executeBoolean();
                            if(shellReady&&!wasReady){phase="Session ready";runOnUiThread(()->{status.setText(distro+" session");terminal.requestFocus();});}
                            boolean ended=node.getExecutor("borzuxSession.status().ended").executeBoolean();
                            if(now>=measure||ended){
                                measure=now+2000;long cpu=android.os.Process.getElapsedCpuTime();long pct=100*(cpu-lastCpu)/Math.max(1,now-lastWall);lastCpu=cpu;lastWall=now;
                                long pss=Debug.getPss()/1024;long blocks=android.system.Os.stat(image().getAbsolutePath()).st_blocks;
                                report=node.getExecutor("borzuxSession.diagnostics()").executeString()+"\nApp CPU "+pct+"% / PSS "+pss+" MiB / disk "+blocks/2048+" MiB";
                                runOnUiThread(()->usage.setText("CPU "+pct+"% · PSS "+pss+" MiB · Disk "+blocks/2048+" MiB"));
                            }
                            if(!chunk.isEmpty()){painting.set(true);runOnUiThread(()->{try{if(!isDestroyed())terminal.display(chunk);}finally{painting.set(false);}});}
                            if(ended){result=node.getExecutor("borzuxSession.status().clean").executeBoolean()?"Clean shutdown":"Guest ended; check disk";break;}
                        }
                        Thread.sleep(3);
                    }
                    if(stopping){node.getExecutor("globalThis.exitSyncDone=false; globalThis.exitSyncConfirmed=false; borzuxSession.prepareExit().then(ok=>{globalThis.exitSyncConfirmed=ok===true}).finally(()=>{globalThis.exitSyncDone=true})").executeVoid();long limit=android.os.SystemClock.elapsedRealtime()+3500;
                        while(android.os.SystemClock.elapsedRealtime()<limit){node.await(V8AwaitMode.RunNoWait);if(node.getExecutor("globalThis.exitSyncDone").executeBoolean())break;Thread.sleep(8);}
                        if(!node.getExecutor("globalThis.exitSyncConfirmed").executeBoolean())result="Stopped; sync not confirmed; check disk";}
                    node.getExecutor("borzuxSession.stop()").executeVoid();node.await(V8AwaitMode.RunNoWait);
                    guestEnded=node.getExecutor("borzuxSession.status().ended").executeBoolean();
                }finally{node.setStopping(true);}
            }
            terminationConfirmed=guestEnded;
            } finally {
                // Both the engine gate and storage lock must fail closed
                // before the try-with-resources scope can release storage.
                if (!runtimeAttempted || terminationConfirmed) admission.confirmEnded();
                else {
                    held.retainUntilProcessExit();
                    admission.quarantine();
                }
            }
        }catch(Throwable e){result="Boot failed";report=e.getClass().getSimpleName()+" during "+phase;String msg=e.toString();runOnUiThread(()->{if(!isDestroyed())terminal.display("\n"+msg+"\n");});}
        finally{if(admission!=null&&runtimeAttempted&&!terminationConfirmed){result="Termination unconfirmed; guest storage locked until process exit";report=report+"\nEngine and guest storage quarantined";}String end=result;phase=end;runOnUiThread(()->{worker=null;shellReady=false;atPrompt=false;login.clear();input.clear();terminalReplies.clear();powerRequested.set(false);if(loginDialog!=null)loginDialog.dismiss();if(!isDestroyed()){controls(false);status.setText(end);summary();}});}
    }
    @Override protected void onPause(){syncRequested=true;super.onPause();}
    @Override public void onBackPressed(){if(libraryOpen)closeLibrary();else if(worker!=null)power();else super.onBackPressed();}
    @Override protected void onDestroy(){stopping=true;if(loginDialog!=null)loginDialog.dismiss();terminal.finish();super.onDestroy();}
}
