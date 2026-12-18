// SPDX-License-Identifier: MIT
package dev.borzux.engine;
public final class AndroidEngineGateTest {
    interface Action { void run(); }
    static void reject(Action action) {
        try { action.run(); } catch(IllegalArgumentException | IllegalStateException expected) { return; }
        throw new AssertionError("Unexpected engine admission");
    }
    public static void main(String[] args) {
        var production=new AndroidEngineGate(AndroidEngineGate.Mode.PRODUCTION_WASM_ONLY);
        reject(()->production.acquire("native-smoke",true,false));
        reject(()->production.acquire("qemu-linux-smoke",true,false));
        reject(()->production.acquire("v8-wasm",true,false));
        var wasm=production.acquire("v8-wasm",false,true);
        reject(()->production.acquire("v8-wasm",false,false));
        wasm.confirmEnded(); assert production.safeToReuse();
        var next=production.acquire("v8-wasm",false,false);
        reject(wasm::confirmEnded);
        next.quarantine(); reject(next::confirmEnded);
        reject(()->production.acquire("v8-wasm",false,false));
        var dev=new AndroidEngineGate(AndroidEngineGate.Mode.OFFLINE_DEVELOPMENT);
        reject(()->dev.acquire("v8-wasm",true,false));
        reject(()->dev.acquire("native-smoke",true,true));
        reject(()->dev.acquire("native-smoke",false,false));
        var n=dev.acquire("native-smoke",true,false);
        reject(()->dev.acquire("qemu-linux-smoke",true,false));
        n.confirmEnded();
        var q=dev.acquire("qemu-linux-smoke",true,false);
        q.confirmEnded(); assert dev.safeToReuse();
        System.out.println("H3_ANDROID_SHARED_ADMISSION_PASS");
    }
}
