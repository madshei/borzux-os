package dev.madshei.unkernel;
import android.content.res.AssetManager;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.net.*;
import java.net.http.*;
import java.util.*;
public class LocalRuntimeServerTest {
 public static void main(String[] args)throws Exception {
  Path root=Files.createTempDirectory("borzux-http-test"),dir=root.resolve("runtime");Files.createDirectories(dir.resolve("borzux-local"));
  Files.writeString(dir.resolve("index.html"),"hello");
  Files.writeString(dir.resolve("borzux-local/unkernel.wasm"),"0123456789");
  Files.writeString(dir.resolve("borzux-local/debian.erofs"),"abcdefghij");
  Files.write(dir.resolve("borzux-local/unkernel-up.wasm.gz.bin"),new byte[]{31,(byte)139,8});
  Files.writeString(dir.resolve("file-index.txt"),"5\tindex.html\t"+"a".repeat(64)+"\n10\tborzux-local/unkernel.wasm\n10\tborzux-local/debian.erofs\t"+"b".repeat(64)+"\n3\tborzux-local/unkernel-up.wasm.gz.bin\n");
  try(LocalRuntimeServer s=new LocalRuntimeServer(new AssetManager(root))) {
   HttpClient c=HttpClient.newHttpClient();String base="http://127.0.0.1:18765";
   var r=c.send(HttpRequest.newBuilder(URI.create(base+"/")).build(),HttpResponse.BodyHandlers.ofString());
   assert r.statusCode()==200 && r.body().equals("hello");
   assert r.headers().firstValue("cross-origin-embedder-policy").orElse("").equals("require-corp");
   assert r.headers().firstValue("document-isolation-policy").isEmpty();
   String etag=r.headers().firstValue("etag").orElseThrow();
   r=c.send(HttpRequest.newBuilder(URI.create(base+"/")).header("If-None-Match",etag).build(),HttpResponse.BodyHandlers.ofString());
   assert r.statusCode()==304 && r.body().isEmpty();
   s.setDocumentIsolation(true);
   r=c.send(HttpRequest.newBuilder(URI.create(base+"/")).build(),HttpResponse.BodyHandlers.ofString());
   assert r.headers().firstValue("document-isolation-policy").orElse("").equals("isolate-and-require-corp");
   assert !r.headers().firstValue("etag").orElseThrow().equals(etag);
   String isolatedTag=r.headers().firstValue("etag").orElseThrow();
   s.setDocumentIsolation(false);
   r=c.send(HttpRequest.newBuilder(URI.create(base+"/")).header("If-None-Match",isolatedTag).build(),HttpResponse.BodyHandlers.ofString());
   assert r.statusCode()==200 && r.headers().firstValue("document-isolation-policy").isEmpty();
   assert BootConfig.isBootAsset("/release/unkernel-up.wasm.gz");
   assert BootConfig.isBootAsset("/release/unkernel-smp.wasm.gz");
   assert BootConfig.isBootAsset("/debian.erofs");
   assert !BootConfig.isBootAsset("/assets/app.js");
   assert !s.hasSmpKernel();
   var gz=c.send(HttpRequest.newBuilder(URI.create(base+"/borzux-local/unkernel-up.wasm.gz")).build(),HttpResponse.BodyHandlers.ofByteArray());
   assert gz.statusCode()==200 && Arrays.equals(gz.body(),new byte[]{31,(byte)139,8});
   assert gz.headers().firstValue("content-encoding").isEmpty();
   RuntimeLog log=new RuntimeLog();for(int i=0;i<500;i++)log.add("TEST","line"+i);
   assert log.snapshot().split("\n").length==300 && log.snapshot().contains("line499") && !log.snapshot().contains("line0\n");
   r=c.send(HttpRequest.newBuilder(URI.create(base+"/kernel/unkernel.wasm")).header("Range","bytes=2-5").build(),HttpResponse.BodyHandlers.ofString());
   assert r.statusCode()==206 && r.body().equals("2345") && r.headers().firstValue("content-range").orElse("").equals("bytes 2-5/10");
   r=c.send(HttpRequest.newBuilder(URI.create(base+"/borzux-local/debian.erofs")).header("Range","bytes=-3").build(),HttpResponse.BodyHandlers.ofString());
   assert r.statusCode()==206 && r.body().equals("hij");
   r=c.send(HttpRequest.newBuilder(URI.create(base+"/distros/debian-"+"b".repeat(16)+".erofs")).header("Range","bytes=0-2").build(),HttpResponse.BodyHandlers.ofString());assert r.statusCode()==206&&r.body().equals("abc");
   r=c.send(HttpRequest.newBuilder(URI.create(base+"/distros/debian-"+"c".repeat(16)+".erofs")).build(),HttpResponse.BodyHandlers.ofString());assert r.statusCode()==404;
   r=c.send(HttpRequest.newBuilder(URI.create(base+"/borzux-local/debian.erofs")).header("Range","bytes=99-").build(),HttpResponse.BodyHandlers.ofString());
   assert r.statusCode()==416;
   r=c.send(HttpRequest.newBuilder(URI.create(base+"/index.html")).method("HEAD",HttpRequest.BodyPublishers.noBody()).build(),HttpResponse.BodyHandlers.ofString());
   assert r.statusCode()==200 && r.body().isEmpty();
   r=c.send(HttpRequest.newBuilder(URI.create(base+"/no-such-file")).build(),HttpResponse.BodyHandlers.ofString());assert r.statusCode()==404;
   r=c.send(HttpRequest.newBuilder(URI.create(base+"/%2e%2e/private")).build(),HttpResponse.BodyHandlers.ofString());assert r.statusCode()==400;
  } finally {try(var paths=Files.walk(root)){for(Path p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
  System.out.println("Local HTTP runtime fixture: range, HEAD, isolation and path checks passed");
 }
}
