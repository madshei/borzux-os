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
  Files.writeString(dir.resolve("file-index.txt"),"5\tindex.html\n10\tborzux-local/unkernel.wasm\n10\tborzux-local/debian.erofs\n");
  try(LocalRuntimeServer s=new LocalRuntimeServer(new AssetManager(root))) {
   HttpClient c=HttpClient.newHttpClient();String base="http://127.0.0.1:18765";
   var r=c.send(HttpRequest.newBuilder(URI.create(base+"/")).build(),HttpResponse.BodyHandlers.ofString());
   assert r.statusCode()==200 && r.body().equals("hello");
   assert r.headers().firstValue("cross-origin-embedder-policy").orElse("").equals("require-corp");
   r=c.send(HttpRequest.newBuilder(URI.create(base+"/kernel/unkernel.wasm")).header("Range","bytes=2-5").build(),HttpResponse.BodyHandlers.ofString());
   assert r.statusCode()==206 && r.body().equals("2345") && r.headers().firstValue("content-range").orElse("").equals("bytes 2-5/10");
   r=c.send(HttpRequest.newBuilder(URI.create(base+"/borzux-local/debian.erofs")).header("Range","bytes=-3").build(),HttpResponse.BodyHandlers.ofString());
   assert r.statusCode()==206 && r.body().equals("hij");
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
