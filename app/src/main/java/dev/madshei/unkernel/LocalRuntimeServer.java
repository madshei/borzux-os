package dev.madshei.unkernel;

import android.content.res.AssetManager;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/** Read-only HTTP host for the bundled web runtime. Never serves user data. */
final class LocalRuntimeServer implements Closeable {
    static final int PORT = 18765;
    private final AssetManager assets;
    private final ServerSocket listener;
    private final Thread acceptor;
    private final ThreadPoolExecutor pool = new ThreadPoolExecutor(4, 8, 30, TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(64));
    private final Set<Socket> clients = ConcurrentHashMap.newKeySet();
    private final Set<String> files = new HashSet<>();
    private final Map<String,Long> sizes = new HashMap<>();
    private final Map<String,String> aliases = new HashMap<>();

    LocalRuntimeServer(AssetManager assets) throws IOException {
        this.assets=assets;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(assets.open("runtime/file-index.txt"), StandardCharsets.UTF_8))) {
            String line; while ((line=r.readLine())!=null) { int tab=line.indexOf('\t'); if(tab<=0)throw new IOException("Invalid runtime index"); String f=line.substring(tab+1); files.add(f); sizes.put(f,Long.parseLong(line.substring(0,tab))); }
        }
        if(!files.contains("index.html")) throw new IOException("Bundled runtime index missing");
        for (String f:files) {
            String base=f.substring(f.lastIndexOf('/')+1);
            if (base.equals("debian.erofs") || base.equals("alpine.erofs") || base.equals("distros.json") || base.equals("unkernel.wasm")) {
                if (!aliases.containsKey(base) || f.startsWith("borzux-local/")) aliases.put(base,f);
            }
        }
        if(!aliases.containsKey("debian.erofs") || !aliases.containsKey("unkernel.wasm")) throw new IOException("Kernel or Debian missing");
        listener=new ServerSocket(); listener.setReuseAddress(true);
        listener.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"),PORT),32);
        acceptor=new Thread(this::accept,"borzux-runtime-http"); acceptor.setDaemon(true); acceptor.start();
    }
    private void accept() {
        while(!listener.isClosed()) { Socket s=null; try { s=listener.accept(); s.setSoTimeout(15000); clients.add(s); final Socket c=s; pool.execute(()->serve(c)); }
            catch(IOException | RejectedExecutionException e){ if(s!=null){clients.remove(s);try{s.close();}catch(IOException ignored){}} } }
    }
    private static String line(InputStream in) throws IOException {
        ByteArrayOutputStream b=new ByteArrayOutputStream(); int c;
        while((c=in.read())!=-1){if(c=='\n')break;if(c!='\r')b.write(c);if(b.size()>8192)throw new IOException("header too long");}
        return c==-1 && b.size()==0?null:b.toString("ISO-8859-1");
    }
    private void serve(Socket s) {
        try(Socket c=s; InputStream in=new BufferedInputStream(c.getInputStream()); OutputStream out=new BufferedOutputStream(c.getOutputStream())){
            String first=line(in); if(first==null)return; String[] req=first.split(" ");
            if(req.length!=3 || !(req[0].equals("GET")||req[0].equals("HEAD"))){error(out,405,"Method Not Allowed");return;}
            Map<String,String> headers=new HashMap<>(); String h;
            for(int i=0;i<64;i++){ h=line(in); if(h==null||h.isEmpty())break; int colon=h.indexOf(':'); if(colon>0)headers.put(h.substring(0,colon).trim().toLowerCase(Locale.ROOT),h.substring(colon+1).trim()); if(i==63)throw new IOException("too many headers"); }
            if(!("127.0.0.1:"+PORT).equals(headers.get("host"))){error(out,403,"Forbidden");return;}
            URI u=new URI(req[1]); String path=u.getPath();
            if(u.isAbsolute()||u.getRawAuthority()!=null||path==null||!path.startsWith("/")||path.contains("..")||path.contains("\\")||path.contains("\u0000")){error(out,400,"Bad Request");return;}
            String f=path.substring(1); if(f.isEmpty())f="index.html"; if(f.endsWith("/"))f+="index.html";
            if(!files.contains(f)){
                if(f.startsWith("borzux-local/") && f.endsWith(".wasm.gz") && files.contains(f+".bin")) f+=".bin";
            }
            if(!files.contains(f)){
                String base=f.substring(f.lastIndexOf('/')+1);
                if(aliases.containsKey(base))f=aliases.get(base);
                else if(files.contains(f+"/index.html"))f+="/index.html";
                else {error(out,404,"Not Found");return;}
            }
            try(InputStream data=assets.open("runtime/"+f,AssetManager.ACCESS_RANDOM)){
                long size=sizes.get(f); long start=0,end=size-1; boolean partial=false; String range=headers.get("range");
                if(range!=null){
                    try{ if(!range.matches("bytes=[0-9]*-[0-9]*")||size==0)throw new NumberFormatException(); String[] parts=range.substring(6).split("-",-1);
                        if(parts[0].isEmpty()){long suffix=Long.parseLong(parts[1]);if(suffix<=0)throw new NumberFormatException();start=Math.max(0,size-suffix);}else{start=Long.parseLong(parts[0]);if(!parts[1].isEmpty())end=Math.min(end,Long.parseLong(parts[1]));}
                        if(start>=size||start>end)throw new NumberFormatException();partial=true;
                    }catch(NumberFormatException e){writeHeaders(out,"416 Range Not Satisfiable","text/plain",0,"Content-Range: bytes */"+size+"\r\n");out.flush();return;}
                }
                long len=end-start+1;
                writeHeaders(out,partial?"206 Partial Content":"200 OK",mime(f),len,"Accept-Ranges: bytes\r\n"+(partial?"Content-Range: bytes "+start+"-"+end+"/"+size+"\r\n":""));
                if(req[0].equals("GET")){long remaining=start;while(remaining>0){long n=data.skip(remaining);if(n==0){if(data.read()==-1)throw new EOFException();n=1;}remaining-=n;} byte[] buf=new byte[65536];remaining=len;while(remaining>0){int n=data.read(buf,0,(int)Math.min(buf.length,remaining));if(n<0)throw new EOFException();out.write(buf,0,n);remaining-=n;}}
                out.flush();
            }
        }catch(Exception ignored){}finally{clients.remove(s);}
    }
    private static void writeHeaders(OutputStream out,String status,String mime,long length,String extra)throws IOException{
        String h="HTTP/1.1 "+status+"\r\nContent-Type: "+mime+"\r\nContent-Length: "+length+"\r\nConnection: close\r\nCross-Origin-Opener-Policy: same-origin\r\nCross-Origin-Embedder-Policy: require-corp\r\nCross-Origin-Resource-Policy: same-origin\r\nX-Content-Type-Options: nosniff\r\nCache-Control: no-cache\r\n"+extra+"\r\n";out.write(h.getBytes(StandardCharsets.US_ASCII));
    }
    private static void error(OutputStream out,int code,String reason)throws IOException{writeHeaders(out,code+" "+reason,"text/plain",0,"");out.flush();}
    private static String mime(String f){if(f.endsWith(".html"))return "text/html; charset=utf-8";if(f.endsWith(".js")||f.endsWith(".mjs"))return "text/javascript";if(f.endsWith(".css"))return "text/css";if(f.endsWith(".wasm"))return "application/wasm";if(f.endsWith(".json")||f.endsWith(".webmanifest"))return "application/json";if(f.endsWith(".svg"))return "image/svg+xml";if(f.endsWith(".png"))return "image/png";if(f.endsWith(".jpg")||f.endsWith(".jpeg"))return "image/jpeg";if(f.endsWith(".webp"))return "image/webp";if(f.endsWith(".woff2"))return "font/woff2";if(f.endsWith(".woff"))return "font/woff";if(f.endsWith(".ico"))return "image/x-icon";if(f.endsWith(".md")||f.endsWith(".txt"))return "text/plain; charset=utf-8";return "application/octet-stream";}
    @Override public void close() throws IOException {listener.close();for(Socket s:clients)try{s.close();}catch(IOException ignored){}pool.shutdownNow();}
}
