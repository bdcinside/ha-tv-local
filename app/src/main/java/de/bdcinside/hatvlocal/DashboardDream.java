package de.bdcinside.hatvlocal;

import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.service.dreams.DreamService;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

/** Android owns the idle trigger and system selection. While dreaming, only playlist controls are interactive. */
public final class DashboardDream extends DreamService {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private FrameLayout root;
    private TextView message;
    private PlaybackControls controls;
    private DashboardSession session;
    private boolean running,displayed;
    @Override public void onAttachedToWindow(){
        super.onAttachedToWindow();
        setInteractive(true);
        setFullscreen(true);
        setScreenBright(false);
        root=new FrameLayout(this);root.setBackgroundColor(Color.BLACK);
        message=new TextView(this);message.setGravity(Gravity.CENTER);message.setTextColor(0xffcbd5e1);
        message.setTextSize(20);message.setText("Home Assistant wird geladen …");
        message.setBackgroundColor(Color.BLACK);
        root.addView(message,new FrameLayout.LayoutParams(-1,-1));
        controls=new PlaybackControls(this,()->session);controls.attach(root);
        setContentView(root);
    }
    private void updatePlayback(){
        if(!running||session==null)return;
        boolean available=session.isReady()&&!session.availableSelection().isEmpty()&&session.isPlaying();
        controls.update(true);
        if(available&&session.isDisplayReady()) {
            displayed=true;message.setVisibility(View.GONE);
        }else if(session.isAuthPage()) {
            message.setVisibility(View.VISIBLE);message.setText("HA-Anmeldung erforderlich. HA TV Local öffnen.");
        }else if(session.isReady()&&session.availableSelection().isEmpty()) {
            message.setVisibility(View.VISIBLE);message.setText("Keine ausgewählten Dashboards verfügbar.");
        }
    }
    @Override public void onDreamingStarted(){
        super.onDreamingStarted();
        if(running)return;running=true;displayed=false;
        Config config=new Config(this);
        if(!config.dream||!config.setupDone||config.origin.isEmpty()||config.selected.isEmpty()){
            message.setText("HA TV Local öffnen und den Bildschirmschoner konfigurieren.");
            handler.postDelayed(this::finish,8000);return;
        }
        session=new DashboardSession(this,config,new DashboardSession.Listener(){
            @Override public void catalogChanged(){updatePlayback();}
            @Override public void status(String text){
                if(!running)return;
                message.setVisibility(View.VISIBLE);message.setText(text);updatePlayback();
            }
            @Override public void fatal(){
                session=null;
                if(running){controls.setVisibility(View.GONE);message.setVisibility(View.VISIBLE);message.setText("Anzeige beendet.");handler.postDelayed(DashboardDream.this::finish,3000);}
            }
        });
        root.addView(session.view,0,new FrameLayout.LayoutParams(-1,-1));
        // Screensaver remains display-only: arrows/OK and buttons affect only the playlist.
        session.view.setFocusable(false);session.view.setFocusableInTouchMode(false);
        session.view.setOnTouchListener((v,e)->true);
        session.start();
        handler.postDelayed(()->{if(running&&!displayed)finish();},45000);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        final int code=event.getKeyCode();
        boolean back=code==KeyEvent.KEYCODE_BACK||code==KeyEvent.KEYCODE_ESCAPE;
        if(back){
            if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)finish();
            return true;
        }
        if(PlaybackControls.handleKey(event,session))return true;
        if(code==KeyEvent.KEYCODE_DPAD_UP||code==KeyEvent.KEYCODE_DPAD_DOWN)return true;
        // Home, power and volume remain Android system controls.
        return super.dispatchKeyEvent(event);
    }
    @Override public void onDreamingStopped(){
        stop();super.onDreamingStopped();
    }
    @Override public void onDetachedFromWindow(){
        stop();super.onDetachedFromWindow();
    }
    private void stop(){
        running=false;handler.removeCallbacksAndMessages(null);
        if(session!=null){session.close();session=null;}
    }
}
