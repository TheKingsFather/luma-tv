package tv.luma;

import android.graphics.Rect;
import android.os.SystemClock;
import android.util.LruCache;
import android.view.View;
import android.view.ViewTreeObserver;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Fill missing movie ratings as posters enter the viewport. All view state belongs to the UI thread. */
final class MoviePosterRatings {
    private static final int MAX_REQUESTS=2;
    private static final long RETRY_DELAY_MS=60_000L;
    private final View browser;
    private final StremioClient api;
    private final ExecutorService worker=Executors.newFixedThreadPool(MAX_REQUESTS);
    private final Map<PosterCard,String> waiting=new LinkedHashMap<>();
    private final Set<String> inFlight=new HashSet<>();
    private final LruCache<String,String> scores=new LruCache<>(256);
    private final LruCache<String,Long> retryAfter=new LruCache<>(256);
    private final Rect visible=new Rect();
    private final ViewTreeObserver.OnPreDrawListener drawListener=this::loadVisible;
    private boolean closed;
    boolean enabled=true;

    MoviePosterRatings(View browser,StremioClient api){
        this.browser=browser;
        this.api=api;
        browser.getViewTreeObserver().addOnPreDrawListener(drawListener);
    }

    void watch(PosterCard card,String id){
        card.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            @Override public void onViewAttachedToWindow(View view){
                if(closed)return;
                String cached=scores.get(id);
                if(cached==null)waiting.put(card,id);
                else card.showRating(cached);
            }

            @Override public void onViewDetachedFromWindow(View view){
                waiting.remove(card);
            }
        });
    }

    private boolean loadVisible(){
        if(!enabled||closed||waiting.isEmpty()||inFlight.size()>=MAX_REQUESTS
                ||!browser.isShown()||browser.getWindowVisibility()!=View.VISIBLE)return true;
        long now=SystemClock.elapsedRealtime();
        for(Map.Entry<PosterCard,String> entry:waiting.entrySet()){
            if(inFlight.size()>=MAX_REQUESTS)break;
            PosterCard card=entry.getKey();
            String id=entry.getValue();
            Long retry=retryAfter.get(id);
            if(inFlight.contains(id)||(retry!=null&&now<retry))continue;
            if(!card.getGlobalVisibleRect(visible)||visible.width()<card.getWidth()/2
                    ||visible.height()<card.getHeight()/2)continue;
            inFlight.add(id);
            worker.execute(()->{
                String rating;
                try{
                    rating=api.imdbMovieRating(id);
                }catch(Exception e){
                    rating=null;
                }
                String result=rating;
                browser.post(()->finish(id,result));
            });
        }
        return true;
    }

    private void finish(String id,String rating){
        if(closed)return;
        inFlight.remove(id);
        if(rating==null){
            retryAfter.put(id,SystemClock.elapsedRealtime()+RETRY_DELAY_MS);
        }else{
            scores.put(id,rating);
            retryAfter.remove(id);
            Iterator<Map.Entry<PosterCard,String>> cards=waiting.entrySet().iterator();
            while(cards.hasNext()){
                Map.Entry<PosterCard,String> entry=cards.next();
                if(!id.equals(entry.getValue()))continue;
                entry.getKey().showRating(rating);
                cards.remove();
            }
        }
        browser.invalidate();
    }

    void close(){
        closed=true;
        browser.getViewTreeObserver().removeOnPreDrawListener(drawListener);
        worker.shutdownNow();
        waiting.clear();
    }
}
