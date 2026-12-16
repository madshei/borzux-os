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
        void session();
        void quick();
        void visit(String page);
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
    private JSONArray entries=new JSONArray();
    private final java.util.LinkedHashSet<Integer> waiting=new java.util.LinkedHashSet<>();
    private boolean[] installed=new boolean[12];
    private boolean loaded,xready,available;
    private String path="",query="",session="";
    private EditText search;
    private LinearLayout results;
    private String[] names,binary,groups,packageIds;
    private int[] group;
    private boolean[] graphical;
    private void loadCatalog(){
        List<String> packages=new ArrayList<>(),labels=new ArrayList<>(),executables=new ArrayList<>(),categories=new ArrayList<>();
        List<Integer> categoryIds=new ArrayList<>();List<Boolean> gui=new ArrayList<>();
        try(java.io.BufferedReader reader=new java.io.BufferedReader(new java.io.InputStreamReader(
                ctx.getAssets().open("apps.tsv"),java.nio.charset.StandardCharsets.UTF_8))){
            String line;
            for(String category:new String[]{"Editors","Tools","Browsers","Media"})categories.add(category);
            while((line=reader.readLine())!=null){
                String[] parts=line.split("\t");
                packages.add(parts[1]);labels.add(parts[0]);executables.add(parts[2]);gui.add(parts[6].equals("gui"));
                if(!categories.contains(parts[5]))categories.add(parts[5]);
                categoryIds.add(categories.indexOf(parts[5]));
            }
        }catch(java.io.IOException e){throw new IllegalStateException("Debian catalog unavailable",e);}
        packageIds=packages.toArray(new String[0]);names=labels.toArray(new String[0]);binary=executables.toArray(new String[0]);groups=categories.toArray(new String[0]);
        group=new int[names.length];graphical=new boolean[names.length];installed=new boolean[names.length];
        for(int i=0;i<names.length;i++){group[i]=categoryIds.get(i);graphical[i]=gui.get(i);}
    }
    private static final int[] icons = {R.drawable.bx_nano, R.drawable.bx_vim, R.drawable.bx_mousepad,
        R.drawable.bx_terminator, R.drawable.bx_xterm, R.drawable.bx_firefox, R.drawable.bx_chromium,
        R.drawable.bx_audacious, R.drawable.bx_vlc, R.drawable.bx_mpv, R.drawable.bx_files, R.drawable.bx_xarchiver};
    private static final int[] colors={0xff497787,0xff40765a,0xff8069ac,0xff994e62,0xff42617e,0xffbd653d,
        0xff3f72a9,0xff925484,0xffb87533,0xff675c9c,0xff56868b,0xff8a6944};
    private static final int[] navIcons={R.drawable.bx_home,R.drawable.bx_apps,R.drawable.bx_files,R.drawable.bx_terminal};
    private boolean searchAll,live,alternate;
    private LinearLayout foot,drawerHeader;
    private TextView searchButton;
    private float drawerDown;
    private boolean outsideTap;
    private float tapX,tapY;
    private final View[] bars=new View[4];
    void meters(float... levels){
        for(int i=0;i<bars.length;i++){
            View bar=bars[i];if(bar==null)continue;
            float fraction=Math.max(0,Math.min(1,levels[i]/100f));
            bar.setPivotY(dp(13));bar.setScaleY(levels[i]<0?0:Math.max(.09f,fraction));
            bar.setBackgroundColor(fraction>=.7f?0xffffa34f:0xff7dd9a3);
        }
    }
    private boolean outsideDrawer(MotionEvent e){
        Rect rect=new Rect();
        for(View part:new View[]{header,taskLine,drawerHeader,body}){
            if(part.getGlobalVisibleRect(rect)&&rect.contains((int)e.getRawX(),(int)e.getRawY()))return false;
        }
        return true;
    }
    private final Runnable rotate=new Runnable(){public void run(){
        if(isShown()&&hasWindowFocus()&&prefs.getBoolean("rotateWallpaper",true)&&prefs.getString("photo","").isEmpty()){
            alternate=!alternate;wallpaper();
        }
        postDelayed(this,240000);
    }};
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();postDelayed(rotate,240000);}
    @Override protected void onDetachedFromWindow(){removeCallbacks(rotate);super.onDetachedFromWindow();}
    void rotateWallpapers(){prefs.edit().remove("photo").putBoolean("rotateWallpaper",true).apply();alternate=!alternate;wallpaper();}
    private LinearLayout shortcuts(boolean bottom){
        LinearLayout row=new LinearLayout(ctx);
        String[] labels=bottom?new String[]{"Terminal","Settings","Docs"}:new String[]{"Terminal","Settings","System","Docs"};
        int[] symbols=bottom?new int[]{R.drawable.bx_terminal,R.drawable.bx_controls,R.drawable.bx_book}
            :new int[]{R.drawable.bx_terminal,R.drawable.bx_controls,R.drawable.bx_status,R.drawable.bx_book};
        for(int i=0;i<labels.length;i++){
            String label=labels[i];LinearLayout item=column();item.setGravity(Gravity.CENTER);item.setContentDescription(label);
            ImageView face=glyph(symbols[i]);int pad=dp(12);face.setPadding(pad,pad,pad,pad);face.setBackground(pane(0xff33313b,40));
            item.addView(face,new LinearLayout.LayoutParams(dp(bottom?46:52),dp(bottom?46:52)));
            if(!bottom){TextView name=text(label,12);name.setGravity(Gravity.CENTER);item.addView(name);}
            item.setAlpha(!live&&i==0?.42f:1f);item.setEnabled(live||i!=0);
            item.setOnClickListener(v->actions.visit(label.equals("Terminal")?"Console":label));
            row.addView(item,new LinearLayout.LayoutParams(0,dp(bottom?52:78),1));
        }
        return row;
    }
    void drawer(boolean focus){
        folder=-1;query="";available=false;searchAll=true;page(1);
        for(View part:new View[]{drawerHeader,scroll}){
            part.setTranslationY(dp(20));part.setAlpha(.65f);part.animate().translationY(0).alpha(1).setDuration(180).start();
        }
        if(focus){search.requestFocus();search.post(()->ctx.getSystemService(android.view.inputmethod.InputMethodManager.class)
            .showSoftInput(search,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT));}
    }
    DesktopHome(MainActivity c,Actions cb){
        super(c);ctx=c;loadCatalog();actions=cb;prefs=c.getPreferences(Context.MODE_PRIVATE);
        addView(new Sky(c),new LayoutParams(-1,-1));
        backdrop=new ImageView(c);backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);addView(backdrop,new LayoutParams(-1,-1));wallpaper();
        View shade=new View(c);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0x77152232,0x33111e28,0x77101b23}));
        addView(shade,new LayoutParams(-1,-1));
        LinearLayout stack=column();stack.setPadding(dp(12),0,dp(12),dp(4));addView(stack,new LayoutParams(-1,-1));
        header=new LinearLayout(c);header.setGravity(Gravity.CENTER_VERTICAL);stack.addView(header);
        title=text("Borzux",18);header.addView(title,new LinearLayout.LayoutParams(0,dp(48),1));
        TextClock panelClock=new TextClock(ctx);panelClock.setFormat24Hour("HH:mm");panelClock.setFormat12Hour("h:mm");
        panelClock.setTextSize(15);panelClock.setTextColor(-1);panelClock.setPadding(0,0,dp(12),0);header.addView(panelClock);
        for(String name:new String[]{"Network","CPU","RAM","Disk","Controls"}){
            int[] symbols={R.drawable.bx_network,R.drawable.bx_cpu,R.drawable.bx_ram,R.drawable.bx_disk,R.drawable.bx_down};
            int n=java.util.Arrays.asList("Network","CPU","RAM","Disk","Controls").indexOf(name);
            ImageView control=glyph(symbols[n]);control.setPadding(dp(6),dp(6),dp(6),dp(6));
            control.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);control.setContentDescription(name);
            control.setOnClickListener(v->{if(name.equals("Controls"))actions.quick();else actions.visit(name);});
            FrameLayout target=new FrameLayout(c);
            target.setContentDescription(name);target.setOnClickListener(v->control.performClick());
            control.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            target.addView(control,new FrameLayout.LayoutParams(dp(28),dp(32),Gravity.CENTER_VERTICAL|Gravity.LEFT));
            if(n<4){
                FrameLayout track=new FrameLayout(c);track.setBackgroundColor(0x55ffffff);
                FrameLayout.LayoutParams size=new FrameLayout.LayoutParams(dp(3),dp(13),Gravity.RIGHT|Gravity.CENTER_VERTICAL);
                size.rightMargin=dp(3);target.addView(track,size);bars[n]=new View(c);track.addView(bars[n]);bars[n].setScaleY(0);
            }
            header.addView(target,new LinearLayout.LayoutParams(dp(36),dp(44)));
        }
        taskLine=text("",14);taskLine.setPadding(dp(12),dp(5),dp(12),dp(5));taskLine.setBackground(pane(0xd23e5455,14));
        stack.addView(taskLine);taskLine.setVisibility(GONE);
        drawerHeader=column();stack.addView(drawerHeader);drawerHeader.setVisibility(GONE);
        scroll=new ScrollView(c);body=column();scroll.addView(body);stack.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        foot=column();stack.addView(foot);
        dock=new LinearLayout(c);dock.setGravity(Gravity.CENTER);foot.addView(dock);
        searchButton=text("    Search apps",16);searchButton.setGravity(Gravity.CENTER_VERTICAL);
        searchButton.setCompoundDrawablesWithIntrinsicBounds(R.drawable.bx_search,0,0,0);
        searchButton.setBackground(pane(0xf02e303a,28));searchButton.setPadding(dp(18),0,dp(16),0);
        searchButton.setOnClickListener(v->{actions.visit("Apps");search.requestFocus();search.post(()->ctx.getSystemService(android.view.inputmethod.InputMethodManager.class).showSoftInput(search,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT));});foot.addView(searchButton,new LinearLayout.LayoutParams(-1,dp(46)));
        setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
            i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i;});
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout v=new LinearLayout(ctx);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private GradientDrawable pane(int color,int r){GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{(color&0xffffff)|0xce000000,0xb51a2336});
        g.setCornerRadius(dp(r));g.setStroke(dp(1),0x668d83ac);return g;}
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
        ImageView icon=glyph(id<icons.length?icons[id]:R.drawable.bx_apps);
        int official=getResources().getIdentifier("upstream_"+id,"drawable",ctx.getPackageName());
        if(official!=0){icon.setImageResource(official);return icon;}int pad=dp(small?3:12);
        icon.setPadding(pad,pad,pad,pad);icon.setBackground(pane(colors[id%colors.length],30));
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
                for(int k=0;k<group.length;k++)if(group[k]==id && preview.getChildCount()<4){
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
            item.setAlpha(live?1f:.46f);item.setContentDescription(folders||installed[id]?name:name+", available to install");item.setOnClickListener(v->{
                if(folders)openFolder(id);else details(id);
            });
        }
    }
    private ScrollView folderScroll(View contents){ScrollView view=new ScrollView(ctx);view.addView(contents);return view;}
    private void openFolder(int id){
        LinearLayout box=column();box.setPadding(dp(14),dp(12),dp(14),dp(12));
        GridLayout apps=new GridLayout(ctx);apps.setColumnCount(3);box.addView(apps);
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(ctx).setTitle(groups[id]).setView(folderScroll(box))
            .setNegativeButton("Close",null).create();
        for(int k=0;k<group.length;k++)if(group[k]==id){
            final int app=k;LinearLayout cell=column();cell.setGravity(Gravity.CENTER);cell.addView(badge(k,false),new LinearLayout.LayoutParams(dp(51),dp(51)));
            cell.addView(text(names[k],12));GridLayout.LayoutParams lp=new GridLayout.LayoutParams();
            lp.width=0;lp.height=dp(82);lp.columnSpec=GridLayout.spec(GridLayout.UNDEFINED,1f);apps.addView(cell,lp);
            cell.setOnClickListener(v->{dialog.dismiss();details(app);});
        }
        dialog.show();if(dialog.getWindow()!=null)dialog.getWindow().setBackgroundDrawable(pane(0xff302e3c,24));
    }
    void wallpaper(){
        String photo=prefs.getString("photo","");
        if(!photo.isEmpty()){
            try{
                android.graphics.ImageDecoder.Source src=android.graphics.ImageDecoder.createSource(ctx.getContentResolver(),android.net.Uri.parse(photo));
                backdrop.setImageBitmap(android.graphics.ImageDecoder.decodeBitmap(src,(decoder,info,source)->{
                    decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
                    int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                    float ratio=Math.min(1f,1920f/Math.max(w,h));
                    decoder.setTargetSize(Math.max(1,(int)(w*ratio)),Math.max(1,(int)(h*ratio)));
                }));return;
            }catch(Exception ignored){prefs.edit().remove("photo").apply();}
        }
        if(prefs.getBoolean("rotateWallpaper",true)?alternate:prefs.getBoolean("aurora",false)){
            try(java.io.InputStream in=ctx.getAssets().open("aurora.png")){backdrop.setImageBitmap(BitmapFactory.decodeStream(in));}
            catch(java.io.IOException e){backdrop.setImageDrawable(null);}
        }else backdrop.setImageResource(R.drawable.borzux_coast);
    }
    void toggleWallpaper(){prefs.edit().remove("photo").putBoolean("rotateWallpaper",false).putBoolean("aurora",!(prefs.getBoolean("rotateWallpaper",true)?alternate:prefs.getBoolean("aurora",false))).apply();wallpaper();}
    void activity(String task){
        job=task;taskLine.setOnClickListener(v->actions.visit("Install"));taskLine.setText(task.isEmpty()?"":"●   "+task+"…");
        taskLine.setVisibility(task.isEmpty()?GONE:VISIBLE);
    }
    void machine(int cpu,int mem,boolean ready,String phase){
        live=ready;session=ready?"Running   ·   "+cpu+" CPU   ·   "+mem+" MiB":phase;
        if(!ready){waiting.clear();loaded=false;entries=new JSONArray();java.util.Arrays.fill(installed,false);}folder=-1;page(0);
    }
    @Override public boolean dispatchTouchEvent(android.view.MotionEvent e){
        if(tab==1&&e.getActionMasked()==MotionEvent.ACTION_DOWN){
            drawerDown=tapY=e.getY();tapX=e.getX();outsideTap=outsideDrawer(e);
            if(outsideTap)return true;
        }
        if(tab==1&&outsideTap){
            if(e.getActionMasked()==MotionEvent.ACTION_UP){
                outsideTap=false;
                if(Math.hypot(e.getX()-tapX,e.getY()-tapY)<ViewConfiguration.get(ctx).getScaledTouchSlop()&&outsideDrawer(e))actions.visit("Desktop");
            }else if(e.getActionMasked()==MotionEvent.ACTION_CANCEL)outsideTap=false;
            return true;
        }
        if(tab==1&&e.getActionMasked()==MotionEvent.ACTION_MOVE&&scroll.canScrollVertically(-1))drawerDown=e.getY();
        if(tab==1&&e.getActionMasked()==MotionEvent.ACTION_UP&&!scroll.canScrollVertically(-1)&&e.getY()-drawerDown>dp(60)){
            MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();
            actions.visit("Desktop");return true;
        }
        return super.dispatchTouchEvent(e);
    }
    void page(int id){
        if(tab==1&&id!=1&&search!=null&&search.hasFocus()){
            ctx.getSystemService(android.view.inputmethod.InputMethodManager.class)
                .hideSoftInputFromWindow(search.getWindowToken(),0);
            search.clearFocus();
        }
        tab=id;body.removeAllViews();body.setPadding(dp(12),dp(12),dp(12),dp(12));body.setBackground(id==0?null:pane(0xdc222c39,22));scroll.scrollTo(0,0);
        title.setText(id==0?"B O R Z U X":id==1?"Applications":"Home files");
        results=null;drawerHeader.removeAllViews();drawerHeader.setVisibility(id==1?VISIBLE:GONE);foot.setVisibility(id==0?VISIBLE:GONE);
        if(id==0){
            dock.removeAllViews();dock.addView(shortcuts(true),new LinearLayout.LayoutParams(-1,-2));
            TextClock date=new TextClock(ctx);date.setFormat24Hour("EEE, MMM d");date.setFormat12Hour("EEE, MMM d");
            date.setTextColor(-1);date.setTextSize(30);body.addView(date);line(body,session,15);
            body.addView(shortcuts(false));List<Integer> folders=new ArrayList<>();for(int i=0;i<groups.length;i++)folders.add(i);grid(body,folders,true);
            if(live){results=column();body.addView(results);if(loaded)renderApps();actions.request("apps","",0);}
        }else if(id==1){
            LinearLayout buttons=new LinearLayout(ctx);drawerHeader.addView(buttons);
            chip(buttons,"Close apps ×",()->actions.visit("Desktop"));
            if(live)chip(buttons,"X11 session",actions::session);
            search=new EditText(ctx);search.setSingleLine(true);search.setTextColor(-1);search.setHintTextColor(0xffc7cfdf);
            search.setHint("Search apps");search.setBackground(pane(0xd643455e,22));search.setPadding(dp(16),0,dp(12),0);
            search.setText(query);body.setFocusableInTouchMode(true);body.requestFocus();drawerHeader.addView(search,new LinearLayout.LayoutParams(-1,dp(46)));
            LinearLayout filters=new LinearLayout(ctx);body.addView(filters);
            chip(filters,"All",()->{searchAll=true;folder=-1;renderApps();});chip(filters,"Installed",()->{available=false;folder=-1;searchAll=false;renderApps();});chip(filters,"Available",()->{available=true;folder=-1;searchAll=false;renderApps();});
            results=column();body.addView(results);
            search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}
                public void onTextChanged(CharSequence s,int a,int b,int c){query=s.toString();renderApps();}public void afterTextChanged(Editable e){}});
            renderApps();if(live)actions.request("apps","",0);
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
        
        ids.sort((a,b)->names[a].compareToIgnoreCase(names[b]));grid(results,ids,false);
        if(tab==1 && folder<0 && (searchAll || !available)){
            for(int i=0;i<entries.length();i++){
                JSONObject entry=entries.optJSONObject(i);
                if(entry==null)continue;
                String name=entry.optString("name"),id=entry.optString("id");
                if(!name.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))continue;
                TextView item=text(name,16);
                item.setGravity(Gravity.CENTER_VERTICAL);item.setCompoundDrawablesWithIntrinsicBounds(R.drawable.bx_apps,0,0,0);
                item.setCompoundDrawablePadding(dp(10));results.addView(item,new LinearLayout.LayoutParams(-1,dp(48)));
                item.setOnClickListener(v->actions.window(id,""));
            }
        }
    }
    private String entryFor(String executable){
        for(int i=0;i<entries.length();i++){
            JSONObject entry=entries.optJSONObject(i);
            if(entry!=null && executable.equals(entry.optString("executable")))return entry.optString("id");
        }
        return "";
    }
    void details(int i){
        if(!live||!loaded){status(live?"Reading Debian package list…":"Boot Debian to install or open apps");return;}
        android.app.AlertDialog.Builder d=new android.app.AlertDialog.Builder(ctx).setTitle(names[i]);
        String entry=entryFor(binary[i]);
        boolean window=graphical[i];
        if(!job.isEmpty()&&(!installed[i]||window&&!xready)){
            Glass.show(d.setMessage("Review this installation after the active transaction finishes?")
                .setPositiveButton("Queue for review",(a,b)->{waiting.add(i);status("Queued "+names[i]);})
                .setNegativeButton("Cancel",null));return;
        }
        if(!installed[i]||window&&!xready)d.setTitle("Install "+names[i]+"?").setMessage("Authorize a Debian package check. Review the download and required disk space before installation.").setPositiveButton("Authorize & review",(a,b)->{
            installer=i;status("Updating APT lists…");actions.request("plan",String.valueOf(i),0);});
        else if(!graphical[i])d.setMessage("Open in the interactive Debian terminal.").setPositiveButton("Open",(a,b)->actions.terminal(binary[i]));
        else if(!entry.isEmpty())d.setPositiveButton("Open in X11",(a,b)->actions.window(entry,""));
        else d.setMessage("Installed in Debian. Graphical entries appear in the Installed drawer.");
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
    String queueText(){
        java.util.List<String> labels=new java.util.ArrayList<>();
        for(int id:waiting)labels.add(names[id]);
        return android.text.TextUtils.join(", ",labels);
    }
    void nextReview(){
        if(waiting.isEmpty()||!job.isEmpty())return;
        int id=waiting.iterator().next();waiting.remove(id);details(id);
    }
    void recover(String pkg,boolean repair){
        // Package identifiers come from the installed catalog asset.
        for(int i=0;i<packageIds.length;i++)if(packageIds[i].equals(pkg)){
            if(!job.isEmpty()){status("Package operation in progress");return;}
            installer=i;
            actions.request(repair?"repair":"plan",String.valueOf(i),0);return;
        }
    }
    String packageName(){return installer>=0&&installer<names.length?names[installer]:"Debian packages";}
    void status(String msg){title.setText(msg);}
    void response(String action,JSONObject json)throws JSONException{
        if(json.optInt("authorize")==1&&(action.equals("install")||action.equals("plan")||action.equals("repair"))){
            final int app=installer;
            EditText password=new EditText(ctx);password.setSaveEnabled(false);password.setSingleLine(true);
            password.setImportantForAutofill(IMPORTANT_FOR_AUTOFILL_NO);
            password.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
            password.setHint("Linux password");
            Glass.show(new android.app.AlertDialog.Builder(ctx).setTitle("Authorize "+names[app])
                .setMessage(json.optInt("retry")==1?"Password was not accepted.":"Debian requires your sudo password.")
                .setView(password).setNegativeButton("Cancel",null).setPositiveButton("Authorize",(dialog,which)->{
                    String secret=password.getText().toString();password.setText("");
                    if(secret.length()>0&&secret.getBytes(java.nio.charset.StandardCharsets.UTF_8).length<=512)
                        actions.request(action,"a"+hex(app+"\0"+secret),0);
                }));
            return;
        }
        if(json.has("error")){status("Action stopped");Glass.show(new android.app.AlertDialog.Builder(ctx).setMessage(json.getString("error")).setPositiveButton("Close",null));return;}
        if(action.equals("apps")){
            JSONArray flags=json.getJSONArray("installed");for(int i=0;i<installed.length;i++)installed[i]=flags.getInt(i)!=0;
            entries=json.getJSONArray("entries");loaded=true;xready=json.getInt("xready")!=0;renderApps();
        }else if(action.equals("files")&&tab==2){
            body.removeAllViews();line(body,"~/"+decode(path),18);JSONArray files=json.getJSONArray("items");
            currentPage=json.getInt("page");
            for(int i=0;i<files.length();i++){
                JSONArray f=files.getJSONArray(i);String part=f.getString(0);String target=path.isEmpty()?part:path+"2f"+part;
                boolean dir=f.getInt(1)!=0;TextView v=text((dir?"▸    ":"·    ")+decode(part),17);
                v.setPadding(dp(14),0,dp(10),0);body.addView(v,new LinearLayout.LayoutParams(-1,dp(48)));
                v.setOnClickListener(w->{if(dir){path=target;currentPage=0;files();}else if(!installed[2]||!xready)details(2);else if(!entryFor("mousepad").isEmpty())actions.window(entryFor("mousepad"),target);else status("No desktop editor entry available");});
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
        }else if(action.equals("repair")||action.equals("install")){
            Toast.makeText(ctx,action.equals("repair")?"Package configuration repaired":"Installation complete",Toast.LENGTH_SHORT).show();actions.request("apps","",0);nextReview();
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
