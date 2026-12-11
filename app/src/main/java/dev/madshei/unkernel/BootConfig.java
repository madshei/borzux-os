package dev.madshei.unkernel;

/** URL options from the upstream web runtime. Never emit data=0 or change the storage origin. */
public final class BootConfig {
    public static final String ORIGIN = "http://127.0.0.1:18765/";
    public final int memoryMiB, cpus, diskGiB, ramCapMiB, diskCapGiB;
    public final boolean networking, jit, requestNoZram;
    public BootConfig(int memoryMiB, boolean networking, boolean jit) {
        this(memoryMiB,networking,jit,1,true);
    }
    public BootConfig(int memoryMiB, boolean networking, boolean jit, int cpus, boolean requestNoZram) {
        this(memoryMiB,networking,jit,cpus,requestNoZram,4,4096,1024);
    }
    public BootConfig(int memoryMiB, boolean networking, boolean jit, int cpus, boolean requestNoZram, int diskGiB, int ramCapMiB, int diskCapGiB) {
        if(memoryMiB<64 || memoryMiB>4096 || memoryMiB%64!=0 || memoryMiB>ramCapMiB || ramCapMiB>4096)
            throw new IllegalArgumentException("RAM outside supported budget (64 MiB steps)");
        if(diskGiB<4 || diskGiB>1024 || diskCapGiB<4 || diskCapGiB>1024 || diskGiB>diskCapGiB) throw new IllegalArgumentException("Invalid disk budget");
        this.diskGiB=diskGiB;this.ramCapMiB=ramCapMiB;this.diskCapGiB=diskCapGiB;
        if(cpus<1 || cpus>16) throw new IllegalArgumentException("Invalid CPU count");
        this.memoryMiB=memoryMiB; this.networking=networking; this.jit=jit; this.cpus=cpus; this.requestNoZram=requestNoZram;
    }
    static boolean isBootAsset(String path) {
        if(path==null)return false;
        String p=path.toLowerCase(java.util.Locale.ROOT);
        String name=p.substring(p.lastIndexOf('/')+1);
        return name.matches("unkernel(?:[-a-z0-9_]+)?\\.wasm(?:\\.gz(?:\\.bin)?)?") || name.endsWith(".erofs") || name.equals("distros.json");
    }
    public String url() {
        // swap=0 is the pinned runtime’s documented option; do not replace the default kernel command line.
        return ORIGIN + "?mem=" + memoryMiB + "&cpus="+cpus+(cpus>1?"&worker=1":"")
            +(networking?"":"&net=0")+(jit?"":"&jit=0")+(requestNoZram?"&swap=0":"")+"&datasize="+diskGiB+"&borzuxRamCap="+ramCapMiB+"&borzuxDiskCap="+diskCapGiB;
    }
}
