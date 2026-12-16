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
import com.caoccao.javet.interop.V8Host;
import java.io.*;
import java.nio.channels.FileLock;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONObject;

/** Native terminal host only. No Linux display, desktop or application drawer. */
public final class MainActivity extends Activity {
    private final ArrayBlockingQueue<String> input=new ArrayBlockingQueue<>(512);
    private final ArrayBlockingQueue<String[]> login=new ArrayBlockingQueue<>(16);
    private final AtomicBoolean painting=new AtomicBoolean();
    private volatile boolean stopping,syncRequested,shellReady,atPrompt;
    private Thread worker;
    private NativeTerminal terminal;
    private TextView status,usage;
    private Button start,stop,resources;
    private AlertDialog loginDialog;
    private final Integer[] sizes={256,384,512,768,1024,1536,2048},cpus={1,2,4,6,8},disks={4,8,16};
    private int memory=512,cpuCount=1,diskGiB=4,columns,rows;
    private boolean online;
    private String distro="debian";
    private static final String[] DISTROS={"debian","alpine","kali","ubuntu","archlinux"};
    private static final String[] DISTRO_LABELS={"Debian","Alpine","Kali (qualification)","Ubuntu (qualification)","Arch Linux ARM (qualification)"};
    private File image(String id){return new File(getNoBackupFilesDir(),id.equals("debian")?"data.ext4":"data-"+id+".ext4");}
    private volatile String report="Not booted",phase="Idle";
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private File image(){return image(distro);}
    private TextView text(String value,int size){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(0xffe6f4ff);return t;}
    private Button button(LinearLayout row,String title,Runnable run){
        Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setOnClickListener(v->run.run());
        row.addView(b,new LinearLayout.LayoutParams(0,dp(48),1));return b;
    }
    private void type(String s){
        if(!shellReady||worker==null||stopping)return;
        if(!input.offer(s))Toast.makeText(this,"Input queue full",Toast.LENGTH_SHORT).show();
        else atPrompt=false;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        android.content.SharedPreferences pref=getPreferences(MODE_PRIVATE);
        int i=pref.getInt("ramIndex",2);memory=sizes[i>=0&&i<sizes.length?i:2];
        int preferred=pref.getInt("cpus",1);
        for(int n:cpus)if(n==preferred&&n<=Runtime.getRuntime().availableProcessors())cpuCount=n;
        diskGiB=pref.getInt("diskGiB",4);if(!java.util.Arrays.asList(disks).contains(diskGiB))diskGiB=4;
        online=pref.getBoolean("directNetwork",true);
        String saved=pref.getString("distro","debian");distro=java.util.Arrays.asList(DISTROS).contains(saved)?saved:"debian";
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(0xff000000);
        TextView heading=text("Borzux HyperEngine · Headless",18);heading.setPadding(dp(12),dp(8),dp(8),dp(8));root.addView(heading);
        LinearLayout controls=new LinearLayout(this);root.addView(controls);
        start=button(controls,"Boot",this::boot);stop=button(controls,"Power",this::power);
        resources=button(controls,"Settings",this::settings);button(controls,"Diag",this::diagnostics);
        status=text("Ready to boot "+distro,14);root.addView(status);
        usage=text("",12);root.addView(usage);
        terminal=new NativeTerminal(this,this::type);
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
    }
    private void controls(boolean running){
        start.setEnabled(!running);resources.setEnabled(!running);stop.setEnabled(running);terminal.setEnabled(running);
    }
    private void summary(){
        if(image().exists())diskGiB=(int)(image().length()>>30);
        usage.setText(distro+" / "+cpuCount+" CPU / "+memory+" MiB / "+diskGiB+" GiB / "+(online?"Online":"Offline"));
    }
    private Spinner pick(LinearLayout panel,String label,Integer[] choices,int value){
        panel.addView(text(label,14));Spinner s=new Spinner(this);
        s.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,choices));
        s.setSelection(Math.max(0,java.util.Arrays.asList(choices).indexOf(value)));panel.addView(s);return s;
    }
    private void settings(){
        if(worker!=null)return;
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(16),dp(8),dp(16),dp(8));
        panel.addView(text("Distribution",14));
        Spinner distroPicker=new Spinner(this);
        distroPicker.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,DISTRO_LABELS));
        distroPicker.setSelection(java.util.Arrays.asList(DISTROS).indexOf(distro));panel.addView(distroPicker);
        int max=Runtime.getRuntime().availableProcessors(),count=1;while(count<cpus.length&&cpus[count]<=max)count++;
        Spinner c=pick(panel,"Virtual CPUs",java.util.Arrays.copyOf(cpus,count),cpuCount);
        Spinner m=pick(panel,"Memory (MiB)",sizes,memory);
        Spinner d=pick(panel,"Data disk (GiB; existing disks preserved)",disks,diskGiB);
        distroPicker.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> p){} public void onItemSelected(AdapterView<?> p,View v,int pos,long id){File selected=image(DISTROS[pos]);d.setEnabled(!selected.exists());if(selected.exists())d.setSelection(Math.max(0,java.util.Arrays.asList(disks).indexOf((int)(selected.length()>>30))));}});
        Switch net=new Switch(this);net.setText("Direct network (including reachable LAN)");net.setChecked(online);panel.addView(net);
        new AlertDialog.Builder(this).setTitle("Machine settings").setView(panel).setNegativeButton("Cancel",null).setPositiveButton("Save",(dlg,w)->{
            distro=DISTROS[distroPicker.getSelectedItemPosition()];
            cpuCount=(Integer)c.getSelectedItem();memory=(Integer)m.getSelectedItem();if(!image().exists())diskGiB=(Integer)d.getSelectedItem();online=net.isChecked();
            getPreferences(MODE_PRIVATE).edit().putInt("cpus",cpuCount).putInt("ramIndex",java.util.Arrays.asList(sizes).indexOf(memory)).putInt("diskGiB",diskGiB).putBoolean("directNetwork",online).putString("distro",distro).apply();summary();status.setText("Ready to boot "+distro);
        }).show();
    }
    private void diagnostics(){
        String s="Borzux HyperEngine / "+java.time.Instant.now()+"\n"+getString(R.string.diag_build)+"\n"+android.os.Build.MODEL+" / "+android.os.Build.VERSION.RELEASE+"\n"+phase+"\n"+report;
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
            .setPositiveButton("Power off",(d,w)->{if(worker!=null&&atPrompt&&input.isEmpty())type("sync && sudo /usr/local/sbin/poweroff\r");else Toast.makeText(this,"Return to the shell prompt",Toast.LENGTH_SHORT).show();}).show();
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
        if(worker!=null)return;summary();
        if(cpuCount>1&&memory<512){status.setText("SMP needs at least 512 MiB");return;}
        ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();getSystemService(ActivityManager.class).getMemoryInfo(info);
        if(info.lowMemory||info.availMem-info.threshold<(memory+192L+48L*(cpuCount-1))*1048576){status.setText("Low Android memory; choose smaller preset");return;}
        stopping=false;syncRequested=false;shellReady=false;atPrompt=false;input.clear();login.clear();
        columns=Math.max(16,terminal.getVisibleColumns());rows=Math.max(5,terminal.getVisibleRows());
        terminal.display("\033c");controls(true);phase="Staging";status.setText("Preparing local image…");
        worker=new Thread(this::runGuest,"BorzuxNode");worker.start();
    }
    private void runGuest(){
        String result="Stopped; check disk";File dir=getNoBackupFilesDir();
        try(RandomAccessFile lock=new RandomAccessFile(new File(dir,"guest.lock"),"rw");FileLock held=lock.getChannel().tryLock()){
            if(held==null)throw new IOException("Disk already in use");
            unpack(dir,cpuCount>1?"smp.wasm":"kernel.wasm");if(cpuCount>1)unpack(dir,"cpu.cjs");
            if(!image().exists()&&diskGiB!=4)unpack(dir,"data"+diskGiB+".bin");
            unpack(dir,distro+".erofs");if(distro.equals("debian"))unpack(dir,"shell.bin");
            phase="Node startup";
            try(NodeRuntime node=V8Host.getNodeInstance().createV8Runtime()){
                try{
                    node.getExecutor(script()).executeVoid();phase="Kernel startup";
                    node.getExecutor("globalThis.borzuxSession=borzuxEngine.start(\"v8-wasm\",{directory:"+JSONObject.quote(dir.getAbsolutePath())+",memoryMiB:"+memory+",cpus:"+cpuCount+",online:"+online+",diskGiB:"+diskGiB+",distro:"+JSONObject.quote(distro)+",columns:"+columns+",rows:"+rows+"})").executeVoid();
                    long next=0,measure=0,lastCpu=android.os.Process.getElapsedCpuTime(),lastWall=android.os.SystemClock.elapsedRealtime();String lastLogin="";
                    while(!stopping){
                        if(syncRequested){syncRequested=false;node.getExecutor("borzuxSession.sync()").executeVoid();}
                        String[] answer=login.poll();if(answer!=null)node.getExecutor("bx.loginInput("+answer[0]+","+JSONObject.quote(answer[1])+")").executeBoolean();
                        String s=input.poll();if(s!=null)node.getExecutor("borzuxSession.send("+JSONObject.quote(s)+")").executeVoid();
                        node.await(V8AwaitMode.RunNoWait);long now=android.os.SystemClock.elapsedRealtime();
                        if(now>=next&&!painting.get()){
                            next=now+50;
                            String chunk=node.getExecutor("borzuxSession.read()").executeString();
                            String req=node.getExecutor("bx.login").executeString();
                            if(!req.isEmpty()&&!req.equals(lastLogin)){lastLogin=req;runOnUiThread(()->loginPrompt(req));}
                            boolean wasReady=shellReady;shellReady=node.getExecutor("bx.ttyReady").executeBoolean();
                            atPrompt=shellReady&&input.isEmpty()&&node.getExecutor("bx.idle").executeBoolean();
                            if(shellReady&&!wasReady){phase="Session ready";runOnUiThread(()->{status.setText(distro+" session");terminal.requestFocus();});}
                            boolean ended=node.getExecutor("bx.ended").executeBoolean();
                            if(now>=measure||ended){
                                measure=now+2000;long cpu=android.os.Process.getElapsedCpuTime();long pct=100*(cpu-lastCpu)/Math.max(1,now-lastWall);lastCpu=cpu;lastWall=now;
                                long pss=Debug.getPss()/1024;long blocks=android.system.Os.stat(image().getAbsolutePath()).st_blocks;
                                report=node.getExecutor("borzuxSession.diagnostics()").executeString()+"\nApp CPU "+pct+"% / PSS "+pss+" MiB / disk "+blocks/2048+" MiB";
                                runOnUiThread(()->usage.setText("CPU "+pct+"% · PSS "+pss+" MiB · Disk "+blocks/2048+" MiB"));
                            }
                            if(!chunk.isEmpty()){painting.set(true);runOnUiThread(()->{try{if(!isDestroyed())terminal.display(chunk);}finally{painting.set(false);}});}
                            if(ended){result=node.getExecutor("bx.clean").executeBoolean()?"Clean shutdown":"Guest ended; check disk";break;}
                        }
                        Thread.sleep(3);
                    }
                    if(stopping){node.getExecutor("globalThis.saved=false; bx.prepareExit()").executeVoid();long limit=android.os.SystemClock.elapsedRealtime()+3500;
                        while(android.os.SystemClock.elapsedRealtime()<limit){node.await(V8AwaitMode.RunNoWait);if(node.getExecutor("globalThis.saved").executeBoolean())break;Thread.sleep(8);}}
                    node.getExecutor("borzuxSession.stop()").executeVoid();node.await(V8AwaitMode.RunNoWait);
                }finally{node.setStopping(true);}
            }
        }catch(Throwable e){result="Boot failed";report=e.getClass().getSimpleName()+" during "+phase;String msg=e.toString();runOnUiThread(()->{if(!isDestroyed())terminal.display("\n"+msg+"\n");});}
        finally{String end=result;phase=end;runOnUiThread(()->{worker=null;shellReady=false;atPrompt=false;login.clear();input.clear();if(loginDialog!=null)loginDialog.dismiss();if(!isDestroyed()){controls(false);status.setText(end);summary();}});}
    }
    @Override protected void onPause(){syncRequested=true;super.onPause();}
    @Override public void onBackPressed(){if(worker!=null)power();else super.onBackPressed();}
    @Override protected void onDestroy(){stopping=true;if(loginDialog!=null)loginDialog.dismiss();terminal.finish();super.onDestroy();}
}
