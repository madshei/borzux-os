package dev.madshei.unkernel;
/** Requested boot profiles, never overrides device budgets or SMP preflight. */
public final class ProfilePolicy {
    private ProfilePolicy(){}
    public enum Profile {
        BATTERY("Battery Saver",1,256), BALANCED("Balanced",2,512), PERFORMANCE("Performance",4,1024), CUSTOM("Custom • manual controls",0,0);
        public final String label; public final int cpus,ramMiB;
        Profile(String label,int cpus,int ramMiB){this.label=label;this.cpus=cpus;this.ramMiB=ramMiB;}
    }
    public static int cpu(Profile p,int threads){if(p==Profile.CUSTOM)throw new IllegalArgumentException("Custom does not change CPU");return Math.max(1,Math.min(p.cpus,Math.min(16,threads)));}
}
