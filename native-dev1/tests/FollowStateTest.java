package dev.borzux.lab;

public final class FollowStateTest {
    public static void main(String[] args){
        FollowState s=new FollowState();
        assert s.accept("first");
        s.touching=true;assert !s.accept("during touch");assert s.resume()==null;
        s.scrolled(55,3);s.touching=false;
        for(int i=0;i<5000;i++)assert !s.accept("apt "+i);
        assert s.resume()==null;
        s.scrolled(4,3);assert !s.following;
        s.scrolled(2,3);assert "apt 4999".equals(s.resume());assert s.resume()==null;
        assert s.accept("current");
        s.scrolled(90,3);assert !s.accept("old");s.reset();assert s.resume()==null;
        StringBuilder text=new StringBuilder("apt 12%");
        for(String next:new String[]{"apt 13%","apt 100%","apt 100%\nDone","Done","😀","😁",""}){
            int i=FollowState.commonPrefix(text,next);
            text.replace(i,text.length(),next.substring(i));
            assert text.toString().equals(next);
        }
        assert FollowState.commonPrefix("😀","😁")==0;
        System.out.println("PASS: terminal follow, pause, backlog, resume, reset, progress and Unicode");
    }
}
