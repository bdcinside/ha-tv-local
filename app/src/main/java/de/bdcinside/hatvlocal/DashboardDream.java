package de.bdcinside.hatvlocal;

import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.service.dreams.DreamService;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * An actual system DreamService, not a foreground service, overlay or idle timer.
 * Android owns the idle trigger, system selection, preview and exit on user input.
 */
public final class DashboardDream extends DreamService {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private FrameLayout root;
    private TextView message;
    private DashboardSession session;
    private boolean running;
    @Override public void onAttachedToWindow(){
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        setScreenBright(false);
        root=new FrameLayout(this);root.setBackgroundColor(Color.BLACK);
        message=new TextView(this);message.setGravity(Gravity.CENTER);message.setTextColor(0xffcbd5e1);
        message.setTextSize(20);message.setText("Home Assistant wird geladen …");
        message.setBackgroundColor(Color.BLACK);
        root.addView(message,new FrameLayout.LayoutParams(-1,-1));
        setContentView(root);
    }
    @Override public void onDreamingStarted(){
        super.onDreamingStarted();
        if(running)return;running=true;
        Config config=new Config(this);
        if(!config.dream||!config.setupDone||config.origin.isEmpty()||config.selected.isEmpty()){
            message.setText("HA TV Local öffnen und den Bildschirmschoner konfigurieren.");
            handler.postDelayed(this::finish,8000);return;
        }
        session=new DashboardSession(this,config,new DashboardSession.Listener(){
            @Override public void catalogChanged(){
                if(!running||session==null)return;
                if(session.isReady()&&!session.availableSelection().isEmpty()){
                    message.setVisibility(android.view.View.GONE);
                }else if(session.isAuthPage()){
                    message.setVisibility(android.view.View.VISIBLE);
                    message.setText("HA-Anmeldung erforderlich. HA TV Local öffnen.");
                }else if(session.isReady()){
                    message.setVisibility(android.view.View.VISIBLE);
                    message.setText("Keine ausgewählten Dashboards verfügbar.");
                }
            }
            @Override public void status(String text){
                if(!running)return;
                message.setVisibility(android.view.View.VISIBLE);message.setText(text);
            }
            @Override public void fatal(){
                session=null;
                if(running){message.setVisibility(android.view.View.VISIBLE);message.setText("Anzeige beendet.");handler.postDelayed(DashboardDream.this::finish,3000);}
            }
        });
        root.addView(session.view,0,new FrameLayout.LayoutParams(-1,-1));
        // Never show a login form in a noninteractive screensaver.
        session.start();
        handler.postDelayed(()->{if(running&&(session==null||!session.isReady()||session.availableSelection().isEmpty()))finish();},45000);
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
