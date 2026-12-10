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

public final class MainActivity extends Activity {
    private LinearLayout root, launcher, toolbar;
    private FrameLayout content;
    private WebView web;
    private TextView status;
    private SeekBar ram;
    private Switch net, jit;
    private boolean booted, full;
    private LocalRuntimeServer runtime;
    private final int[] memorySteps={64,128,256,512,1024,2048,4096};
    private boolean glass=true;
    private int selectedRam = 512;
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private TextView text(String s, int sp) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(sp); t.setTextColor(Color.WHITE); t.setPadding(0,dp(8),0,dp(8)); return t;
    }
    private Button button(String s, Runnable action) {
        Button b = new Button(this); b.setText(s); b.setAllCaps(false); b.setTextColor(Color.WHITE); b.setBackground(glassBackground(0xFF28233D, 0xFF171A2B)); b.setOnClickListener(v -> action.run()); return b;
    }
    private GradientDrawable glassBackground(int top, int bottom) { GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{top,bottom}); g.setCornerRadius(dp(18)); g.setStroke(dp(1),0x557C5CFF); return g; }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xFF090B14,0xFF171A2B,0xFF090B14}));
        root.setOnApplyWindowInsetsListener((v, insets) -> { v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(), insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom()); return insets; });
        toolbar = new LinearLayout(this); toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.addView(button("Home", this::showLauncher));
        toolbar.addView(button("Desktop", this::showDesktop));
        toolbar.addView(button("Full screen", this::toggleFull));
        root.addView(toolbar);
        content = new FrameLayout(this); root.addView(content, new LinearLayout.LayoutParams(-1,0,1));
        status = text("Ready • bundled runtime (alpha)",12); status.setPadding(dp(12),0,dp(12),dp(4)); root.addView(status);
        setContentView(root); createLauncher(); showLauncher();
    }
    private void createLauncher() {
        SharedPreferences p = getSharedPreferences("profile", MODE_PRIVATE);
        ScrollView scroll = new ScrollView(this); launcher = new LinearLayout(this); launcher.setOrientation(LinearLayout.VERTICAL); launcher.setPadding(dp(22),dp(18),dp(22),dp(24)); scroll.addView(launcher); content.addView(scroll);
        ImageView logo=new ImageView(this); logo.setImageResource(R.drawable.borzux_logo); logo.setContentDescription("Borzux OS logo"); LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(96),dp(96)); lp.gravity=Gravity.CENTER_HORIZONTAL; launcher.addView(logo,lp);
        TextView title=text("Borzux OS",30); title.setGravity(Gravity.CENTER); launcher.addView(title); TextView tagline=text("Beyond the Kernel",16); tagline.setTextColor(0xFFB48CFF); tagline.setGravity(Gravity.CENTER); launcher.addView(tagline);
        launcher.addView(text("Machine settings",23));
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo(); ((ActivityManager)getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(info);
        int max=(int)Math.max(64,Math.min(4096,info.totalMem/(1024*1024)/3)); int last=0; while(last+1<memorySteps.length && memorySteps[last+1]<=max)last++; int requested=p.getInt("ram",512); int idx=0; while(idx<last && memorySteps[idx+1]<=requested)idx++; selectedRam=memorySteps[idx];
        TextView ramLabel = text("Guest RAM: " + selectedRam + " MiB",20); launcher.addView(ramLabel);
        ram = new SeekBar(this); ram.setMax(last); ram.setProgress(idx); launcher.addView(ram);
        ram.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s,int progress,boolean user) { selectedRam=memorySteps[progress]; ramLabel.setText("Guest RAM: "+selectedRam+" MiB"); }
            public void onStartTrackingTouch(SeekBar s) {} public void onStopTrackingTouch(SeekBar s) {}
        });
        launcher.addView(text("RAM changes apply on the next boot. The native slider is capped at roughly one third of physical memory for safety; the actual CPU, swap and disk controls remain in the upstream desktop settings.",13));
        launcher.addView(text("Performance presets",20));
        LinearLayout presets=new LinearLayout(this); String[] names={"Eco","Balanced","Performance"}; int[] values={256,512,2048}; for(int i=0;i<names.length;i++){final int target=values[i]; Button b=button(names[i],()->{int n=0;while(n<ram.getMax()&&memorySteps[n+1]<=target)n++;ram.setProgress(n);}); presets.addView(b,new LinearLayout.LayoutParams(0,dp(52),1));} launcher.addView(presets);
        launcher.addView(text("Virtual disk / storage",20));
        launcher.addView(text("Set disk capacity in Linux desktop → Settings → Storage → Disk size. This uses the real upstream persistent disk; the Android launcher does not simulate a disk quota.",14));
        net = new Switch(this); net.setText("Guest networking (upstream proxy may be used)"); net.setChecked(p.getBoolean("net",true)); launcher.addView(net);
        jit = new Switch(this); jit.setText("JIT acceleration"); jit.setChecked(p.getBoolean("jit",true)); launcher.addView(jit);
        launcher.addView(button("Boot Linux desktop", this::requestBoot));
        launcher.addView(button("Return to current session", this::showDesktop));
        launcher.addView(text("Linux applications",20));
        launcher.addView(text("Use the desktop Dock / Apps to install and launch upstream Linux applications. Debian is required for many graphical apps. Compatibility varies by device.",14));
        launcher.addView(button("Open desktop / app catalog", this::showDesktop));
        launcher.addView(button("Runtime diagnostics", this::diagnostics));
        Switch effects=new Switch(this); effects.setText("Glass accents in desktop (experimental)"); effects.setChecked(p.getBoolean("glass",true)); glass=effects.isChecked(); effects.setOnCheckedChangeListener((b,on)->{glass=on;p.edit().putBoolean("glass",on).apply();applyGlass();}); launcher.addView(effects);
        launcher.addView(button("Copy Linux README command",this::copyReadme)); launcher.addView(button("About Borzux OS",this::about));
        launcher.addView(text("Bundled runtime • no remote desktop fallback. Additional Linux apps are installed on demand. A compatible Android System WebView is required.",13));
    }
    private void showLauncher() { if (content==null) return; if (web!=null) web.setVisibility(View.GONE); ((View)launcher.getParent()).setVisibility(View.VISIBLE); }
    private void showDesktop() { if (!booted) { requestBoot(); return; } ((View)launcher.getParent()).setVisibility(View.GONE); web.setVisibility(View.VISIBLE); }
    private void requestBoot() {
        if (booted) new AlertDialog.Builder(this).setTitle("Restart runtime?").setMessage("Save your work and shut Linux down cleanly first. Reloading can interrupt disk writes.").setNegativeButton("Cancel",null).setPositiveButton("Reload",(d,w)->boot()).show(); else boot();
    }
    private void boot() {
        BootConfig cfg = new BootConfig(selectedRam,net.isChecked(),jit.isChecked());
        getSharedPreferences("profile",MODE_PRIVATE).edit().putInt("ram",selectedRam).putBoolean("net",net.isChecked()).putBoolean("jit",jit.isChecked()).apply();
        try { if(runtime==null) runtime=new LocalRuntimeServer(getAssets()); } catch(IOException e) { status.setText("Local runtime failed: "+e.getMessage()); new AlertDialog.Builder(this).setTitle("Cannot start bundled runtime").setMessage(e.toString()).setPositiveButton("OK",null).show(); return; }
        if (web==null) createWeb(); booted=true; showDesktop(); status.setText("Loading bundled runtime…"); web.loadUrl(cfg.url());
    }
    private static boolean trusted(Uri u) { return "http".equalsIgnoreCase(u.getScheme()) && "127.0.0.1".equals(u.getHost()) && u.getPort()==LocalRuntimeServer.PORT && u.getUserInfo()==null; }
    private void createWeb() {
        web = new WebView(this); content.addView(web,new FrameLayout.LayoutParams(-1,-1));
        WebSettings s = web.getSettings(); s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setAllowFileAccess(false); s.setAllowContentAccess(false); s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW); s.setSupportMultipleWindows(false); s.setJavaScriptCanOpenWindowsAutomatically(false); s.setSafeBrowsingEnabled(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        web.setWebChromeClient(new WebChromeClient() { @Override public void onPermissionRequest(PermissionRequest r) { r.deny(); } });
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return r.isForMainFrame() && !trusted(r.getUrl()); }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r) { Uri u=r.getUrl(); String path=u.getPath(); if(!trusted(u) && path!=null && (path.endsWith("/unkernel.wasm") || path.endsWith(".erofs") || path.endsWith("/distros.json"))) return new WebResourceResponse("text/plain","UTF-8",403,"External boot assets disabled",java.util.Collections.emptyMap(),new ByteArrayInputStream(new byte[0])); return null; }
            @Override public void onPageFinished(WebView v,String url) { if(trusted(Uri.parse(url))) { status.setText("Local desktop loaded • check System for kernel status"); probe(false); applyGlass(); } }
            @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e) { if(r.isForMainFrame()) status.setText("Runtime load failed: "+e.getDescription()); }
            @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail d) { content.removeView(v); v.destroy(); web=null; booted=false; showLauncher(); status.setText("Runtime process ended. Boot again; verify persistent disk."); return true; }
        });
        web.setDownloadListener((url,ua,disposition,mime,length)->new AlertDialog.Builder(this).setTitle("Export limitation").setMessage("This alpha does not export browser blob downloads. Use a supported upstream browser to export data; do not clear app storage without a backup.").setPositiveButton("OK",null).show());
    }
    private void probe(boolean dialog) {
        if (web==null) { if(dialog) new AlertDialog.Builder(this).setMessage("Boot the desktop first. Update Android System WebView if JSPI is missing.").setPositiveButton("OK",null).show(); return; }
        web.evaluateJavascript("JSON.stringify({jspi:typeof WebAssembly.Suspending==='function'&&typeof WebAssembly.promising==='function',worker:typeof Worker==='function',opfs:!!navigator.storage?.getDirectory,isolated:crossOriginIsolated,webgpu:!!navigator.gpu})", result -> { if(dialog) new AlertDialog.Builder(this).setTitle("Runtime capabilities").setMessage(result).setPositiveButton("OK",null).show(); else if(result.contains("jspi\\\":false")) status.setText("JSPI missing • update Android System WebView"); });
    }
    private String assetText(String name) throws IOException { try(InputStream in=getAssets().open(name); ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096]; int n;while((n=in.read(b))!=-1)out.write(b,0,n);return new String(out.toByteArray(),StandardCharsets.UTF_8);} }
    private void applyGlass(){ if(web==null || web.getUrl()==null || !trusted(Uri.parse(web.getUrl())))return; try{String css=glass?assetText("branding/glass.css"):""; web.evaluateJavascript("(()=>{let s=document.getElementById('borzux-glass');if(!s){s=document.createElement('style');s.id='borzux-glass';document.head.appendChild(s)}s.textContent="+org.json.JSONObject.quote(css)+"})()",null);}catch(IOException ignored){} }
    private void copyReadme(){try{String readme=assetText("branding/README.md"); String command="(umask 022; test ! -e \"$HOME/README.borzux.md\" && cat > \"$HOME/README.borzux.md\" <<'BORZUX_README_EOF'\n"+readme+"BORZUX_README_EOF\n)\n"; ((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Borzux README command",command)); new AlertDialog.Builder(this).setTitle("README command copied").setMessage("Paste into the Linux terminal to create README.borzux.md in your home directory. Existing files are not overwritten.").setPositiveButton("OK",null).show();}catch(IOException e){status.setText(e.toString());}}
    private void about(){new AlertDialog.Builder(this).setTitle("Borzux OS · 0.2.0 Alpha").setIcon(R.drawable.borzux_logo).setMessage("Beyond the Kernel\n\nIn loving memory of my brother.\nForever remembered. Never forgotten.\n\nCreated by Madshei\nPowered by Unkernel\n\nhttps://github.com/madshei/borzux-os\nhttps://github.com/pithings/unkernel").setPositiveButton("Close",null).show();}
    private void diagnostics() { probe(true); }
    private void toggleFull() {
        full=!full; status.setVisibility(full?View.GONE:View.VISIBLE);
        getWindow().getDecorView().setSystemUiVisibility(full ? (View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY) : 0);
    }
    @Override public void onBackPressed() { if(web!=null && web.getVisibility()==View.VISIBLE) showLauncher(); else super.onBackPressed(); }
    @Override protected void onDestroy() { if(web!=null) { content.removeView(web); web.destroy(); web=null; } if(runtime!=null){try{runtime.close();}catch(IOException ignored){}runtime=null;} super.onDestroy(); }
}
