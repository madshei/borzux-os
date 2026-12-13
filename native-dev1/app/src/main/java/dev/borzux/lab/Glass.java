package dev.borzux.lab;

import android.animation.*;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Build;
import android.view.*;
import android.view.animation.OvershootInterpolator;
import android.widget.*;
import java.io.InputStream;
import java.io.IOException;

final class Glass {
    private static int dp(View v,float n){
        return Math.round(v.getResources().getDisplayMetrics().density*n);
    }
    private static GradientDrawable layer(float radius,int... colors){
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,colors);
        g.setCornerRadius(radius);
        return g;
    }
    private static Drawable pane(View v,int radius,int a,int b,int c){
        float r=dp(v,radius);
        int rim=Math.max(1,dp(v,.8f));
        GradientDrawable edge=layer(r,0xc0e6ffff,0x24b8e3ff,0x186c9ecf,0x80e7edff);
        GradientDrawable face=layer(r-rim,a,b,c);
        LayerDrawable layers=new LayerDrawable(new Drawable[]{edge,face});
        layers.setLayerInset(1,rim,rim,rim,rim);
        return layers;
    }
    static void wallpaper(View v){
        try(InputStream in=v.getResources().getAssets().open("aurora.png")){
            Bitmap sheet=BitmapFactory.decodeStream(in);
            if(sheet!=null){
                BitmapDrawable bg=new BitmapDrawable(v.getResources(),sheet);
                bg.setGravity(Gravity.FILL);
                bg.setColorFilter(0x63041026,PorterDuff.Mode.SRC_ATOP);
                v.setBackground(bg);
            }
        }catch(IOException ignored){v.setBackgroundColor(0xff081023);}
    }
    static void button(Button b,boolean accent){
        b.setBackgroundTintList(null);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        b.setTextColor(new ColorStateList(new int[][]{{-android.R.attr.state_enabled},{}},new int[]{0xffa4b4cd,Color.WHITE}));
        StateListDrawable faces=new StateListDrawable();
        faces.addState(new int[]{-android.R.attr.state_enabled},pane(b,26,0xcc273652,0xbc122039,0xba213152));
        faces.addState(new int[]{android.R.attr.state_pressed},pane(b,26,0xcc57b6ca,0xbc24689b,0xbc6860cd));
        faces.addState(new int[]{android.R.attr.state_focused},pane(b,26,0xff377b96,0xee1b517b,0xee434084));
        faces.addState(new int[]{},accent?pane(b,26,0xef397fa4,0xda234c9b,0xce5755ab):
            pane(b,26,0x99587996,0x9c152740,0x93424f80));
        GradientDrawable mask=layer(dp(b,26),Color.WHITE,Color.WHITE);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x5bddfaff),faces,mask));
        b.setPadding(dp(b,7),0,dp(b,7),0);
        b.setMinimumHeight(dp(b,46));b.setMinHeight(dp(b,46));
        b.setMinWidth(dp(b,58));b.setMinimumWidth(dp(b,58));
        b.setElevation(dp(b,3));
        StateListAnimator press=new StateListAnimator();
        press.addState(new int[]{android.R.attr.state_pressed},scale(b,1.035f,.93f,92));
        press.addState(new int[]{},scale(b,1,1,280));
        b.setStateListAnimator(press);
    }
    private static Animator scale(View v,float x,float y,int ms){
        ObjectAnimator a=ObjectAnimator.ofPropertyValuesHolder(v,
            PropertyValuesHolder.ofFloat(View.SCALE_X,x),PropertyValuesHolder.ofFloat(View.SCALE_Y,y));
        a.setDuration(ms);
        if(ms>100)a.setInterpolator(new OvershootInterpolator(1.7f));
        return a;
    }
    static void field(View v){
        v.setBackgroundTintList(null);
        v.setBackground(pane(v,22,0xab233e60,0xc4091730,0x9930305f));
        v.setPadding(dp(v,16),dp(v,7),dp(v,16),dp(v,7));
        v.setMinimumHeight(dp(v,46));
        if(v instanceof EditText){
            ((EditText)v).setTextColor(Color.WHITE);
            ((EditText)v).setHintTextColor(0xffc7d7e8);
        }
    }
    static void console(View v){
        GradientDrawable bg=layer(dp(v,20),0xeb0d1e35,0xdc060e22,0xe0121833);
        bg.setStroke(dp(v,1),0x5793c9f6);v.setBackground(bg);v.setClipToOutline(true);
    }
    static void show(AlertDialog.Builder builder){
        show(builder.create());
    }
    static void show(AlertDialog d){
        Window w=d.getWindow();
        if(w!=null){
            View decor=w.getDecorView();
            w.setDimAmount(.46f);
            w.setBackgroundDrawable(pane(decor,28,0xee233b59,0xed0d1832,0xec2c2854));
            if(Build.VERSION.SDK_INT>=31)w.setBackgroundBlurRadius(dp(decor,24));
        }
        d.show();
        for(int id:new int[]{-1,-2,-3}){
            Button b=d.getButton(id);
            if(b!=null&&b.getVisibility()==View.VISIBLE){
                button(b,id==-1);b.setTextSize(13);
                if(b.getLayoutParams() instanceof ViewGroup.MarginLayoutParams){
                    ViewGroup.MarginLayoutParams lp=(ViewGroup.MarginLayoutParams)b.getLayoutParams();
                    lp.setMargins(dp(b,3),dp(b,4),dp(b,3),dp(b,4));b.setLayoutParams(lp);
                }
            }
        }
    }

    /** Native range semantics, discrete RAM presets and a spring-loaded lens. */
    static final class Slider extends SeekBar {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Drawable lens=pane(this,20,0xaef1fcff,0x6979cbf9,0xafc5ccff);
        private float held;
        private ValueAnimator spring;
        Slider(Context context,Integer[] choices,int selected,TextView value){
            super(context);
            setMax(choices.length-1);
            setPadding(dp(this,30),0,dp(this,30),0);
            setMinimumHeight(dp(this,56));
            setThumb(null);setBackground(null);
            setOnSeekBarChangeListener(new OnSeekBarChangeListener(){
                public void onProgressChanged(SeekBar s,int index,boolean user){
                    String text="Memory   ·   "+choices[index]+" MiB";
                    value.setText(text);setContentDescription(text);
                }
                public void onStartTrackingTouch(SeekBar s){expand(1);}
                public void onStopTrackingTouch(SeekBar s){expand(0);}
            });
            setProgress(java.util.Arrays.asList(choices).indexOf(selected));
            setContentDescription(value.getText());
        }
        private void expand(int target){
            if(spring!=null)spring.cancel();
            spring=ValueAnimator.ofFloat(held,target);
            spring.setDuration(240);spring.setInterpolator(new OvershootInterpolator(1.7f));
            spring.addUpdateListener(a->{held=(float)a.getAnimatedValue();invalidate();});
            spring.start();
        }
        @Override protected synchronized void onDraw(Canvas c){
            float left=getPaddingLeft(),right=getWidth()-getPaddingRight(),y=getHeight()/2f;
            float fraction=(float)getProgress()/getMax();
            boolean rtl=getLayoutDirection()==LAYOUT_DIRECTION_RTL;
            float x=left+(rtl?1-fraction:fraction)*(right-left);
            p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(dp(this,8));
            p.setColor(0x505c7fac);c.drawLine(left,y,right,y,p);
            p.setColor(0xff5dceff);c.drawLine(rtl?right:left,y,x,y,p);
            float w=dp(this,17+10*held),h=dp(this,11+6*held);
            p.setStrokeWidth(dp(this,11));p.setColor(0xca91ecff);
            c.drawLine(rtl?x+w*.62f:x-w*.62f,y,x,y,p);
            lens.setBounds(Math.round(x-w),Math.round(y-h),Math.round(x+w),Math.round(y+h));
            lens.draw(c);
        }
    }

    /** Magnify the live framebuffer under the finger without modifying input coordinates. */
    static final class Display extends ImageView {
        private final Path clip=new Path();
        private final Paint rim=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF lens=new RectF();
        private float x,y,amount;
        private ValueAnimator anim;
        Display(Context c){super(c);}
        private void animateTo(float to){
            if(anim!=null)anim.cancel();
            if(!ValueAnimator.areAnimatorsEnabled()){amount=0;invalidate();return;}
            anim=ValueAnimator.ofFloat(amount,to);
            anim.setDuration(to>0?145:190);
            if(to>0)anim.setInterpolator(new OvershootInterpolator(1.6f));
            anim.addUpdateListener(a->{amount=(float)a.getAnimatedValue();invalidate();});
            anim.start();
        }
        @Override public boolean dispatchTouchEvent(MotionEvent e){
            int a=e.getActionMasked();
            x=e.getX();y=e.getY();
            if(a==MotionEvent.ACTION_DOWN)animateTo(1);
            else if(a==MotionEvent.ACTION_CANCEL||a==MotionEvent.ACTION_UP)animateTo(0);
            else invalidate();
            return super.dispatchTouchEvent(e);
        }
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);
            if(amount<.015f||getDrawable()==null)return;
            float w=dp(this,40)*amount,h=dp(this,29)*amount;
            lens.set(x-w,y-h,x+w,y+h);
            clip.reset();clip.addRoundRect(lens,h,h,Path.Direction.CW);
            c.save();c.clipPath(clip);
            c.scale(1+.22f*amount,1+.22f*amount,x,y);
            super.onDraw(c);c.restore();
            rim.setStyle(Paint.Style.FILL);rim.setColor(0x2545dfff);c.drawPath(clip,rim);
            rim.setStyle(Paint.Style.STROKE);rim.setStrokeWidth(dp(this,1));
            rim.setColor(0xcce1fcff);c.drawPath(clip,rim);
        }
    }
}
