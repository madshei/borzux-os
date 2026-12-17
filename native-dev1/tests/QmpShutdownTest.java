// SPDX-License-Identifier: MIT
package dev.borzux.h3probe;
import java.io.*;
import java.nio.charset.StandardCharsets;
public final class QmpShutdownTest {
    static final String start="{\"QMP\":{\"version\":{},\"capabilities\":[]}}\n{\"return\":{},\"id\":\"caps\"}\n{\"return\":{},\"id\":\"run\"}\n";
    static final String good="{\"event\":\"SHUTDOWN\",\"data\":{\"guest\":true,\"reason\":\"guest-shutdown\"}}\n";
    static void run(String text,boolean expected) throws Exception {
        boolean passed=false;
        try {
            var out=new ByteArrayOutputStream();
            QmpShutdown.confirm(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)),out);
            if(!out.toString("UTF-8").contains("\"execute\":\"cont\""))throw new AssertionError("Missing cont");
            passed=true;
        } catch(IOException e){if(expected)throw e;}
        if(passed!=expected)throw new AssertionError("Incorrect QMP verdict");
    }
    public static void main(String[] args) throws Exception {
        run(start+good,true);
        run(start,false);
        run(start+good+good,false);
        run(start+good.replace("guest-shutdown","guest-reset"),false);
        run(start+good.replace("true","false"),false);
        run(start+"{\"event\":\"RESET\"}\n"+good,false);
        run(start+"{\"event\":\"GUEST_PANICKED\"}\n"+good,false);
        run(start+good.replace("\"guest\":true","\"guest\":true,\"guest\":false"),false);
        run(start+good.trim(),false);
        run(start+"{\"error\":{}}\n"+good,false);
        run(start+" ".repeat(65537)+good,false);
        System.out.println("H3_QMP_SHUTDOWN_CONTRACT_PASS");
    }
}
