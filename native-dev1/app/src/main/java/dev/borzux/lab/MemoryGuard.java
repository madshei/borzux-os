package dev.borzux.lab;

/** Pure decision model; preserves the existing conservative Android guard. */
final class MemoryGuard {
    static final long MIB=1048576L;
    static final class Decision {
        final boolean allowed;
        final String reason;
        final long available, threshold, required;
        final int requested, cpus;
        Decision(boolean allowed,String reason,long available,long threshold,long required,int requested,int cpus){
            this.allowed=allowed;this.reason=reason;this.available=available;this.threshold=threshold;this.required=required;this.requested=requested;this.cpus=cpus;
        }
        String describe(){
            return "allowed="+allowed+" / reason="+reason+" / requestedMiB="+requested+" / cpus="+cpus+
                " / availableBytes="+available+" / thresholdBytes="+threshold+" / requiredBytes="+required+
                " / headroomBytes="+(available-threshold);
        }
    }
    static Decision evaluate(long available,long threshold,boolean lowMemory,int requested,int cpus){
        if(available<0||threshold<0||requested<1||cpus<1)throw new IllegalArgumentException("Invalid memory input");
        long required=(requested+192L+48L*(cpus-1))*MIB;
        String reason=lowMemory?"android-low-memory":available-threshold<required?"insufficient-headroom":"ok";
        return new Decision(reason.equals("ok"),reason,available,threshold,required,requested,cpus);
    }
}
