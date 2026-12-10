package dev.madshei.unkernel;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.Color;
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
    private int selectedRam = 512;
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private TextView text(String s, int sp) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(sp); t.setTextColor(Color.WHITE); t.setPadding(0,dp(8),0,dp(8)); return t;
    }
    private Button button(String s, Runnable action) {
        Button b = new Button(this); b.setText(s); b.setAllCaps(false); b.setOnClickListener(v -> action.run()); return b;
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Color.rgb(16,21,29));
        root.setOnApplyWindowInsetsListener((v, insets) -> { v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(), insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom()); return insets; });
        toolbar = new LinearLayout(this); toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.addView(button("Home", this::showLauncher));
        toolbar.addView(button("Desktop", this::showDesktop));
        toolbar.addView(button("Full screen", this::toggleFull));
        root.addView(toolbar);
        content = new FrameLayout(this); root.addView(content, new LinearLayout.LayoutParams(-1,0,1));
        status = text("Ready • experimental WebView runtime",12); status.setPadding(dp(12),0,dp(12),dp(4)); root.addView(status);
        setContentView(root); createLauncher(); showLauncher();
    }
    private void createLauncher() {
        SharedPreferences p = getSharedPreferences("profile", MODE_PRIVATE);
        ScrollView scroll = new ScrollView(this); launcher = new LinearLayout(this); launcher.setOrientation(LinearLayout.VERTICAL); launcher.setPadding(dp(22),dp(18),dp(22),dp(24)); scroll.addView(launcher); content.addView(scroll);
        launcher.addView(text("UNKERNEL / ANDROID",28));
        launcher.addView(text("Linux on your device • alpha",16));
        ActivityManager.MemoryInfo info = new ActivityManager.MemoryInfo(); ((ActivityManager)getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(info);
        int max = (int)Math.max(128, Math.min(4096, (info.totalMem / (1024*1024) / 3 / 128) * 128));
        selectedRam = Math.max(128, Math.min(max,p.getInt("ram",512)));
        TextView ramLabel = text("Guest RAM: " + selectedRam + " MiB",20); launcher.addView(ramLabel);
        ram = new SeekBar(this); ram.setMax(max / 128 - 1); ram.setProgress(selectedRam / 128 - 1); launcher.addView(ram);
        ram.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s,int progress,boolean user) { selectedRam=(progress+1)*128; ramLabel.setText("Guest RAM: "+selectedRam+" MiB"); }
            public void onStartTrackingTouch(SeekBar s) {} public void onStopTrackingTouch(SeekBar s) {}
        });
        launcher.addView(text("RAM changes apply on the next boot. Android and the runtime need additional memory.",13));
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
        launcher.addView(text("This alpha loads the official HTTPS runtime. It is not a bundled/offline engine. No root, native file bridge, or background VM service is included.",13));
    }
    private void showLauncher() { if (content==null) return; if (web!=null) web.setVisibility(View.GONE); ((View)launcher.getParent()).setVisibility(View.VISIBLE); }
    private void showDesktop() { if (!booted) { requestBoot(); return; } ((View)launcher.getParent()).setVisibility(View.GONE); web.setVisibility(View.VISIBLE); }
    private void requestBoot() {
        if (booted) new AlertDialog.Builder(this).setTitle("Restart runtime?").setMessage("Save your work and shut Linux down cleanly first. Reloading can interrupt disk writes.").setNegativeButton("Cancel",null).setPositiveButton("Reload",(d,w)->boot()).show(); else boot();
    }
    private void boot() {
        BootConfig cfg = new BootConfig(selectedRam,net.isChecked(),jit.isChecked());
        getSharedPreferences("profile",MODE_PRIVATE).edit().putInt("ram",selectedRam).putBoolean("net",net.isChecked()).putBoolean("jit",jit.isChecked()).apply();
        if (web==null) createWeb(); booted=true; showDesktop(); status.setText("Loading official runtime…"); web.loadUrl(cfg.url());
    }
    private static boolean trusted(Uri u) { return "https".equalsIgnoreCase(u.getScheme()) && "unkernel.dev".equalsIgnoreCase(u.getHost()) && (u.getPort()==-1 || u.getPort()==443) && u.getUserInfo()==null; }
    private void createWeb() {
        web = new WebView(this); content.addView(web,new FrameLayout.LayoutParams(-1,-1));
        WebSettings s = web.getSettings(); s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setAllowFileAccess(false); s.setAllowContentAccess(false); s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW); s.setSupportMultipleWindows(false); s.setJavaScriptCanOpenWindowsAutomatically(false); s.setSafeBrowsingEnabled(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        web.setWebChromeClient(new WebChromeClient() { @Override public void onPermissionRequest(PermissionRequest r) { r.deny(); } });
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return r.isForMainFrame() && !trusted(r.getUrl()); }
            @Override public void onPageFinished(WebView v,String url) { if(trusted(Uri.parse(url))) { status.setText("Desktop page loaded • check System for kernel status"); probe(false); } }
            @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e) { if(r.isForMainFrame()) status.setText("Runtime load failed: "+e.getDescription()); }
            @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail d) { content.removeView(v); v.destroy(); web=null; booted=false; showLauncher(); status.setText("Runtime process ended. Boot again; verify persistent disk."); return true; }
        });
        web.setDownloadListener((url,ua,disposition,mime,length)->new AlertDialog.Builder(this).setTitle("Export limitation").setMessage("This alpha does not export browser blob downloads. Use a supported upstream browser to export data; do not clear app storage without a backup.").setPositiveButton("OK",null).show());
    }
    private void probe(boolean dialog) {
        if (web==null) { if(dialog) new AlertDialog.Builder(this).setMessage("Boot the desktop first. Update Android System WebView if JSPI is missing.").setPositiveButton("OK",null).show(); return; }
        web.evaluateJavascript("JSON.stringify({jspi:typeof WebAssembly.Suspending==='function'&&typeof WebAssembly.promising==='function',worker:typeof Worker==='function',opfs:!!navigator.storage?.getDirectory,isolated:crossOriginIsolated,webgpu:!!navigator.gpu})", result -> { if(dialog) new AlertDialog.Builder(this).setTitle("Runtime capabilities").setMessage(result).setPositiveButton("OK",null).show(); else if(result.contains("jspi\\\":false")) status.setText("JSPI missing • update Android System WebView"); });
    }
    private void diagnostics() { probe(true); }
    private void toggleFull() {
        full=!full; status.setVisibility(full?View.GONE:View.VISIBLE);
        getWindow().getDecorView().setSystemUiVisibility(full ? (View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY) : 0);
    }
    @Override public void onBackPressed() { if(web!=null && web.getVisibility()==View.VISIBLE) showLauncher(); else super.onBackPressed(); }
    @Override protected void onDestroy() { if(web!=null) { content.removeView(web); web.destroy(); web=null; } super.onDestroy(); }
}
