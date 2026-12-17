package dev.borzux.lab;
public final class MemoryGuardTest {
    static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args){
        long m=MemoryGuard.MIB,t=256*m,r=2240*m;
        check(MemoryGuard.evaluate(t+r,t,false,2048,1).allowed);
        check(!MemoryGuard.evaluate(t+r-1,t,false,2048,1).allowed);
        check(!MemoryGuard.evaluate(t+r,t,true,2048,1).allowed);
        check(!MemoryGuard.evaluate(t+r,t,false,2048,2).allowed);
        check(MemoryGuard.evaluate(t+r+48*m,t,false,2048,2).allowed);
        check(MemoryGuard.evaluate(1600*m,t,false,1024,1).allowed);
        check(!MemoryGuard.evaluate(1600*m,t,false,2048,1).allowed);
        check(!MemoryGuard.evaluate(100*m,t,false,1024,1).allowed);
        System.out.println("PASS MemoryGuard boundary and low-memory checks");
    }
}
