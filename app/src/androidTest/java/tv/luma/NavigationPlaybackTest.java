package tv.luma;

import android.app.Instrumentation;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.*;
import android.widget.*;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.BooleanSupplier;
import static org.junit.Assert.*;
import static tv.luma.Models.*;

/** Isolated UI/video regressions. Never run fixtures against an owner's connected account. */
@RunWith(AndroidJUnit4.class)
public class NavigationPlaybackTest {
    private final Instrumentation i=InstrumentationRegistry.getInstrumentation();
    private final LumaApp app=(LumaApp)i.getTargetContext().getApplicationContext();
    private StremioClient.Transport oldTransport;private List<Addon> oldAddons;private boolean oldGuest;
    private MainActivity activity;private File clip;
    private final AtomicInteger requests=new AtomicInteger();
    private final CountDownLatch releaseLate=new CountDownLatch(1),lateStarted=new CountDownLatch(1);
    private boolean delay;
    @Before public void setup()throws Exception{
        Assume.assumeFalse("Use an unpaired emulator for account-free fixtures",app.connected());
        oldTransport=app.api.transport;oldAddons=app.addons;oldGuest=app.guest;
        app.guest=true;app.addons=Collections.singletonList(new Addon(new JSONObject("{\"transportUrl\":\"https://fixture.invalid/manifest.json\",\"manifest\":{\"id\":\"fixture\",\"name\":\"Fixtures\",\"types\":[\"tv\",\"movie\"],\"resources\":[\"catalog\"],\"catalogs\":[{\"id\":\"channels\",\"type\":\"tv\",\"name\":\"Fixture channels\",\"extraSupported\":[\"skip\"]},{\"id\":\"late\",\"type\":\"tv\",\"name\":\"Late channels\"},{\"id\":\"movies\",\"type\":\"movie\",\"name\":\"Fixture movies\"}]}}")));
        app.api.transport=(url,body)->{if(url.contains("/late.json")&&delay){lateStarted.countDown();if(!releaseLate.await(15,TimeUnit.SECONDS))throw new IOException("Fixture timed out");}requests.incrementAndGet();JSONArray metas=new JSONArray();for(int n=0;n<40;n++)metas.put(new JSONObject().put("id",(url.contains("skip=")?"page2-":"fixture-")+n).put("name",url.contains("/late.json")?"Late channel "+n:"Fixture "+n));return new JSONObject().put("metas",metas);};
        i.runOnMainSync(()->androidx.test.platform.graphics.HardwareRendererCompat.setDrawingEnabled(true));
    }
    @After public void cleanup(){releaseLate.countDown();if(activity!=null){i.runOnMainSync(activity::finish);i.waitForIdleSync();}if(oldTransport!=null){app.api.transport=oldTransport;app.addons=oldAddons;app.guest=oldGuest;}if(clip!=null)clip.delete();}
    private void open()throws Exception{activity=(MainActivity)i.startActivitySync(new Intent(app,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitFor(()->firstPoster(root())!=null);}
    private void live()throws Exception{onMain(()->invoke(activity,"showHome",new Class<?>[]{String.class},"Live"));waitFor(()->firstPoster(root())!=null&&find(root(),"Late channel 0")!=null);}
    private void onMain(Runnable r){i.runOnMainSync(r);i.waitForIdleSync();}
    private static Object field(Object owner,String name){try{Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);}catch(Exception e){throw new AssertionError(e);}}
    private static Object invoke(Object owner,String name,Class<?>[] types,Object...args){try{Method m=owner.getClass().getDeclaredMethod(name,types);m.setAccessible(true);return m.invoke(owner,args);}catch(Exception e){throw new AssertionError(e);}}
    private View root(){return (View)field(activity,"root");}
    private void waitFor(BooleanSupplier condition)throws Exception{long end=System.currentTimeMillis()+15000;AtomicBoolean done=new AtomicBoolean();while(System.currentTimeMillis()<end){i.runOnMainSync(()->done.set(condition.getAsBoolean()));if(done.get())return;Thread.sleep(60);}fail("Timed out waiting for UI/video condition");}
    private static View find(View v,String label){if(v instanceof TextView&&label.contentEquals(((TextView)v).getText()))return v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int n=0;n<g.getChildCount();n++){View match=find(g.getChildAt(n),label);if(match!=null)return match;}}return null;}
    private static View firstPoster(View v){if(v instanceof PosterCard)return v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int n=0;n<g.getChildCount();n++){View match=firstPoster(g.getChildAt(n));if(match!=null)return match;}}return null;}
    private static <T> T first(View v,Class<T> type){if(type.isInstance(v))return type.cast(v);if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int n=0;n<g.getChildCount();n++){T match=first(g.getChildAt(n),type);if(match!=null)return match;}}return null;}
    private ExoPlayer engine(){Object panel=field(activity,"playerPanel");return panel==null?null:(ExoPlayer)field(panel,"player");}
    private void playFixture()throws Exception{playFixture("tv");}

    private void playFixture(String type)throws Exception{
        clip=new File(app.getCacheDir(),"mini-player-fixture.mp4");try(InputStream in=i.getContext().getAssets().open("playback-fixture.mp4");OutputStream out=new FileOutputStream(clip)){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}
        Title t=new Title(new JSONObject().put("id","fixture-video").put("name","Mini player verification").put("type",type));Stream stream=new Stream(new JSONObject().put("url",clip.toURI().toString()),"Fixture");
        onMain(()->activity.play(t,t.id,Collections.singletonList(stream),0));waitFor(()->engine()!=null&&engine().getPlaybackState()==Player.STATE_READY&&engine().getCurrentPosition()>250);
    }
    @Test public void backRestoresIdenticalCardsFocusAndBothScrollAxesWithoutRequests()throws Exception{
        open();live();AtomicReference<View> savedRoot=new AtomicReference<>(),savedPoster=new AtomicReference<>();AtomicInteger x=new AtomicInteger(),y=new AtomicInteger();
        onMain(()->{savedRoot.set(root());HorizontalScrollView h=first(root(),HorizontalScrollView.class);LinearLayout cards=(LinearLayout)h.getChildAt(0);View poster=cards.getChildAt(12);poster.requestFocus();h.scrollTo(750,0);ScrollView v=first(root(),ScrollView.class);v.scrollTo(0,45);x.set(h.getScrollX());y.set(v.getScrollY());savedPoster.set(poster);poster.performClick();});
        int count=requests.get();onMain(activity::onBackPressed);
        onMain(()->{assertSame(savedRoot.get(),root());assertSame(savedPoster.get(),root().findFocus());assertEquals(x.get(),first(root(),HorizontalScrollView.class).getScrollX());assertEquals(y.get(),first(root(),ScrollView.class).getScrollY());assertEquals(count,requests.get());});
    }
    @Test public void dpadMovesBetweenTitlesAndKeepsViewAllReachable()throws Exception{
        open();
        live();
        AtomicReference<HorizontalScrollView> firstRow=new AtomicReference<>();
        onMain(()->{
            firstRow.set(first(root(),HorizontalScrollView.class));
            assertTrue(firstPoster(firstRow.get()).requestFocus());
        });
        i.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN);
        waitFor(()->root().findFocus() instanceof PosterCard
                &&"Late channel 0".contentEquals(root().findFocus().getContentDescription()));
        i.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP);
        waitFor(()->firstPoster(firstRow.get()).hasFocus());
        i.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT);
        waitFor(()->find(root(),"View all  →").hasFocus());
        i.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT);
        waitFor(()->firstPoster(firstRow.get()).hasFocus());
        i.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT);
        waitFor(()->firstRow.get().getScrollX()>0
                &&"Fixture 1".contentEquals(root().findFocus().getContentDescription()));
    }

    @Test public void repeatedRightThenLeftSettlesOnTheCorrectCardAndHero()throws Exception{
        open();
        live();
        PosterRow row=first(root(),PosterRow.class);
        onMain(()->assertTrue(row.titles.get(0).requestFocus()));
        for(int n=0;n<5;n++)i.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT);
        waitFor(()->row.getScrollX()>0);
        for(int n=0;n<3;n++)i.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT);
        PosterCard chosen=row.titles.get(2);
        TextView heading=(TextView)field(activity,"heroTitle");
        waitFor(()->chosen.hasFocus()&&chosen.getForeground().getAlpha()==255
                &&row.getScrollX()==chosen.getLeft()-row.cards.getPaddingLeft()
                &&"Fixture 2".contentEquals(heading.getText()));
        onMain(()->{
            row.focusTitle(row.titles.get(3));
            row.titles.get(3).performClick();
        });
        onMain(activity::onBackPressed);
        waitFor(()->row.titles.get(3).hasFocus()&&row.getScrollX()==row.titles.get(3).getLeft()-row.cards.getPaddingLeft());
    }

    @Test public void heroClearsPreviousArtworkWhenTheNextTitleHasNone()throws Exception{
        open();
        live();
        TextView title=(TextView)field(activity,"heroTitle");
        ImageView artwork=(ImageView)field(activity,"heroArt");
        onMain(()->firstPoster(root()).requestFocus());
        waitFor(()->"Fixture 0".contentEquals(title.getText()));
        onMain(()->{
            artwork.setImageBitmap(Bitmap.createBitmap(2,2,Bitmap.Config.ARGB_8888));
            HorizontalScrollView row=first(root(),HorizontalScrollView.class);
            LinearLayout cards=(LinearLayout)row.getChildAt(0);
            cards.getChildAt(2).requestFocus();
            cards.getChildAt(4).requestFocus();
            assertEquals("Fixture 0",title.getText().toString());
            assertNotNull(artwork.getDrawable());
        });
        waitFor(()->"Fixture 2".contentEquals(title.getText()));
        onMain(()->assertNull(artwork.getDrawable()));
    }

    @Test public void detailsStartsWithCardArtworkAndUpdatesWithoutStealingFocus()throws Exception{
        StremioClient.Transport fixture=app.api.transport;
        app.addons.get(0).manifest.optJSONArray("resources").put("meta");
        CountDownLatch requested=new CountDownLatch(1),release=new CountDownLatch(1);
        app.api.transport=(url,body)->{
            if(!url.contains("/meta/"))return fixture.read(url,body);
            requested.countDown();
            if(!release.await(10,TimeUnit.SECONDS))throw new IOException("Metadata fixture timed out");
            return new JSONObject().put("meta",new JSONObject().put("description","Enriched description"));
        };
        try{
            open();
            AtomicReference<View> browse=new AtomicReference<>(),details=new AtomicReference<>(),source=new AtomicReference<>();
            AtomicReference<PosterCard> selected=new AtomicReference<>();
            Bitmap seed=Bitmap.createBitmap(8,8,Bitmap.Config.ARGB_8888);
            onMain(()->{
                browse.set(root());
                selected.set((PosterCard)firstPoster(root()));
                ImageView cardArt=(ImageView)field(selected.get(),"artwork");
                cardArt.setImageBitmap(seed);
                assertTrue(selected.get().requestFocus());
                selected.get().performClick();
                details.set(root());
                assertSame(seed,((android.graphics.drawable.BitmapDrawable)
                        first(details.get(),ImageView.class).getDrawable()).getBitmap());
                assertNotNull(find(details.get(),"Loading title information…"));
                source.set(find(details.get(),"Choose source"));
                assertTrue(source.get().requestFocus());
            });
            assertTrue(requested.await(5,TimeUnit.SECONDS));
            release.countDown();
            waitFor(()->find(details.get(),"Enriched description")!=null);
            onMain(()->{
                assertSame(details.get(),root());
                assertSame(source.get(),find(root(),"Choose source"));
                assertSame(source.get(),root().findFocus());
            });
            onMain(activity::onBackPressed);
            waitFor(()->root()==browse.get()&&root().findFocus()==selected.get());
        }finally{
            release.countDown();
        }
    }

    @Test public void moviePostersShowCatalogAndVisibleLookupRatings()throws Exception{
        JSONArray cards=new JSONArray()
                .put(new JSONObject().put("id","tt10000").put("type","movie").put("name","Catalog score").put("imdbRating",8.4))
                .put(new JSONObject().put("id","tt10001").put("type","movie").put("name","Fetched score"))
                .put(new JSONObject().put("id","tt10002").put("type","movie").put("name","Unrated").put("imdbRating","N/A"))
                .put(new JSONObject().put("id","tt10003").put("type","series").put("name","Series score").put("imdbRating","7.9"));
        for(int n=4;n<12;n++){
            cards.put(new JSONObject().put("id","tt1000"+n).put("type","movie").put("name","Offscreen "+n));
        }
        Set<String> lookedUp=ConcurrentHashMap.newKeySet();
        StremioClient.Transport fixture=app.api.transport;
        app.api.transport=(url,body)->{
            if(url.startsWith(StremioClient.CINEMETA+"/meta/movie/")){
                lookedUp.add(url.substring(url.lastIndexOf('/')+1));
                JSONObject result=new JSONObject();
                if(url.endsWith("/tt10001.json"))result.put("imdbRating","7.6");
                return new JSONObject().put("meta",result);
            }
            if(url.contains("/catalog/"))return new JSONObject().put("metas",cards);
            return fixture.read(url,body);
        };
        open();
        waitFor(()->find(root(),"7.6")!=null&&find(root(),"8.4")!=null);
        onMain(()->{
            PosterCard first=(PosterCard)firstPoster(root());
            assertEquals("Catalog score, IMDb 8.4 out of 10",first.getContentDescription());
            assertNull(find(root(),"N/A"));
            assertNull(find(root(),"7.9"));
            assertTrue(lookedUp.contains("tt10001.json"));
            assertFalse(lookedUp.contains("tt10000.json"));
            assertFalse(lookedUp.contains("tt10003.json"));
            assertFalse(lookedUp.contains("tt100011.json"));
        });
    }

    @Test public void detailsKeepsChosenSeasonAndFocusedEpisodeWhenMetadataArrives()throws Exception{
        JSONObject pilot=new JSONObject().put("id","show:1:1").put("season",1).put("episode",1).put("title","Pilot");
        JSONObject episode=new JSONObject().put("id","show:2:1").put("season",2).put("episode",1).put("title","Arrival");
        JSONObject next=new JSONObject().put("id","show:2:2").put("season",2).put("episode",2).put("title","Next");
        JSONObject series=new JSONObject().put("id","show").put("type","series").put("name","Fixture series")
                .put("videos",new JSONArray().put(pilot).put(episode));
        app.addons.get(0).manifest.optJSONArray("resources").put(new JSONObject().put("name","meta")
                .put("types",new JSONArray().put("series")));
        StremioClient.Transport fixture=app.api.transport;
        CountDownLatch release=new CountDownLatch(1);
        app.api.transport=(url,body)->{
            if(url.contains("/meta/")){
                if(!release.await(10,TimeUnit.SECONDS))throw new IOException("Episode metadata fixture timed out");
                return new JSONObject().put("meta",new JSONObject()
                        .put("videos",new JSONArray().put(pilot).put(episode).put(next)));
            }
            if(url.contains("/catalog/"))return new JSONObject().put("metas",new JSONArray().put(series));
            return fixture.read(url,body);
        };
        try{
            open();
            AtomicReference<View> selected=new AtomicReference<>();
            onMain(()->firstPoster(root()).performClick());
            waitFor(()->find(root(),"Season 1  ▾")!=null);
            onMain(()->{
                find(root(),"Season 1  ▾").performClick();
                choose(browseDialog(),"Season 2");
                selected.set(find(root(),"E1\nArrival"));
                assertNotNull(selected.get());
                assertTrue(selected.get().requestFocus());
            });
            release.countDown();
            waitFor(()->find(root(),"E2\nNext")!=null);
            onMain(()->{
                assertNotNull(find(root(),"Season 2  ▾"));
                assertSame(selected.get(),find(root(),"E1\nArrival"));
                assertSame(selected.get(),root().findFocus());
            });
        }finally{
            release.countDown();
        }
    }

    @Test public void catalogPaginationAndCardsSurviveDetailsAndSectionSwitchInvalidatesThem()throws Exception{
        open();live();onMain(()->find(root(),"View all  →").performClick());waitFor(()->find(root(),"Load more")!=null);onMain(()->find(root(),"Load more").performClick());waitFor(()->find(root(),"Fixture 39")!=null&&find(root(),"Load more")!=null);
        AtomicReference<View> catalog=new AtomicReference<>();onMain(()->{catalog.set(root());firstPoster(root()).performClick();});onMain(activity::onBackPressed);onMain(()->assertSame(catalog.get(),root()));
        onMain(()->invoke(activity,"showHome",new Class<?>[]{String.class},"Movies"));waitFor(()->firstPoster(root())!=null);onMain(()->invoke(activity,"showHome",new Class<?>[]{String.class},"Live"));waitFor(()->firstPoster(root())!=null);onMain(()->assertNotSame(catalog.get(),root()));
    }
    @Test public void liveShowsSavedProvidersBeforeRefreshAndReusesRecentRows()throws Exception{
        String previousKey=app.authKey;
        StremioClient.Transport fixtures=app.api.transport;
        CountDownLatch refreshStarted=new CountDownLatch(1), finishRefresh=new CountDownLatch(1);
        AtomicInteger liveRequests=new AtomicInteger();
        Addon configured=app.addons.get(0);
        app.authKey="isolated-fixture";
        app.api.transport=(url,body)->{
            if(url.endsWith("addonCollectionGet")){
                refreshStarted.countDown();
                if(!finishRefresh.await(15,TimeUnit.SECONDS))throw new IOException("Fixture refresh timed out");
                return new JSONObject().put("result",new JSONObject().put("addons",new JSONArray().put(configured.descriptor)));
            }
            if(url.endsWith("manifest.json"))return configured.manifest;
            if(url.contains("/catalog/tv/"))liveRequests.incrementAndGet();
            return fixtures.read(url,body);
        };
        try{
            open();live();
            waitFor(()->find(root(),"Fixture 0")!=null);
            assertTrue(refreshStarted.await(5,TimeUnit.SECONDS));
            assertEquals(1L,finishRefresh.getCount());
            onMain(()->invoke(activity,"showHome",new Class<?>[]{String.class},"Movies"));
            int beforeReturn=liveRequests.get();
            live();
            assertEquals(beforeReturn,liveRequests.get());
        }finally{
            app.authKey=previousKey;
            finishRefresh.countDown();
        }
    }

    @Test public void liveRowOrderUpdatesInPlaceAndSurvivesRelaunch()throws Exception{
        String key="catalogOrder.Live";
        String previous=app.settings.getString(key,null);
        try{
            onMain(()->app.settings.edit().remove(key).apply());
            open();live();
            waitFor(()->find(root(),"Fixture channels")!=null);
            int before=requests.get();
            onMain(()->{
                View liveRoot=root();
                assertTrue(top(find(liveRoot,"Fixture channels"))<top(find(liveRoot,"Late channels")));
                find(liveRoot,"Reorder rows").performClick();
                choose(browseDialog(),"2. Late channels");
                choose(browseDialog(),"Move up");
                assertNotNull(find(browseDialog().getWindow().getDecorView(),"1. Late channels"));
                choose(browseDialog(),"Close");
                assertSame(liveRoot,root());
            });
            waitFor(()->top(find(root(),"Late channels"))<top(find(root(),"Fixture channels")));
            assertEquals(before,requests.get());
            onMain(activity::finish);
            open();live();
            waitFor(()->find(root(),"Fixture channels")!=null);
            onMain(()->assertTrue(top(find(root(),"Late channels"))<top(find(root(),"Fixture channels"))));
        }finally{
            onMain(()->{
                if(previous==null)app.settings.edit().remove(key).apply();
                else app.settings.edit().putString(key,previous).apply();
            });
        }
    }

    private static int top(View view){
        int[] location=new int[2];
        view.getLocationInWindow(location);
        return location[1];
    }

    private Dialog browseDialog(){
        List<?> list=(List<?>)field(activity,"browseDialogs");
        return (Dialog)list.get(list.size()-1);
    }

    @Test public void fullPlayerKeepsControlsTogetherAndMiniUsesTheSameEngine()throws Exception{
        open();playFixture("movie");
        PlayerPanel panel=(PlayerPanel)field(activity,"playerPanel");
        ExoPlayer original=engine();
        FrameLayout transport=panel.view().findViewWithTag("luma.player.transport");
        SeekBar seek=first(transport,SeekBar.class);
        onMain(()->{
            original.pause();
            invoke(panel,"showControls",new Class<?>[]{boolean.class},true);
            assertSame(transport,((View)field(panel,"titleLabel")).getParent());
            assertSame(transport,find(panel.view(),"Playback").getParent());
            assertSame(transport,find(panel.view(),"Sources").getParent());
            assertTrue(transport.getTop()>panel.view().getHeight()/2);
            assertTrue(transport.getHeight()<=panel.view().getHeight()*.21f);
            assertEquals(panel.view().getWidth()/2f,transport.getLeft()+transport.getWidth()/2f,1f);
            assertTrue(seek.getLeft()>=((View)field(panel,"timeLabel")).getRight()-activity.glass().u(14));
            assertTrue(seek.getBottom()<=find(transport,"Playback").getTop());
        });
        i.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_UP);
        waitFor(seek::hasFocus);
        i.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN);
        waitFor(()->((View)field(panel,"playButton")).hasFocus());
        capture("unified-player.png");
        SeekBar volume=(SeekBar)field(panel,"volume");
        onMain(()->assertTrue(find(transport,"More").requestFocus()));
        i.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT);
        waitFor(volume::hasFocus);
        i.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT);
        waitFor(()->Math.abs(original.getVolume()-.95f)<.01f);
        i.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER);
        waitFor(()->original.getVolume()==0);
        i.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER);
        waitFor(()->Math.abs(original.getVolume()-.95f)<.01f);
        i.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN);
        waitFor(()->find(transport,"More").hasFocus());
        onMain(()->{
            find(transport,"More").performClick();
            assertEquals(activity.glass().u(400),playerDialog().getWindow().getAttributes().width);
            choose(playerDialog(),"Mini player");
            assertTrue(panel.isMini());
            assertEquals(View.GONE,transport.getVisibility());
            assertSame(original,engine());
            activity.restorePlayer();
            assertEquals(View.VISIBLE,transport.getVisibility());
            assertSame(original,engine());
        });
    }

    @Test public void lateCatalogCompletesOnRetainedPageWithoutReplacingDetails()throws Exception{
        delay=true;open();assertTrue(lateStarted.await(5,TimeUnit.SECONDS));AtomicReference<View> home=new AtomicReference<>(),details=new AtomicReference<>();onMain(()->{home.set(root());firstPoster(root()).performClick();details.set(root());});releaseLate.countDown();waitFor(()->find(home.get(),"Late channel 0")!=null);onMain(()->assertSame(details.get(),root()));onMain(activity::onBackPressed);onMain(()->assertSame(home.get(),root()));
    }
    @Test public void miniAndFullReuseEnginePositionTracksAndPauseStateWhileBrowsing()throws Exception{
        open();live();playFixture();AtomicReference<ExoPlayer> original=new AtomicReference<>();onMain(()->{original.set(engine());engine().pause();engine().seekTo(3000);engine().setVolume(.4f);activity.miniPlayer();assertTrue(((PlayerPanel)field(activity,"playerPanel")).isMini());assertFalse(engine().getPlayWhenReady());});
        onMain(()->invoke(activity,"showHome",new Class<?>[]{String.class},"Movies"));waitFor(()->firstPoster(root())!=null);
        for(int n=0;n<3;n++)onMain(()->{activity.restorePlayer();assertSame(original.get(),engine());assertTrue(engine().getCurrentPosition()>=2900);assertEquals(.4f,engine().getVolume(),.01f);assertFalse(engine().getPlayWhenReady());activity.miniPlayer();});
        onMain(()->{activity.restorePlayer();engine().play();});waitFor(()->engine().getCurrentPosition()>3400);onMain(activity::miniPlayer);capture("mini-player.png");onMain(activity::stopPlayer);onMain(()->assertNull(field(activity,"playerPanel")));
    }
    @Test public void liveCompletionReturnsToCachedCardsInFullAndMiniModes()throws Exception{
        open();live();AtomicReference<View> saved=new AtomicReference<>();onMain(()->saved.set(root()));
        for(boolean mini:new boolean[]{false,true}){playFixture();onMain(()->{if(mini)activity.miniPlayer();engine().seekTo(engine().getDuration());});waitFor(()->field(activity,"playerPanel")==null);onMain(()->assertSame(saved.get(),root()));}
    }
    @Test public void leavingAppPausesAndResumesOnlyPreviouslyPlayingVideo()throws Exception{
        open();live();playFixture();onMain(()->{PlayerPanel panel=(PlayerPanel)field(activity,"playerPanel");panel.onStop();assertFalse(engine().getPlayWhenReady());panel.onResume();assertTrue(engine().getPlayWhenReady());engine().pause();panel.onStop();panel.onResume();assertFalse(engine().getPlayWhenReady());activity.stopPlayer();assertNull(field(activity,"playerPanel"));});
    }
    private Dialog playerDialog(){List<?> list=(List<?>)field(field(activity,"playerPanel"),"dialogs");return (Dialog)list.get(list.size()-1);}
    private void choose(Dialog dialog,String label){View text=find(dialog.getWindow().getDecorView(),label);assertNotNull(text);View target=text;while(!target.isClickable()&&target.getParent() instanceof View)target=(View)target.getParent();assertTrue(target.isClickable());target.performClick();}
    @Test public void playerSidePanelKeepsPlayingAndRestoresRemoteFocus()throws Exception{
        open();
        playFixture("movie");
        PlayerPanel panel=(PlayerPanel)field(activity,"playerPanel");
        ExoPlayer original=engine();
        View audio=find(panel.view(),"Audio & subtitles");
        View sources=find(panel.view(),"Sources");
        View controls=panel.view().findViewWithTag("luma.player.transport");
        onMain(()->{
            original.setRepeatMode(Player.REPEAT_MODE_ONE);
            assertTrue(audio.requestFocus());
        });
        i.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER);
        waitFor(()->field(panel,"menu")!=null&&playerDialog().getWindow().getDecorView().hasWindowFocus());
        AtomicLong position=new AtomicLong();
        onMain(()->{
            WindowManager.LayoutParams params=playerDialog().getWindow().getAttributes();
            assertEquals(Gravity.RIGHT,params.gravity&Gravity.HORIZONTAL_GRAVITY_MASK);
            assertEquals(activity.glass().u(400),params.width);
            assertTrue(params.dimAmount<=.15f);
            assertEquals(R.style.PlayerMenuAnimation,params.windowAnimations);
            assertEquals(0f,controls.getAlpha(),0f);
            position.set(original.getCurrentPosition());
        });
        waitFor(()->original.getCurrentPosition()>position.get()+300);
        capture("player-audio-menu.png");
        i.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN);
        i.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER);
        waitFor(()->find(playerDialog().getWindow().getDecorView(),"Off")!=null);
        onMain(()->assertTrue(playerDialog().getCurrentFocus().isSelected()));
        i.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        waitFor(()->field(panel,"menu")!=null&&playerDialog().getCurrentFocus()!=null
                &&find(playerDialog().getCurrentFocus(),"Embedded subtitles")!=null);
        i.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        waitFor(()->audio.hasWindowFocus()&&audio.hasFocus()&&controls.getAlpha()==1f);
        i.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_LEFT);
        waitFor(sources::hasFocus);
        i.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER);
        waitFor(()->field(panel,"menu")!=null&&playerDialog().getWindow().getDecorView().hasWindowFocus());
        onMain(()->assertTrue(playerDialog().getCurrentFocus().isSelected()));
        i.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER);
        waitFor(()->sources.hasWindowFocus()&&sources.hasFocus()&&controls.getAlpha()==1f);
        onMain(()->{assertSame(original,engine());assertTrue(original.isPlaying());});
    }

    @Test public void longSourceMenuScrollsToTheActiveChoiceAndKeepsPauseState()throws Exception{
        open();
        playFixture("movie");
        PlayerPanel panel=(PlayerPanel)field(activity,"playerPanel");
        PlayerActivity.Request request=(PlayerActivity.Request)field(panel,"request");
        List<Stream> extra=new ArrayList<>();
        for(int n=1;n<=15;n++){
            JSONObject stream=new JSONObject().put("url",clip.toURI().toString())
                    .put("name","Source "+n).put("description","A long description that wraps across several lines on a narrow screen");
            extra.add(new Stream(stream,"Local video"));
        }
        View sources=find(panel.view(),"Sources");
        onMain(()->{
            engine().pause();
            request.streams.addAll(extra);
            sources.requestFocus();
            sources.performClick();
            choose(playerDialog(),"Source 12");
        });
        waitFor(()->field(panel,"menu")==null&&engine().getPlaybackState()==Player.STATE_READY);
        onMain(()->{
            assertFalse(engine().getPlayWhenReady());
            assertTrue(sources.hasFocus());
            sources.performClick();
        });
        waitFor(()->{
            View row=playerDialog().getCurrentFocus();
            android.graphics.Rect visible=new android.graphics.Rect();
            return row!=null&&row.isSelected()&&find(row,"Source 12")!=null
                    &&row.getGlobalVisibleRect(visible)&&visible.height()==row.getHeight();
        });
        i.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN);
        waitFor(()->find(playerDialog().getCurrentFocus(),"Source 13")!=null);
        i.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);
        waitFor(()->field(panel,"menu")==null&&sources.hasFocus());
        onMain(()->{assertFalse(engine().getPlayWhenReady());assertEquals(12,field(panel,"sourceIndex"));});
    }

    @Test public void nestedPlayerSubtitlesKeepDialogStateAndDoNotRestartPlayback()throws Exception{
        open();live();playFixture();AtomicReference<ExoPlayer> original=new AtomicReference<>();AtomicReference<Dialog> parent=new AtomicReference<>();
        onMain(()->{original.set(engine());engine().pause();Object panel=field(activity,"playerPanel");invoke(panel,"trackMenu",new Class<?>[]{});parent.set(playerDialog());choose(parent.get(),"Embedded subtitles");});
        waitFor(()->parent.get().isShowing()&&find(parent.get().getWindow().getDecorView(),"Off")!=null);
        onMain(()->{Object panel=field(activity,"playerPanel");assertTrue((Boolean)field(panel,"dialogOpen"));assertTrue(playerDialog() instanceof PlayerMenuDialog);choose(playerDialog(),"Off");});
        waitFor(()->!(Boolean)field(field(activity,"playerPanel"),"dialogOpen"));
        onMain(()->{assertSame(original.get(),engine());assertFalse(engine().getPlayWhenReady());assertTrue(engine().getTrackSelectionParameters().disabledTrackTypes.contains(androidx.media3.common.C.TRACK_TYPE_TEXT));});
    }
    @Test public void playerSourceAndSleepMenusCancelCleanlyAndReleaseDismissesOpenMenus()throws Exception{
        open();live();playFixture();AtomicReference<ExoPlayer> original=new AtomicReference<>();AtomicReference<Dialog> last=new AtomicReference<>();
        onMain(()->{engine().pause();original.set(engine());invoke(field(activity,"playerPanel"),"sourceMenu",new Class<?>[]{});assertTrue(playerDialog() instanceof PlayerMenuDialog);playerDialog().cancel();});
        waitFor(()->!(Boolean)field(field(activity,"playerPanel"),"dialogOpen"));
        onMain(()->{assertSame(original.get(),engine());assertFalse(engine().getPlayWhenReady());invoke(field(activity,"playerPanel"),"sleepMenu",new Class<?>[]{});choose(playerDialog(),"In 30 minutes");});
        waitFor(()->!(Boolean)field(field(activity,"playerPanel"),"dialogOpen"));
        onMain(()->{Object panel=field(activity,"playerPanel");assertEquals(2,field(panel,"sleepChoice"));invoke(panel,"sleepMenu",new Class<?>[]{});last.set(playerDialog());activity.stopPlayer();assertFalse(last.get().isShowing());assertNull(field(activity,"playerPanel"));});
    }
    @Test public void playbackChoicesApplyImmediatelyAndSurvivePlayerRecreation()throws Exception{
        Map<String,?> settings=app.settings.getAll();
        try{
            onMain(()->app.settings.edit().remove("playbackSpeed").remove("pictureSize").apply());
            open();
            playFixture("movie");
            onMain(()->{
                ExoPlayer original=engine();
                original.pause();
                PlayerPanel panel=(PlayerPanel)field(activity,"playerPanel");
                PlayerView video=first(panel.view(),PlayerView.class);
                View button=find(panel.view(),"Playback");
                assertNotNull(button);
                button.performClick();
                choose(playerDialog(),"Playback speed");
                choose(playerDialog(),"1.5×");
                assertEquals(1.5f,engine().getPlaybackParameters().speed,0f);
                button.performClick();
                choose(playerDialog(),"Picture size");
                choose(playerDialog(),"Zoom");
                assertEquals(AspectRatioFrameLayout.RESIZE_MODE_ZOOM,video.getResizeMode());
                activity.miniPlayer();
                assertEquals(AspectRatioFrameLayout.RESIZE_MODE_FIT,video.getResizeMode());
                activity.restorePlayer();
                assertEquals(AspectRatioFrameLayout.RESIZE_MODE_ZOOM,video.getResizeMode());
                assertSame(original,engine());
                assertFalse(engine().getPlayWhenReady());
                activity.stopPlayer();
            });
            playFixture("movie");
            onMain(()->{
                assertEquals(1.5f,engine().getPlaybackParameters().speed,0f);
                PlayerPanel panel=(PlayerPanel)field(activity,"playerPanel");
                assertEquals(AspectRatioFrameLayout.RESIZE_MODE_ZOOM,first(panel.view(),PlayerView.class).getResizeMode());
                activity.stopPlayer();
            });
            playFixture("tv");
            onMain(()->assertEquals(1f,engine().getPlaybackParameters().speed,0f));
        }finally{
            onMain(()->{
                android.content.SharedPreferences.Editor editor=app.settings.edit();
                for(String key:new String[]{"playbackSpeed","pictureSize"}){
                    if(settings.containsKey(key)) editor.putInt(key,(Integer)settings.get(key));
                    else editor.remove(key);
                }
                editor.apply();
            });
        }
    }

    @Test public void themePickerRepaintsBrowseAndRestoresSelectionOnStartup()throws Exception{
        String saved=app.settings.getString("theme",null);
        try{
            onMain(()->app.settings.edit().remove("theme").apply());
            open();
            onMain(()->{
                View originalBrowse=root();
                assertEquals(Glass.Theme.LIQUID,activity.glass().theme());
                int cinema=ambientPixel(originalBrowse);
                root().findViewWithTag("luma.settings").performClick();
                find(root(),"Theme · Liquid Glass").performClick();
                List<?> dialogs=(List<?>)field(activity,"browseDialogs");
                choose((Dialog)dialogs.get(dialogs.size()-1),"Ember");
                assertEquals(Glass.Theme.EMBER,activity.glass().theme());
                assertTrue(find(root(),"Theme · Ember").hasFocus());
                activity.onBackPressed();
                assertSame(originalBrowse,root());
                assertNotEquals(cinema,ambientPixel(root()));
            });
            onMain(activity::finish);
            open();
            onMain(()->assertEquals(Glass.Theme.EMBER,activity.glass().theme()));
        }finally{
            onMain(()->{
                android.content.SharedPreferences.Editor editor=app.settings.edit();
                if(saved==null) editor.remove("theme"); else editor.putString("theme",saved);
                editor.apply();
            });
        }
    }

    private static int ambientPixel(View view){
        Bitmap pixel=Bitmap.createBitmap(1,1,Bitmap.Config.ARGB_8888);
        try{
            view.getBackground().draw(new Canvas(pixel));
            return pixel.getPixel(0,0);
        }finally{pixel.recycle();}
    }

    private void capture(String name)throws Exception{i.waitForIdleSync();Thread.sleep(300);Bitmap image=i.getUiAutomation().takeScreenshot();assertNotNull(image);try(FileOutputStream out=new FileOutputStream(new File(app.getFilesDir(),name))){image.compress(Bitmap.CompressFormat.PNG,100,out);}finally{image.recycle();}}
}
