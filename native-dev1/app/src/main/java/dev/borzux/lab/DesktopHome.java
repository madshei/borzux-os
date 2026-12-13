package dev.borzux.lab;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.util.function.IntConsumer;

/** Device-resolution launcher. The guest owns the app windows. */
final class DesktopHome extends FrameLayout {
    private final Context ctx;
    private final TextView session;
    private final LinearLayout dock;
    DesktopHome(Context c,IntConsumer open){
        super(c);ctx=c;
        addView(new Sky(c),new LayoutParams(-1,-1));
        LinearLayout stack=new LinearLayout(c);stack.setOrientation(LinearLayout.VERTICAL);
        stack.setPadding(dp(24),dp(40),dp(24),dp(24));addView(stack,new LayoutParams(-1,-1));
        TextView brand=text("B O R Z U X",16);brand.setLetterSpacing(.15f);stack.addView(brand);
        stack.addView(new View(c),new LinearLayout.LayoutParams(1,0,1.3f));
        TextClock clock=new TextClock(c);clock.setFormat24Hour("HH:mm");clock.setFormat12Hour("h:mm");
        clock.setTextColor(-1);clock.setTextSize(68);clock.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));stack.addView(clock);
        TextClock date=new TextClock(c);date.setFormat24Hour("EEEE, MMMM d");date.setFormat12Hour("EEEE, MMMM d");
        date.setTextColor(0xffd5efff);date.setTextSize(18);stack.addView(date);
        stack.addView(new View(c),new LinearLayout.LayoutParams(1,0,2));
        session=text("",14);stack.addView(session);
        dock=new LinearLayout(c);dock.setPadding(dp(5),dp(8),dp(5),dp(8));
        GradientDrawable pane=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xcf45627d,0xc0192841,0xb64c476d});
        pane.setCornerRadius(dp(26));pane.setStroke(dp(1),0x88c8e8ff);dock.setBackground(pane);
        LinearLayout.LayoutParams bar=new LinearLayout.LayoutParams(-1,-2);bar.topMargin=dp(12);stack.addView(dock,bar);
        String[] names={"System","Apps","Files","Users","Terminal"};
        for(int i=0;i<names.length;i++){
            int tab=i;LinearLayout item=new LinearLayout(c);item.setOrientation(LinearLayout.VERTICAL);item.setGravity(Gravity.CENTER);
            item.setContentDescription(names[i]);item.setFocusable(true);
            item.addView(new Icon(c,i),new LinearLayout.LayoutParams(dp(31),dp(34)));
            item.addView(text(names[i],12));item.setOnClickListener(v->open.accept(tab));
            dock.addView(item,new LinearLayout.LayoutParams(0,dp(54),1));
        }
        setOnApplyWindowInsetsListener((v,i)->{setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
            i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
    }
    void machine(int cpus,int mem){session.setText("Debian   /   "+cpus+" CPU   ·   "+mem+" MiB");}
    private TextView text(String s,int size){TextView t=new TextView(ctx);t.setText(s);t.setTextSize(size);t.setTextColor(-1);return t;}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    static final class Icon extends View {
        final int index;final Paint p=new Paint(1);
        Icon(Context c,int index){super(c);this.index=index;}
        protected void onDraw(Canvas c){
            c.save();c.scale(getWidth()/32f,getHeight()/34f);p.setColor(0xffd8f6ff);p.setStrokeWidth(1.7f);
            p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);
            switch(index){
            case 0:c.drawRoundRect(3,5,29,23,4,4,p);c.drawLine(10,27,22,27,p);break;
            case 1:for(int n=0;n<4;n++){int x=4+14*(n%2),y=4+14*(n/2);c.drawRoundRect(x,y,x+10,y+10,3,3,p);}break;
            case 2:c.drawRoundRect(2,10,30,26,4,4,p);c.drawLine(5,7,15,7,p);break;
            case 3:c.drawCircle(16,10,5,p);c.drawArc(4,17,28,34,185,170,false,p);break;
            default:c.drawLine(4,8,12,15,p);c.drawLine(12,15,4,22,p);c.drawLine(16,24,27,24,p);
            }
            c.restore();
        }
    }
    static final class Sky extends View {
        final Paint paint=new Paint(3); final Path path=new Path();
        Sky(Context c){super(c);}
        protected void onDraw(Canvas c){
            int w=getWidth(),h=getHeight();
            paint.setShader(new LinearGradient(0,0,w,h,new int[]{0xff091326,0xff192748,0xff302c56},null,Shader.TileMode.CLAMP));
            c.drawRect(0,0,w,h,paint);c.save();c.scale(w/400f,h/800f);
            int[][] colors={{0xff10315a,0xff76d2d7,0xff204466},{0xff283a74,0xff97a4e7,0xff373965},{0xff173148,0xff599eaa,0xff1d2541}};
            for(int i=0;i<3;i++){
                c.save();c.translate(-30*i,58*i);path.reset();path.moveTo(-110,640);
                path.cubicTo(95,645,120,350,253,307);path.cubicTo(320,278,385,385,510,146);
                path.cubicTo(410,398,350,316,281,347);path.cubicTo(149,400,149,690,-110,710);path.close();
                paint.setShader(new LinearGradient(85,580,358,308,colors[i],null,Shader.TileMode.CLAMP));c.drawPath(path,paint);c.restore();
            }
            c.restore();paint.setShader(null);
        }
    }
}
