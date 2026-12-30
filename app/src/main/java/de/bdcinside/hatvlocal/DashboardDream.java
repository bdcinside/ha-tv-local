package de.bdcinside.hatvlocal;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.service.dreams.DreamService;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Android owns the idle trigger and system selection. While dreaming, only playlist controls are interactive. */
public final class DashboardDream extends DreamService {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private FrameLayout root;
    private TextView message,previous,pause,next;
    private LinearLayout controls;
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
        controls=new LinearLayout(this);controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER_VERTICAL);controls.setPadding(dp(2),dp(1),dp(2),dp(1));
        GradientDrawable background=new GradientDrawable();background.setColor(0xb0121822);background.setCornerRadius(dp(9));
        controls.setBackground(background);
        previous=control("‹","Vorheriges Dashboard",()->{if(session!=null)session.previous();});
        pause=control("Ⅱ","Rotation pausieren",()->{if(session!=null)session.toggleRotationPause();});
        next=control("›","Nächstes Dashboard",()->{if(session!=null)session.next();});
        FrameLayout.LayoutParams bar=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.RIGHT);
        bar.rightMargin=dp(7);bar.bottomMargin=dp(7);root.addView(controls,bar);
        controls.setVisibility(View.GONE);
        setContentView(root);
    }
    private int dp(float value){return (int)(value*getResources().getDisplayMetrics().density+0.5f);}
    private TextView control(String glyph,String description,Runnable click){
        TextView t=new TextView(this);t.setText(glyph);t.setGravity(Gravity.CENTER);t.setTextColor(0xffeff8fb);
        t.setTextSize(17);t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);t.setContentDescription(description);
        t.setFocusable(false);t.setOnClickListener(v->click.run());
        controls.addView(t,new LinearLayout.LayoutParams(dp(31),dp(29)));return t;
    }
    private void updatePlayback(){
        if(!running||session==null)return;
        boolean available=session.isReady()&&!session.availableSelection().isEmpty()&&session.isPlaying();
        controls.setVisibility(available?View.VISIBLE:View.GONE);
        boolean multiple=available&&session.availableSelection().size()>1;
        previous.setEnabled(multiple);next.setEnabled(multiple);
        previous.setAlpha(multiple?1f:0.38f);next.setAlpha(multiple?1f:0.38f);
        boolean canPause=session.canPauseRotation();boolean paused=session.isRotationPaused();
        pause.setEnabled(canPause);pause.setText(paused?"▶":"Ⅱ");
        pause.setContentDescription(paused?"Rotation fortsetzen":"Rotation pausieren");
        pause.setTextColor(paused?0xff67e8f9:0xffeff8fb);pause.setAlpha(canPause?1f:0.38f);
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
        boolean left=code==KeyEvent.KEYCODE_DPAD_LEFT||code==KeyEvent.KEYCODE_MEDIA_PREVIOUS||code==KeyEvent.KEYCODE_MEDIA_REWIND;
        boolean right=code==KeyEvent.KEYCODE_DPAD_RIGHT||code==KeyEvent.KEYCODE_MEDIA_NEXT||code==KeyEvent.KEYCODE_MEDIA_FAST_FORWARD;
        boolean toggle=code==KeyEvent.KEYCODE_DPAD_CENTER||code==KeyEvent.KEYCODE_ENTER||code==KeyEvent.KEYCODE_NUMPAD_ENTER||code==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
        boolean play=code==KeyEvent.KEYCODE_MEDIA_PLAY,pauseKey=code==KeyEvent.KEYCODE_MEDIA_PAUSE;
        if(back||left||right||toggle||play||pauseKey||code==KeyEvent.KEYCODE_DPAD_UP||code==KeyEvent.KEYCODE_DPAD_DOWN){
            // A held key must not skip several screens or toggle pause twice.
            if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0){
                if(back){finish();return true;}
                if(session!=null){
                    if(left)session.previous();else if(right)session.next();else if(toggle)session.toggleRotationPause();
                    else if(play)session.setRotationPaused(false);else if(pauseKey)session.setRotationPaused(true);
                }
            }
            return true;
        }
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
