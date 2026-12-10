package dev.madshei.unkernel;

/** Only documented upstream URL options are emitted. */
public final class BootConfig {
    public static final String ORIGIN = "https://unkernel.dev/";
    public final int memoryMiB;
    public final boolean networking, jit;
    public BootConfig(int memoryMiB, boolean networking, boolean jit) {
        if (memoryMiB < 128 || memoryMiB > 4096 || memoryMiB % 128 != 0)
            throw new IllegalArgumentException("RAM must be 128–4096 MiB, in 128 MiB steps");
        this.memoryMiB = memoryMiB;
        this.networking = networking;
        this.jit = jit;
    }
    public String url() {
        return ORIGIN + "?mem=" + memoryMiB + (networking ? "" : "&net=0") + (jit ? "" : "&jit=0");
    }
}
