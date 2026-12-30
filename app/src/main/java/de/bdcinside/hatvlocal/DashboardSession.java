package de.bdcinside.hatvlocal;

import android.content.Context;
import android.graphics.Color;
import android.net.http.SslError;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ServiceWorkerClient;
import android.webkit.ServiceWorkerController;
import android.webkit.SslErrorHandler;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.os.Message;
import android.net.Uri;
import android.webkit.ValueCallback;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.json.JSONArray;
import org.json.JSONObject;

/** Single WebView renderer and playlist engine used by both Activity and DreamService. */
final class DashboardSession {
    static final class Panel {
        final String path,title;
        Panel(String p,String t){path=p; title=t;}
        @Override public boolean equals(Object other) {
            return other instanceof Panel p && path.equals(p.path) && title.equals(p.title);
        }
        @Override public int hashCode(){return Objects.hash(path,title);}
    }
    interface Listener {
        void catalogChanged();
        void status(String message);
        void fatal();
    }
    final WebView view;
    private final Config config;
    private final String origin;
    private final Listener listener;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final String discover, navigate, check, layout;
    private final Runnable pollTask=this::poll;
    private final Runnable rotateTask=this::rotate;
    private final Runnable renderTask=this::waitForLayout;
    private final PlaylistControl playback=new PlaylistControl();
    private boolean closed, loading=true, ready, playing, switching, pollBusy, startPending;
    private boolean displayReady=true, renderBusy;
    private int generation, serial, renderSerial;
    private long renderStarted;
    private String renderTarget="";
    private String current="";
    private List<Panel> catalog=Collections.emptyList();

