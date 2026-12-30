package de.bdcinside.hatvlocal;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.function.Supplier;

/** The same temporary playlist controls in both normal playback and the system dream. */
final class PlaybackControls extends LinearLayout {
    private final Supplier<DashboardSession> currentSession;
    private final TextView previous,pause,next;

    PlaybackControls(Context context,Supplier<DashboardSession> currentSession){
        super(context);
        this.currentSession=currentSession;
        setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(2),dp(1),dp(2),dp(1));
        GradientDrawable background=new GradientDrawable();background.setColor(0xb0121822);background.setCornerRadius(dp(9));
        setBackground(background);
        previous=control("‹","Vorheriges Dashboard",()->{DashboardSession s=currentSession.get();if(s!=null)s.previous();});
        pause=control("Ⅱ","Rotation pausieren",()->{DashboardSession s=currentSession.get();if(s!=null)s.toggleRotationPause();});
        next=control("›","Nächstes Dashboard",()->{DashboardSession s=currentSession.get();if(s!=null)s.next();});
        setVisibility(View.GONE);
    }
    private int dp(float value){return (int)(value*getResources().getDisplayMetrics().density+0.5f);}
    private TextView control(String glyph,String description,Runnable click){
        TextView t=new TextView(getContext());t.setText(glyph);t.setGravity(Gravity.CENTER);t.setTextColor(0xffeff8fb);
        t.setTextSize(17);t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);t.setContentDescription(description);
        t.setFocusable(false);t.setOnClickListener(v->click.run());
        addView(t,new LinearLayout.LayoutParams(dp(31),dp(29)));return t;
    }
    void attach(FrameLayout root){
        FrameLayout.LayoutParams bar=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.RIGHT);
        bar.rightMargin=dp(7);bar.bottomMargin=dp(7);root.addView(this,bar);
    }
    void update(boolean playingMode){
        DashboardSession s=currentSession.get();
        boolean available=playingMode&&s!=null&&s.isReady()&&!s.availableSelection().isEmpty()&&s.isPlaying();
        setVisibility(available?View.VISIBLE:View.GONE);
        if(!available)return;
        boolean multiple=s.availableSelection().size()>1;
        previous.setEnabled(multiple);next.setEnabled(multiple);
        previous.setAlpha(multiple?1f:0.38f);next.setAlpha(multiple?1f:0.38f);
        boolean canPause=s.canPauseRotation(),paused=s.isRotationPaused();
        pause.setEnabled(canPause);pause.setText(paused?"▶":"Ⅱ");
        pause.setContentDescription(paused?"Rotation fortsetzen":"Rotation pausieren");
        pause.setTextColor(paused?0xff67e8f9:0xffeff8fb);pause.setAlpha(canPause?1f:0.38f);
    }

    /** Consume both DOWN and UP, but execute only the first DOWN of each press. */
    static boolean handleKey(KeyEvent event,DashboardSession session){
        int code=event.getKeyCode();
        boolean left=code==KeyEvent.KEYCODE_DPAD_LEFT||code==KeyEvent.KEYCODE_MEDIA_PREVIOUS||code==KeyEvent.KEYCODE_MEDIA_REWIND;
        boolean right=code==KeyEvent.KEYCODE_DPAD_RIGHT||code==KeyEvent.KEYCODE_MEDIA_NEXT||code==KeyEvent.KEYCODE_MEDIA_FAST_FORWARD;
        boolean toggle=code==KeyEvent.KEYCODE_DPAD_CENTER||code==KeyEvent.KEYCODE_ENTER||code==KeyEvent.KEYCODE_NUMPAD_ENTER||code==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
        boolean play=code==KeyEvent.KEYCODE_MEDIA_PLAY,pauseKey=code==KeyEvent.KEYCODE_MEDIA_PAUSE;
        if(!left&&!right&&!toggle&&!play&&!pauseKey)return false;
        if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0&&session!=null){
            if(left)session.previous();else if(right)session.next();else if(toggle)session.toggleRotationPause();
            else if(play)session.setRotationPaused(false);else session.setRotationPaused(true);
        }
        return true;
    }
}
