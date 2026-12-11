package dev.madshei.unkernel;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.widget.*;
import java.util.*;

/** Android-managed HTTPS downloads, independent of the guest's Wisp connection. */
final class HostDownloads {
    private final Activity activity;
    private final DownloadManager manager;
    private final SharedPreferences prefs;
    HostDownloads(Activity a) { activity=a; manager=(DownloadManager)a.getSystemService(Context.DOWNLOAD_SERVICE); prefs=a.getSharedPreferences("borzux_downloads",Context.MODE_PRIVATE); }
    private Set<String> ids(){return new HashSet<>(prefs.getStringSet("ids",Collections.emptySet()));}
    private void save(Set<String> ids){prefs.edit().putStringSet("ids",ids).apply();}
    void prompt(String initial){
        EditText url=new EditText(activity);url.setSingleLine(true);url.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_URI);url.setText(initial==null?"":initial);url.setHint("https://example.org/file.zip");
        new AlertDialog.Builder(activity).setTitle("New Android download").setMessage("Downloads directly using Android networking, not the Linux network. Public Downloads folder; no guest mount. Only download files you trust.").setView(url).setNegativeButton("Cancel",null).setPositiveButton("Download",(d,w)->enqueue(url.getText().toString().trim())).show();
    }
    private void enqueue(String url){try{
        Uri uri=Uri.parse(TransferPolicy.https(url).toASCIIString());
        String name=System.currentTimeMillis()+"-"+java.util.UUID.randomUUID().toString().substring(0,8)+"-"+TransferPolicy.safeName(uri.getLastPathSegment());
        DownloadManager.Request req=new DownloadManager.Request(uri).setTitle(name).setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED).setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,"Borzux-"+name);
        long id=manager.enqueue(req);Set<String> ids=ids();ids.add(Long.toString(id));save(ids);Toast.makeText(activity,"Download queued",Toast.LENGTH_SHORT).show();show();
    }catch(Exception e){new AlertDialog.Builder(activity).setTitle("Download not started").setMessage(e.getMessage()).setPositiveButton("OK",null).show();}}
    void show(){
        ArrayList<Long> active=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();StringBuilder report=new StringBuilder();Set<String> known=ids();
        for(String raw:known){try{long id=Long.parseLong(raw);try(Cursor c=manager.query(new DownloadManager.Query().setFilterById(id))){if(c==null||!c.moveToFirst()){report.append("Download ").append(id).append(": unavailable\n");continue;}
            String title=c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE));int state=c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));long done=c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),total=c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));int reason=c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON));
            String status=state==DownloadManager.STATUS_SUCCESSFUL?"Complete":state==DownloadManager.STATUS_FAILED?"Failed ("+reason+")":state==DownloadManager.STATUS_PAUSED?"Paused ("+reason+")":state==DownloadManager.STATUS_RUNNING?"Downloading":"Queued";
            report.append(title).append("\n").append(status).append(" • ").append(done).append(" / ").append(total<0?"?":Long.toString(total)).append(" bytes");if(total>0)report.append(" • ").append(Math.min(100,(long)(100.0*done/total))).append("%");report.append("\n\n");
            if(state!=DownloadManager.STATUS_SUCCESSFUL&&state!=DownloadManager.STATUS_FAILED){active.add(id);labels.add(title);}
        }}catch(Exception e){report.append("Cannot query download ").append(raw).append("\n");}}
        ScrollView scroll=new ScrollView(activity);TextView text=new TextView(activity);text.setPadding(24,16,24,16);text.setText(report.length()==0?"No Android downloads yet. Linux app downloads are shown in the desktop Transfers panel.":report.toString());scroll.addView(text);
        new AlertDialog.Builder(activity).setTitle("Borzux Download Manager").setView(scroll).setPositiveButton("New",(d,w)->prompt(null)).setNeutralButton("Refresh",(d,w)->show()).setNegativeButton("Cancel download…",(d,w)->{if(active.isEmpty()){Toast.makeText(activity,"No active downloads",Toast.LENGTH_SHORT).show();return;}new AlertDialog.Builder(activity).setTitle("Cancel and delete partial download?").setItems(labels.toArray(new String[0]),(a,n)->{long id=active.get(n);try(Cursor c=manager.query(new DownloadManager.Query().setFilterById(id))){if(c!=null&&c.moveToFirst()&&c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))!=DownloadManager.STATUS_SUCCESSFUL){manager.remove(id);Set<String> next=ids();next.remove(Long.toString(id));save(next);}}show();}).setNegativeButton("Back",(a,n)->show()).show();}).show();
    }
}
