import dev.madshei.unkernel.ProfilePolicy;
public class ProfilePolicyTest {
 public static void main(String[] args){
  assert ProfilePolicy.Profile.BATTERY.ramMiB==256;
  assert ProfilePolicy.Profile.BALANCED.cpus==2;
  assert ProfilePolicy.Profile.PERFORMANCE.ramMiB==1024;
  assert ProfilePolicy.cpu(ProfilePolicy.Profile.PERFORMANCE,2)==2;
  assert ProfilePolicy.cpu(ProfilePolicy.Profile.PERFORMANCE,8)==4;
  assert ProfilePolicy.cpu(ProfilePolicy.Profile.BALANCED,1)==1;
  try {ProfilePolicy.cpu(ProfilePolicy.Profile.CUSTOM,8);throw new AssertionError();}catch(IllegalArgumentException expected){}
  System.out.println("ProfilePolicy tests passed");
 }
}
