package dev.borzux.lab;

import android.content.Context;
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
    NativeTerminal(Context ctx,Consumer<String> send){
        this(ctx,new Session(send),send);
    }
    private NativeTerminal(Context ctx,Session session,Consumer<String> send){
        super(ctx,session,ctx.getResources().getDisplayMetrics());
        this.session=session;
        this.send=send;
        setColorScheme(new ColorScheme(0xffe6f4ff,0xff0a1222));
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
        Session(Consumer<String> send){
            this.send=send;setDefaultUTF8Mode(true);
            setTermIn(new ByteArrayInputStream(new byte[0]));
            setTermOut(new ByteArrayOutputStream());
        }
        @Override public void write(byte[] bytes,int off,int len){
            send.accept(new String(bytes,off,len,StandardCharsets.UTF_8));
        }
        void display(String chunk){
            if(!isRunning())return;
            byte[] data=chunk.getBytes(StandardCharsets.UTF_8);
            appendToEmulator(data,0,data.length);notifyUpdate();
        }
    }
    void display(String chunk){session.display(chunk);}
    void finish(){session.finish();}
    @Override public boolean onSingleTapUp(MotionEvent e){
        requestFocus();getContext().getSystemService(InputMethodManager.class).showSoftInput(this,0);
        return super.onSingleTapUp(e);
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        scale.onTouchEvent(e);
        return e.getPointerCount()>1||super.onTouchEvent(e);
    }
    @Override public void onLongPress(MotionEvent e){
        PopupMenu menu=new PopupMenu(getContext(),this);
        menu.getMenu().add("Select & copy").setOnMenuItemClickListener(i->{
            if(!getSelectingText())toggleSelectingText();
            Toast.makeText(getContext(),"Drag across text to copy",Toast.LENGTH_SHORT).show();return true;
        });
        menu.getMenu().add("Paste").setOnMenuItemClickListener(i->{paste();return true;});
        menu.show();
    }
    private void paste(){
        ClipboardManager cb=getContext().getSystemService(ClipboardManager.class);
        ClipData data=cb.getPrimaryClip();
        if(data==null||data.getItemCount()==0)return;
        CharSequence value=data.getItemAt(0).getText();
        if(value==null)return;
        String s=value.toString().replace("\r\n","\n").replace('\r','\n').replaceAll("[\\x00-\\x08\\x0b-\\x1f\\x7f]","");
        if(s.contains("\n")){
            Glass.show(new android.app.AlertDialog.Builder(getContext()).setTitle("Paste multiple lines?")
                .setMessage(s).setNegativeButton("Cancel",null).setPositiveButton("Paste",(d,w)->send.accept(s)));
        }else send.accept(s);
    }
}
