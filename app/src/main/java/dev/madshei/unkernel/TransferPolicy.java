package dev.madshei.unkernel;

import java.net.URI;

/** Shared, JVM-testable input and export size policy. */
final class TransferPolicy {
    static final long EXPORT_LIMIT=32L*1024*1024;
    static final int EXPORT_CHUNK=32768;
    private TransferPolicy(){}
    static URI https(String raw){
        URI u=URI.create(raw);
        if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getRawUserInfo()!=null)
            throw new IllegalArgumentException("An HTTPS URL without embedded credentials is required.");
        return u;
    }
    static String safeName(String name){
        if(name==null)name="";
        name=name.replaceAll("[^A-Za-z0-9._-]","_");
        if(name.length()>96)name=name.substring(0,96);
        return name.isEmpty()||name.equals(".")||name.equals("..")?"download":name;
    }
    static boolean validExport(long size){return size>=0&&size<=EXPORT_LIMIT;}
    static boolean validChunk(long written,long size,int length){return validExport(size)&&written>=0&&written<=size&&length>0&&length<=EXPORT_CHUNK&&length<=size-written;}
}
