package dev.borzux.lab;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import android.text.*;
import org.json.*;
import java.util.*;

final class DesktopHome extends FrameLayout {
    interface Actions {
        void request(String action,String arg,int page);
        void terminal(String command);
        void window(String app,String path);
        void quick();
    }
    private final MainActivity ctx;
    private final Actions actions;
    private final LinearLayout body,dock,header;
    private final TextView title,taskLine;
    private String job="";
    private final ScrollView scroll;
    private final ImageView backdrop;
    private final SharedPreferences prefs;
    private int tab,folder=-1,currentPage,installer=-1;
    private boolean[] installed=new boolean[12];
    private boolean loaded,xready,available;
    private String path="",query="",session="";
    private EditText search;
    private LinearLayout results;
    private static final String[] names={"Nano","Vim","Mousepad","Terminator","XTerm","Firefox","Chromium","Audacious","VLC","mpv","Thunar","Xarchiver"};
    private static final String[] binary={"nano","vim","mousepad","terminator","xterm","firefox-esr","chromium","audacious","vlc","mpv","thunar","xarchiver"};
    private static final int[] icons = {R.drawable.bx_nano, R.drawable.bx_vim, R.drawable.bx_mousepad,
        R.drawable.bx_terminator, R.drawable.bx_xterm, R.drawable.bx_firefox, R.drawable.bx_chromium,
        R.drawable.bx_audacious, R.drawable.bx_vlc, R.drawable.bx_mpv, R.drawable.bx_files, R.drawable.bx_xarchiver};
    private static final int[] group={0,0,0,1,1,2,2,3,3,3,1,1};
    private static final String[] groups={"Editors","Tools","Browsers","Media"};
    private static final int[] colors={0xff497787,0xff40765a,0xff8069ac,0xff994e62,0xff42617e,0xffbd653d,
        0xff3f72a9,0xff925484,0xffb87533,0xff675c9c,0xff56868b,0xff8a6944};
    private static final int[] navIcons={R.drawable.bx_home,R.drawable.bx_apps,R.drawable.bx_files,R.drawable.bx_terminal};
    private boolean searchAll;
    DesktopHome(MainActivity c,Actions cb){
        super(c);ctx=c;actions=cb;prefs=c.getPreferences(Context.MODE_PRIVATE);
        addView(new Sky(c),new LayoutParams(-1,-1));
        backdrop=new ImageView(c);backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);addView(backdrop,new LayoutParams(-1,-1));wallpaper();
        View shade=new View(c);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0x77152232,0x33111e28,0x77101b23}));
        addView(shade,new LayoutParams(-1,-1));
        LinearLayout stack=column();stack.setPadding(dp(16),dp(10),dp(16),dp(12));addView(stack,new LayoutParams(-1,-1));
        header=new LinearLayout(c);header.setGravity(Gravity.CENTER_VERTICAL);stack.addView(header);
        title=text("Borzux",18);header.addView(title,new LinearLayout.LayoutParams(0,dp(48),1));
        TextClock panelClock=new TextClock(ctx);panelClock.setFormat24Hour("HH:mm");panelClock.setFormat12Hour("h:mm");
        panelClock.setTextSize(15);panelClock.setTextColor(-1);panelClock.setPadding(0,0,dp(12),0);header.addView(panelClock);
        TextView controls=text("  Controls",14);
        controls.setCompoundDrawablesWithIntrinsicBounds(R.drawable.bx_controls,0,0,0);
        controls.setPadding(dp(12),0,dp(12),0);controls.setBackground(pane(0xaf192b3c,24));
        controls.setOnClickListener(v->actions.quick());header.addView(controls,new LinearLayout.LayoutParams(-2,dp(44)));
        taskLine=text("",14);taskLine.setPadding(dp(12),dp(5),dp(12),dp(5));taskLine.setBackground(pane(0xd23e5455,14));
        stack.addView(taskLine);taskLine.setVisibility(GONE);
        scroll=new ScrollView(c);body=column();scroll.addView(body);stack.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        dock=new LinearLayout(c);dock.setGravity(Gravity.CENTER);dock.setBackground(pane(0xd21c2940,28));stack.addView(dock);
        for(String name:new String[]{"Home","Apps","Files","Terminal"}){
            int id=dock.getChildCount();
            LinearLayout button=column();button.setGravity(Gravity.CENTER);button.setContentDescription(name);
            button.addView(glyph(navIcons[id]),new LinearLayout.LayoutParams(dp(23),dp(23)));
            TextView caption=text(name,11);caption.setGravity(Gravity.CENTER);button.addView(caption);
            button.setOnClickListener(v->{
                if(id==3)actions.terminal("");
                else {if(id==1){query="";folder=-1;available=false;searchAll=false;}page(id);}
            });
            dock.addView(button,new LinearLayout.LayoutParams(0,dp(54),1));
        }
        setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
            i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout v=new LinearLayout(ctx);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private GradientDrawable pane(int color,int r){GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{color,0xe91a2336});
        g.setCornerRadius(dp(r));g.setStroke(dp(1),0x554fe0da);return g;}
    private TextView text(String s,int size){TextView v=new TextView(ctx);v.setText(s);v.setTextColor(-1);v.setTextSize(size);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    private void chip(LinearLayout row,String s,Runnable action){
        TextView v=text(s,14);v.setGravity(Gravity.CENTER);v.setBackground(pane(0xe63e4663,20));v.setPadding(dp(12),0,dp(12),0);
        v.setOnClickListener(view->action.run());row.addView(v,new LinearLayout.LayoutParams(-2,dp(40)));
    }
    private void line(LinearLayout layout,String s,int size){TextView t=text(s,size);t.setPadding(0,dp(10),0,dp(8));layout.addView(t);}
    private ImageView glyph(int resource){
        ImageView icon=new ImageView(ctx);
        icon.setImageResource(resource);icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        return icon;
    }
    private ImageView badge(int id,boolean small){
        ImageView icon=glyph(icons[id]);int pad=dp(small?3:12);
        icon.setPadding(pad,pad,pad,pad);icon.setBackground(pane(colors[id],30));
        return icon;
    }
    // A non-scrolling grid sizes itself from its actual viewport, including split-screen.
    private final class Tiles extends android.view.ViewGroup {
        private int columns;
        Tiles(){super(DesktopHome.this.ctx);}
        @Override protected void onMeasure(int ws,int hs){
            int width=MeasureSpec.getSize(ws);
            columns=Math.max(1,Math.min(8,width/dp(75)));
            int rows=(getChildCount()+columns-1)/columns;
            for(int i=0;i<getChildCount();i++){
                int col=i%columns,cell=(col+1)*width/columns-col*width/columns;
                getChildAt(i).measure(MeasureSpec.makeMeasureSpec(cell,MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(dp(84),MeasureSpec.EXACTLY));
            }
            setMeasuredDimension(width,rows*dp(84));
        }
        @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
            for(int i=0;i<getChildCount();i++){
                int col=i%columns,y=i/columns*dp(84);
                getChildAt(i).layout(col*getWidth()/columns,y,(col+1)*getWidth()/columns,y+dp(84));
            }
        }
    }
    private void grid(LinearLayout parent,List<Integer> list,boolean folders){
        Tiles tiles=new Tiles();parent.addView(tiles);
        for(int id:list){
            String name=folders?groups[id]:names[id];
            LinearLayout item=column();item.setGravity(Gravity.CENTER);tiles.addView(item);
            if(folders){
                GridLayout preview=new GridLayout(ctx);preview.setColumnCount(2);
                preview.setPadding(dp(7),dp(7),0,0);preview.setBackground(pane(0xe3333541,30));
                for(int k=0;k<group.length;k++)if(group[k]==id){
                    GridLayout.LayoutParams cell=new GridLayout.LayoutParams();
                    cell.width=dp(18);cell.height=dp(18);cell.setMargins(0,0,dp(1),dp(1));
                    preview.addView(badge(k,true),cell);
                }
                item.addView(preview,new LinearLayout.LayoutParams(dp(54),dp(54)));
            }else {
                FrameLayout face=new FrameLayout(ctx);
                face.addView(badge(id,false),new FrameLayout.LayoutParams(-1,-1));
                if(!installed[id]){
                    TextView download=text("↓",12);download.setGravity(Gravity.CENTER);
                    download.setBackground(pane(0xff3f5975,12));face.addView(download,
                        new FrameLayout.LayoutParams(dp(19),dp(19),Gravity.TOP|Gravity.END));
                }
                item.addView(face,new LinearLayout.LayoutParams(dp(54),dp(54)));
            }
            TextView caption=text(name,12);caption.setGravity(Gravity.CENTER);
            caption.setShadowLayer(dp(2),0,1,0xff101920);item.addView(caption);
            item.setContentDescription(folders||installed[id]?name:name+", available to install");item.setOnClickListener(v->{
                if(folders){folder=id;query="";searchAll=false;page(1);}else details(id);
            });
        }
    }
    private final class HomeSections extends LinearLayout {
        final LinearLayout intro,library;
        HomeSections(){
            super(DesktopHome.this.ctx);
            intro=column();library=column();addView(intro);addView(library);
        }
        @Override protected void onMeasure(int ws,int hs){
            boolean wide=MeasureSpec.getSize(ws)>=dp(590);
            setOrientation(wide?HORIZONTAL:VERTICAL);
            LinearLayout.LayoutParams left=(LinearLayout.LayoutParams)intro.getLayoutParams();
            LinearLayout.LayoutParams right=(LinearLayout.LayoutParams)library.getLayoutParams();
            left.width=wide?0:-1;left.height=-2;left.weight=wide?2:0;
            right.width=wide?0:-1;right.height=-2;right.weight=wide?3:0;
            left.rightMargin=wide?dp(24):0;
            super.onMeasure(ws,hs);
        }
    }
    private void openSearch(){
        query="";folder=-1;searchAll=true;page(1);search.requestFocus();
        search.post(()->ctx.getSystemService(android.view.inputmethod.InputMethodManager.class)
            .showSoftInput(search,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT));
    }
    void wallpaper(){
        String photo=prefs.getString("photo","");
        if(!photo.isEmpty()){
            try{
                android.graphics.ImageDecoder.Source src=android.graphics.ImageDecoder.createSource(ctx.getContentResolver(),android.net.Uri.parse(photo));
                backdrop.setImageBitmap(android.graphics.ImageDecoder.decodeBitmap(src,(decoder,info,source)->{
                    int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                    float ratio=Math.min(1f,1920f/Math.max(w,h));
                    decoder.setTargetSize(Math.max(1,(int)(w*ratio)),Math.max(1,(int)(h*ratio)));
                }));return;
            }catch(Exception ignored){prefs.edit().remove("photo").apply();}
        }
        if(prefs.getBoolean("aurora",false)){
            try(java.io.InputStream in=ctx.getAssets().open("aurora.png")){backdrop.setImageBitmap(BitmapFactory.decodeStream(in));}
            catch(java.io.IOException e){backdrop.setImageDrawable(null);}
        }else backdrop.setImageResource(R.drawable.borzux_coast);
    }
    void toggleWallpaper(){prefs.edit().remove("photo").putBoolean("aurora",!prefs.getBoolean("aurora",false)).apply();wallpaper();}
    void activity(String task){
        job=task;taskLine.setText(task.isEmpty()?"":"●   "+task+"…");
        taskLine.setVisibility(task.isEmpty()?GONE:VISIBLE);
    }
    void machine(int cpu,int mem){session=cpu+" CPU   ·   "+mem+" MiB";folder=-1;page(0);}
    void page(int id){
        if(tab==1&&id!=1&&search!=null&&search.hasFocus()){
            ctx.getSystemService(android.view.inputmethod.InputMethodManager.class)
                .hideSoftInputFromWindow(search.getWindowToken(),0);
            search.clearFocus();
        }
        tab=id;body.removeAllViews();body.setPadding(dp(12),dp(12),dp(12),dp(12));body.setBackground(id==0?null:pane(0xdc222c39,22));scroll.scrollTo(0,0);
        title.setText(id==0?"B O R Z U X":id==1?"Applications":"Home files");
        for(int i=0;i<dock.getChildCount();i++){
            View button=dock.getChildAt(i);button.setSelected(i==id);
            button.setBackground(i==id?pane(0xb55a697e,26):null);
        }
        if(id==0){
            HomeSections sections=new HomeSections();body.addView(sections);
            TextClock date=new TextClock(ctx);date.setFormat24Hour("EEE, MMM d");date.setFormat12Hour("EEE, MMM d");
            date.setTextColor(-1);date.setTextSize(34);sections.intro.addView(date);line(sections.intro,"Running   ·   "+session,15);
            TextView find=text("   Search apps",16);
            find.setCompoundDrawablesWithIntrinsicBounds(R.drawable.bx_search,0,0,0);
            find.setPadding(dp(18),0,dp(12),0);find.setBackground(pane(0xc52c3649,25));
            find.setOnClickListener(v->openSearch());sections.intro.addView(find,new LinearLayout.LayoutParams(-1,dp(48)));
            line(sections.library,"Applications",16);grid(sections.library,Arrays.asList(0,1,2,3),true);
            line(sections.library,"Installed",16);results=column();sections.library.addView(results);if(loaded)renderApps();
            actions.request("apps","",0);
        }else if(id==1){
            search=new EditText(ctx);search.setSingleLine(true);search.setTextColor(-1);search.setHintTextColor(0xffc7cfdf);
            search.setHint("Search apps");search.setBackground(pane(0xd643455e,22));search.setPadding(dp(16),0,dp(12),0);
            search.setText(query);body.setFocusableInTouchMode(true);body.requestFocus();body.addView(search,new LinearLayout.LayoutParams(-1,dp(46)));
            LinearLayout filters=new LinearLayout(ctx);body.addView(filters);
            chip(filters,"Installed",()->{available=false;folder=-1;searchAll=false;renderApps();});chip(filters,"Available",()->{available=true;folder=-1;searchAll=false;renderApps();});
            results=column();body.addView(results);
            search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}
                public void onTextChanged(CharSequence s,int a,int b,int c){query=s.toString();renderApps();}public void afterTextChanged(Editable e){}});
            if(loaded)renderApps();actions.request("apps","",0);
        }else files();
    }
    private void renderApps(){
        if(tab>1||results==null)return;results.removeAllViews();List<Integer> ids=new ArrayList<>();
        for(int i=0;i<names.length;i++){
            if(tab==0&&!installed[i])continue;
            if(tab==1&&((!searchAll&&available==installed[i]&&folder<0)||(folder>=0&&group[i]!=folder)||!names[i].toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT))))continue;
            ids.add(i);
        }
        if(tab==1)line(results,folder>=0?groups[folder]:searchAll?"All apps":available?"Available to install":"Installed",19);
        if(ids.isEmpty())line(results,tab==0?"Find Debian tools in Apps":"No matching apps",14);
        grid(results,ids,false);
    }
    void details(int i){
        android.app.AlertDialog.Builder d=new android.app.AlertDialog.Builder(ctx).setTitle(names[i]);
        boolean window=i==2||i==4;
        if(!job.isEmpty()&&(!installed[i]||window&&!xready)){status(job+"…");return;}
        if(!installed[i]||window&&!xready)d.setMessage("Review the Debian package download and disk usage.").setPositiveButton("Review install",(a,b)->{
            installer=i;status("Updating APT lists…");actions.request("plan",String.valueOf(i),0);});
        else if(i<2)d.setMessage("Open in the interactive Debian terminal.").setPositiveButton("Open",(a,b)->actions.terminal(binary[i]));
        else if(window)d.setPositiveButton("Open in X11",(a,b)->actions.window(binary[i],""));
        else d.setMessage("Package installed. Desktop launch support is pending.");
        Glass.show(d.setNegativeButton("Close",null));
    }
    private void files(){body.removeAllViews();line(body,"~/"+decode(path),18);actions.request("files",path,currentPage);}
    private static String decode(String hex){byte[] b=new byte[hex.length()/2];for(int i=0;i<b.length;i++)b[i]=(byte)Integer.parseInt(hex.substring(i*2,i*2+2),16);return new String(b,java.nio.charset.StandardCharsets.UTF_8);}
    boolean goUp(){
        if(tab==2&&!path.isEmpty()){
            String s=decode(path);int i=s.lastIndexOf('/');path=i<0?"":hex(s.substring(0,i));currentPage=0;files();return true;}
        if(tab!=0){folder=-1;page(0);return true;}return false;
    }
    private static String hex(String s){StringBuilder b=new StringBuilder();for(byte c:s.getBytes(java.nio.charset.StandardCharsets.UTF_8))b.append(String.format(Locale.ROOT,"%02x",c&255));return b.toString();}
    void status(String msg){title.setText(msg);}
    void response(String action,JSONObject json)throws JSONException{
        if(json.has("error")){status("Action stopped");Glass.show(new android.app.AlertDialog.Builder(ctx).setMessage(json.getString("error")).setPositiveButton("Close",null));return;}
        if(action.equals("apps")){
            JSONArray flags=json.getJSONArray("installed");for(int i=0;i<12;i++)installed[i]=flags.getInt(i)!=0;
            loaded=true;xready=json.getInt("xready")!=0;renderApps();
        }else if(action.equals("files")&&tab==2){
            body.removeAllViews();line(body,"~/"+decode(path),18);JSONArray files=json.getJSONArray("items");
            currentPage=json.getInt("page");
            for(int i=0;i<files.length();i++){
                JSONArray f=files.getJSONArray(i);String part=f.getString(0);String target=path.isEmpty()?part:path+"2f"+part;
                boolean dir=f.getInt(1)!=0;TextView v=text((dir?"▸    ":"·    ")+decode(part),17);
                v.setPadding(dp(14),0,dp(10),0);body.addView(v,new LinearLayout.LayoutParams(-1,dp(48)));
                v.setOnClickListener(w->{if(dir){path=target;currentPage=0;files();}else if(!installed[2]||!xready)details(2);else actions.window("mousepad",target);});
            }
            if(files.length()==0)line(body,"Empty folder",15);
            LinearLayout nav=new LinearLayout(ctx);body.addView(nav);
            if(!path.isEmpty())chip(nav,"Up",this::goUp);
            if(currentPage>0)chip(nav,"Previous",()->{currentPage--;files();});
            if((currentPage+1)*24<json.getInt("total"))chip(nav,"Next",()->{currentPage++;files();});
        }else if(action.equals("plan")){
            status("Review installation");int id=installer;
            Glass.show(new android.app.AlertDialog.Builder(ctx).setTitle("Install "+names[id]+"?").setMessage(json.getString("plan"))
                .setNegativeButton("Cancel",(d,w)->page(1)).setPositiveButton("Install",(d,w)->{
                    status("Installing "+names[id]+"…");actions.request("install",String.valueOf(id),0);}));
        }else if(action.equals("install")){
            Toast.makeText(ctx,"Installation complete",Toast.LENGTH_SHORT).show();available=false;folder=-1;page(1);
        }
    }
    static final class Sky extends View {
        final Paint paint=new Paint(3); final Path path=new Path();
        Sky(Context c){super(c);}
        protected void onDraw(Canvas c){
            int w=getWidth(),h=getHeight();
            paint.setShader(new LinearGradient(0,0,w,h,new int[]{0xff111c33,0xff56687d,0xffb18075},null,Shader.TileMode.CLAMP));
            c.drawRect(0,0,w,h,paint);c.save();c.scale(w/400f,h/800f);
            // Layered ridgelines sit below the icons, leaving the sky clear for text.
            paint.setShader(new RadialGradient(308,425,126,0x88ffdca4,0x00ffdca4,Shader.TileMode.CLAMP));
            c.drawCircle(308,425,126,paint);paint.setShader(null);paint.setColor(0xffefd8ad);c.drawCircle(308,425,16,paint);
            int[] ridges={0xff657180,0xff405766,0xff293f4c,0xff162a35};
            for(int i=0;i<ridges.length;i++){
                path.reset();path.moveTo(0,800);
                for(int x=0;x<=400;x+=2){
                    double depth=24*Math.sin(x*.022+i*1.7)+14*Math.cos(x*.047-i)+6*Math.sin(x*.095+i);
                    path.lineTo(x,470+57*i+(float)depth);
                }
                path.lineTo(400,800);path.close();paint.setColor(ridges[i]);c.drawPath(path,paint);
            }
            paint.setColor(0xffffffff);
            c.restore();paint.setShader(null);
        }
    }
}
