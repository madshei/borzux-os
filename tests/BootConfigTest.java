import dev.madshei.unkernel.BootConfig;
import dev.madshei.unkernel.MemoryPolicy;
public class BootConfigTest {
 public static void main(String[] args) {
  assert new BootConfig(512,true,true).url().equals("http://127.0.0.1:18765/?mem=512&cpus=1&swap=0&datasize=4&borzuxRamCap=4096&borzuxDiskCap=1024");
  assert new BootConfig(1024,false,false,2,false).url().equals("http://127.0.0.1:18765/?mem=1024&cpus=2&worker=1&net=0&jit=0&datasize=4&borzuxRamCap=4096&borzuxDiskCap=1024");
  for(int n:new int[]{0,129,8192}) { try { new BootConfig(n,true,true); throw new AssertionError(); } catch(IllegalArgumentException expected) {} }
  try { new BootConfig(512,true,true,17,false); throw new AssertionError(); } catch(IllegalArgumentException expected) {}
  assert MemoryPolicy.recommended(8192,4000,256)==512;
  assert MemoryPolicy.canBoot(512,8192,4000,256,false);
  assert !MemoryPolicy.canBoot(2048,8192,2000,256,false);
  assert !MemoryPolicy.canBoot(64,8192,500,256,false);
  assert !MemoryPolicy.canBoot(512,8192,4000,256,true);
  assert MemoryPolicy.recommended(4096,768,256)==256;
  assert MemoryPolicy.effectiveCpus(8,6,true,true,true)==6;
  assert MemoryPolicy.effectiveCpus(4,8,false,true,true)==1;
  assert MemoryPolicy.effectiveCpus(4,8,true,false,true)==1;
  assert MemoryPolicy.effectiveCpus(4,8,true,true,false)==1;
  assert MemoryPolicy.budget(8192,4000,256)==2000;
  assert MemoryPolicy.floorStep(2000)==1984;
  assert MemoryPolicy.storageCapGiB(100L*1073741824L)==80;
  assert MemoryPolicy.storageCapGiB(4L*1073741824L)==3;
  assert new BootConfig(1536,true,true,3,true,20,2048,80).url().contains("&datasize=20&borzuxRamCap=2048&borzuxDiskCap=80");
  System.out.println("BootConfig and MemoryPolicy tests passed");
 }
}
