package dev.madshei.unkernel;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.SystemClock;
import android.util.Base64;
import androidx.webkit.JavaScriptReplyProxy;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/** One foreground-only guest capture. All session ownership changes run on the UI thread. */
final class GuestMic {
    private final Activity host;
    private final ExecutorService io;
    private final BooleanSupplier allowed;
    private final RuntimeLog logs;
    private Session current;

    GuestMic(Activity host, ExecutorService io, BooleanSupplier allowed, RuntimeLog logs) {
        this.host=host; this.io=io; this.allowed=allowed; this.logs=logs;
    }
    private boolean permission() {
        return host.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
    }
    private static final class Session {
        final String id;
        final JavaScriptReplyProxy port;
        final Semaphore credits=new Semaphore(3);
        int pending;
        AlertDialog prompt;
        Future<?> task;
        Session(String id, JavaScriptReplyProxy port){this.id=id;this.port=port;}
        void send(String body){port.postMessage(id+" "+body);}
    }
    void message(String msg, JavaScriptReplyProxy port) {
        if(msg==null || msg.length()>45 || !msg.matches("[0-9a-f-]{36} (start|ack|stop)"))return;
        String id=msg.substring(0,36);
        Session s=current;
        if(msg.endsWith(" start")){
            if(!allowed.getAsBoolean() || !permission() || s!=null || !host.hasWindowFocus()){
                port.postMessage(id+" denied");return;
            }
            Session next=new Session(id,port);
            current=next;
            next.prompt=new AlertDialog.Builder(host).setTitle("Allow Linux microphone?")
                .setMessage("A Linux program wants live audio from this device. Allow this recording only? Opening Home or leaving Borzux stops capture.")
                .setNegativeButton("Deny",(d,w)->finish(next,"denied"))
                .setOnCancelListener(d->finish(next,"denied"))
                .setPositiveButton("Allow once",(d,w)->{
                    if(current!=next)return;
                    if(!permission() || !allowed.getAsBoolean()){finish(next,"denied");return;}
                    next.task=io.submit(()->record(next));
                }).show();
        } else if(s!=null && s.id.equals(id)){
            if(msg.endsWith(" stop"))finish(s,"stopped");
            else if(s.pending>0){s.pending--;s.credits.release();}
        }
    }
    void stop(){if(current!=null)finish(current,"stopped");}
    private void finish(Session s,String reason){
        if(current!=s)return;
        current=null;
        if(s.task!=null)s.task.cancel(true);
        if(s.prompt!=null)s.prompt.dismiss();
        try{s.send(reason);}catch(RuntimeException ignored){}
        logs.add("GUEST MIC",reason);
    }
    private void record(Session s){
        AudioRecord ar=null;
        String reason="capture failed";
        try{
            int channel=AudioFormat.CHANNEL_IN_MONO, format=AudioFormat.ENCODING_PCM_16BIT;
            int min=AudioRecord.getMinBufferSize(48000,channel,format);
            if(min<=0 || host.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)return;
            ar=new AudioRecord(MediaRecorder.AudioSource.MIC,48000,channel,format,Math.max(min,7680));
            if(ar.getState()!=AudioRecord.STATE_INITIALIZED)return;
            ar.startRecording();
            if(ar.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)return;
            byte[] pcm=new byte[1920];
            int offset=0;
            long last=SystemClock.elapsedRealtime();
            while(!Thread.currentThread().isInterrupted() && permission()){
                int n=ar.read(pcm,offset,pcm.length-offset,AudioRecord.READ_NON_BLOCKING);
                if(n<0)return;
                if(n==0){if(SystemClock.elapsedRealtime()-last>1500)return;Thread.sleep(4);continue;}
                offset+=n;
                if(offset<pcm.length)continue;
                offset=0;
                last=SystemClock.elapsedRealtime();
                if(!s.credits.tryAcquire(750,TimeUnit.MILLISECONDS)){reason="receiver stalled";return;}
                String data=Base64.encodeToString(pcm,Base64.NO_WRAP);
                host.runOnUiThread(()->{
                    if(current!=s)return;
                    if(!allowed.getAsBoolean() || !permission()){finish(s,"stopped");return;}
                    try{s.pending++;s.send(data);}catch(RuntimeException ex){finish(s,"delivery failed");}
                });
            }
        }catch(InterruptedException ex){Thread.currentThread().interrupt();}
        catch(RuntimeException ex){reason=ex.getClass().getSimpleName();}
        finally{
            if(ar!=null){try{ar.stop();}catch(RuntimeException ignored){}ar.release();}
            String result=reason;
            host.runOnUiThread(()->finish(s,result));
        }
    }
}
