package dev.borzux.lab;

/** UI thread only. The runtime sends bounded snapshots, not individual lines. */
final class FollowState {
    boolean following=true, touching=false;
    private String pending;

    void reset(){following=true;touching=false;pending=null;}
    void scrolled(int distance,int tolerance){
        following=distance<=tolerance;
    }
    boolean accept(String snapshot){
        if(touching||!following){pending=snapshot;return false;}
        pending=null;return true;
    }
    String resume(){
        if(touching||!following)return null;
        String s=pending;pending=null;return s;
    }
    static int commonPrefix(CharSequence previous,String next){
        int end=Math.min(previous.length(),next.length()),i=0;
        while(i<end && previous.charAt(i)==next.charAt(i))i++;
        if(i>0 && Character.isHighSurrogate(next.charAt(i-1)))i--;
        return i;
    }
}
