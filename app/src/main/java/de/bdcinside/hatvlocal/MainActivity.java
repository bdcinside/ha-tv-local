package de.bdcinside.hatvlocal;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/** D-pad friendly native setup and one settings/playback screen. */
public final class MainActivity extends Activity {
    private static final int BG=0xff101923, SURFACE=0xff1a2936, FG=0xffedf5f7, MUTED=0xffb3c5cf, ACCENT=0xff4dd8e8;
    private enum Mode { SERVER, LOGIN, MENU, PLAY }
    private Mode mode=Mode.SERVER;
    private Config config;
    private FrameLayout root;
    private LinearLayout overlay;
    private ScrollView scroll;
    private DashboardSession session;
    private PlaybackControls playbackControls;
    private String draftHost="",draftPort="8123",status="";
    private boolean draftTls=false,connecting=false,choiceOpen=false;
    private int connectTicket;
    private final LinkedHashMap<String,View> focusViews=new LinkedHashMap<>();

    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        config=new Config(this);
        draftHost=config.host;draftPort=config.port;draftTls=config.tls;
        root=new FrameLayout(this);root.setBackgroundColor(BG);
        playbackControls=new PlaybackControls(this,()->session);playbackControls.attach(root);
        setContentView(root); immersive();
        setDreamComponent(config.dream&&config.setupDone&&!config.origin.isEmpty());
        if(config.origin.isEmpty())showServer();
        else mode=config.setupDone?Mode.MENU:Mode.LOGIN;
    }
    @Override protected void onStart(){
        super.onStart();
        if(mode!=Mode.SERVER&&session==null&&!config.origin.isEmpty()){
            Mode desired=mode;
            openSession();
            if(desired==Mode.MENU)renderMenu();
            else if(desired==Mode.PLAY)session.start();
        }
    }
    @Override protected void onResume(){
        super.onResume();
        // Read again after the user returns from the system screensaver settings.
        if(mode==Mode.MENU&&session!=null)renderMenu();
    }
    @Override protected void onStop(){
        super.onStop();
        // A background activity must not leave a second dashboard running beside a system dream.
        stopSession();
    }
    @Override protected void onDestroy(){
        connectTicket++;stopSession();super.onDestroy();
    }
    @Override public void onWindowFocusChanged(boolean hasFocus){super.onWindowFocusChanged(hasFocus);if(hasFocus)immersive();}
    @SuppressWarnings("deprecation") private void immersive(){
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_STABLE|
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }
    private int dp(float x){return (int)(x*getResources().getDisplayMetrics().density+0.5f);}
    private static GradientDrawable bg(int color,int border,int radius,int stroke){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);
        if(stroke>0)d.setStroke(stroke,border);return d;
    }
    private Button button(String text,String tag,Runnable action,boolean enabled){
        Button b=new Button(this);
        b.setText(text);b.setTextSize(15);b.setTextColor(enabled?FG:MUTED);b.setAllCaps(false);
        b.setFocusable(true);b.setEnabled(enabled);b.setTag(tag);b.setMinHeight(dp(42));
        b.setMinimumHeight(dp(42));b.setPadding(dp(13),dp(6),dp(13),dp(6));
        StateListDrawable s=new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused},bg(0xff204554,ACCENT,dp(9),dp(2)));
        s.addState(new int[]{android.R.attr.state_pressed},bg(0xff2b5261,ACCENT,dp(9),dp(2)));
        s.addState(new int[]{},bg(SURFACE,0xff344653,dp(9),dp(1)));
        b.setBackground(s);
        b.setOnClickListener(v->action.run());focusViews.put(tag,b);
        return b;
    }
    private CheckBox checkbox(String label,String tag,boolean value,boolean enabled,java.util.function.Consumer<Boolean> action){
        CheckBox b=new CheckBox(this);
        b.setText(label);b.setTextColor(FG);b.setTextSize(14);b.setButtonTintList(ColorStateList.valueOf(ACCENT));
        b.setChecked(value);b.setEnabled(enabled);b.setTag(tag);b.setMinHeight(dp(42));b.setFocusable(true);
        StateListDrawable s=new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused},bg(0xff204554,ACCENT,dp(8),dp(2)));
        s.addState(new int[]{},bg(Color.TRANSPARENT,Color.TRANSPARENT,dp(8),0));b.setBackground(s);
        b.setOnCheckedChangeListener((v,checked)->action.accept(checked));focusViews.put(tag,b);
        return b;
    }
    private LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private TextView text(String msg,int sp,int color,boolean bold){
        TextView t=new TextView(this);t.setText(msg);t.setTextSize(sp);t.setTextColor(color);
        if(bold)t.setTypeface(null,Typeface.BOLD);return t;
    }
    private void add(LinearLayout l,View v,int width,int height,float weight,int gap){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(width,height,weight);
        if(l.getOrientation()==LinearLayout.HORIZONTAL)lp.setMarginEnd(dp(gap));else lp.bottomMargin=dp(gap);
        l.addView(v,lp);
    }
    private void clearOverlay(){
        if(overlay!=null){root.removeView(overlay);overlay=null;}scroll=null;focusViews.clear();
    }
    private LinearLayout newOverlay(){
        playbackControls.update(false);clearOverlay();overlay=col();overlay.setBackgroundColor(BG);overlay.setPadding(dp(24),dp(16),dp(24),dp(16));
        overlay.setFocusable(false);
        root.addView(overlay,new FrameLayout.LayoutParams(-1,-1));return overlay;
    }
    private void focus(String tag){
        View v=focusViews.get(tag);
        if(v!=null&&v.isEnabled())v.post(()->{if(v.isAttachedToWindow())v.requestFocus();});
    }
    private String focusedTag(){
        View v=root.findFocus();return v!=null&&v.getTag() instanceof String?(String)v.getTag():null;
    }
    private void stopSession(){
        if(session!=null){session.close();session=null;}
        if(playbackControls!=null)playbackControls.update(false);
    }
    private void openSession(){
        stopSession();
        session=new DashboardSession(this,config,new DashboardSession.Listener(){
            @Override public void catalogChanged(){
                if(isFinishing()||session==null)return;
                if(session.isAuthPage()&&!session.isReady()){
                    if(mode==Mode.MENU||mode==Mode.PLAY){mode=Mode.LOGIN;playbackControls.update(false);clearOverlay();}
                    return;
                }
                if(mode==Mode.LOGIN&&session.isReady()){
                    showMenu();
                    if(!config.setupDone)chooseDream();
                } else if(mode==Mode.MENU)renderMenu();
                else if(mode==Mode.PLAY)playbackControls.update(true);
            }
            @Override public void status(String message){
                status=message;
                if(mode==Mode.MENU&&session!=null)renderMenu();
                else if((mode==Mode.LOGIN&&message.contains("nicht erreichbar"))||(mode==Mode.PLAY&&(message.contains("nicht erreichbar")||message.contains("nicht vollständig"))))Toast.makeText(MainActivity.this,message,Toast.LENGTH_LONG).show();
            }
            @Override public void fatal(){
                session=null;mode=Mode.MENU;status="WebView beendet. Aktualisieren stellt die Verbindung wieder her.";renderMenu();
            }
        });
        root.addView(session.view,0,new FrameLayout.LayoutParams(-1,-1));
        if(mode==Mode.LOGIN||mode==Mode.PLAY){clearOverlay();session.view.requestFocus();}
    }
    private void showServer(){
        connectTicket++;connecting=false;stopSession();mode=Mode.SERVER;
        LinearLayout screen=newOverlay();
        screen.setGravity(Gravity.CENTER_VERTICAL);
        add(screen,text("Home Assistant",28,FG,true),-1,-2,0,12);
        add(screen,text("Lokale IP-Adresse oder Hostname. Der Dashboard-Pfad wird nach der Anmeldung erkannt.",15,MUTED,false),-1,-2,0,16);
        LinearLayout fields=row();
        add(fields,button(draftHost.isEmpty()?"IP-Adresse / Hostname eingeben":draftHost,"host",()->editField(true),!connecting),0,dp(54),3,10);
        add(fields,button("Port: "+draftPort,"port",()->editField(false),!connecting),0,dp(54),1,0);
        add(screen,fields,-1,-2,0,10);
        add(screen,checkbox("HTTPS (gültiges Zertifikat)","tls",draftTls,!connecting,v->draftTls=v),-2,-2,0,10);
        if(!status.isEmpty())add(screen,text(status,14,MUTED,false),-1,-2,0,10);
        LinearLayout actions=row();
        if(!config.origin.isEmpty())add(actions,button("Zurück zu Einstellungen","cancel",()->{mode=Mode.MENU;openSession();renderMenu();},!connecting),-2,-2,0,8);
        add(actions,button(connecting?"Verbinden …":"Verbinden","connect",this::connect,!connecting),-2,-2,0,0);
        add(screen,actions,-1,-2,0,0);focus(draftHost.isEmpty()?"host":"connect");
    }
    private void editField(boolean hostField){
        EditText input=new EditText(this);
        input.setSingleLine(true);input.setText(hostField?draftHost:draftPort);
        input.setInputType(hostField?InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI:InputType.TYPE_CLASS_NUMBER);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);input.setSelectAllOnFocus(false);input.setSelection(input.length());
        FrameLayout wrap=new FrameLayout(this);wrap.setPadding(dp(20),dp(8),dp(20),0);wrap.addView(input,new FrameLayout.LayoutParams(-1,-2));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(hostField?"Lokale IP oder Hostname":"Port").setView(wrap)
            .setPositiveButton("Fertig",(d,w)->{}).create();
        dialog.setOnDismissListener(d->{
            if(hostField)draftHost=input.getText().toString().trim();else draftPort=input.getText().toString().trim();
            status="";showServer();focus(OriginPolicy.candidate(draftHost,draftPort,draftTls)!=null?"connect":hostField?"host":"port");
        });
        input.setOnEditorActionListener((v,action,event)->{
            if(action==EditorInfo.IME_ACTION_DONE||(event!=null&&event.getKeyCode()==KeyEvent.KEYCODE_ENTER&&event.getAction()==KeyEvent.ACTION_UP)){
                ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(input.getWindowToken(),0);
                dialog.dismiss();return true;
            }return false;
        });
        dialog.show();input.requestFocus();
        if(dialog.getWindow()!=null)dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        input.post(()->((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(input,InputMethodManager.SHOW_IMPLICIT));
    }
    private void connect(){
        String candidate=OriginPolicy.candidate(draftHost,draftPort,draftTls);
        if(candidate==null){status="Bitte eine private IPv4-Adresse oder einen lokalen Hostnamen und gültigen Port eingeben.";showServer();return;}
        showServer();connecting=true;status="Serveradresse wird geprüft …";renderServerConnecting();
        final int ticket=++connectTicket;
        final String h=draftHost,p=draftPort;final boolean tls=draftTls;
        new Thread(()->{
            String resolved=OriginPolicy.resolve(candidate);
            runOnUiThread(()->{
                if(isFinishing()||ticket!=connectTicket)return;
                connecting=false;
                if(resolved==null){status="Kein privater IPv4-Server gefunden.";showServer();return;}
                config.setServer(this,resolved,h,p,tls);
                setDreamComponent(config.dream&&config.setupDone);
                status="";mode=Mode.LOGIN;openSession();
            });
        },"local-server-resolver").start();
    }
    // Preserve the draft during the asynchronous resolution without rebuilding editable fields.
    private void renderServerConnecting(){
        for(View v:focusViews.values())v.setEnabled(false);
        add(overlay,text(status,14,MUTED,false),-1,-2,0,0);
    }
    private void chooseDream(){
        if(choiceOpen||isFinishing())return;
        choiceOpen=true;
        new AlertDialog.Builder(this).setTitle("Bildschirmschoner")
            .setMessage("Soll HA TV Local als Android-TV-Bildschirmschoner zur Auswahl stehen? Das System bestimmt, wann er startet.")
            .setPositiveButton("Ja",(d,w)->finishChoice(true))
            .setNegativeButton("Nein",(d,w)->finishChoice(false))
            .setCancelable(false).setOnDismissListener(d->choiceOpen=false).show();
    }
    private void finishChoice(boolean enable){
        config.setupDone=true;config.dream=enable;config.save();setDreamComponent(enable);renderMenu();
    }
    private void setDreamComponent(boolean enabled){
        try{
            getPackageManager().setComponentEnabledSetting(new ComponentName(this,DashboardDream.class),
              enabled?PackageManager.COMPONENT_ENABLED_STATE_ENABLED:PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
              PackageManager.DONT_KILL_APP);
        }catch(RuntimeException e){Toast.makeText(this,"Bildschirmschoner konnte nicht registriert werden.",Toast.LENGTH_LONG).show();}
    }
    private String dreamStartLabel(){
        // Android TV normally uses this screen timeout for the idle-to-dream trigger.
        // Read only: writing it requires special system-settings access, which we do not request.
        try{
            long millis=Settings.System.getLong(getContentResolver(),Settings.System.SCREEN_OFF_TIMEOUT,-1L);
            if(millis>0&&millis<86400000L){
                long seconds=millis/1000L;
                return "Start: "+(seconds>=60&&seconds%60==0?seconds/60+" min":Math.max(1,seconds)+" s");
            }
        }catch(RuntimeException ignored){}
        return "System auswählen";
    }
    private void systemDreamSettings(){
        try{startActivity(new Intent(Settings.ACTION_DREAM_SETTINGS));}
        catch(Exception e){
            try{startActivity(new Intent(Settings.ACTION_DISPLAY_SETTINGS));}
            catch(Exception ignored){Toast.makeText(this,"Bitte Android-TV-Einstellungen → Bildschirmschoner öffnen.",Toast.LENGTH_LONG).show();}
        }
    }
    private void showMenu(){
        mode=Mode.MENU;if(session!=null)session.pause();renderMenu();
    }
    private void renderMenu(){
        if(mode!=Mode.MENU||isFinishing())return;
        String oldFocus=focusedTag();
        int oldScroll=scroll==null?0:scroll.getScrollY();
        LinearLayout screen=newOverlay();
        boolean ready=session!=null&&session.isReady();
        boolean hasActive=ready&&!session.availableSelection().isEmpty();
        LinearLayout heading=row();
        add(heading,text("HA TV Local",24,FG,true),0,-2,1,6);
        add(heading,button("Aktualisieren","refresh",()->{
            if(session==null)openSession();else session.refresh();
        },true),-2,-2,0,6);
        add(heading,button("Server ändern","server",()->{status="";showServer();},true),-2,-2,0,0);
        add(screen,heading,-1,-2,0,6);

        LinearLayout options=row();
        add(options,checkbox("Rotation","rotation",config.rotate,true,v->{config.rotate=v;config.save();}),-2,-2,0,5);
        add(options,button("−","minus",()->{config.stepInterval(-1);renderMenu();},true),-2,-2,0,4);
        add(options,text(config.seconds+" s",16,FG,true),-2,-2,0,4);
        add(options,button("+","plus",()->{config.stepInterval(1);renderMenu();},true),-2,-2,0,12);
        add(options,checkbox("Nur Dashboard","clean",config.clean,true,v->{config.clean=v;config.save();if(session!=null)session.applyLayout();}),-2,-2,0,0);
        add(screen,options,-1,-2,0,2);

        LinearLayout dreams=row();
        add(dreams,checkbox("Bildschirmschoner","dream",config.dream,true,v->{
            config.dream=v;config.setupDone=true;config.save();setDreamComponent(v);renderMenu();
        }),-2,-2,0,6);
        add(dreams,button(dreamStartLabel(),"dreamSystem",this::systemDreamSettings,config.dream),-2,-2,0,8);
        add(dreams,checkbox("Windy erlauben","windy",config.windy,true,v->{
            config.windy=v;config.save();
            status=v?"Windy: HTTPS-Ressourcen erlaubt; ggf. Aktualisieren.":"Windy gesperrt; Aktualisieren entfernt bereits geladene Inhalte.";
            if(session!=null)session.refresh();else renderMenu();
        }),-2,-2,0,0);
        add(screen,dreams,-1,-2,0,4);

        String info=ready?session.catalog().size()+" verfügbar · "+session.availableSelection().size()+" ausgewählt · Reihenfolge von oben nach unten":
            (status.isEmpty()?"Warte auf Home Assistant …":status);
        add(screen,text(info,14,MUTED,false),-1,-2,0,4);

        scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setVerticalScrollBarEnabled(true);
        LinearLayout list=col();scroll.addView(list,new ScrollView.LayoutParams(-1,-2));
        LinkedHashMap<String,String> titles=new LinkedHashMap<>();
        if(session!=null)for(DashboardSession.Panel p:session.catalog())titles.put(p.path,p.title);
        ArrayList<String> order=new ArrayList<>(config.selected);
        for(String p:titles.keySet())if(!order.contains(p))order.add(p);
        for(String path:order){
            int index=config.selected.indexOf(path);
            boolean available=titles.containsKey(path);
            String label=(index>=0?(index+1)+". ":"")+titles.getOrDefault(path,path.substring(1))+
                (!available?" (nicht verfügbar)":"");
            LinearLayout item=row();
            add(item,checkbox(label,"pick:"+path,index>=0,available||index>=0,checked->{
                if(checked&&!config.selected.contains(path))config.selected.add(path);
                if(!checked)config.selected.remove(path);
                config.save();renderMenu();
            }),0,-2,1,8);
            add(item,button("↑","up:"+path,()->move(path,-1),index>0),-2,-2,0,4);
            add(item,button("↓","down:"+path,()->move(path,1),index>=0&&index<config.selected.size()-1),-2,-2,0,4);
            add(item,button("Anzeigen","show:"+path,()->playOne(path),ready&&available),-2,-2,0,0);
            add(list,item,-1,-2,0,2);
        }
        if(order.isEmpty()&&ready)add(list,text("Keine Lovelace-Dashboards für dieses HA-Konto.",15,MUTED,false),-1,-2,0,0);
        add(screen,scroll,-1,0,1,6);
        LinearLayout footer=row();
        add(footer,text("Diese Playlist gilt für App und Bildschirmschoner.",13,MUTED,false),0,-2,1,8);
        add(footer,button("Abspielen","play",this::play,hasActive),-2,-2,0,0);
        add(screen,footer,-1,-2,0,0);
        final ScrollView sc=scroll;sc.post(()->sc.scrollTo(0,oldScroll));
        focus(oldFocus!=null&&focusViews.containsKey(oldFocus)&&focusViews.get(oldFocus).isEnabled()?oldFocus:hasActive?"play":"refresh");
    }
    private void move(String path,int dir){
        int i=config.selected.indexOf(path),j=i+dir;
        if(i>=0&&j>=0&&j<config.selected.size()){
            java.util.Collections.swap(config.selected,i,j);config.save();renderMenu();
        }
    }
    private void play(){
        if(session==null||!session.isReady()||session.availableSelection().isEmpty())return;
        mode=Mode.PLAY;clearOverlay();session.view.requestFocus();session.start();playbackControls.update(true);
    }
    private void playOne(String path){
        if(session==null||!session.isReady()||!session.hasPanel(path))return;
        mode=Mode.PLAY;clearOverlay();session.view.requestFocus();session.showOnce(path);playbackControls.update(true);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        if(mode==Mode.PLAY){
            if(PlaybackControls.handleKey(event,session))return true;
            if(event.getKeyCode()==KeyEvent.KEYCODE_MENU){
                if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)showMenu();
                return true;
            }
            if(event.getAction()==KeyEvent.ACTION_DOWN&&session!=null)session.interaction();
        }
        return super.dispatchKeyEvent(event);
    }
    @SuppressWarnings("deprecation") @Override public void onBackPressed(){
        if(mode==Mode.PLAY){showMenu();return;}
        if(mode==Mode.LOGIN){status="";showServer();return;}
        if(mode==Mode.SERVER&&connecting){showServer();return;}
        finish();
    }
}
