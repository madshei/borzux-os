package dev.madshei.unkernel;
public final class TransferPolicyTest {
 public static void main(String[] args){
  assert TransferPolicy.https("https://example.org/a.zip").getHost().equals("example.org");
  for(String raw:new String[]{"http://example.org/a","file:///etc/passwd","https://user:pass@example.org/a","https:///file","not a URL"}){
   boolean rejected=false;try{TransferPolicy.https(raw);}catch(IllegalArgumentException ex){rejected=true;}assert rejected:raw;
  }
  assert TransferPolicy.safeName("../file\\bad").equals(".._file_bad");
  assert TransferPolicy.safeName("..").equals("download");
  assert TransferPolicy.safeName(null).equals("download");
  assert TransferPolicy.safeName("x".repeat(150)).length()==96;
  assert TransferPolicy.validExport(0);
  assert TransferPolicy.validExport(32L*1024*1024);
  assert !TransferPolicy.validExport(-1);
  assert !TransferPolicy.validExport(32L*1024*1024+1);
  assert TransferPolicy.validChunk(0,32768,32768);
  assert !TransferPolicy.validChunk(0,65536,32769);
  assert !TransferPolicy.validChunk(32760,32768,9);
  assert !TransferPolicy.validChunk(0,0,0);
  System.out.println("TransferPolicy: URL, filename and bounded chunk validation passed");
 }
}
