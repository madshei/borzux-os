package dev.madshei.unkernel;
public class CrashSummaryTest {
 public static void main(String[] args){String s=CrashSummary.describe(new IllegalStateException("secret-password /home/user https://example.com"));assert s.contains("IllegalStateException");assert !s.contains("secret-password");assert !s.contains("https://");System.out.println("Crash summary privacy test passed");}
}