    DashboardSession(Context context,Config config,Listener listener) {
        this.config=config; this.origin=config.origin; this.listener=listener;
        discover=asset(context,"discover.js"); navigate=asset(context,"navigate.js");
        check=asset(context,"check.js"); layout=asset(context,"layout.js");
        view=new WebView(context);
        view.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT));
        view.setBackgroundColor(Color.BLACK);
        view.setFocusableInTouchMode(true);
        view.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
        WebView.setWebContentsDebuggingEnabled(false);
        WebSettings settings=view.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setGeolocationEnabled(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setSaveFormData(false);
        settings.setSupportZoom(false);
        if (Build.VERSION.SDK_INT>=26) try {settings.setSafeBrowsingEnabled(false);} catch(Throwable ignored){}
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(view,false);
        view.setWebChromeClient(new WebChromeClient(){
            @Override public void onPermissionRequest(PermissionRequest request){request.deny();}
            @Override public void onGeolocationPermissionsShowPrompt(String origin,GeolocationPermissions.Callback callback){callback.invoke(origin,false,false);}
            @Override public boolean onCreateWindow(WebView view,boolean isDialog,boolean isUserGesture,Message resultMsg){return false;}
            @Override public boolean onShowFileChooser(WebView w,ValueCallback<Uri[]> cb,FileChooserParams params){cb.onReceiveValue(null);return true;}
        });
        view.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){
                return !OriginPolicy.navigation(origin,r.getUrl().toString(),r.isForMainFrame(),config.windy);
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView w,WebResourceRequest r){
                return OriginPolicy.request(origin,r.getUrl().toString(),r.isForMainFrame(),config.windy,r.getMethod())?null:blocked();
            }
            @Override public void onReceivedSslError(WebView w,SslErrorHandler h,SslError error){h.cancel();}
            @Override public void onPageStarted(WebView w,String url,android.graphics.Bitmap icon){
                if(closed)return;
                if(!OriginPolicy.sameOrigin(origin,url)){w.stopLoading();return;}
                generation++; serial++; switching=false;loading=true;pollBusy=false;
                current=OriginPolicy.panel(url);
                if(playing) {
                    // A router fallback uses the same masked transition as an SPA route.
                    // Login is allowed to be shown only by MainActivity (Dream has an opaque message).
                    if("/auth".equals(current))cancelDisplay();
                    else if(!renderTarget.isEmpty())prepareDisplay(renderTarget);
                    else if(!startPending&&hasPanel(current))prepareDisplay(current);
                    else if(startPending)prepareDisplay("");
                    else cancelDisplay();
                }
                setReady(false);
                handler.removeCallbacks(rotateTask);
                listener.status("Home Assistant wird geladen …");
            }
            @Override public void onPageCommitVisible(WebView w,String url){
                if(!closed&&OriginPolicy.sameOrigin(origin,url))applyLayout();
            }
            @Override public void onPageFinished(WebView w,String url){
                if(closed||!OriginPolicy.sameOrigin(origin,url))return;
                loading=false;current=OriginPolicy.panel(url);
                CookieManager.getInstance().flush();
                if(isAuthPage()){cancelDisplay();listener.status("Bitte in Home Assistant anmelden.");listener.catalogChanged();}
                applyLayout();kickPoll();
            }
            @Override public void doUpdateVisitedHistory(WebView w,String url,boolean reload){
                if(!closed&&OriginPolicy.sameOrigin(origin,url)){
                    String p=OriginPolicy.panel(url);
                    if(!p.equals(current)){current=p;listener.catalogChanged();}
                }
            }
            @Override public void onReceivedError(WebView w,WebResourceRequest req,WebResourceError error){
                if(!closed&&req.isForMainFrame()){
                    loading=false;setReady(false);
                    listener.status("HA nicht erreichbar. Verbindung oder Serveradresse prüfen.");
                }
            }
            @Override public boolean onRenderProcessGone(WebView w,RenderProcessGoneDetail detail){
                if(Build.VERSION.SDK_INT<26)return false;
                close();
                listener.fatal();
                return true;
            }
        });
        // Service worker callbacks are process-wide; only the current URL policy is installed.
        // This is not a network firewall: browser redirects, WS and the provider need independent tests.
        try {
            ServiceWorkerController.getInstance().setServiceWorkerClient(new ServiceWorkerClient(){
                @Override public WebResourceResponse shouldInterceptRequest(WebResourceRequest r){
                    return OriginPolicy.request(origin,r.getUrl().toString(),r.isForMainFrame(),config.windy,r.getMethod())?null:blocked();
                }
            });
        } catch(Throwable ignored){}
        if(OriginPolicy.origin(origin)!=null)view.loadUrl(origin+"/");
        handler.postDelayed(pollTask,1000);
    }
    private static String asset(Context c,String name){
        try(InputStream in=c.getAssets().open(name)){
            java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
            byte[] buf=new byte[4096];int n;
            while((n=in.read(buf))!=-1)out.write(buf,0,n);
            return new String(out.toByteArray(),StandardCharsets.UTF_8);
        }catch(Exception e){throw new IllegalStateException("Missing local renderer script: "+name,e);}
    }
    private static WebResourceResponse blocked(){
        return new WebResourceResponse("text/plain","UTF-8",403,"Blocked by HA TV Local",Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));
    }
    boolean isAuthPage(){String u=view.getUrl(); return OriginPolicy.sameOrigin(origin,u)&&"/auth".equals(OriginPolicy.panel(u));}
    boolean isReady(){return ready;}
    boolean isPlaying(){return playing;}
    boolean isDisplayReady(){return displayReady;}
    boolean isRotationPaused(){return playback.isPaused();}
    boolean canPauseRotation(){return playing&&config.rotate&&availableSelection().size()>1;}
    String current(){return current;}
    List<Panel> catalog(){return new ArrayList<>(catalog);}
    List<String> availableSelection(){
        ArrayList<String> active=new ArrayList<>();
        for(String p:config.selected)if(hasPanel(p))active.add(p);
        return active;
    }
    boolean hasPanel(String path){for(Panel p:catalog)if(p.path.equals(path))return true;return false;}
    private void setReady(boolean value){
        if(ready!=value){ready=value;listener.catalogChanged();}
    }
    private void kickPoll(){handler.removeCallbacks(pollTask);if(!closed)handler.post(pollTask);}
    private boolean samePage(){return !closed&&OriginPolicy.sameOrigin(origin,view.getUrl());}
    private void poll(){
        if(closed)return;
        handler.postDelayed(pollTask,2000);
        if(loading||pollBusy||!samePage())return;
        pollBusy=true;
        final int g=generation;
        view.evaluateJavascript(discover,result->{
            if(closed||g!=generation)return;
            pollBusy=false;
            List<Panel> next=parse(result);
            if(next==null){setReady(false);return;}
            boolean changed=!catalog.equals(next);
            catalog=next;
            String detected=OriginPolicy.panel(view.getUrl());
            if(!detected.equals(current)){current=detected;changed=true;}
            boolean wasReady=ready;setReady(true);
            if(changed)listener.catalogChanged();
            // The new menu or Dream may have requested playback before HA finished loading.
            if(startPending && playing){
                startPending=false;
                List<String> active=availableSelection();
                if(!active.isEmpty())show(active.get(0));
                else{playing=false;cancelDisplay();listener.status("Keine ausgewählten Dashboards verfügbar.");listener.catalogChanged();}
            } else if(!wasReady||changed)scheduleRotation();
            applyLayout();
        });
        handler.postDelayed(()->{if(!closed&&g==generation)pollBusy=false;},1800);
    }
    private static List<Panel> parse(String json){
        if(json==null||json.equals("null")||json.length()>200000)return null;
        try{
            JSONArray a=new JSONObject(json).getJSONArray("panels");
            ArrayList<Panel> result=new ArrayList<>();
            for(int i=0;i<Math.min(500,a.length());i++){
                JSONObject p=a.getJSONObject(i);
                String path=p.optString("path"),title=p.optString("title");
                if(!OriginPolicy.PANEL.matcher(path).matches())continue;
                if(title.isEmpty())title=path.substring(1);
                boolean exists=false;for(Panel old:result)if(old.path.equals(path)){exists=true;break;}
                if(!exists)result.add(new Panel(path,title.substring(0,Math.min(title.length(),100))));
            }
            return result;
        }catch(Exception e){return null;}
    }
    void applyLayout(){
        // Install the document-local observer as soon as the WebView can evaluate JavaScript.
        if(samePage())view.evaluateJavascript(layout+"("+config.clean+")",null);
    }
    private void prepareDisplay(String path){
        renderSerial++;renderTarget=path;renderStarted=SystemClock.uptimeMillis();renderBusy=false;
        handler.removeCallbacks(renderTask);handler.removeCallbacks(rotateTask);
        displayReady=false;view.setAlpha(0f);listener.catalogChanged();
        if(!path.isEmpty())handler.post(renderTask);
    }
    private void cancelDisplay(){
        renderSerial++;renderTarget="";renderBusy=false;
        handler.removeCallbacks(renderTask);displayReady=true;view.setAlpha(1f);
    }
    private void waitForLayout(){
        if(closed||!playing||displayReady||renderTarget.isEmpty())return;
        // Wait for correct, measured content. A timeout is a visible error, never a header flash.
        if(SystemClock.uptimeMillis()-renderStarted>20000){
            String target=renderTarget;renderSerial++;renderBusy=false;
            listener.status("Dashboard wird nicht vollständig geladen.");
            // Keep checking a valid selected route in case HA is simply slow to render.
            // Manual next/previous remains available; never reveal an unmeasured dashboard.
            if(!closed&&playing&&samePage()&&hasPanel(target)){
                renderStarted=SystemClock.uptimeMillis();handler.postDelayed(renderTask,1000);
            }
            return;
        }
        handler.postDelayed(renderTask,150);
        if(renderBusy||loading||switching||!ready||!samePage())return;
        final int ticket=renderSerial;
        final String path=renderTarget;
        renderBusy=true;
        view.evaluateJavascript(layout+"("+config.clean+","+JSONObject.quote(path)+")",result->{
            if(closed||ticket!=renderSerial)return;
            renderBusy=false;
            if(!"true".equals(result))return;
            handler.removeCallbacks(renderTask);
            // The visual-state callback confirms the styled DOM can be drawn before revealing it.
            // A bounded fallback avoids a stuck mask on a WebView that suppresses invisible draws.
            view.postVisualStateCallback(ticket,new WebView.VisualStateCallback(){
                @Override public void onComplete(long id){reveal(ticket,path);}
            });
            handler.postDelayed(()->reveal(ticket,path),500);
        });
        handler.postDelayed(()->{if(!closed&&ticket==renderSerial)renderBusy=false;},1000);
    }
    private void reveal(int ticket,String path){
        if(closed||ticket!=renderSerial||displayReady||!playing)return;
        if(loading||switching||!ready||!samePage()||!path.equals(OriginPolicy.panel(view.getUrl()))){
            handler.removeCallbacks(renderTask);handler.postDelayed(renderTask,150);return;
        }
        displayReady=true;renderTarget="";renderBusy=false;view.setAlpha(1f);
        listener.catalogChanged();scheduleRotation();
    }
    void start(){
        playing=true;startPending=true;playback.reset();
        if(!ready){prepareDisplay("");kickPoll();return;}
        List<String> active=availableSelection();
        if(active.isEmpty()){
            playing=false;startPending=false;cancelDisplay();listener.status("Bitte mindestens ein verfügbares Dashboard auswählen.");return;
        }
        startPending=false;show(active.get(0));
    }
    void showOnce(String path){
        if(!ready||!hasPanel(path))return;
        playing=true;startPending=false;playback.reset();show(path);
    }
    void pause(){
        playing=false;startPending=false;playback.reset();handler.removeCallbacks(rotateTask);
        serial++;switching=false;cancelDisplay();
    }
    void toggleRotationPause(){setRotationPaused(!playback.isPaused());}
    void setRotationPaused(boolean value){
        if(!canPauseRotation())return;
        playback.setPaused(value);scheduleRotation();listener.catalogChanged();
    }
    void previous(){step(-1);}
    void next(){step(1);}
    void interaction(){if(playing)scheduleRotation();}
    void configChanged(){
        applyLayout();scheduleRotation();
    }
    void refresh(){
        if(closed)return;
        if(samePage()){
            pause();loading=true;setReady(false);
            listener.status("Dashboard-Liste wird aktualisiert …");
            view.reload();
        }else view.loadUrl(origin+"/");
    }
    private void rotate(){if(playback.mayRotate(config.rotate,availableSelection().size()))step(1);}
    private void step(int direction){
        if(!playing||!ready||switching||loading)return;
        String next=PlaylistControl.adjacent(availableSelection(),current,direction);
        if(next!=null)show(next);
    }
    private void scheduleRotation(){
        handler.removeCallbacks(rotateTask);
        if(!closed&&playing&&ready&&displayReady&&!loading&&!switching&&playback.mayRotate(config.rotate,availableSelection().size()))
            handler.postDelayed(rotateTask,config.seconds*1000L);
    }
    private void show(String path){
        if(!ready||switching||!hasPanel(path)||!OriginPolicy.PANEL.matcher(path).matches()||!samePage())return;
        handler.removeCallbacks(rotateTask);
        if(path.equals(OriginPolicy.panel(view.getUrl()))){current=path;prepareDisplay(path);applyLayout();return;}
        switching=true;
        // Mask the old view before starting route changes. Mutation observation keeps new
        // shadow roots styled, and the renderer is unveiled only after layout is confirmed.
        prepareDisplay(path);applyLayout();
        final int ticket=++serial;
        final int g=generation;
        final String previous=OriginPolicy.panel(view.getUrl());
        String arg=JSONObject.quote(path);
        view.evaluateJavascript(navigate+"("+arg+")",sent->{
            if(closed||ticket!=serial||g!=generation)return;
            if(!"true".equals(sent)){
                switching=false;
                if(playing&&ready&&samePage()&&hasPanel(path))view.loadUrl(origin+path);
                return;
            }
            verify(path,previous,ticket,g,0);
        });
        // Prevent a hung WebView callback from stopping the playlist permanently.
        handler.postDelayed(()->{
            if(!closed&&ticket==serial&&g==generation&&switching){
                switching=false;
                if(playing&&ready&&samePage()&&hasPanel(path))view.loadUrl(origin+path);
            }
        },4500);
    }
    private void verify(String path,String prior,int ticket,int g,int tries){
        if(closed||ticket!=serial||g!=generation||!switching||!samePage())return;
        view.evaluateJavascript(check+"("+JSONObject.quote(path)+")",result->{
            if(closed||ticket!=serial||g!=generation||!switching)return;
            if("true".equals(result)){
                current=path;switching=false;applyLayout();listener.catalogChanged();
            }else if(tries<7)handler.postDelayed(()->verify(path,prior,ticket,g,tries+1),250);
            else{
                switching=false;
                String actual=OriginPolicy.panel(view.getUrl());
                // Only fall back after authorized navigation and only if no unrelated route intervened.
                if(playing&&ready&&samePage()&&hasPanel(path)&&(actual.equals(path)||actual.equals(prior))){
                    view.loadUrl(origin+path);
                }else if(playing&&ready&&hasPanel(actual)){current=actual;prepareDisplay(actual);}
            }
        });
    }
    void close(){
        if(closed)return;
        closed=true;handler.removeCallbacksAndMessages(null);
        try{view.stopLoading();}catch(RuntimeException ignored){}
        try{if(view.getParent() instanceof ViewGroup parent)parent.removeView(view);}catch(RuntimeException ignored){}
        try{view.destroy();}catch(RuntimeException ignored){}
    }
}
