package dev.madshei.unkernel;

import android.content.res.AssetManager;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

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
    private final Map<String,String> etags = new HashMap<>();
    private final RuntimeLog log;
    private final AtomicLong requests = new AtomicLong(), bytesSent = new AtomicLong(), notModified = new AtomicLong();
    private volatile boolean documentIsolation;
    void setDocumentIsolation(boolean enabled) { documentIsolation=enabled; }
    boolean hasSmpKernel() { return files.contains("borzux-local/unkernel-smp.wasm.gz.bin"); }
    String stats() { return "HTTP requests="+requests.get()+", bytes served="+bytesSent.get()+", revalidated (304)="+notModified.get(); }

    LocalRuntimeServer(AssetManager assets) throws IOException { this(assets,new RuntimeLog()); }
    LocalRuntimeServer(AssetManager assets, RuntimeLog log) throws IOException {
        this.assets=assets; this.log=log;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(assets.open("runtime/file-index.txt"), StandardCharsets.UTF_8))) {
            String line; while ((line=r.readLine())!=null) {
                String[] parts=line.split("\t",-1);
                if(parts.length<2||parts.length>3||parts[1].isEmpty())throw new IOException("Invalid runtime index");
                String f=parts[1]; long n;
                try { n=Long.parseLong(parts[0]); } catch(NumberFormatException e) { throw new IOException("Invalid runtime size",e); }
                if(n<0||!files.add(f))throw new IOException("Duplicate or invalid runtime entry: "+f);
                sizes.put(f,n);
                if(parts.length==3) { if(!parts[2].matches("[0-9a-f]{64}"))throw new IOException("Invalid runtime checksum"); etags.put(f,"\""+parts[2]+"\""); }
            }
        }
        if(!files.contains("index.html")) throw new IOException("Bundled runtime index missing");
        for (String f:files) {
            String base=f.substring(f.lastIndexOf('/')+1);
            if (base.equals("debian.erofs") || base.equals("alpine.erofs") || base.equals("distros.json") || base.equals("unkernel.wasm")) {
                if (!aliases.containsKey(base) || f.startsWith("borzux-local/")) aliases.put(base,f);
                if(f.startsWith("borzux-local/") && base.endsWith(".erofs") && etags.containsKey(f)) {
                    aliases.put(base.replace(".erofs","-"+etags.get(f).substring(1,17)+".erofs"),f);
                }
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
            String first=line(in); if(first==null)return; requests.incrementAndGet(); String[] req=first.split(" ");
            if(req.length!=3 || !(req[0].equals("GET")||req[0].equals("HEAD"))){error(out,405,"Method Not Allowed");return;}
            Map<String,String> headers=new HashMap<>(); String h;
            for(int i=0;i<64;i++){ h=line(in); if(h==null||h.isEmpty())break; int colon=h.indexOf(':'); if(colon>0)headers.put(h.substring(0,colon).trim().toLowerCase(Locale.ROOT),h.substring(colon+1).trim()); if(i==63)throw new IOException("too many headers"); }
            if(!("127.0.0.1:"+PORT).equals(headers.get("host"))){error(out,403,"Forbidden");return;}
            URI u=new URI(req[1]); String path=u.getPath();
            if(u.isAbsolute()||u.getRawAuthority()!=null||path==null||!path.startsWith("/")||path.contains("..")||path.contains("\\")||path.contains("\u0000")){error(out,400,"Bad Request");return;}
            String f=path.substring(1); if(f.isEmpty())f="index.html"; if(f.endsWith("/"))f+="index.html";
            if(!files.contains(f)){
                if(f.endsWith(".gz") && files.contains(f+".bin")) f+=".bin";
            }
            if(!files.contains(f)){
                String base=f.substring(f.lastIndexOf('/')+1);
                if(aliases.containsKey(base))f=aliases.get(base);
                else if(files.contains(f+"/index.html"))f+="/index.html";
                else {log.add("HTTP","Missing asset path: "+(f.matches("[A-Za-z0-9_./-]{1,160}")?f:"[redacted]"));error(out,404,"Not Found");return;}
            }
            String tag=etags.get(f), range=headers.get("range");
            // A cached response with isolation headers must not be re-used when opt-in changes.
            if(tag!=null && documentIsolation) tag=tag.substring(0,tag.length()-1)+"-dip\"";
            String extraTag=tag==null?"":"ETag: "+tag+"\r\n";
            if(range!=null && headers.containsKey("if-range") && !Objects.equals(tag,headers.get("if-range"))) range=null;
            if(range==null && tag!=null && (tag.equals(headers.get("if-none-match")) || "*".equals(headers.get("if-none-match")))) {
                writeHeaders(out,"304 Not Modified",mime(f),-1,extraTag); notModified.incrementAndGet(); out.flush(); return;
            }
            try(InputStream data=assets.open("runtime/"+f,AssetManager.ACCESS_RANDOM)){
                long size=sizes.get(f); long start=0,end=size-1; boolean partial=false;
                if(range!=null){
                    try{ if(!range.matches("bytes=[0-9]*-[0-9]*")||size==0)throw new NumberFormatException(); String[] parts=range.substring(6).split("-",-1);
                        if(parts[0].isEmpty()){long suffix=Long.parseLong(parts[1]);if(suffix<=0)throw new NumberFormatException();start=Math.max(0,size-suffix);}else{start=Long.parseLong(parts[0]);if(!parts[1].isEmpty())end=Math.min(end,Long.parseLong(parts[1]));}
                        if(start>=size||start>end)throw new NumberFormatException();partial=true;
                    }catch(NumberFormatException e){writeHeaders(out,"416 Range Not Satisfiable","text/plain",0,"Content-Range: bytes */"+size+"\r\n");out.flush();return;}
                }
                long len=end-start+1;
                writeHeaders(out,partial?"206 Partial Content":"200 OK",mime(f),len,extraTag+"Accept-Ranges: bytes\r\n"+(partial?"Content-Range: bytes "+start+"-"+end+"/"+size+"\r\n":""));
                if(req[0].equals("GET")){long remaining=start;while(remaining>0){long n=data.skip(remaining);if(n==0){if(data.read()==-1)throw new EOFException();n=1;}remaining-=n;} byte[] buf=new byte[65536];remaining=len;while(remaining>0){int n=data.read(buf,0,(int)Math.min(buf.length,remaining));if(n<0)throw new EOFException();out.write(buf,0,n);bytesSent.addAndGet(n);remaining-=n;}}
                out.flush();
            }
        }catch(Exception e){log.add("HTTP",e.getClass().getSimpleName());}finally{clients.remove(s);}
    }
    private void writeHeaders(OutputStream out,String status,String mime,long length,String extra)throws IOException{
        String h="HTTP/1.1 "+status+"\r\nContent-Type: "+mime+"\r\n"+(length>=0?"Content-Length: "+length+"\r\n":"")+"Connection: close\r\nCross-Origin-Opener-Policy: same-origin\r\nCross-Origin-Embedder-Policy: require-corp\r\nCross-Origin-Resource-Policy: same-origin\r\n"+(documentIsolation?"Document-Isolation-Policy: isolate-and-require-corp\r\n":"")+"X-Content-Type-Options: nosniff\r\nCache-Control: no-cache\r\n"+extra+"\r\n";out.write(h.getBytes(StandardCharsets.US_ASCII));
    }
    private void error(OutputStream out,int code,String reason)throws IOException{log.add("HTTP",code+" "+reason);writeHeaders(out,code+" "+reason,"text/plain",0,"");out.flush();}
    private static String mime(String f){if(f.endsWith(".html"))return "text/html; charset=utf-8";if(f.endsWith(".js")||f.endsWith(".mjs"))return "text/javascript";if(f.endsWith(".css"))return "text/css";if(f.endsWith(".wasm"))return "application/wasm";if(f.endsWith(".json")||f.endsWith(".webmanifest"))return "application/json";if(f.endsWith(".svg"))return "image/svg+xml";if(f.endsWith(".png"))return "image/png";if(f.endsWith(".jpg")||f.endsWith(".jpeg"))return "image/jpeg";if(f.endsWith(".webp"))return "image/webp";if(f.endsWith(".woff2"))return "font/woff2";if(f.endsWith(".woff"))return "font/woff";if(f.endsWith(".ico"))return "image/x-icon";if(f.endsWith(".md")||f.endsWith(".txt"))return "text/plain; charset=utf-8";return "application/octet-stream";}
    @Override public void close() throws IOException {listener.close();for(Socket s:clients)try{s.close();}catch(IOException ignored){}pool.shutdownNow();}
}
