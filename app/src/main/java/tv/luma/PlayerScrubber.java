package tv.luma;

import android.graphics.Bitmap;
import android.os.Handler;
import android.view.Gravity;
import android.view.PixelCopy;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.media3.ui.PlayerView;

/** Seek thumbnails from the active decoder only. No second stream, disk cache or provider request. */
@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
final class PlayerScrubber {
    private final android.widget.SeekBar seek;
    private final FrameLayout bubble;
    private final ImageView still;
    private final TextView time;
    private final PlayerView video;
    private final Glass glass;
    private final Handler main;
    private int generation;
    private boolean waiting;
    private final Runnable dismiss=this::clear;

    PlayerScrubber(Glass g, FrameLayout controls, PlayerView video, Handler handler, android.widget.SeekBar seek) {
        this.seek=seek;
        glass=g;
        main=handler;
        this.video=video;
        bubble=new FrameLayout(g.activity);
        g.material(bubble,14);
        still=new ImageView(g.activity);
        still.setScaleType(ImageView.ScaleType.CENTER_CROP);
        g.at(bubble,still,192,108,2,2);
        time=g.text("",14,Glass.WHITE,true);
        time.setGravity(Gravity.CENTER);
        time.setBackgroundColor(0xda0a0b12);
        g.at(bubble,time,196,28,0,84);
        g.at(controls,bubble,196,112,0,-122);
        bubble.setVisibility(View.GONE);
        bubble.setElevation(g.u(10));
    }

    void target(float fraction,String label) {
        clear();
        float start=seek.getLeft()+seek.getPaddingLeft();
        float track=seek.getWidth()-seek.getPaddingLeft()-seek.getPaddingRight();
        bubble.setTranslationX(start+track*fraction-glass.u(98));
        time.setText(label);
        bubble.setVisibility(View.VISIBLE);
        waiting=true;
        main.postDelayed(dismiss,3800);
    }

    void rendered() {
        if(!waiting)return;
        waiting=false;
        View surface=video.getVideoSurfaceView();
        if(!(surface instanceof SurfaceView)||!surface.isShown())return;
        int ticket=generation;
        // PixelCopy reads the last queued buffer. Wait until the seek frame has reached the surface.
        surface.postOnAnimation(()->{
            if(ticket!=generation||!surface.isShown())return;
            Bitmap frame=Bitmap.createBitmap(240,135,Bitmap.Config.ARGB_8888);
            try{
                PixelCopy.request((SurfaceView)surface,frame,result->{
                    if(result==PixelCopy.SUCCESS&&ticket==generation){
                        still.setImageBitmap(frame);
                        main.removeCallbacks(dismiss);
                        main.postDelayed(dismiss,1800);
                    }else frame.recycle();
                },main);
            }catch(IllegalArgumentException unavailable){
                frame.recycle();
            }
        });
    }

    void clear() {
        generation++;
        waiting=false;
        main.removeCallbacks(dismiss);
        still.setImageDrawable(null);
        bubble.setVisibility(View.GONE);
    }
}
