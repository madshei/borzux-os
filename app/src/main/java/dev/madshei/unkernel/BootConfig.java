package dev.madshei.unkernel;

/** Only documented upstream URL options are emitted. */
public final class BootConfig {
    public static final String ORIGIN = "http://127.0.0.1:18765/";
    public final int memoryMiB;
    public final boolean networking, jit;
    public BootConfig(int memoryMiB, boolean networking, boolean jit) {
        if (memoryMiB < 64 || memoryMiB > 4096 || (memoryMiB & (memoryMiB - 1)) != 0)
            throw new IllegalArgumentException("RAM must be 64–4096 MiB, powers of two");
        this.memoryMiB = memoryMiB;
        this.networking = networking;
        this.jit = jit;
    }
    public String url() {
        return ORIGIN + "?mem=" + memoryMiB + (networking ? "" : "&net=0") + (jit ? "" : "&jit=0");
    }
}
