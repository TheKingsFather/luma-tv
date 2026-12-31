package tv.luma;

import android.content.Context;
import android.os.Looper;
import androidx.media3.common.*;
import androidx.media3.common.util.Clock;
import androidx.media3.exoplayer.*;
import androidx.media3.exoplayer.analytics.PlayerId;
import androidx.media3.exoplayer.source.MediaSource.MediaPeriodId;
import androidx.media3.exoplayer.source.SampleStream;
import androidx.media3.exoplayer.text.TextOutput;
import java.util.ArrayList;

/** Shift only the subtitle presentation clock. Audio and video stay on the media timeline. */
@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
final class CaptionClock extends DefaultRenderersFactory {
    volatile int delayMs;
    CaptionClock(Context context){super(context);}
    @Override protected void buildTextRenderers(Context context,TextOutput output,Looper looper,int mode,ArrayList<Renderer> renderers){
        int first=renderers.size();
        super.buildTextRenderers(context,output,looper,mode,renderers);
        for(int i=first;i<renderers.size();i++)renderers.set(i,new Shift(renderers.get(i)));
    }
    private final class Shift implements Renderer {
        final Renderer text;
        Shift(Renderer text){this.text=text;}
        public void render(long position,long realtime)throws ExoPlaybackException{text.render(position-delayMs*1000L,realtime);}
        public String getName(){return text.getName();}
        public int getTrackType(){return text.getTrackType();}
        public RendererCapabilities getCapabilities(){return text.getCapabilities();}
        public void init(int i,PlayerId id,Clock clock){text.init(i,id,clock);}
        public MediaClock getMediaClock(){return text.getMediaClock();}
        public int getState(){return text.getState();}
        public void enable(RendererConfiguration c,Format[] f,SampleStream s,long p,boolean joining,boolean start,long startUs,long offset,MediaPeriodId id)throws ExoPlaybackException{text.enable(c,f,s,p,joining,start,startUs,offset,id);}
        public void start()throws ExoPlaybackException{text.start();}
        public void replaceStream(Format[] f,SampleStream s,long p,long offset,MediaPeriodId id)throws ExoPlaybackException{text.replaceStream(f,s,p,offset,id);}
        public SampleStream getStream(){return text.getStream();}
        public boolean hasReadStreamToEnd(){return text.hasReadStreamToEnd();}
        public long getReadingPositionUs(){return text.getReadingPositionUs();}
        public void setCurrentStreamFinal(){text.setCurrentStreamFinal();}
        public boolean isCurrentStreamFinal(){return text.isCurrentStreamFinal();}
        public void maybeThrowStreamError()throws java.io.IOException{text.maybeThrowStreamError();}
        public void resetPosition(long p)throws ExoPlaybackException{text.resetPosition(p);}
        public void setPlaybackSpeed(float current,float target)throws ExoPlaybackException{text.setPlaybackSpeed(current,target);}
        public void enableMayRenderStartOfStream(){text.enableMayRenderStartOfStream();}
        public void setTimeline(Timeline t){text.setTimeline(t);}
        public boolean isReady(){return text.isReady();}
        public boolean isEnded(){return text.isEnded();}
        public void stop(){text.stop();}
        public void disable(){text.disable();}
        public void reset(){text.reset();}
        public void release(){text.release();}
        public void handleMessage(int type,Object data)throws ExoPlaybackException{text.handleMessage(type,data);}
    }
}
