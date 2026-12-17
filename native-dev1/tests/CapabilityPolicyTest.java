// SPDX-License-Identifier: MIT
package dev.borzux.h3probe;
public final class CapabilityPolicyTest {
    static CapabilityPolicy.Facts facts(int sdk,String abi,String primary,boolean uid,boolean offline,
        boolean jni,int rx,int split,boolean nativeExe,boolean qemuExe,boolean fixtures,boolean user,boolean physical) {
        return new CapabilityPolicy.Facts(sdk,abi,primary,uid,offline,jni,rx,split,nativeExe,qemuExe,fixtures,user,physical);
    }
    static void check(CapabilityPolicy.Facts f,boolean n,boolean q) {
        if(CapabilityPolicy.nativeEngine(f).available()!=n || CapabilityPolicy.qemuEngine(f).available()!=q)
            throw new AssertionError(f.toString());
    }
    public static void main(String[] args) {
        check(facts(31,"arm64-v8a","arm64-v8a",true,true,true,0,0,true,true,true,true,true),true,true);
        check(facts(35,"x86_64","x86_64",true,true,true,0,0,true,true,true,false,false),true,true);
        check(facts(35,"x86_64","x86_64",true,true,true,0,0,true,true,true,true,true),false,false);
        check(facts(28,"arm64-v8a","arm64-v8a",true,true,true,0,0,true,true,true,true,false),false,false);
        check(facts(31,"armeabi-v7a","arm64-v8a",true,true,true,0,0,true,true,true,true,false),false,false);
        check(facts(31,"arm64-v8a","arm64-v8a",false,true,true,0,0,true,true,true,true,false),false,false);
        check(facts(31,"arm64-v8a","arm64-v8a",true,false,true,0,0,true,true,true,true,false),false,false);
        check(facts(31,"arm64-v8a","arm64-v8a",true,true,false,0,0,true,true,true,true,false),false,false);
        check(facts(31,"arm64-v8a","arm64-v8a",true,true,true,13,13,true,true,true,true,false),true,false);
        check(facts(31,"arm64-v8a","arm64-v8a",true,true,true,-1,0,true,true,true,true,false),false,false);
        check(facts(31,"arm64-v8a","arm64-v8a",true,true,true,0,-1,true,true,true,true,false),false,false);
        check(facts(31,"arm64-v8a","arm64-v8a",true,true,true,0,0,false,true,true,true,false),false,false);
        check(facts(31,"arm64-v8a","arm64-v8a",true,true,true,0,0,true,false,true,true,false),true,false);
        check(facts(31,"arm64-v8a","arm64-v8a",true,true,true,0,0,true,true,false,true,false),true,false);
        check(facts(31,"arm64-v8a","x86_64",true,true,true,0,0,true,true,true,true,true),false,false);
        check(facts(31,"arm64-v8a","arm64-v8a",true,true,true,0,0,true,true,true,false,true),false,false);
        System.out.println("H3_CAPABILITY_POLICY_16_CASES_PASS");
    }
}
