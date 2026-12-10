import dev.madshei.unkernel.BootConfig;
public class BootConfigTest {
 public static void main(String[] args) {
  if(!new BootConfig(512,true,true).url().equals("http://127.0.0.1:18765/?mem=512")) throw new AssertionError();
  if(!new BootConfig(1024,false,false).url().equals("http://127.0.0.1:18765/?mem=1024&net=0&jit=0")) throw new AssertionError();
  for(int n:new int[]{0,129,8192}) { try { new BootConfig(n,true,true); throw new AssertionError(); } catch(IllegalArgumentException expected) {} }
  System.out.println("BootConfig tests passed");
 }
}
