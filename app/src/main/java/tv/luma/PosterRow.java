package tv.luma;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.view.Choreographer;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.List;

/** A single scroll timeline for taps and repeated remote input. */
final class PosterRow extends HorizontalScrollView implements Choreographer.FrameCallback {
    static final int SLIDE_MS=190;
    final LinearLayout cards;
    final List<PosterCard> titles=new ArrayList<>();
    private final Glass glass;
    private final Rect visible=new Rect();
    private final ViewTreeObserver.OnPreDrawListener prefetch=this::prefetchVisible;
    private final GradientDrawable ring=new GradientDrawable();
    private PosterCard moving;
    private int start,target;
    private long started;
    private float velocity,tangent;
    private boolean requesting;

    PosterRow(Glass g){
        super(g.activity);
        glass=g;
        cards=g.row();
        cards.setPadding(g.u(6),g.u(8),g.u(10),g.u(8));
        setHorizontalScrollBarEnabled(false);
        setClipToPadding(false);
        ring.setColor(Color.TRANSPARENT);
        ring.setCornerRadius(g.u(14));
        addView(cards);
    }

    // Check the viewport once per row instead of walking the view tree for every image.
    private boolean prefetchVisible(){
        if(!isShown()||!getLocalVisibleRect(visible))return true;
        for(PosterCard card:titles){
            int margin=card.getWidth();
            if(card.getRight()>visible.left-margin&&card.getLeft()<visible.right+margin)
                card.prefetchArtwork();
        }
        return true;
    }

    @Override public void requestChildFocus(View child,View focused){
        // Keep normal vertical focus propagation. The row owns horizontal positioning.
        requesting=focused instanceof PosterCard&&moving==focused;
        try{super.requestChildFocus(child,focused);}finally{requesting=false;}
    }

    @Override protected int computeScrollDeltaToGetChildRectOnScreen(Rect rect){
        return requesting||moving!=null?0:super.computeScrollDeltaToGetChildRectOnScreen(rect);
    }

    void focusTitle(PosterCard title){
        boolean running=moving!=null;
        PosterCard previous=moving;
        moving=title;
        if(!title.requestFocus()){moving=previous;return;}
        start=getScrollX();
        int limit=Math.max(0,cards.getWidth()-getWidth());
        target=Math.max(0,Math.min(limit,title.getLeft()-cards.getPaddingLeft()));
        if(start==target||!ValueAnimator.areAnimatorsEnabled()){
            finishSlide();
            return;
        }
        // Carry velocity through repeated presses. Bound the slope so reversals never overshoot.
        float distance=target-start;
        tangent=Math.max(0f,Math.min(3f,velocity*SLIDE_MS/distance))*distance;
        started=System.nanoTime();
        title.getForeground().setAlpha(0);
        ring.setStroke(glass.u(3),glass.accent());
        if(!running)Choreographer.getInstance().postFrameCallback(this);
    }

    @Override public void doFrame(long frameTimeNanos){
        if(moving==null)return;
        float t=Math.max(0f,(frameTimeNanos-started)/(SLIDE_MS*1_000_000f));
        if(t>=1f){finishSlide();return;}
        float d=target-start;
        // Cubic Hermite curve ending exactly at the chosen card with zero velocity.
        float x=start+tangent*t*(1-t)*(1-t)+d*t*t*(3-2*t);
        velocity=(tangent*(1-t)*(1-3*t)+6*d*t*(1-t))/SLIDE_MS;
        scrollTo(Math.round(x),0);
        Choreographer.getInstance().postFrameCallback(this);
    }

    @Override protected void dispatchDraw(Canvas canvas){
        super.dispatchDraw(canvas);
        if(moving==null||!moving.hasFocus())return;
        int left=getScrollX()+moving.getLeft()-target;
        ring.setBounds(left,moving.getTop(),left+moving.getWidth(),moving.getBottom());
        ring.draw(canvas);
    }

    void finishSlide(){
        if(moving==null)return;
        Choreographer.getInstance().removeFrameCallback(this);
        scrollTo(target,0);
        if(moving.hasFocus())moving.getForeground().setAlpha(255);
        moving=null;
        velocity=0;
        invalidate();
    }

    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        getViewTreeObserver().addOnPreDrawListener(prefetch);
    }
    @Override protected void onDetachedFromWindow(){
        getViewTreeObserver().removeOnPreDrawListener(prefetch);
        finishSlide();
        super.onDetachedFromWindow();
    }
}
