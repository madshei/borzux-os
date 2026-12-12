package dev.madshei.unkernel;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import java.io.*;
import java.nio.charset.StandardCharsets;
import android.net.Uri;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import org.json.JSONObject;

public final class MainActivity extends Activity {
    private static final String VERSION="0.2.7 RC6-dev2";
    private static final String PROBE_PATH="/borzux-probe-v021.html";
    private LinearLayout root, launcher, toolbar;
    private FrameLayout content;
    private WebView web;
    private HostDownloads downloads;
    private ValueCallback<Uri[]> filePicker;
    private PermissionRequest mediaRequest;
    private View customView;
    private WebChromeClient.CustomViewCallback customCallback;
    private static final int PICK_FILES=2401, MEDIA_PERMISSIONS=2402, NATIVE_MIC_PERMISSION=2405;
    private final java.util.concurrent.ExecutorService micIo=java.util.concurrent.Executors.newSingleThreadExecutor();
    private java.util.concurrent.Future<?> micTask;
    private Thread.UncaughtExceptionHandler oldCrashHandler, crashHandler;
    private static final int SAVE_FILE=2403, PICK_NATIVE=2404;
    private InputStream importStream;
    private androidx.webkit.JavaScriptReplyProxy importReply;
    private boolean importPending;
    private long importRead;
    private final java.util.concurrent.ExecutorService transferIo=java.util.concurrent.Executors.newSingleThreadExecutor();
    private boolean transferChunkInFlight;
    private java.io.OutputStream exportStream;
    private androidx.webkit.JavaScriptReplyProxy exportReply;
    private long exportSize, exportWritten;
    private boolean exportPending;
    private Uri exportUri;
    private Button fullButton;
    private TextView status, ramLabel, hostLabel, diskLabel;
    private SeekBar ram, diskSlider;
    private Switch net, jit, automaticRam, safeZram, experimentalSmp;
    private Spinner cpuSelector;
    private int[] cpuSteps;
    private boolean booted, full, booting, glass=true, mainLoadFailed, smpConsent;
    private boolean lowEffects;
    private long lastPressureSync;
    private int requestedCpus=1, preflightCpus=1;
    private TextView cpuResult;
    private volatile boolean externalNetwork=true;
    private LocalRuntimeServer runtime;
    private final RuntimeLog logs=new RuntimeLog();
    private Switch guestMicSwitch;
    private boolean foreground;
    private final GuestMic guestMic=new GuestMic(this,micIo,
        ()->foreground && guestMicSwitch.isChecked() && runtimePage() && web.isShown()
            && "1".equals(Uri.parse(web.getUrl()).getQueryParameter("borzuxMic")),logs);
    private final Handler handler=new Handler(Looper.getMainLooper());
    private int selectedRam=512, selectedDisk=4, bootGeneration;
    private BootConfig pendingBoot;
    private long loadStarted;
    private final int[] memorySteps=MemoryPolicy.STEPS;
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private TextView text(String s, int sp) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(sp); t.setTextColor(Color.WHITE); t.setPadding(0,dp(6),0,dp(6)); return t;
    }
    private TextView note(String s) { TextView t=text(s,13); t.setTextColor(0xFFCBC5DE); return t; }
    private Button button(String s, Runnable action) {
        Button b = new Button(this); b.setText(s); b.setAllCaps(false); b.setTextColor(Color.WHITE); b.setTextSize(14); b.setMinHeight(dp(44)); b.setBackground(glassBackground(0xCC312844, 0xDD171A2B)); b.setOnClickListener(v -> action.run()); return b;
    }
    private GradientDrawable glassBackground(int top, int bottom) { GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{top,bottom}); g.setCornerRadius(dp(18)); g.setStroke(dp(1),0x557C5CFF); return g; }
    private void addButton(LinearLayout card,String label,Runnable action) { LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.topMargin=dp(8); card.addView(button(label,action),lp); }
    private LinearLayout card(String title) {
        LinearLayout c=new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(dp(16),dp(10),dp(16),dp(14)); c.setBackground(glassBackground(0xB52B2841,0xCC141A2A));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.topMargin=dp(12); launcher.addView(c,lp);
        TextView t=text(title,19); t.setTextColor(0xFFD8C4FF); c.addView(t); return c;
    }
    private Switch toggle(LinearLayout card,String title,boolean enabled) { Switch s=new Switch(this); s.setText(title); s.setTextColor(Color.WHITE); s.setChecked(enabled); s.setPadding(0,dp(5),0,dp(5)); card.addView(s); return s; }
    private SharedPreferences prefs(){return getSharedPreferences("profile",MODE_PRIVATE);}
    private ActivityManager.MemoryInfo memoryInfo(){ActivityManager.MemoryInfo i=new ActivityManager.MemoryInfo(); ((ActivityManager)getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(i); return i;}
    private static long mib(long n){return n/(1024L*1024L);}
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        oldCrashHandler=Thread.getDefaultUncaughtExceptionHandler();
        crashHandler=(thread,error)->{try{prefs().edit().putString("lastCrash",CrashSummary.describe(error)).commit();}catch(Throwable ignored){}if(oldCrashHandler!=null)oldCrashHandler.uncaughtException(thread,error);else android.os.Process.killProcess(android.os.Process.myPid());};
        Thread.setDefaultUncaughtExceptionHandler(crashHandler);
        if(!prefs().contains("offerPersonalSetup")) prefs().edit().putBoolean("offerPersonalSetup",!prefs().contains("ram")).apply();
        downloads=new HostDownloads(this);lowEffects=prefs().getBoolean("lowEffects",false);
        root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xFF090B14,0xFF24203B,0xFF101A29,0xFF090B14}));
        root.setOnApplyWindowInsetsListener((v,insets)->{v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());return insets;});
        toolbar=new LinearLayout(this); toolbar.setPadding(dp(8),dp(6),dp(8),dp(6)); toolbar.setGravity(Gravity.CENTER_VERTICAL);
        String[] labels={"Home","Desktop","Full screen"}; Runnable[] actions={this::showLauncher,this::revealDesktop,this::toggleFull};
        for(int i=0;i<labels.length;i++){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(46),1); lp.setMargins(dp(3),0,dp(3),0);Button b=button(labels[i],actions[i]);if(i==2)fullButton=b;toolbar.addView(b,lp);}
        root.addView(toolbar);
        content=new FrameLayout(this); root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        status=note("Ready • bundled runtime (alpha)"); status.setPadding(dp(12),0,dp(12),dp(6)); root.addView(status);
        setContentView(root); createLauncher(); showLauncher();
    }
    private void createLauncher() {
        SharedPreferences p=prefs();
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true); launcher=new LinearLayout(this); launcher.setOrientation(LinearLayout.VERTICAL); launcher.setPadding(dp(16),dp(18),dp(16),dp(24)); scroll.addView(launcher); content.addView(scroll);
        ImageView logo=new ImageView(this); logo.setImageResource(R.drawable.borzux_logo); logo.setContentDescription("Borzux OS logo"); LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(96),dp(96)); lp.gravity=Gravity.CENTER_HORIZONTAL; launcher.addView(logo,lp);
        TextView title=text("Borzux OS",30); title.setGravity(Gravity.CENTER); launcher.addView(title); TextView tagline=text("Beyond the Kernel",16); tagline.setTextColor(0xFFB48CFF); tagline.setGravity(Gravity.CENTER); launcher.addView(tagline);
        LinearLayout memory=card("Memory & performance");
        hostLabel=note(""); memory.addView(hostLabel);
        automaticRam=toggle(memory,"Auto RAM (safe recommendation)",p.getBoolean("autoRam",!p.contains("ram")));
        ramLabel=text("Guest RAM: 512 MiB",18); memory.addView(ramLabel);
        ram=new SeekBar(this); ram.setContentDescription("Guest RAM"); memory.addView(ram);
        refreshMemory(p.getInt("ram",512));
        ram.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar s,int progress,boolean user){selectedRam=memorySteps[progress];ramLabel.setText("Guest RAM: "+selectedRam+" MiB");}
            public void onStartTrackingTouch(SeekBar s){} public void onStopTrackingTouch(SeekBar s){}
        });
        automaticRam.setOnCheckedChangeListener((b,on)->refreshMemory(selectedRam));
        memory.addView(note("Performance profiles are available below Virtual CPUs; manual settings are the Custom profile."));
        memory.addView(note("Uses at most 50% of Android available RAM, with additional headroom for WebView/JIT and the current 4096 MiB runtime cap. Applied only on next boot; no live memory resizing."));
        jit=toggle(memory,"JIT acceleration",p.getBoolean("jit",true));
        safeZram=toggle(memory,"Swap off (recommended)",p.getBoolean("safeZram",true));
        memory.addView(note("Swap OFF eliminated the observed 512 MiB boot warning. This uses the official swap=0 setting (uncheck to use desktop swap settings); verify /proc/swaps and /proc/cmdline. If needed, also set Swap OFF in desktop Machine settings."));
        LinearLayout cpu=card("Virtual CPUs");
        int threads=Math.max(1,Runtime.getRuntime().availableProcessors()); java.util.ArrayList<Integer> allowed=new java.util.ArrayList<>(); for(int n=1;n<=Math.min(16,threads);n++)allowed.add(n);
        cpuSteps=new int[allowed.size()];String[] cpuLabels=new String[allowed.size()];int idx=0;for(int i=0;i<allowed.size();i++){cpuSteps[i]=allowed.get(i);cpuLabels[i]=cpuSteps[i]+" vCPU";if(cpuSteps[i]<=p.getInt("cpus",1))idx=i;}
        cpuSelector=new Spinner(this);ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,cpuLabels);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);cpuSelector.setAdapter(adapter);cpuSelector.setSelection(idx);cpu.addView(cpuSelector);
        experimentalSmp=toggle(cpu,"Experimental local-origin shared memory",false);
        cpuResult=note("Choose 2 or more vCPUs to test SMP.");cpu.addView(cpuResult);
        experimentalSmp.setOnCheckedChangeListener((b,on)->{if(!on){smpConsent=false;return;} if(!smpConsent)new AlertDialog.Builder(this).setTitle("Enable experimental SMP?").setMessage("WebView does not guarantee per-origin renderer isolation. This opt-in relaxes that protection for the bundled 127.0.0.1:18765 origin only, so shared-memory APIs may work. Do not load untrusted web content. It applies to the next boot and is not remembered after reopening the app.").setNegativeButton("Cancel",(d,w)->experimentalSmp.setChecked(false)).setPositiveButton("Enable",(d,w)->{smpConsent=true;}).setOnCancelListener(d->experimentalSmp.setChecked(false)).show();});
        cpu.addView(note("Multiple CPUs require a bundled SMP kernel and a real isolated shared-memory Worker. If the preflight fails, Borzux boots with one CPU. Confirm with nproc in Linux."));
        LinearLayout profiles=card("Performance profiles");
        profiles.addView(note("Profiles change the requested CPU/RAM, JIT and swap settings for the next boot. Android resource caps and SMP consent still apply."));
        for(ProfilePolicy.Profile profile:ProfilePolicy.Profile.values())addButton(profiles,profile.label,()->applyProfile(profile));
        LinearLayout disk=card("Storage & network");
        diskLabel=text("Virtual disk: 4 GiB",18);disk.addView(diskLabel);
        diskSlider=new SeekBar(this);diskSlider.setContentDescription("Virtual disk capacity");disk.addView(diskSlider);refreshStorage(p.getInt("diskGiB",4));
        diskSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int progress,boolean user){selectedDisk=progress+4;updateDiskLabel();}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}});
        disk.addView(note("Maximum new disk request: 80% of free Android storage, and the runtime quota. Disk capacity is sparse and existing disks never shrink. Save and shut down before resizing."));
        net=toggle(disk,"Guest networking",p.getBoolean("net",true));
        disk.addView(note("Turn networking off for an offline guest. For a genuine cold-boot test, also enable Android airplane mode and turn Wi-Fi off."));
        addButton(disk,"Boot Linux desktop",this::requestBoot); addButton(disk,"Return to current session",this::showDesktop);
        LinearLayout apps=card("Linux applications"); apps.addView(note("The upstream desktop catalog installs apps on demand. Manage Debian packages and Linux downloads in Application Manager, or download directly into Android Downloads using Download Manager."));
        addButton(apps,"Open desktop / App Catalog",this::showDesktop); addButton(apps,"Application Manager",this::packageManager); addButton(apps,"Download Manager",()->downloads.show()); addButton(apps,"Paste Android clipboard",this::pasteAndroidClipboard);
        addButton(apps,"Linux users",()->new AlertDialog.Builder(this)
            .setTitle("Linux users")
            .setMessage("Run borzux-users in the Debian terminal to create an account, set a password or open a login shell. Only the primary account starts the desktop. Enter passwords in Linux only.")
            .setPositiveButton("Copy command",(dialog,which)->copyCommand("Linux users","borzux-users"))
            .setNegativeButton("Cancel",null).show());
        addButton(disk,"Clean shutdown Linux",()->desktopEvent("borzux-clean-shutdown"));
        LinearLayout developer=card("Advanced settings");
        Switch developerMode=toggle(developer,"Developer Mode",p.getBoolean("developerMode",false));
        LinearLayout diagnostics=card("Developer tools");
        diagnostics.setVisibility(developerMode.isChecked()?View.VISIBLE:View.GONE);
        developerMode.setOnCheckedChangeListener((b,on)->{prefs().edit().putBoolean("developerMode",on).apply();diagnostics.setVisibility(on?View.VISIBLE:View.GONE);});
        addButton(diagnostics,"Account setup / recovery",()->desktopEvent("borzux-account"));
        addButton(diagnostics,"Test microphone / camera / speaker",()->desktopEvent("borzux-media-tests"));
        guestMicSwitch=toggle(diagnostics,"Native Linux microphone (experimental)",false);
        guestMicSwitch.setEnabled(androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.WEB_MESSAGE_LISTENER));
        diagnostics.addView(note("Enable before boot. Linux must request recording and you must allow it each time. Leaving the desktop stops audio. Restart the guest to change input modes."));
        guestMicSwitch.setOnCheckedChangeListener((b,on)->{
            if(!on){guestMic.stop();return;}
            if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},2406);
        });
        addButton(diagnostics,"Native microphone test",this::requestNativeMic);
        addButton(diagnostics,"Network status and speed",this::networkStatus);
        addButton(diagnostics,"Test Linux network / Wisp",()->desktopEvent("borzux-network-test"));
        addButton(diagnostics,"Local crash report",this::crashReport);
        addButton(diagnostics,"Android app permissions",()->startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()))));
        addButton(diagnostics,"Runtime capabilities",()->probe(true)); addButton(diagnostics,"Runtime / error log",this::showLogs);
        addButton(diagnostics,"Copy guest diagnostics command",()->copyGuestTool("report","Guest diagnostics"));
        addButton(diagnostics,"Create persistence marker",()->copyGuestTool("create","Create persistence marker"));
        addButton(diagnostics,"Verify marker after reboot",()->copyGuestTool("verify","Verify persistence marker"));
        addButton(diagnostics,"Copy clean shutdown command",()->copyCommand("Clean shutdown","sync && sudo poweroff\n"));
        LinearLayout appearance=card("Appearance & identity");
        Switch effects=toggle(appearance,"Glass effects in desktop",p.getBoolean("glass",true));glass=effects.isChecked();effects.setOnCheckedChangeListener((b,on)->{glass=on;prefs().edit().putBoolean("glass",on).apply();applyGlass();});
        addButton(appearance,"Personal wallpaper / offline themes",()->desktopEvent("borzux-wallpaper"));
        addButton(appearance,"About Borzux OS",this::about);
        launcher.addView(note("Bundled runtime • no remote desktop fallback • v"+VERSION));
    }
    private void applyProfile(ProfilePolicy.Profile profile){
        if(profile==ProfilePolicy.Profile.CUSTOM){Toast.makeText(this,"Adjust RAM and CPU manually above; applies on next boot",Toast.LENGTH_LONG).show();return;}
        automaticRam.setChecked(false);refreshMemory(profile.ramMiB);
        lowEffects=profile==ProfilePolicy.Profile.BATTERY;prefs().edit().putBoolean("lowEffects",lowEffects).apply();applyGlass();
        int cpu=ProfilePolicy.cpu(profile,cpuSteps.length);cpuSelector.setSelection(cpu-1);
        jit.setChecked(true);safeZram.setChecked(true);
        Toast.makeText(this,profile.label+" • "+cpu+" vCPU • "+selectedRam+" MiB requested for next boot",Toast.LENGTH_LONG).show();
    }
    private void desktopEvent(String event){if(!booted||!runtimePage()){Toast.makeText(this,"Boot Linux before using this feature",Toast.LENGTH_LONG).show();return;}showDesktop();web.evaluateJavascript("window.dispatchEvent(new Event("+JSONObject.quote(event)+"))",null);}
    private void refreshMemory(int requested) {
        ActivityManager.MemoryInfo i=memoryInfo();long total=mib(i.totalMem), available=mib(i.availMem), threshold=mib(i.threshold), budget=MemoryPolicy.budget(total,available,threshold);
        int max=MemoryPolicy.floorStep(budget), last=0;while(last+1<memorySteps.length&&memorySteps[last+1]<=max)last++;
        int target=automaticRam.isChecked()?MemoryPolicy.recommended(total,available,threshold):requested;
        int pos=0;while(pos<last&&memorySteps[pos+1]<=target)pos++;
        selectedRam=memorySteps[pos];ram.setMax(last);ram.setProgress(pos);ram.setEnabled(!automaticRam.isChecked()&&budget>=64&&!i.lowMemory);ramLabel.setText("Guest RAM: "+selectedRam+" MiB");
        hostLabel.setText("Android available: "+available+" / "+total+" MiB\nGuest budget: "+budget+" MiB"+(i.lowMemory?" • low memory":""));
    }
    private int storageCap(){return MemoryPolicy.storageCapGiB(new StatFs(getFilesDir().getAbsolutePath()).getAvailableBytes());}
    private void updateDiskLabel(){int cap=storageCap();diskLabel.setText("Requested virtual disk: "+selectedDisk+" GiB\nAndroid free: "+String.format(java.util.Locale.ROOT,"%.2f",new StatFs(getFilesDir().getAbsolutePath()).getAvailableBytes()/1073741824.0)+" GiB\n80% free-space budget: "+cap+" GiB"+(cap<4?" • no growth available":""));}
    private void refreshStorage(int requested){if(diskSlider==null)return;int cap=storageCap();selectedDisk=Math.max(4,Math.min(requested,cap));diskSlider.setMax(Math.max(0,cap-4));diskSlider.setProgress(selectedDisk-4);diskSlider.setEnabled(cap>4);updateDiskLabel();}
    private void showLauncher(){guestMic.stop();if(content==null)return;if(full)setFull(false);if(web!=null)web.setVisibility(View.GONE);((View)launcher.getParent()).setVisibility(View.VISIBLE);if(!booting){refreshMemory(selectedRam);refreshStorage(selectedDisk);}}
    private void showDesktop(){if(!booted&&!booting){requestBoot();return;}((View)launcher.getParent()).setVisibility(View.GONE);if(web!=null)web.setVisibility(View.VISIBLE);}
    private void revealDesktop(){
        boolean wasRunning=booted;showDesktop();
        if(wasRunning&&web!=null&&trusted(Uri.parse(web.getUrl())))web.evaluateJavascript("window.dispatchEvent(new Event('borzux-show-desktop'))",null);
    }
    private void requestBoot(){if(booting){showDesktop();return;}if(booted)new AlertDialog.Builder(this).setTitle("Restart runtime?").setMessage("Save your work. Run sync and shut Linux down cleanly first. Reloading a live VM can interrupt disk writes.").setNegativeButton("Cancel",null).setPositiveButton("Reload",(d,w)->boot()).show();else boot();}
    private void boot(){
        if(cpuSteps[cpuSelector.getSelectedItemPosition()]>1&&!smpConsent){
            new AlertDialog.Builder(this).setTitle("Test multiple CPUs?").setMessage("Enable experimental shared memory for the local Borzux origin only. WebView does not guarantee renderer isolation. If unsupported, Linux will boot on one CPU.").setNegativeButton("Boot single CPU",(d,w)->{cpuSelector.setSelection(0);boot();}).setPositiveButton("Enable and boot",(d,w)->{smpConsent=true;experimentalSmp.setChecked(true);boot();}).setNeutralButton("Cancel",null).show();return;
        }
        ActivityManager.MemoryInfo i=memoryInfo();long total=mib(i.totalMem),available=mib(i.availMem),threshold=mib(i.threshold);
        if(automaticRam.isChecked())refreshMemory(selectedRam);
        if(!MemoryPolicy.canBoot(selectedRam,total,available,threshold,i.lowMemory)){refreshMemory(selectedRam);status.setText("Low host memory • choose a lower RAM value or close other apps");new AlertDialog.Builder(this).setTitle("RAM budget changed").setMessage("Guest boot has been stopped to avoid host memory pressure. Check the updated memory budget and retry.").setPositiveButton("OK",null).show();return;}
        refreshStorage(selectedDisk);
        int ramCap=MemoryPolicy.floorStep(MemoryPolicy.budget(total,available,threshold));
        int diskCap=Math.max(4,storageCap());
        BootConfig cfg=new BootConfig(selectedRam,net.isChecked(),jit.isChecked(),cpuSteps[cpuSelector.getSelectedItemPosition()],safeZram.isChecked(),selectedDisk,ramCap,diskCap);
        prefs().edit().putInt("ram",selectedRam).putBoolean("net",cfg.networking).putBoolean("jit",cfg.jit).putBoolean("autoRam",automaticRam.isChecked()).putBoolean("safeZram",cfg.requestNoZram).putInt("cpus",cfg.cpus).putInt("diskGiB",cfg.diskGiB).apply();
        logs.clear(); logs.add("BOOT","Requested RAM="+cfg.memoryMiB+" MiB, CPUs="+cfg.cpus+", networking="+cfg.networking+", ZRAM-off request="+cfg.requestNoZram);
        try{if(runtime==null)runtime=new LocalRuntimeServer(getAssets(),logs);}catch(IOException e){logs.add("BOOT",e.toString());status.setText("Local runtime failed: "+e.getMessage());new AlertDialog.Builder(this).setTitle("Cannot start bundled runtime").setMessage(e.toString()).setPositiveButton("OK",null).show();return;}
        if(web==null)createWeb();
        abortExport();abortImport();if(filePicker!=null){filePicker.onReceiveValue(null);filePicker=null;}if(mediaRequest!=null){mediaRequest.deny();mediaRequest=null;}booting=true;booted=false;externalNetwork=cfg.networking;pendingBoot=cfg;int generation=++bootGeneration;
        requestedCpus=cfg.cpus;preflightCpus=1;
        boolean trySmp=cfg.cpus>1&&runtime.hasSmpKernel();
        boolean optedIn=IsolationController.configure(web,trySmp&&smpConsent,logs);runtime.setDocumentIsolation(optedIn);
        showDesktop();
        if(trySmp){status.setText("Checking shared-memory Worker…");web.loadUrl(BootConfig.ORIGIN.substring(0,BootConfig.ORIGIN.length()-1)+PROBE_PATH+"?attempt="+SystemClock.elapsedRealtime());handler.postDelayed(()->{if(generation==bootGeneration&&pendingBoot!=null)finishProbe(generation,false,false,"Preflight timed out");},8000);}
        else finishProbe(generation,false,false,cfg.cpus>1?"No bundled SMP kernel":"Single CPU requested");
    }
    private void pollSmp(int generation,int tries){
        if(generation!=bootGeneration||pendingBoot==null||web==null)return;
        web.evaluateJavascript("window.borzuxProbe || null",result->{
            if(generation!=bootGeneration||pendingBoot==null)return;
            try{JSONObject j=new JSONObject(result);if(j.optBoolean("done")){finishProbe(generation,j.optBoolean("isolated"),j.optBoolean("sharedWorker"),j.optString("reason"));return;}}catch(Exception ignored){}
            if(tries<24)handler.postDelayed(()->pollSmp(generation,tries+1),250);else finishProbe(generation,false,false,"No shared-memory probe result");
        });
    }
    private void finishProbe(int generation,boolean isolated,boolean shared,String reason){
        if(generation!=bootGeneration||pendingBoot==null||web==null||runtime==null)return;
        BootConfig requested=pendingBoot;pendingBoot=null;
        int effective=MemoryPolicy.effectiveCpus(requested.cpus,Runtime.getRuntime().availableProcessors(),isolated,shared,runtime.hasSmpKernel());
        preflightCpus=effective;
        logs.add("SMP",reason+"; requested="+requested.cpus+", effective="+effective);
        cpuResult.setText("Requested: "+requested.cpus+" • preflight: "+effective+"\n"+reason+"\nConfirm actual CPUs with nproc.");
        if(effective==1){IsolationController.configure(web,false,logs);runtime.setDocumentIsolation(false);}
        BootConfig cfg=new BootConfig(requested.memoryMiB,requested.networking,requested.jit,effective,requested.requestNoZram,requested.diskGiB,requested.ramCapMiB,requested.diskCapGiB);
        status.setText(effective<requested.cpus?"SMP unavailable • booting with one CPU":"Loading bundled runtime…");mainLoadFailed=false;loadStarted=SystemClock.elapsedRealtime();web.loadUrl(cfg.url()+(guestMicSwitch.isChecked()?"&borzuxMic=1":"")+(prefs().getBoolean("offerPersonalSetup",false)?"&borzuxSetup=1":""));
    }
    private static boolean trusted(Uri u){return u!=null&&"http".equalsIgnoreCase(u.getScheme())&&"127.0.0.1".equals(u.getHost())&&u.getPort()==LocalRuntimeServer.PORT&&u.getUserInfo()==null;}
    private WebResourceResponse intercept(WebResourceRequest request){
        Uri u=request.getUrl();String scheme=u.getScheme();if(!trusted(u)&&("http".equalsIgnoreCase(scheme)||"https".equalsIgnoreCase(scheme))&&(!externalNetwork||BootConfig.isBootAsset(u.getPath()))){logs.add("NETWORK","Blocked external request to "+u.getHost()+(!externalNetwork?" (offline guest)":" (boot asset)"));return new WebResourceResponse("text/plain","UTF-8",403,"External request disabled",java.util.Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));}return null;
    }
    private void createWeb(){
        web=new WebView(this);web.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);content.addView(web,new FrameLayout.LayoutParams(-1,-1));WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);s.setSupportMultipleWindows(false);s.setJavaScriptCanOpenWindowsAutomatically(false);s.setSafeBrowsingEnabled(true);s.setMediaPlaybackRequiresUserGesture(false);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        ServiceWorkerController.getInstance().setServiceWorkerClient(new ServiceWorkerClient(){@Override public WebResourceResponse shouldInterceptRequest(WebResourceRequest request){return intercept(request);}});
        installNativeMessages();
        web.setWebChromeClient(new WebChromeClient(){
            @Override public void onPermissionRequest(PermissionRequest r){requestMedia(r);}
            @Override public void onPermissionRequestCanceled(PermissionRequest r){if(mediaRequest==r)mediaRequest=null;}
            @Override public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> callback,FileChooserParams params){
                if(v!=web||!runtimePage()){callback.onReceiveValue(null);return true;}
                if(filePicker!=null)filePicker.onReceiveValue(null);filePicker=callback;
                try{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,params.getMode()==FileChooserParams.MODE_OPEN_MULTIPLE);startActivityForResult(i,PICK_FILES);}catch(Exception e){filePicker=null;callback.onReceiveValue(null);logs.add("FILES",e.toString());}return true;
            }
            @Override public void onShowCustomView(View view,CustomViewCallback callback){if(customView!=null){callback.onCustomViewHidden();return;}customView=view;customCallback=callback;content.addView(view,new FrameLayout.LayoutParams(-1,-1));if(web!=null)web.setVisibility(View.GONE);setFull(true);}
            @Override public void onHideCustomView(){hideCustomView();}
            @Override public boolean onConsoleMessage(ConsoleMessage m){logs.add("WEB "+m.messageLevel(),m.message());return true;}
        });
        web.setWebViewClient(new WebViewClient(){
            @Override public void onPageStarted(WebView v,String url,android.graphics.Bitmap favicon){if(v==web){guestMic.stop();abortExport();abortImport();if(filePicker!=null){filePicker.onReceiveValue(null);filePicker=null;}if(mediaRequest!=null){mediaRequest.deny();mediaRequest=null;}}}
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return r.isForMainFrame()&&!trusted(r.getUrl());}
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){return intercept(r);}
            @Override public void onPageFinished(WebView v,String url){if(!trusted(Uri.parse(url))||v!=web)return;if(PROBE_PATH.equals(Uri.parse(url).getPath())){pollSmp(bootGeneration,0);return;}if(!"/".equals(Uri.parse(url).getPath())||pendingBoot!=null||mainLoadFailed)return;booting=false;booted=true;long ms=SystemClock.elapsedRealtime()-loadStarted;logs.add("BOOT","Desktop document loaded in "+ms+" ms (not guest-ready timing)");status.setText("CPU requested: "+requestedCpus+" • preflight: "+preflightCpus+" • waiting for guest");probe(false);applyGlass();refreshGuestCpu(bootGeneration,0);syncFullState();}
            @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){logs.add("WEB ERROR",e.getErrorCode()+" "+e.getDescription());if(r.isForMainFrame()&&!PROBE_PATH.equals(r.getUrl().getPath())){mainLoadFailed=true;booting=false;booted=false;status.setText("Runtime load failed: "+e.getDescription());}}
            @Override public void onReceivedHttpError(WebView v,WebResourceRequest r,WebResourceResponse e){logs.add("HTTP ERROR",e.getStatusCode()+" "+r.getUrl().getHost());if(r.isForMainFrame()&&!PROBE_PATH.equals(r.getUrl().getPath())){mainLoadFailed=true;booting=false;booted=false;status.setText("Runtime HTTP error: "+e.getStatusCode());}}
            @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail d){guestMic.stop();logs.add("RENDERER",d.didCrash()?"Crashed":"Ended by Android");prefs().edit().putString("lastRenderer",d.didCrash()?"Renderer crashed":"Renderer ended by Android").apply();pendingBoot=null;bootGeneration++;abortExport();abortImport();if(filePicker!=null){filePicker.onReceiveValue(null);filePicker=null;}mediaRequest=null;if(customView!=null){content.removeView(customView);customView=null;customCallback=null;}content.removeView(v);v.destroy();web=null;booted=false;booting=false;showLauncher();status.setText("Runtime process ended. Boot again; verify persistent disk.");return true;}
        });
        web.setDownloadListener((url,ua,disposition,mime,length)->{if(url!=null&&url.startsWith("https://"))downloads.prompt(url);else Toast.makeText(this,"Use Borzux file export for guest files; unsupported download URL",Toast.LENGTH_LONG).show();});
    }
    private void probe(boolean dialog){
        if(web==null||web.getUrl()==null||!trusted(Uri.parse(web.getUrl()))){if(dialog)new AlertDialog.Builder(this).setMessage("Boot the desktop first. Update Android System WebView if JSPI is missing.").setPositiveButton("OK",null).show();return;}
        web.evaluateJavascript("({jspi:typeof WebAssembly.Suspending==='function'&&typeof WebAssembly.promising==='function',worker:typeof Worker==='function',opfs:!!navigator.storage?.getDirectory,isolated:crossOriginIsolated,sab:typeof SharedArrayBuffer==='function',webgpu:!!navigator.gpu})",result->{logs.add("CAPABILITIES",result);if(dialog)new AlertDialog.Builder(this).setTitle("Runtime capabilities").setMessage(result).setPositiveButton("OK",null).show();else try{if(!new JSONObject(result).optBoolean("jspi"))status.setText("JSPI missing • update Android System WebView");}catch(Exception ignored){}});
    }
    private void requestNativeMic(){
        new AlertDialog.Builder(this).setTitle("Native microphone diagnostic").setMessage("Close other recording apps and speak during the test. Audio samples are discarded; only signal level is displayed.").setNegativeButton("Cancel",null).setPositiveButton("Test",(d,w)->{if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},NATIVE_MIC_PERMISSION);else startNativeMic();}).show();
    }
    private void startNativeMic(){if(micTask!=null&&!micTask.isDone())return;status.setText("Testing Android AudioRecord…");micTask=micIo.submit(()->{String result=NativeMicProbe.run(getApplicationContext());runOnUiThread(()->{if(isFinishing()||isDestroyed()||!hasWindowFocus())return;logs.add("NATIVE MIC",result);status.setText("Native microphone test completed");new AlertDialog.Builder(this).setTitle("Android microphone result").setMessage(result).setPositiveButton("OK",null).show();});});}
    @Override protected void onResume(){super.onResume();foreground=true;}
    @Override protected void onPause(){foreground=false;guestMic.stop();if(micTask!=null)micTask.cancel(true);super.onPause();}
    private void crashReport(){if(runtimePage())web.evaluateJavascript("Number(window.KW?.errors?.length||0)",r->showCrashReport(r));else showCrashReport("not running");}
    private void showCrashReport(String runtimeCount){String report="Borzux OS "+VERSION+"\nAndroid API "+Build.VERSION.SDK_INT+"\nLast Java exception: "+prefs().getString("lastCrash","None recorded")+"\nLast renderer event: "+prefs().getString("lastRenderer","None recorded")+"\nCurrent Runtime error count: "+runtimeCount;
        new AlertDialog.Builder(this).setTitle("Local crash report — review before copying").setMessage(report).setNeutralButton("Clear",(d,w)->prefs().edit().remove("lastCrash").remove("lastRenderer").apply()).setNegativeButton("Close",null).setPositiveButton("Copy",(d,w)->copyRaw("Borzux crash summary",report)).show();}
    private void networkStatus(){
        android.net.ConnectivityManager cm=(android.net.ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);
        android.net.Network active=cm==null?null:cm.getActiveNetwork();android.net.NetworkCapabilities c=active==null?null:cm.getNetworkCapabilities(active);
        String state=c==null?"No active Android network":(c.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)?"Validated Android network":"Android network not validated");
        int uid=android.os.Process.myUid();long rx=android.net.TrafficStats.getUidRxBytes(uid),tx=android.net.TrafficStats.getUidTxBytes(uid),start=SystemClock.elapsedRealtime();
        status.setText("Sampling application network traffic…");handler.postDelayed(()->{if(isFinishing()||isDestroyed())return;long r=android.net.TrafficStats.getUidRxBytes(uid),t=android.net.TrafficStats.getUidTxBytes(uid);double secs=Math.max(0.001,(SystemClock.elapsedRealtime()-start)/1000.0);String rate=rx<0||tx<0||r<rx||t<tx?"Traffic counters unavailable":String.format(java.util.Locale.ROOT,"App traffic: ↓ %.1f KiB/s · ↑ %.1f KiB/s",(r-rx)/1024.0/secs,(t-tx)/1024.0/secs);status.setText("Network sample completed");new AlertDialog.Builder(this).setTitle("Network status").setMessage(state+"\n"+rate+"\nGuest network requested: "+externalNetwork+"\nIncludes all Borzux app traffic, not a connection speed test. Guest Wisp errors remain in System diagnostics.").setPositiveButton("OK",null).show();},1000);
    }
    private void showLogs(){String report="Borzux OS "+VERSION+"\n"+(runtime==null?"Local HTTP server not started":runtime.stats())+"\n\n"+logs.snapshot();ScrollView scroll=new ScrollView(this);TextView t=text(report,12);t.setTextIsSelectable(true);t.setTextColor(0xFFE2E8F0);t.setPadding(dp(16),dp(12),dp(16),dp(12));scroll.addView(t);new AlertDialog.Builder(this).setTitle("Runtime log (review before sharing)").setView(scroll).setNeutralButton("Clear",(d,w)->logs.clear()).setNegativeButton("Close",null).setPositiveButton("Copy",(d,w)->copyRaw("Borzux diagnostics",report)).show();}
    private String assetText(String name)throws IOException{try(InputStream in=getAssets().open(name);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return new String(out.toByteArray(),StandardCharsets.UTF_8);}}
    private void applyGlass(){if(web==null||web.getUrl()==null||!trusted(Uri.parse(web.getUrl())))return;try{String css=glass?assetText("branding/glass.css"):"";if(lowEffects)css+="\n:where([role=dialog],[role=menu],dialog,[data-tb-pop],.popover,#dock,.borzux-personal-dialog){backdrop-filter:none!important;box-shadow:none!important;}";web.evaluateJavascript("(()=>{let s=document.getElementById('borzux-glass');if(!s){s=document.createElement('style');s.id='borzux-glass';document.head.appendChild(s)}s.textContent="+JSONObject.quote(css)+"})()",null);}catch(IOException e){logs.add("UI",e.toString());}}
    private void copyRaw(String title,String value){((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText(title,value));}
    private void copyCommand(String title,String command){copyRaw(title,command);new AlertDialog.Builder(this).setTitle(title).setMessage("Command copied. Open the Linux terminal, review it and paste to execute. The Android app does not execute guest commands directly.").setPositiveButton("OK",null).show();}
    private void copyGuestTool(String action,String title){try{String script=assetText("branding/guest-tools.sh");copyCommand(title,"sh -s -- "+action+" <<'BORZUX_GUEST_TOOL_EOF'\n"+script+"\nBORZUX_GUEST_TOOL_EOF\n");}catch(IOException e){logs.add("GUEST TOOL",e.toString());status.setText(e.toString());}}
    private boolean runtimePage(){if(web==null||web.getUrl()==null)return false;Uri u=Uri.parse(web.getUrl());return trusted(u)&&"/".equals(u.getPath());}
    private void packageManager(){if(!booted||!runtimePage()){Toast.makeText(this,"Boot Linux before managing packages",Toast.LENGTH_LONG).show();return;}showDesktop();web.evaluateJavascript("window.dispatchEvent(new Event('borzux-app-manager'))",null);}
    private void pasteAndroidClipboard(){if(!booted||!runtimePage()){Toast.makeText(this,"Boot Linux and select a terminal first",Toast.LENGTH_SHORT).show();return;} android.content.ClipboardManager c=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);ClipData clip=c.getPrimaryClip();if(clip==null||clip.getItemCount()==0)return;CharSequence value=clip.getItemAt(0).getText();if(value==null||value.length()>65536){Toast.makeText(this,"Only plain text up to 64 KiB is supported",Toast.LENGTH_SHORT).show();return;}String text=value.toString();new AlertDialog.Builder(this).setTitle("Paste into current Linux terminal?").setMessage("Review before pasting; line breaks may execute commands.\n\n"+(text.length()>2000?text.substring(0,2000)+"… (truncated preview)":text)).setNegativeButton("Cancel",null).setPositiveButton("Paste",(d,w)->{if(runtimePage()){showDesktop();web.evaluateJavascript("window.KW?.term?.paste("+JSONObject.quote(text)+")",null);}}).show();}
    private void requestMedia(PermissionRequest r){
        logs.add("MEDIA","Capture request; Android microphone permission="+(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==android.content.pm.PackageManager.PERMISSION_GRANTED)+", camera permission="+(checkSelfPermission(android.Manifest.permission.CAMERA)==android.content.pm.PackageManager.PERMISSION_GRANTED));
        if(!runtimePage()||!trusted(r.getOrigin())||mediaRequest!=null){r.deny();return;}
        java.util.ArrayList<String> permissions=new java.util.ArrayList<>();
        for(String resource:r.getResources()){
            String p=PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(resource)?android.Manifest.permission.RECORD_AUDIO:PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(resource)?android.Manifest.permission.CAMERA:null;
            if(p==null){r.deny();return;}if(checkSelfPermission(p)!=android.content.pm.PackageManager.PERMISSION_GRANTED&&!permissions.contains(p))permissions.add(p);
        }
        mediaRequest=r;
        new AlertDialog.Builder(this).setTitle("Allow Linux media capture?").setMessage("Borzux requests access to "+(java.util.Arrays.asList(r.getResources()).contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)?"camera":"")+(r.getResources().length>1?" and ":"")+(java.util.Arrays.asList(r.getResources()).contains(PermissionRequest.RESOURCE_AUDIO_CAPTURE)?"microphone":"")+". Only allow if you intended to use this Linux device.")
            .setNegativeButton("Deny",(d,w)->{if(mediaRequest==r){mediaRequest=null;r.deny();}}).setOnCancelListener(d->{if(mediaRequest==r){mediaRequest=null;r.deny();}})
            .setPositiveButton("Allow",(d,w)->{if(mediaRequest!=r)return;if(!runtimePage()||!trusted(r.getOrigin())){mediaRequest=null;r.deny();return;}if(permissions.isEmpty()){mediaRequest=null;r.grant(r.getResources());}else requestPermissions(permissions.toArray(new String[0]),MEDIA_PERMISSIONS);}).show();
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){super.onRequestPermissionsResult(code,permissions,results);if(code==2406){
            if(results.length!=1||results[0]!=android.content.pm.PackageManager.PERMISSION_GRANTED)guestMicSwitch.setChecked(false);
            return;
        }
        if(code==NATIVE_MIC_PERMISSION){if(results.length==1&&results[0]==android.content.pm.PackageManager.PERMISSION_GRANTED)startNativeMic();else Toast.makeText(this,"Microphone permission denied",Toast.LENGTH_SHORT).show();return;}if(code!=MEDIA_PERMISSIONS)return;PermissionRequest r=mediaRequest;mediaRequest=null;if(r==null)return;boolean ok=results.length>0&&runtimePage()&&trusted(r.getOrigin());for(int result:results)ok&=result==android.content.pm.PackageManager.PERMISSION_GRANTED;if(ok)r.grant(r.getResources());else r.deny();logs.add("MEDIA",ok?"Capture allowed":"Capture denied");}
    private void refreshGuestCpu(int generation,int tries){if(generation!=bootGeneration||!runtimePage())return;web.evaluateJavascript("window.borzuxGuestCpu || 0",result->{if(generation!=bootGeneration)return;try{int n=Integer.parseInt(result);if(n>0&&n<=16){status.setText("Guest CPUs available: "+n+" (nproc)");cpuResult.setText("Guest CPUs available: "+n+" • last Android preflight: "+preflightCpus);return;}}catch(Exception ignored){}if(tries<40)handler.postDelayed(()->refreshGuestCpu(generation,tries+1),500);});}
    private void installNativeMessages(){
        if(!androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.WEB_MESSAGE_LISTENER)){logs.add("BRIDGE","Origin-scoped WebMessageListener unavailable");return;}
        androidx.webkit.WebViewCompat.addWebMessageListener(web,"BorzuxMic",java.util.Collections.singleton("http://127.0.0.1:18765"),(view,message,origin,isMainFrame,reply)->{
            if(view!=web || !isMainFrame || !trusted(origin) || !runtimePage()
                || message.getType()!=androidx.webkit.WebMessageCompat.TYPE_STRING)return;
            guestMic.message(message.getData(),reply);
        });
        androidx.webkit.WebViewCompat.addWebMessageListener(web,"BorzuxNative",java.util.Collections.singleton("http://127.0.0.1:18765"),(view,message,origin,isMainFrame,reply)->{
            if(view!=web||!isMainFrame||!trusted(origin)||!runtimePage())return;
            try{JSONObject j=new JSONObject(message.getData());String op=j.optString("op");
                if("fullscreen".equals(op)){toggleFull();return;}
                if("downloads".equals(op)){downloads.show();return;}
                if("paste".equals(op)){pasteAndroidClipboard();return;}
                if("import-start".equals(op)){
                    if(importPending||importStream!=null||exportPending||exportStream!=null){reply.postMessage("error:Another file transfer is active");return;}
                    importPending=true;importReply=reply;importRead=0;
                    Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);intent.setType(j.optBoolean("imageOnly",false)?"image/*":"*/*");intent.addCategory(Intent.CATEGORY_OPENABLE);intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivityForResult(intent,PICK_NATIVE);return;
                }
                if("import-read".equals(op)&&importStream!=null){
                    if(transferChunkInFlight){reply.postMessage("error:Concurrent transfer chunk");return;}
                    final InputStream stream=importStream;transferChunkInFlight=true;
                    transferIo.execute(()->{try{byte[] data=new byte[TransferPolicy.EXPORT_CHUNK];int n=stream.read(data);String encoded=n>0?android.util.Base64.encodeToString(data,0,n,android.util.Base64.NO_WRAP):"";
                        handler.post(()->{if(importStream!=stream)return;transferChunkInFlight=false;if(n<0){abortImport();reply.postMessage("eof");}else if(n==0||importRead+n>TransferPolicy.EXPORT_LIMIT){abortImport();reply.postMessage("error:Import exceeds 32 MiB or read failed");}else{importRead+=n;reply.postMessage(encoded);}});
                    }catch(IOException e){handler.post(()->{if(importStream!=stream)return;abortImport();reply.postMessage("error:Could not read selected file");});}});return;
                }
                if("import-abort".equals(op)){abortImport();return;}
                if("export-start".equals(op)){if(exportPending||exportStream!=null||importPending||importStream!=null){reply.postMessage("error:Another export is active");return;}long n=j.optLong("size",-1);if(!TransferPolicy.validExport(n)){reply.postMessage("error:Export limit is 32 MiB in this alpha");return;}String name=j.optString("name","guest-file").replaceAll("[^A-Za-z0-9._ -]","_");if(name.length()>120)name=name.substring(0,120);if(name.isEmpty()||name.equals(".")||name.equals(".."))name="guest-file";exportSize=n;exportWritten=0;exportReply=reply;exportPending=true;Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT);intent.setType("application/octet-stream");intent.addCategory(Intent.CATEGORY_OPENABLE);intent.putExtra(Intent.EXTRA_TITLE,name);startActivityForResult(intent,SAVE_FILE);return;}
                if("export-chunk".equals(op)&&exportStream!=null){
                    if(transferChunkInFlight){reply.postMessage("error:Concurrent transfer chunk");return;}
                    String raw=j.optString("data");if(raw.length()>65536)throw new IOException("Chunk too large");byte[] data=android.util.Base64.decode(raw,android.util.Base64.NO_WRAP);if(!TransferPolicy.validChunk(exportWritten,exportSize,data.length))throw new IOException("Invalid export size");
                    final OutputStream stream=exportStream;transferChunkInFlight=true;
                    transferIo.execute(()->{try{stream.write(data);handler.post(()->{if(exportStream!=stream)return;transferChunkInFlight=false;exportWritten+=data.length;reply.postMessage("ok");});}catch(IOException e){handler.post(()->{if(exportStream!=stream)return;abortExport();reply.postMessage("error:Could not write destination");});}});return;
                }
                if("export-end".equals(op)&&exportStream!=null){if(transferChunkInFlight)throw new IOException("Write in progress");if(exportWritten!=exportSize)throw new IOException("Incomplete export");exportStream.close();exportStream=null;exportReply=null;exportPending=false;exportUri=null;reply.postMessage("ok");return;}
                if("export-abort".equals(op)){abortExport();return;}
                reply.postMessage("error:Invalid bridge operation");
            }catch(Exception e){abortExport();abortImport();reply.postMessage("error:"+e.getClass().getSimpleName());logs.add("BRIDGE",e.toString());}
        });
    }
    private void abortExport(){if(exportStream!=null)try{exportStream.close();}catch(IOException ignored){}exportStream=null;exportUri=null;exportPending=false;exportReply=null;transferChunkInFlight=false;}
    private void abortImport(){if(importStream!=null)try{importStream.close();}catch(IOException ignored){}importStream=null;importReply=null;importPending=false;importRead=0;transferChunkInFlight=false;}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);
        if(request==PICK_FILES){ValueCallback<Uri[]> callback=filePicker;filePicker=null;if(callback==null)return;Uri[] chosen=WebChromeClient.FileChooserParams.parseResult(result,data);if(chosen!=null){java.util.ArrayList<Uri> safe=new java.util.ArrayList<>();for(Uri u:chosen)if(u!=null&&"content".equals(u.getScheme())&&checkUriPermission(u,android.os.Process.myPid(),android.os.Process.myUid(),Intent.FLAG_GRANT_READ_URI_PERMISSION)==android.content.pm.PackageManager.PERMISSION_GRANTED)safe.add(u);chosen=safe.isEmpty()?null:safe.toArray(new Uri[0]);}callback.onReceiveValue(chosen);return;}
        if(request==PICK_NATIVE&&importPending){
            importPending=false;androidx.webkit.JavaScriptReplyProxy reply=importReply;if(reply==null)return;
            try{
                if(result!=RESULT_OK||data==null||data.getData()==null){abortImport();reply.postMessage("error:File selection cancelled");return;}
                Uri u=data.getData();if(!"content".equals(u.getScheme())||checkUriPermission(u,android.os.Process.myPid(),android.os.Process.myUid(),Intent.FLAG_GRANT_READ_URI_PERMISSION)!=android.content.pm.PackageManager.PERMISSION_GRANTED)throw new IOException("Invalid document grant");
                String name="imported-file";long size=-1;
                try(android.database.Cursor c=getContentResolver().query(u,new String[]{android.provider.OpenableColumns.DISPLAY_NAME,android.provider.OpenableColumns.SIZE},null,null,null)){
                    if(c!=null&&c.moveToFirst()){int i=c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME),j=c.getColumnIndex(android.provider.OpenableColumns.SIZE);if(i>=0&&!c.isNull(i))name=TransferPolicy.safeName(c.getString(i));if(j>=0&&!c.isNull(j))size=c.getLong(j);}
                }
                if(size>TransferPolicy.EXPORT_LIMIT){abortImport();reply.postMessage("error:Import limit is 32 MiB per file");return;}
                importStream=getContentResolver().openInputStream(u);if(importStream==null)throw new IOException("Cannot open document");
                reply.postMessage(new JSONObject().put("name",name).put("size",size).toString());
            }catch(Exception e){abortImport();reply.postMessage("error:Cannot open selected file");logs.add("FILES",e.getClass().getSimpleName());}
            return;
        }
        if(request==SAVE_FILE&&exportPending){exportPending=false;androidx.webkit.JavaScriptReplyProxy reply=exportReply;if(reply==null)return;try{if(result!=RESULT_OK||data==null||data.getData()==null){abortExport();reply.postMessage("error:Save cancelled");return;}exportUri=data.getData();if(!"content".equals(exportUri.getScheme()))throw new IOException("Invalid destination");exportStream=getContentResolver().openOutputStream(exportUri,"w");if(exportStream==null)throw new IOException("Cannot open destination");reply.postMessage("ok");}catch(Exception e){abortExport();reply.postMessage("error:Cannot open destination");}}
    }
    private void about(){
        ScrollView scroll=new ScrollView(this); LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(24),dp(24),dp(24),dp(24));panel.setBackground(glassBackground(0xF035294D,0xF0101829));scroll.addView(panel);
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.borzux_logo);logo.setContentDescription("Borzux OS logo");LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(96),dp(96));lp.gravity=Gravity.CENTER_HORIZONTAL;panel.addView(logo,lp);
        for(String line:new String[]{"Borzux OS","Beyond the Kernel",VERSION,"Borzux System 0.1.6 Alpha • Debian ARM64","In loving memory of my brother.","Created by Madshei","Powered by Unkernel"}){TextView t=text(line,line.equals("Borzux OS")?26:15);t.setGravity(Gravity.CENTER);t.setTextColor(0xFFEDE4FF);panel.addView(t);}
        AlertDialog dialog=new AlertDialog.Builder(this).setView(scroll).create();addButton(panel,"Close",dialog::dismiss);dialog.show();if(dialog.getWindow()!=null)dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
    }
    private void syncFullState(){if(runtimePage())web.evaluateJavascript("window.borzuxNativeFullscreen="+full+";document.dispatchEvent(new Event('borzux-fullscreenchange'))",null);}
    private void setFull(boolean value){full=value;toolbar.setVisibility(full?View.GONE:View.VISIBLE);status.setVisibility(full?View.GONE:View.VISIBLE);if(fullButton!=null)fullButton.setText(full?"Exit full screen":"Full screen");getWindow().getDecorView().setSystemUiVisibility(full?(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY):0);syncFullState();}
    private void hideCustomView(){if(customView==null)return;content.removeView(customView);customView=null;if(web!=null)web.setVisibility(View.VISIBLE);WebChromeClient.CustomViewCallback cb=customCallback;customCallback=null;if(cb!=null)cb.onCustomViewHidden();setFull(false);}
    private void toggleFull(){if(customView!=null){hideCustomView();return;}setFull(!full);}
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus&&full)getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);}
    @Override public void onTrimMemory(int level){super.onTrimMemory(level);if(level!=ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN&&level>=ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW){logs.add("MEMORY","Android trim signal: "+level+"; save work if pressure persists");long now=SystemClock.elapsedRealtime();if(runtimePage()&&booted&&now-lastPressureSync>60000){lastPressureSync=now;web.evaluateJavascript("void window.KW?.sync?.({timeout:3000}).catch(()=>{})",null);}}}
    @Override public void onBackPressed(){if(customView!=null)hideCustomView();else if(web!=null&&web.getVisibility()==View.VISIBLE&&runtimePage())web.evaluateJavascript("(()=>{if(document.getElementById('launcher')){window.dispatchEvent(new Event('borzux-show-desktop'));return true}return false})()",r->{if(!"true".equals(r)){if(full)setFull(false);else showLauncher();}});else if(full)setFull(false);else if(web!=null&&web.getVisibility()==View.VISIBLE)showLauncher();else super.onBackPressed();}
    @Override protected void onDestroy(){guestMic.stop();if(micTask!=null)micTask.cancel(true);micIo.shutdownNow();if(Thread.getDefaultUncaughtExceptionHandler()==crashHandler)Thread.setDefaultUncaughtExceptionHandler(oldCrashHandler);pendingBoot=null;bootGeneration++;handler.removeCallbacksAndMessages(null);abortExport();abortImport();transferIo.shutdownNow();if(filePicker!=null){filePicker.onReceiveValue(null);filePicker=null;}if(mediaRequest!=null){mediaRequest.deny();mediaRequest=null;}if(web!=null){IsolationController.configure(web,false,logs);content.removeView(web);web.destroy();web=null;}ServiceWorkerController.getInstance().setServiceWorkerClient(null);if(runtime!=null){try{runtime.close();}catch(IOException ignored){}runtime=null;}super.onDestroy();}
}
