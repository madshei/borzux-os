package android.content.res;
import java.io.*;
import java.nio.file.*;
/** JVM-only test adapter; not shipped in Android source sets. */
public class AssetManager {
 public static final int ACCESS_RANDOM=1;
 private final Path root;
 public AssetManager(Path root){this.root=root;}
 public InputStream open(String name)throws IOException{return Files.newInputStream(root.resolve(name));}
 public InputStream open(String name,int mode)throws IOException{return open(name);}
}
