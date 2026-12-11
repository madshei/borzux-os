package dev.madshei.unkernel;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;

/** Explicit, bounded foreground test. Samples are discarded; only peak RMS is reported. */
final class NativeMicProbe {
    static String run(Context context) {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            return "Microphone permission denied";
        StringBuilder report=new StringBuilder();
        for(int source:new int[]{MediaRecorder.AudioSource.MIC,MediaRecorder.AudioSource.VOICE_RECOGNITION}) {
            for(int rate:new int[]{48000,16000}) {
                AudioRecord r=null;
                try {
                    int min=AudioRecord.getMinBufferSize(rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
                    if(min<=0){report.append("Unsupported rate ").append(rate).append('\n');continue;}
                    if (Thread.currentThread().isInterrupted()) return "Test interrupted";
                    if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
                        return "Microphone permission denied or revoked";
                    r=new AudioRecord(source,rate,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min,8192));
                    if(r.getState()!=AudioRecord.STATE_INITIALIZED)throw new IllegalStateException("init failed");
                    r.startRecording();
                    if(r.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException("start failed");
                    short[] samples=new short[1024];double peak=0;int count=0;
                    long until=android.os.SystemClock.elapsedRealtime()+1800;
                    while(android.os.SystemClock.elapsedRealtime()<until&&!Thread.currentThread().isInterrupted()) {
                        int n=r.read(samples,0,samples.length,AudioRecord.READ_NON_BLOCKING);
                        if(n<0)throw new IllegalStateException("read error "+n);
                        if(n==0){Thread.sleep(20);continue;}
                        count+=n;double sum=0;for(int i=0;i<n;i++){double x=samples[i]/32768.0;sum+=x*x;}peak=Math.max(peak,Math.sqrt(sum/n));
                    }
                    if(count==0)throw new IllegalStateException("no samples");
                    return report+String.format(java.util.Locale.ROOT,"AudioRecord started: source %d, %d Hz, %d samples, peak RMS %.2f%%. %s",source,rate,count,peak*100,peak>0.001?"Signal detected":"No clear signal detected");
                }catch(SecurityException e){return "Microphone permission denied or revoked";}catch(InterruptedException e){Thread.currentThread().interrupt();return "Test interrupted";}catch(Exception e){report.append("Source ").append(source).append(", ").append(rate).append(" Hz: ").append(e.getClass().getSimpleName()).append('\n');}
                finally{if(r!=null){try{r.stop();}catch(Exception ignored){}r.release();}}
                if(Thread.currentThread().isInterrupted())return "Test interrupted";
            }
        }
        return report+"Native capture failed; check microphone privacy, permissions, and other recording apps.";
    }
}
