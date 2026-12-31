package tv.luma;

import android.app.Activity;
import android.os.Bundle;
import android.view.*;
import android.webkit.*;
import android.widget.TextView;
import java.io.InputStream;
import java.util.Scanner;

/** Separate from the main player so previews never write watch history or source preferences. */
public final class TrailerActivity extends Activity {
    private WebView web;
    private boolean active;

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        Glass.fullscreen(this);
        String id=getIntent().getStringExtra("video");
        if(id==null||!id.matches("[a-zA-Z0-9_-]{11}")){finish();return;}
        try(InputStream asset=getAssets().open("trailer.html"); Scanner html=new Scanner(asset,"UTF-8")){
            String page=html.useDelimiter("\\A").next().replace("VIDEO_ID",id);
            web=new WebView(this);
            web.setBackgroundColor(0xff080c14);
            WebSettings settings=web.getSettings();
            settings.setAllowFileAccess(false);
            settings.setAllowContentAccess(false);
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            settings.setMediaPlaybackRequiresUserGesture(false);
            settings.setDomStorageEnabled(true);
            settings.setJavaScriptEnabled(true);
            web.setWebViewClient(new WebViewClient(){
                @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){
                    return request.isForMainFrame()||!"https".equals(request.getUrl().getScheme());
                }
            });
            web.setWebChromeClient(new WebChromeClient(){
                @Override public void onReceivedTitle(WebView view,String title){
                    view.setKeepScreenOn(active&&"state:1".equals(title));
                    if(!active)command("pause");
                }
            });
            setContentView(web);
            web.loadDataWithBaseURL("https://"+getPackageName()+"/",page,"text/html","UTF-8",null);
        }catch(Exception e){
            TextView error=new TextView(this);
            error.setText("Trailer unavailable. Press Back to return.");
            error.setGravity(Gravity.CENTER);
            setContentView(error);
        }
    }
    private void command(String key){
        if(web!=null)web.evaluateJavascript("if(window.remote)remote('"+key+"')",null);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        String action;
        switch(event.getKeyCode()){
            case KeyEvent.KEYCODE_BACK:
                if(event.getAction()==KeyEvent.ACTION_UP)finish();
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:action="toggle";break;
            case KeyEvent.KEYCODE_MEDIA_PLAY:action="play";break;
            case KeyEvent.KEYCODE_MEDIA_PAUSE:action="pause";break;
            case KeyEvent.KEYCODE_DPAD_LEFT:case KeyEvent.KEYCODE_MEDIA_REWIND:action="seekBack";break;
            case KeyEvent.KEYCODE_DPAD_RIGHT:case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:action="seekNext";break;
            default:return super.dispatchKeyEvent(event);
        }
        if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)command(action);
        return true;
    }
    @Override protected void onResume(){super.onResume();active=true;if(web!=null)web.onResume();}
    @Override protected void onPause(){
        active=false;
        if(web!=null){command("pause");web.setKeepScreenOn(false);web.onPause();}
        super.onPause();
    }
    @Override protected void onDestroy(){
        if(web!=null){
            if(web.getParent() instanceof ViewGroup)((ViewGroup)web.getParent()).removeView(web);
            web.destroy();web=null;
        }
        super.onDestroy();
    }
}
