package dev.borzux.lab;

import android.content.Context;
import android.graphics.Rect;
import android.text.Editable;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.ScrollView;
import android.widget.TextView;

/** Pin before drawing. Never queue a focus change or animate through old output. */
final class TerminalScroll extends ScrollView {
    private final FollowState state=new FollowState();
    private final TextView console;
    private final Button latest;
    private final int tolerance;
    private boolean layingOut, pinning;
    private final Runnable resumeTask=this::resume;

    TerminalScroll(Context context,TextView console,Button latest){
        super(context);
        this.console=console;
        this.latest=latest;
        tolerance=Math.max(1,Math.round(3*getResources().getDisplayMetrics().density));
        setSmoothScrollingEnabled(false);
        setOverScrollMode(OVER_SCROLL_NEVER);
        setSaveEnabled(false);
        console.setText(console.getText(),TextView.BufferType.EDITABLE);
        addView(console,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT));
        latest.setVisibility(GONE);
        latest.setOnClickListener(v->{
            state.following=true;
            resume();
        });
    }
    private int bottom(){return Math.max(0,console.getBottom()-getHeight()+getPaddingBottom());}
    private void pin(){
        if(!state.following||state.touching)return;
        pinning=true;
        try{scrollTo(0,bottom());}finally{pinning=false;}
    }
    @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){
        layingOut=true;
        try{super.onLayout(changed,left,top,right,bottom);pin();}
        finally{layingOut=false;}
    }
    @Override public boolean requestChildRectangleOnScreen(View child,Rect rectangle,boolean immediate){
        // A selectable TextView can otherwise move the viewport to offset zero
        // while it recalculates its selection after a terminal repaint.
        return child!=console && super.requestChildRectangleOnScreen(child,rectangle,immediate);
    }
    @Override protected void onScrollChanged(int x,int y,int oldX,int oldY){
        super.onScrollChanged(x,y,oldX,oldY);
        if(layingOut||pinning||console==null||y==oldY)return;
        state.scrolled(bottom()-y,tolerance);
        latest.setVisibility(state.following?GONE:VISIBLE);
        if(state.following&&!state.touching){removeCallbacks(resumeTask);post(resumeTask);}
    }
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN)state.touching=true;
        boolean handled=super.dispatchTouchEvent(event);
        if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL||!handled){
            state.touching=false;
            if(state.following)resume();
        }
        return handled;
    }
    private void resume(){
        if(!state.following||state.touching)return;
        latest.setVisibility(GONE);
        String snapshot=state.resume();
        if(snapshot!=null)render(snapshot);
        pin();
    }
    void reset(){
        removeCallbacks(resumeTask);state.reset();latest.setVisibility(GONE);
        console.setText("",TextView.BufferType.EDITABLE);
    }
    void display(String snapshot){
        if(state.accept(snapshot))render(snapshot);
    }
    private void render(String snapshot){
        Editable text=console.getEditableText();
        int i=FollowState.commonPrefix(text,snapshot);
        if(i==text.length()&&i==snapshot.length())return;
        text.replace(i,text.length(),snapshot,i,snapshot.length());
        requestLayout();
    }
}
