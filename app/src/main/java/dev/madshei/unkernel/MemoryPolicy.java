package dev.madshei.unkernel;

/** Guest RAM sizing; MiB throughout. Host WebView/JIT overhead is not included in guest RAM. */
public final class MemoryPolicy {
    private MemoryPolicy() {}
    public static final int[] STEPS = java.util.stream.IntStream.rangeClosed(1,64).map(n->n*64).toArray();
    public static int floorStep(long value) {
        int result=64;
        for(int n:STEPS) if(n<=value) result=n;
        return result;
    }
    public static long reserve(long totalMiB, long thresholdMiB) {
        return Math.max(384L, Math.max(totalMiB/8, thresholdMiB+128));
    }
    public static long budget(long totalMiB, long availableMiB, long thresholdMiB) {
        return Math.max(0, Math.min(4096, Math.min(availableMiB/2, availableMiB-reserve(totalMiB,thresholdMiB))));
    }
    public static boolean canBoot(int requested, long total, long available, long threshold, boolean lowMemory) {
        return !lowMemory && requested>=64 && requested<=budget(total,available,threshold);
    }
    public static int recommended(long total, long available, long threshold) {
        // Retain the proven 512 MiB idle Debian baseline unless host pressure requires less.
        return floorStep(Math.min(512,budget(total,available,threshold)));
    }
    public static int storageCapGiB(long freeBytes) {
        return (int)Math.max(0, Math.min(1024, (freeBytes / 5 * 4) / 1073741824L));
    }
    public static int effectiveCpus(int requested, int hostThreads, boolean isolated, boolean sharedWorker, boolean smpAsset) {
        if(!isolated || !sharedWorker || !smpAsset) return 1;
        return Math.max(1,Math.min(16,Math.min(requested,hostThreads)));
    }
}
