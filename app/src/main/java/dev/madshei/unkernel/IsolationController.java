package dev.madshei.unkernel;

import android.webkit.WebView;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import java.util.Collections;

/** Experimental opt-in only. This does not provide renderer process isolation. */
final class IsolationController {
    private IsolationController() {}
    static boolean configure(WebView web, boolean requested, RuntimeLog log) {
        try {
            if(!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
                || !WebViewFeature.isFeatureSupported(WebViewFeature.CROSS_ORIGIN_ISOLATED_ALLOWLIST)) {
                if(requested) log.add("SMP","WebView profile isolation API unavailable");
                return false;
            }
            // Keep the existing default profile and its OPFS/IndexedDB data. Never use a wildcard.
            WebViewCompat.getProfile(web).setCrossOriginIsolatedAllowlist(requested
                ? Collections.singleton("http://127.0.0.1:18765") : Collections.emptySet());
            if(requested) log.add("SMP","Experimental local-origin allowlist requested; probing real shared memory");
            return requested;
        } catch(RuntimeException | LinkageError e) {
            log.add("SMP","Profile API failed: "+e.getClass().getSimpleName());
            return false;
        }
    }
}
