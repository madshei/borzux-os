package dev.borzux.lab;

import android.app.Activity;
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
    private TextView output, status;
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
        start.setEnabled(!running);stop.setEnabled(running);send.setEnabled(running);command.setEnabled(running);
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);
        layout.setBackgroundColor(0xff090b14);layout.setPadding(dp(14),dp(12),dp(14),dp(10));
        layout.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(dp(14),dp(12)+i.getSystemWindowInsetTop(),dp(14),dp(10)+i.getSystemWindowInsetBottom());return i;
        });
        layout.addView(line("Borzux Native",26,0xffeeeaff));
        layout.addView(line("DEV 1    /    ARM64    /    512 MiB    /    1 CPU",12,0xffb48cff));
        status=line("Offline test • Changes disappear on stop",14,0xff4ccbff);
        status.setPadding(0,dp(9),0,dp(9));layout.addView(status);
        scroll=new ScrollView(this);scroll.setBackgroundColor(0xff121627);
        output=line("Start Debian to check the native host.\n\nLine console only. Avoid passwords and private data.",13,0xffdae2ff);
        output.setTypeface(Typeface.MONOSPACE);output.setTextIsSelectable(true);
        output.setPadding(dp(10),dp(10),dp(10),dp(10));scroll.addView(output);
        layout.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        command=new EditText(this);command.setHint("Linux command");command.setSingleLine();
        command.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        command.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);
        command.setOnEditorActionListener((v,a,e)->{submit();return true;});
        command.setSaveEnabled(false);layout.addView(command);
        LinearLayout buttons=new LinearLayout(this);layout.addView(buttons);
        start=button(buttons,"Boot",this::boot);
        send=button(buttons,"Send",this::submit);
        button(buttons,"Ctrl+C",()->{if(!stopping && worker!=null)input.offer("\003");});
        stop=button(buttons,"Stop",()->{stopping=true;status.setText("Stopping…");controls(true);send.setEnabled(false);stop.setEnabled(false);});
        controls(false);setContentView(layout);
    }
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
        stopping=false;input.clear();controls(true);output.setText("");status.setText("Preparing offline image…");
        worker=new Thread(this::runGuest,"BorzuxNode");worker.start();
    }
    private void runGuest(){
        String end="Stopped";
        try{
            File dir=getNoBackupFilesDir();
            unpack(dir,"kernel.wasm");unpack(dir,"debian.erofs");
            runOnUiThread(()->status.setText("Starting Node / V8…"));
            try(NodeRuntime node=V8Host.getNodeInstance().createV8Runtime()){
                try{
                    node.getExecutor(script()).executeVoid();
                    node.getExecutor("bootBorzux("+JSONObject.quote(dir.getAbsolutePath())+")").executeVoid();
                    long next=0;String tail="";
                    while(!stopping){
                        String s=input.poll();
                        if(s!=null)node.getExecutor("bx.send("+JSONObject.quote(s)+")").executeVoid();
                        node.await(V8AwaitMode.RunNoWait);
                        long now=android.os.SystemClock.elapsedRealtime();
                        if(now>=next && !painting.get()){
                            next=now+65;
                            String chunk=node.getExecutor("bx.drain()").executeString();
                            tail=(tail+chunk);tail=tail.substring(Math.max(0,tail.length()-300));
                            boolean ready=tail.contains("BX_READY");
                            if(!chunk.isEmpty()){
                                painting.set(true);
                                runOnUiThread(()->{
                                    try{append(chunk);if(ready)status.setText("Debian online • Temporary session");}
                                    finally{painting.set(false);}
                                });
                            }
                            if(node.getExecutor("bx.ended").executeBoolean()){end="Guest exited";break;}
                        }
                        Thread.sleep(3);
                    }
                    node.getExecutor("bx.stop()").executeVoid();
                }finally{node.setStopping(true);}
            }
        }catch(Throwable e){
            if(!stopping){end="Boot failed";String msg=e.toString();runOnUiThread(()->append("\n"+msg+"\n"));}
        }finally{
            String result=end;
            runOnUiThread(()->{worker=null;controls(false);status.setText(result);});
        }
    }
    private void append(String s){
        output.append(s.replaceAll("\\x1B\\[[0-9;?]*[ -/]*[@-~]","").replaceAll("[\\x00-\\x08\\x0b-\\x1f]",""));
        if(output.length()>48000)output.setText(output.getText().subSequence(output.length()-36000,output.length()));
        scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
    }
    @Override protected void onDestroy(){stopping=true;super.onDestroy();}
}
