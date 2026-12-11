self.onmessage = event => {
    try { Atomics.store(new Int32Array(event.data), 0, 42); self.postMessage(true); }
    catch (_) { self.postMessage(false); }
};
