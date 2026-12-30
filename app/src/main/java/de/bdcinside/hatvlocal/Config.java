package de.bdcinside.hatvlocal;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** App-owned settings; credentials remain only inside Android WebView's HA origin. */
final class Config {
    static final int[] INTERVALS={10,15,30,60,120,300};
    private final SharedPreferences prefs;
    String origin="";
    String host="";
    String port="8123";
    boolean tls=false, setupDone=false, dream=false, rotate=true, clean=true;
    volatile boolean windy=true;
    int seconds=30;
    final ArrayList<String> selected=new ArrayList<>();

    Config(Context ctx) {
        prefs=ctx.getSharedPreferences("ha_tv_local_v3",Context.MODE_PRIVATE);
        String saved=prefs.getString("origin","");
        if (OriginPolicy.origin(saved)!=null) origin=OriginPolicy.origin(saved);
        host=prefs.getString("host","");
        port=prefs.getString("port","8123");
        tls=prefs.getBoolean("tls",false);
        setupDone=prefs.getBoolean("setupDone",false);
        dream=prefs.getBoolean("dream",false);
        windy=prefs.getBoolean("windy",true);
        rotate=prefs.getBoolean("rotate",true);
        clean=prefs.getBoolean("clean",true);
        int n=prefs.getInt("seconds",30);
        for (int value:INTERVALS) if (value==n) seconds=n;
        readSelection(prefs.getString("paths","[]"));
        // If the original debug app can be updated with the same signing key,
        // migrate the old per-origin playlist after the user enters the server.
    }
    private void readSelection(String raw) {
        try {
            JSONArray a=new JSONArray(raw);
            for(int i=0;i<Math.min(500,a.length());i++){
                String path=a.optString(i);
                if(OriginPolicy.PANEL.matcher(path).matches()&&!selected.contains(path)) selected.add(path);
            }
        } catch(Exception ignored){}
    }
    void setServer(Context ctx,String newOrigin,String newHost,String newPort,boolean https) {
        boolean changed=!origin.equals(newOrigin);
        origin=newOrigin; host=newHost; port=newPort; tls=https;
        if(changed) {
            selected.clear(); setupDone=false; dream=false;
            try {
                String old=ctx.getSharedPreferences("ha_tv_playlists",Context.MODE_PRIVATE).getString(origin,null);
                if(old!=null) {
                    JSONObject json=new JSONObject(old);
                    readSelection(json.optJSONArray("paths")==null?"[]":json.optJSONArray("paths").toString());
                    int oldSeconds=json.optInt("interval",30);
                    for(int n:INTERVALS) if(n==oldSeconds) seconds=n;
                    rotate=json.optBoolean("rotate",true);
                    clean=json.optBoolean("hideSidebar",true);
                }
            } catch(Exception ignored){}
        }
        save();
    }
    void save() {
        prefs.edit().putString("origin",origin).putString("host",host).putString("port",port)
          .putBoolean("tls",tls).putBoolean("setupDone",setupDone).putBoolean("dream",dream)
          .putBoolean("windy",windy).putBoolean("rotate",rotate).putBoolean("clean",clean)
          .putInt("seconds",seconds).putString("paths",new JSONArray(selected).toString()).apply();
    }
    void stepInterval(int delta) {
        int idx=0; for(int i=0;i<INTERVALS.length;i++) if(INTERVALS[i]==seconds) idx=i;
        seconds=INTERVALS[(idx+delta+INTERVALS.length)%INTERVALS.length]; save();
    }
}
