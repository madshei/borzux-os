package dev.madshei.unkernel;

import java.util.ArrayDeque;

/** Bounded, process-local diagnostics. Never uploaded or written to external storage. */
final class RuntimeLog {
    private final ArrayDeque<String> lines=new ArrayDeque<>();
    private static final int MAX_LINES=300, MAX_LINE=700;
    synchronized void add(String kind,String message) {
        if(message==null) message="";
        // Console output may still contain sensitive guest data; user must review before sharing.
        String s=message.replace('\r',' ').replace('\n',' ');
        if(s.length()>MAX_LINE) s=s.substring(0,MAX_LINE)+"…";
        if(lines.size()>=MAX_LINES) lines.removeFirst();
        lines.addLast(kind+": "+s);
    }
    synchronized String snapshot() { return String.join("\n",lines); }
    synchronized void clear() { lines.clear(); }
}
