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
    private final ArrayBlockingQueue<String> input = new ArrayBlockingQueue<>(16);
    private final AtomicBoolean painting = new AtomicBoolean();
    private volatile boolean stopping;
    private Thread worker;
    private TextView output, status, usage;
    private Spinner ram;
    private final Integer[] sizes={256,384,512,768,1024};
    private volatile boolean syncRequested;
    private int memory;
    private ScrollView scroll;
    private Button start, stop, send;
    private EditText command;
    private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private TextView line(String message,int size,int color){
        TextView t=new TextView(this); t.setText(message); t.setTextSize(size); t.setTextColor(color);return t;
    }
    private Button button(LinearLayout row,String label,Runnable action){
        Button b=new Button(this);b.setText(label);b.setAllCaps(false);
        b.setOnClickListener(v->action.run());row.addView(b,new LinearLayout.LayoutParams(0,dp(52),1));return b;
    }
    private void controls(boolean running){
        ram.setEnabled(!running);start.setEnabled(!running);stop.setEnabled(running);send.setEnabled(running);command.setEnabled(running);
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);
        layout.setBackgroundColor(0xff090b14);layout.setPadding(dp(14),dp(12),dp(14),dp(10));
        layout.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(dp(14),dp(12)+i.getSystemWindowInsetTop(),dp(14),dp(10)+i.getSystemWindowInsetBottom());return i;
        });
        layout.addView(line("Borzux Native",26,0xffeeeaff));
        LinearLayout settings=new LinearLayout(this);
        settings.setGravity(Gravity.CENTER_VERTICAL);
        settings.addView(line("DEV 2   /   1 CPU   /   RAM (MiB)",12,0xffb48cff));
        ram=new Spinner(this);
        ram.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,sizes));
        int selected=getPreferences(MODE_PRIVATE).getInt("ramIndex",2);
        ram.setSelection(selected>=0 && selected<sizes.length?selected:2);
        settings.addView(ram);layout.addView(settings);
        usage=line("Private disk 4 GiB",12,0xffc7badf);layout.addView(usage);
        status=line("Offline • Persistent Linux storage",14,0xff4ccbff);
        status.setPadding(0,dp(9),0,dp(9));layout.addView(status);
        scroll=new ScrollView(this);scroll.setBackgroundColor(0xff121627);
        output=line("Boot Debian to open the console. Use Power at an idle shell and wait for clean shutdown.\n\nLine console only. Avoid passwords and private data.",13,0xffdae2ff);
        output.setSaveEnabled(false);output.setTypeface(Typeface.MONOSPACE);output.setTextIsSelectable(true);
        output.setPadding(dp(10),dp(10),dp(10),dp(10));scroll.addView(output);
        layout.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        command=new EditText(this);command.setHint("Linux command");command.setSingleLine();
        command.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        command.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);
        command.setOnEditorActionListener((v,a,e)->{submit();return true;});
        command.setSaveEnabled(false);command.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);layout.addView(command);
        LinearLayout buttons=new LinearLayout(this);layout.addView(buttons);
        start=button(buttons,"Boot",this::boot);
        send=button(buttons,"Send",this::submit);
        button(buttons,"Ctrl+C",()->{if(!stopping && worker!=null)input.offer("\003");});
        stop=button(buttons,"Power",this::power);
        controls(false);setContentView(layout);
    }
    private void power(){
        new AlertDialog.Builder(this).setTitle("Shut down Debian?")
            .setMessage("Return to an idle shell first. Power off sends sync && sudo -n poweroff. Wait for clean shutdown before leaving. Sync alone keeps Linux running.")
            .setNegativeButton("Cancel",null)
            .setNeutralButton("Sync",(d,w)->syncRequested=true)
            .setPositiveButton("Power off",(d,w)->{
                if(worker!=null && input.isEmpty())input.offer("sync && sudo -n poweroff\r");
                else Toast.makeText(this,"Wait for the console",Toast.LENGTH_SHORT).show();
            }).show();
    }
    @Override public void onBackPressed(){
        if(worker!=null){power();return;}
        super.onBackPressed();
    }
    @Override protected void onPause(){syncRequested=true;super.onPause();}
    private void submit(){
        String s=command.getText().toString();
        if(!stopping && worker!=null && s.length()<=1024 && input.offer(s+"\r"))command.setText("");
    }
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
        memory=sizes[ram.getSelectedItemPosition()];
        ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();
        getSystemService(ActivityManager.class).getMemoryInfo(info);
        if(info.lowMemory || info.availMem-info.threshold < (memory+192L)*1048576){
            status.setText("Low Android memory • Choose a smaller preset");return;
        }
        getPreferences(MODE_PRIVATE).edit().putInt("ramIndex",ram.getSelectedItemPosition()).apply();
        syncRequested=false;stopping=false;input.clear();command.setText("");controls(true);output.setText("");status.setText("Preparing offline image…");
        worker=new Thread(this::runGuest,"BorzuxNode");worker.start();
    }
    private void runGuest(){
        String end="Stopped";
        File dir=getNoBackupFilesDir();
        try(RandomAccessFile lock=new RandomAccessFile(new File(dir,"guest.lock"),"rw");
            FileLock held=lock.getChannel().tryLock()){
            if(held==null)throw new IOException("Disk already in use");
            unpack(dir,"kernel.wasm");unpack(dir,"debian.erofs");
            runOnUiThread(()->status.setText("Starting Node / V8…"));
            try(NodeRuntime node=V8Host.getNodeInstance().createV8Runtime()){
                try{
                    node.getExecutor(script()).executeVoid();
                    node.getExecutor("bootBorzux("+JSONObject.quote(dir.getAbsolutePath())+","+memory+")").executeVoid();
                    long next=0,measure=0;boolean shown=false;
                    while(!stopping){
                        if(syncRequested){syncRequested=false;node.getExecutor("bx.sync()").executeVoid();}
                        String s=input.poll();
                        if(s!=null)node.getExecutor("bx.send("+JSONObject.quote(s)+")").executeVoid();
                        node.await(V8AwaitMode.RunNoWait);
                        long now=android.os.SystemClock.elapsedRealtime();
                        if(now>=next && !painting.get()){
                            next=now+65;
                            String chunk=node.getExecutor("bx.drain()").executeString();
                            if(!shown && node.getExecutor("bx.ready").executeBoolean()){
                                shown=true;
                                runOnUiThread(()->status.setText("Debian session • "+memory+" MiB"));
                            }
                            if(now>=measure){
                                measure=now+3000;
                                long pss=Debug.getPss()/1024;
                                boolean failed=node.getExecutor("bx.failed").executeBoolean();
                                runOnUiThread(()->{
                                    usage.setText("App PSS "+pss+" MiB   •   Private disk 4 GiB");
                                    if(failed)status.setText("Disk error • Check free space");
                                });
                            }
                            if(!chunk.isEmpty()){
                                painting.set(true);
                                runOnUiThread(()->{
                                    try{output.setText(chunk);scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));}
                                    finally{painting.set(false);}
                                });
                            }
                            if(node.getExecutor("bx.ended").executeBoolean()){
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
            if(!stopping){end="Boot failed";String msg=e.toString();runOnUiThread(()->output.append("\n"+msg+"\n"));}
        }finally{
            String result=end;
            runOnUiThread(()->{worker=null;controls(false);status.setText(result);});
        }
    }
    @Override protected void onDestroy(){stopping=true;super.onDestroy();}
}
