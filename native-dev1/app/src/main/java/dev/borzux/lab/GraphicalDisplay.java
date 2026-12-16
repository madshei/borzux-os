package dev.borzux.lab;

import android.content.Context;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.inputmethod.BaseInputConnection;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;

/** Keep composing text local until the IME commits it to the focused X11 client. */
final class GraphicalDisplay extends Glass.Display {
    interface Input {
        boolean active();
        void send(String operation,String value);
    }
    private final Input input;
    GraphicalDisplay(Context context,Input input){
        super(context);
        this.input=input;
        setFocusableInTouchMode(true);
    }
    @Override public boolean onCheckIsTextEditor(){return input.active();}
    @Override public InputConnection onCreateInputConnection(EditorInfo info){
        if(!input.active())return null;
        info.inputType=InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE;
        info.imeOptions=EditorInfo.IME_FLAG_NO_EXTRACT_UI|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING;
        return new BaseInputConnection(this,false){
            private String composing="";
            @Override public boolean setComposingText(CharSequence text,int cursor){
                composing=text.toString();return true;
            }
            @Override public boolean commitText(CharSequence text,int cursor){
                composing="";
                if(text.length()>0)input.send("xkey",text.toString());
                return true;
            }
            @Override public boolean finishComposingText(){return commitText(composing,1);}
            @Override public boolean deleteSurroundingText(int before,int after){
                if(before<0||after<0||before+after>16)return false;
                for(int i=0;i<before;i++)input.send("xstroke","BackSpace");
                for(int i=0;i<after;i++)input.send("xstroke","Delete");
                return true;
            }
            @Override public boolean performEditorAction(int action){input.send("xstroke","Return");return true;}
        };
    }
    @Override public boolean onKeyDown(int code,KeyEvent e){
        if(!input.active())return super.onKeyDown(code,e);
        String key;
        switch(code){
            case KeyEvent.KEYCODE_DPAD_LEFT:key="Left";break;
            case KeyEvent.KEYCODE_DPAD_RIGHT:key="Right";break;
            case KeyEvent.KEYCODE_DPAD_UP:key="Up";break;
            case KeyEvent.KEYCODE_DPAD_DOWN:key="Down";break;
            case KeyEvent.KEYCODE_ENTER:key="Return";break;
            case KeyEvent.KEYCODE_TAB:key="Tab";break;
            case KeyEvent.KEYCODE_ESCAPE:key="Escape";break;
            case KeyEvent.KEYCODE_FORWARD_DEL:key="Delete";break;
            case KeyEvent.KEYCODE_DEL:key="BackSpace";break;
            case KeyEvent.KEYCODE_MOVE_HOME:key="Home";break;
            case KeyEvent.KEYCODE_MOVE_END:key="End";break;
            case KeyEvent.KEYCODE_PAGE_UP:key="Page_Up";break;
            case KeyEvent.KEYCODE_PAGE_DOWN:key="Page_Down";break;
            default:
                if(code>=KeyEvent.KEYCODE_F1 && code<=KeyEvent.KEYCODE_F12){
                    key="F"+(code-KeyEvent.KEYCODE_F1+1);
                }else if((e.isCtrlPressed()||e.isAltPressed()) && code>=KeyEvent.KEYCODE_A && code<=KeyEvent.KEYCODE_Z){
                    key=String.valueOf((char)('a'+code-KeyEvent.KEYCODE_A));
                }else{
                    int ch=e.getUnicodeChar();
                    if(ch<32||!Character.isValidCodePoint(ch))return super.onKeyDown(code,e);
                    input.send("xkey",new String(Character.toChars(ch)));return true;
                }
        }
        input.send("xstroke",(e.isCtrlPressed()?"ctrl+":"")+(e.isAltPressed()?"alt+":"")+(e.isShiftPressed()?"shift+":"")+key);
        return true;
    }
}
