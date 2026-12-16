package dev.borzux.lab;

import android.content.Context;
import android.graphics.*;
import android.content.Intent;
import android.util.Patterns;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.PopupMenu;
import android.widget.Toast;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import jackpal.androidterm.emulatorview.*;

final class NativeTerminal extends EmulatorView {
    private final Session session;
    private final Consumer<String> send;
    private int font=13;
    private final ScaleGestureDetector scale;
    NativeTerminal(Context ctx,Consumer<String> send,Consumer<String> reply){
        this(ctx,new Session(send,reply),send);
    }
    private NativeTerminal(Context ctx,Session session,Consumer<String> send){
        super(ctx,session,ctx.getResources().getDisplayMetrics());
        this.session=session;
        this.send=send;
        setColorScheme(new ColorScheme(0xffe6f4ff,0xff000000));
        setTextSize(font);
        setTermType("xterm-256color");
        setUseCookedIME(true);
        setAltSendsEsc(true);
        scale=new ScaleGestureDetector(ctx,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            float factor;
            public boolean onScaleBegin(ScaleGestureDetector d){factor=1;return true;}
            public boolean onScale(ScaleGestureDetector d){
                factor*=d.getScaleFactor();
                if(factor>1.12f||factor<.89f){
                    font=Math.max(9,Math.min(23,font+(factor>1?1:-1)));
                    setTextSize(font);factor=1;
                }
                return true;
            }
        });
    }
    static final class Session extends TermSession {
        private final Consumer<String> send;
        private final Consumer<String> reply;
        private boolean ctrl,alt,rendering;
        private Runnable changed;
        private void input(String value){
            if(value.isEmpty())return;
            if(ctrl&&value.charAt(0)>=32&&value.charAt(0)<127){
                char c=Character.toUpperCase(value.charAt(0));
                if(c=='?'||c==' '||(c>='@'&&c<='_'))
                    value=(char)(c=='?'?127:c&31)+value.substring(1);
            }
            if(alt)value="\033"+value;
            boolean consumed=ctrl||alt;ctrl=alt=false;
            send.accept(value);if(consumed&&changed!=null)changed.run();
        }
        Session(Consumer<String> send,Consumer<String> reply){
            this.send=send;this.reply=reply;setDefaultUTF8Mode(true);
            setTermIn(new ByteArrayInputStream(new byte[0]));
            setTermOut(new ByteArrayOutputStream());
        }
        @Override public void write(byte[] bytes,int off,int len){
            String value=new String(bytes,off,len,StandardCharsets.UTF_8);
            if(rendering)reply.accept(value);else input(value);
        }
        void display(String chunk){
            if(!isRunning())return;
            byte[] data=chunk.getBytes(StandardCharsets.UTF_8);
            rendering=true;try{appendToEmulator(data,0,data.length);}finally{rendering=false;}notifyUpdate();
        }
    }
    Runnable modifierChanged;
    boolean ctrl(){return session.ctrl;}
    boolean alt(){return session.alt;}
    void modifier(boolean control){
        if(control)session.ctrl=!session.ctrl;else session.alt=!session.alt;
        session.changed=modifierChanged;if(modifierChanged!=null)modifierChanged.run();
    }
    void clearModifiers(){session.ctrl=session.alt=false;if(modifierChanged!=null)modifierChanged.run();}
    void extra(String code){session.input(code);}
    void display(String chunk){session.display(chunk);}
    void finish(){session.finish();}
    @Override public boolean onSingleTapUp(MotionEvent e){
        requestFocus();getContext().getSystemService(InputMethodManager.class).showSoftInput(this,0);
        return super.onSingleTapUp(e);
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(mode!=null){
            int action=e.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN){
                float hit=radius()*3;
                Rect a=cellRect(left,top),b=cellRect(right,bottom);
                if(Math.hypot(e.getX()-a.left,e.getY()-a.bottom)<hit)drag=1;
                else if(Math.hypot(e.getX()-b.right,e.getY()-b.bottom)<hit)drag=2;
                else {mode.finish();return true;}
            }else if(action==MotionEvent.ACTION_MOVE&&drag!=0){
                int x=cellX(e.getX()),y=cellY(e.getY()-radius());
                if(drag==1&&(y<bottom||y==bottom&&x<=right)){left=x;top=y;}
                if(drag==2&&(y>top||y==top&&x>=left)){right=x;bottom=y;}
                selectCells(left,top,right,bottom);mode.invalidateContentRect();
            }else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)drag=0;
            return true;
        }
        scale.onTouchEvent(e);
        return e.getPointerCount()>1||super.onTouchEvent(e);
    }
    private int left,right,top,bottom,drag;
    private ActionMode mode;
    void finishSelection(){
        if(mode!=null)mode.finish();
    }
    @Override protected void onDetachedFromWindow(){
        finishSelection();
        super.onDetachedFromWindow();
    }
    private final Paint handle=new Paint(Paint.ANTI_ALIAS_FLAG);
    private float radius(){return 7*getResources().getDisplayMetrics().density;}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        if(mode==null)return;
        handle.setColor(0xff74ded6);
        Rect a=cellRect(left,top),b=cellRect(right,bottom);
        c.drawCircle(a.left,a.bottom+radius(),radius(),handle);
        c.drawCircle(b.right,b.bottom+radius(),radius(),handle);
    }
    @Override public void onLongPress(MotionEvent e){
        if(!session.isRunning())return;
        left=right=cellX(e.getX());top=bottom=cellY(e.getY());
        if(!cellText(left,top).trim().isEmpty()){
            while(left>0&&!cellText(left-1,top).trim().isEmpty())left--;
            while(right+1<getVisibleColumns()&&!cellText(right+1,top).trim().isEmpty())right++;
        }
        selectCells(left,top,right,bottom);
        mode=startActionMode(new ActionMode.Callback2(){
            public boolean onCreateActionMode(ActionMode m,Menu menu){
                for(String label:new String[]{"Copy","Paste","More…"})
                    menu.add(label).setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
                return true;
            }
            public void onGetContentRect(ActionMode m,View v,Rect out){
                out.set(cellRect(drag==2?right:left,drag==2?bottom:top));
                if(drag==0&&top==bottom)out.union(cellRect(right,bottom));
            }
            public boolean onPrepareActionMode(ActionMode m,Menu menu){return false;}
            public boolean onActionItemClicked(ActionMode m,MenuItem item){
                String label=item.getTitle().toString();
                if(label.equals("Copy")){
                    String text=getSelectedText();
                    if(!text.isEmpty())getContext().getSystemService(ClipboardManager.class)
                        .setPrimaryClip(ClipData.newPlainText("Terminal",text));
                }
                m.finish();
                if(label.equals("Paste"))paste();
                if(label.equals("More…"))more();
                return true;
            }
            public void onDestroyActionMode(ActionMode m){mode=null;drag=0;selectCells(-1,-1,-1,-1);}
        },ActionMode.TYPE_FLOATING);
    }
    private static void showDialog(android.app.AlertDialog.Builder builder){builder.show();}
    private void more(){
        String[] items={"Select URL","Share transcript","Smaller text","Larger text",getKeepScreenOn()?"Allow screen sleep":"Keep screen on"};
        showDialog(new android.app.AlertDialog.Builder(getContext()).setTitle("Terminal").setItems(items,(d,i)->{
            if(i==0){
                java.util.LinkedHashSet<String> urls=new java.util.LinkedHashSet<>();
                java.util.regex.Matcher m=Patterns.WEB_URL.matcher(session.getTranscriptText());
                while(m.find())urls.add(m.group());
                String[] list=urls.toArray(new String[0]);
                if(list.length==0){Toast.makeText(getContext(),"No links in transcript",Toast.LENGTH_SHORT).show();return;}
                showDialog(new android.app.AlertDialog.Builder(getContext()).setTitle("Copy link").setItems(list,(dlg,n)->
                    getContext().getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("URL",list[n]))));
            }else if(i==1){
                String text=session.getTranscriptText();
                if(text.length()>64000)text=text.substring(text.length()-64000);
                getContext().startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,text),"Share transcript"));
            }else if(i==4)setKeepScreenOn(!getKeepScreenOn());
            else{font=Math.max(9,Math.min(23,font+(i==3?1:-1)));setTextSize(font);}
        }));
    }
    private void paste(){
        ClipboardManager cb=getContext().getSystemService(ClipboardManager.class);
        ClipData data=cb.getPrimaryClip();
        if(data==null||data.getItemCount()==0)return;
        CharSequence value=data.getItemAt(0).getText();
        if(value==null)return;
        String s=value.toString().replace("\r\n","\n").replace('\r','\n').replaceAll("[\\x00-\\x08\\x0b-\\x1f\\x7f]","");
        if(s.contains("\n")){
            showDialog(new android.app.AlertDialog.Builder(getContext()).setTitle("Paste multiple lines?")
                .setMessage(s).setNegativeButton("Cancel",null).setPositiveButton("Paste",(d,w)->send.accept(s)));
        }else send.accept(s);
    }
}
