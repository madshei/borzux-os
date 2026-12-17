// SPDX-License-Identifier: MIT
// Copyright (C) 2026 Madshei
package dev.borzux.h3probe;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Private QMP pipe. No listening socket, user commands or guest console parsing. */
final class QmpShutdown {
    private static final int LIMIT = 65536;
    private static final String CAPS = "{\"execute\":\"qmp_capabilities\",\"id\":\"caps\"}\r\n";
    private static final String CONT = "{\"execute\":\"cont\",\"id\":\"run\"}\r\n";

    static void confirm(InputStream in, OutputStream out) throws IOException {
        int total = 0, state = 0, shutdown = 0;
        ByteArrayOutputStream line = new ByteArrayOutputStream();
        for (int b; (b = in.read()) != -1;) {
            if (++total > LIMIT) throw new IOException("QMP output limit");
            if (b != '\n') { line.write(b); continue; }
            String text = line.toString(StandardCharsets.UTF_8.name()).trim();
            line.reset();
            if (text.isEmpty()) continue;
            Map<?,?> m = object(new Json(text).parse());
            if (m.containsKey("error")) throw new IOException("QMP command failed");
            if (state == 0) {
                if (!(m.get("QMP") instanceof Map)) throw new IOException("Missing QMP greeting");
                send(out, CAPS); state = 1; continue;
            }
            if (m.containsKey("event")) {
                Object event = m.get("event");
                if (!(event instanceof String)) throw new IOException("Invalid QMP event");
                if ("RESET".equals(event) || "GUEST_PANICKED".equals(event))
                    throw new IOException("QMP reset or panic");
                if ("SHUTDOWN".equals(event)) {
                    Map<?,?> data = object(m.get("data"));
                    if (state < 2 || ++shutdown != 1 || !Boolean.TRUE.equals(data.get("guest"))
                            || !"guest-shutdown".equals(data.get("reason")))
                        throw new IOException("Unqualified QMP shutdown");
                }
                continue;
            }
            if (!(m.get("return") instanceof Map)) throw new IOException("Invalid QMP reply");
            if (state == 1 && "caps".equals(m.get("id"))) {
                send(out, CONT); state = 2;
            } else if (state == 2 && "run".equals(m.get("id"))) {
                state = 3;
            } else throw new IOException("Unexpected QMP reply");
        }
        if (line.size() != 0 || state != 3 || shutdown != 1)
            throw new IOException("QMP guest shutdown not confirmed");
    }
    private static void send(OutputStream out, String text) throws IOException {
        out.write(text.getBytes(StandardCharsets.US_ASCII)); out.flush();
    }
    private static Map<?,?> object(Object value) throws IOException {
        if (value instanceof Map<?,?>) return (Map<?,?>)value;
        throw new IOException("Expected QMP object");
    }
    // Strict bounded JSON reader for host QMP objects. Reject duplicate keys,
    // invalid syntax and deep nesting. No external runtime dependencies.
    private static final class Json {
        final String s; int i;
        Json(String s) { this.s=s; }
        IOException bad() { return new IOException("Invalid QMP JSON"); }
        void ws() { while (i<s.length() && " \t\r\n".indexOf(s.charAt(i))>=0) i++; }
        boolean eat(char c) { ws(); if(i<s.length()&&s.charAt(i)==c){i++;return true;}return false; }
        Object parse() throws IOException { Object v=value(0);ws();if(i!=s.length())throw bad();return v; }
        Object value(int depth) throws IOException {
            ws(); if(depth>16||i>=s.length())throw bad();
            char c=s.charAt(i);
            if(c=='{'){
                i++;Map<String,Object> m=new LinkedHashMap<>();
                if(eat('}'))return m;
                do {ws();String k=string();if(!eat(':')||m.containsKey(k))throw bad();m.put(k,value(depth+1));}while(eat(','));
                if(!eat('}'))throw bad();return m;
            }
            if(c=='['){
                i++;List<Object> a=new ArrayList<>();if(eat(']'))return a;
                do{a.add(value(depth+1));}while(eat(','));if(!eat(']'))throw bad();return a;
            }
            if(c=='"')return string();
            if(s.startsWith("true",i)){i+=4;return Boolean.TRUE;}
            if(s.startsWith("false",i)){i+=5;return Boolean.FALSE;}
            if(s.startsWith("null",i)){i+=4;return null;}
            int start=i;
            while(i<s.length()&&"-+0123456789.eE".indexOf(s.charAt(i))>=0)i++;
            String n=s.substring(start,i);
            if(!n.matches("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?"))throw bad();
            return new java.math.BigDecimal(n);
        }
        String string() throws IOException {
            if(i>=s.length()||s.charAt(i++)!='"')throw bad();
            StringBuilder b=new StringBuilder();
            while(i<s.length()){
                char c=s.charAt(i++);if(c=='"')return b.toString();if(c<32)throw bad();
                if(c=='\\'){
                    if(i>=s.length())throw bad();c=s.charAt(i++);
                    switch(c){
                        case '"':case '\\':case '/':break;
                        case 'b':c='\b';break;case 'f':c='\f';break;
                        case 'n':c='\n';break;case 'r':c='\r';break;case 't':c='\t';break;
                        case 'u':
                            if(i+4>s.length()||!s.substring(i,i+4).matches("[0-9a-fA-F]{4}"))throw bad();
                            c=(char)Integer.parseInt(s.substring(i,i+4),16);i+=4;break;
                        default:throw bad();
                    }
                }
                b.append(c);
            }
            throw bad();
        }
    }
}
