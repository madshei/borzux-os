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
    private static final String[] marks={"N","V","✎",">_","$_","F","◎","♫","▶","▷","▣","Z"};
    private static final int[] group={0,0,0,1,1,2,2,3,3,3,1,1};
    private static final String[] groups={"Editors","Tools","Browsers","Media"};
    private static final int[] colors={0xff755fbd,0xff397f86,0xff536ca4,0xffa65e7e};
    DesktopHome(MainActivity c,Actions cb){
        super(c);ctx=c;actions=cb;prefs=c.getPreferences(Context.MODE_PRIVATE);
        addView(new Sky(c),new LayoutParams(-1,-1));
        backdrop=new ImageView(c);backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);addView(backdrop,new LayoutParams(-1,-1));wallpaper();
        LinearLayout stack=column();stack.setPadding(dp(16),dp(10),dp(16),dp(12));addView(stack,new LayoutParams(-1,-1));
        header=new LinearLayout(c);header.setGravity(Gravity.CENTER_VERTICAL);stack.addView(header);
        title=text("Borzux",18);header.addView(title,new LinearLayout.LayoutParams(0,dp(48),1));
        TextClock panelClock=new TextClock(ctx);panelClock.setFormat24Hour("HH:mm");panelClock.setFormat12Hour("h:mm");
        panelClock.setTextSize(15);panelClock.setTextColor(-1);panelClock.setPadding(0,0,dp(12),0);header.addView(panelClock);
        chip(header,"☷  Controls",actions::quick);
        taskLine=text("",14);taskLine.setPadding(dp(12),dp(5),dp(12),dp(5));taskLine.setBackground(pane(0xd23e5455,14));
        stack.addView(taskLine);taskLine.setVisibility(GONE);
        scroll=new ScrollView(c);body=column();scroll.addView(body);stack.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        dock=new LinearLayout(c);dock.setGravity(Gravity.CENTER);dock.setBackground(pane(0xd21c2940,28));stack.addView(dock);
        for(String name:new String[]{"Home","Apps","Files","Terminal"}){
            int id=dock.getChildCount();
            TextView t=text(name,14);t.setGravity(Gravity.CENTER);t.setOnClickListener(v->{if(id==3)actions.terminal("");else page(id);});
            dock.addView(t,new LinearLayout.LayoutParams(0,dp(48),1));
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
    private int cols(){return Math.max(3,Math.min(7,(int)(getResources().getConfiguration().screenWidthDp/91)));}
    private void grid(LinearLayout parent,List<Integer> list,boolean folders){
        for(int pos=0;pos<list.size();){
            LinearLayout row=new LinearLayout(ctx);parent.addView(row);
            for(int col=0;col<cols();col++){
                LinearLayout item=column();item.setGravity(Gravity.CENTER);row.addView(item,new LinearLayout.LayoutParams(0,dp(88),1));
                if(pos==list.size())continue;
                int id=list.get(pos++);String name=folders?groups[id]:names[id];
                TextView icon=text(folders?new String[]{"✎","⌘","◎","♫"}[id]:marks[id],23);
                icon.setGravity(Gravity.CENTER);icon.setBackground(pane(colors[folders?id:group[id]],30));
                if(folders){
                    LinearLayout preview=column();preview.setGravity(Gravity.CENTER);preview.setBackground(pane(0xf948405a,28));
                    List<Integer> members=new ArrayList<>();for(int k=0;k<group.length;k++)if(group[k]==id)members.add(k);
                    for(int r=0;r<2;r++){
                        LinearLayout mini=new LinearLayout(ctx);mini.setGravity(Gravity.CENTER);preview.addView(mini);
                        for(int k=0;k<2;k++){
                            int j=r*2+k;TextView glyph=text(j<members.size()?marks[members.get(j)]:"",11);glyph.setGravity(Gravity.CENTER);
                            if(j<members.size())glyph.setBackground(pane(colors[(id+k+r)%4],10));
                            mini.addView(glyph,new LinearLayout.LayoutParams(dp(19),dp(19)));
                        }
                    }
                    item.addView(preview,new LinearLayout.LayoutParams(dp(54),dp(54)));
                }else item.addView(icon,new LinearLayout.LayoutParams(dp(54),dp(54)));
                item.addView(text(name,12));
                item.setContentDescription(name);item.setOnClickListener(v->{if(folders){folder=id;available=true;page(1);}else details(id);});
            }
        }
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
        }else backdrop.setImageDrawable(null);
    }
    void toggleWallpaper(){prefs.edit().remove("photo").putBoolean("aurora",!prefs.getBoolean("aurora",false)).apply();wallpaper();}
    void activity(String task){
        job=task;taskLine.setText(task.isEmpty()?"":"●   "+task+"…");
        taskLine.setVisibility(task.isEmpty()?GONE:VISIBLE);
    }
    void machine(int cpu,int mem){session=cpu+" CPU   ·   "+mem+" MiB";folder=-1;page(0);}
    void page(int id){
        tab=id;body.removeAllViews();body.setPadding(dp(12),dp(12),dp(12),dp(12));body.setBackground(id==0?null:pane(0xdc222c39,22));scroll.scrollTo(0,0);
        title.setText(id==0?"B O R Z U X":id==1?"Applications":"Home files");
        for(int i=0;i<dock.getChildCount();i++)((TextView)dock.getChildAt(i)).setTextColor(i==id?0xff94fff1:0xffe6e5f2);
        if(id==0){
            TextClock date=new TextClock(ctx);date.setFormat24Hour("EEE, MMM d");date.setFormat12Hour("EEE, MMM d");
            date.setTextColor(-1);date.setTextSize(34);body.addView(date);line(body,"Running   ·   "+session,15);
            LinearLayout launch=new LinearLayout(ctx);body.addView(launch);
            chip(launch,"❯  Terminal",()->actions.terminal(""));chip(launch,"⌂  Home files",()->page(2));
            line(body,"Applications",16);grid(body,Arrays.asList(0,1,2,3),true);
            line(body,"Installed",16);results=column();body.addView(results);if(loaded)renderApps();
            actions.request("apps","",0);
        }else if(id==1){
            search=new EditText(ctx);search.setSingleLine(true);search.setTextColor(-1);search.setHintTextColor(0xffc7cfdf);
            search.setHint("Search apps");search.setBackground(pane(0xd643455e,22));search.setPadding(dp(16),0,dp(12),0);
            search.setText(query);body.setFocusableInTouchMode(true);body.requestFocus();body.addView(search,new LinearLayout.LayoutParams(-1,dp(46)));
            LinearLayout filters=new LinearLayout(ctx);body.addView(filters);
            chip(filters,"Installed",()->{available=false;folder=-1;renderApps();});chip(filters,"Available",()->{available=true;folder=-1;renderApps();});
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
            if(tab==1&&((available==installed[i]&&folder<0)||(folder>=0&&group[i]!=folder)||!names[i].toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT))))continue;
            ids.add(i);
        }
        if(tab==1)line(results,folder>=0?groups[folder]:available?"Available to install":"Installed",19);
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
