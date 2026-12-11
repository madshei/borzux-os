package dev.madshei.unkernel;

/** Deliberately excludes exception messages, paths, URLs, credentials and guest output. */
final class CrashSummary {
    static String describe(Throwable error) {
        if(error==null)return "Unknown exception";
        StringBuilder b=new StringBuilder(error.getClass().getName());
        StackTraceElement[] frames=error.getStackTrace();
        for(int i=0;i<Math.min(8,frames.length);i++) {
            StackTraceElement f=frames[i];
            b.append('\n').append(f.getClassName()).append('.').append(f.getMethodName()).append(':').append(f.getLineNumber());
        }
        return b.toString();
    }
}
