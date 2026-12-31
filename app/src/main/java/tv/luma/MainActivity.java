package tv.luma;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.*;
import android.util.TypedValue;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
import org.json.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import static tv.luma.Models.*;

public final class MainActivity extends Activity {
    private LumaApp app;
    private Glass g;
    private FrameLayout root,shell,browser;
    private View launchSplash;
    private PlayerPanel playerPanel;
    private MoviePosterRatings movieRatings;
    private AppUpdateScreen updates;
    private TextView returnToPlayer;
    private final Map<String,BrowsePage> browsePages=new LinkedHashMap<>();
    private BrowsePage listing;
    private static final long LIVE_CACHE_MS=120_000L;
    private static final long LIVE_REFRESH_MS=300_000L;
    private static final long HERO_SETTLE_MS=PosterRow.SLIDE_MS+40L;
    private static final long HERO_ARTWORK_WAIT_MS=450L;
    private long nextLiveRefresh;
    private boolean liveRefreshing;
    private final android.util.LruCache<String,LiveCatalogPage> liveCache=new android.util.LruCache<>(24);
    private static final class LiveCatalogPage {
        final long loadedAt=SystemClock.elapsedRealtime();
        final List<Title> titles;
        LiveCatalogPage(List<Title> titles){this.titles=titles;}
    }
    private static final class BrowsePage {
        String key,page;FrameLayout root;LinearLayout rows;View focus,navFocus;
        TextView heroTitle,heroSubtitle,heroDescription;ImageView heroArt;Title hero;
        Catalog catalog;volatile boolean valid=true;
        boolean loading;
        LinearLayout liveStatus;
        LiveGuide guide;
        boolean resumeLive;
        final Map<String,CatalogRow> catalogRows=new LinkedHashMap<>();
        View reorderButton;
        Title heroTarget;
        ImageView previous,logo;LinearLayout actions;View lastCard;
        int heroGeneration;
        View featuredRow;
        boolean userSelected;
        Runnable heroLoad,heroFallback;
        final Map<View,Point> focusedScroll=new LinkedHashMap<>();
    }
    private static final class CatalogRow {
        final Catalog catalog;
        final LinearLayout view;
        final String orderId,name,provider;
        CatalogRow(Catalog catalog,LinearLayout view){
            this(catalog,view,UUID.nameUUIDFromBytes(catalogKey(catalog).getBytes(StandardCharsets.UTF_8)).toString(),
                    catalog.name,catalog.addon.name);
        }
        CatalogRow(Catalog catalog,LinearLayout view,String orderId,String name,String provider){
            this.catalog=catalog;
            this.view=view;
            this.orderId=orderId;
            this.name=name;
            this.provider=provider;
        }
    }

    private final Handler main=new Handler(Looper.getMainLooper());
    private int screen=0,searchSerial=0,pairGeneration=0,sourceRequest=0;
    private String page="Home",pairCode="";
    private boolean active=false,pairing=false,connecting=false;
    private long pairCreated;
    private Runnable pairPoll;
    private TextView pairStatus,pairCodeView,heroTitle,heroSubtitle,heroDescription;
    private ImageView pairQr,heroArt;
    private Title hero;
    private View navFocus;
    private LinearLayout rows;
    private Catalog selectedCatalog;
    private int catalogOffset=0;
    private String homeTab="Home";
    private Dialog sourcesDialog,exitDialog;
    private final List<Dialog> browseDialogs=new ArrayList<>();


    @Override public void onCreate(Bundle state){
        setTheme(R.style.AppTheme);
        super.onCreate(state);
        app=(LumaApp)getApplication();
        g=new Glass(this);
        g.setTheme(Glass.Theme.fromPreference(app.settings.getString("theme","")),null);
        shell=g.root();
        browser=new FrameLayout(this);
        shell.addView(browser,new FrameLayout.LayoutParams(-1,-1));
        returnToPlayer=g.button("Return to player",false,this::restorePlayer);
        returnToPlayer.setPadding(0,0,0,0);shell.getViewTreeObserver().addOnGlobalLayoutListener(()->{
            View logo=browser.findViewWithTag("luma.wordmark");
            if(logo!=null)logo.setVisibility(returnToPlayer.getVisibility()==View.VISIBLE?View.INVISIBLE:View.VISIBLE);
        });g.at(shell,returnToPlayer,186,48,35,30);
        returnToPlayer.setVisibility(View.GONE);
        setContentView(shell);
        shell.getViewTreeObserver().addOnGlobalFocusChangeListener((old,focus)->{
            if(playerPanel!=null&&playerPanel.isMini()&&focus!=null&&!playerPanel.view().hasFocus())
                focus.post(()->{
                    if(focus.hasFocus()&&playerPanel!=null&&playerPanel.isMini())playerPanel.avoidFocus(focus);
                });
        });
        movieRatings=new MoviePosterRatings(browser,app.api);
        movieRatings.enabled=app.settings.getBoolean(NetworkPrivacy.LOOKUP,true);
        Glass.fullscreen(this);
        PlayerActivity.Request pending=getIntent().getBooleanExtra("playPending",false)?app.playback:null;
        if(app.connected()||app.guest||pending!=null)showHome("Home");
        else showPairing();
        if(pending!=null)play(pending.title,pending.videoId,pending.streams,pending.index);
        else if(state==null)showLaunchSplash();
    }

    private void showLaunchSplash(){
        FrameLayout splash=new FrameLayout(this);
        splash.setBackgroundColor(getColor(R.color.luma_launch_background));
        splash.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        ImageView icon=new ImageView(this);
        icon.setImageResource(R.drawable.icon);
        int size=Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP,132,
                getResources().getDisplayMetrics()));
        splash.addView(icon,new FrameLayout.LayoutParams(size,size,Gravity.CENTER));
        launchSplash=splash;
        shell.addView(splash,new FrameLayout.LayoutParams(-1,-1));
        if(hasWindowFocus())dismissLaunchSplash();
    }

    @Override public void onWindowFocusChanged(boolean hasFocus){
        super.onWindowFocusChanged(hasFocus);
        if(hasFocus)dismissLaunchSplash();
    }

    private void dismissLaunchSplash(){
        View splash=launchSplash;
        if(splash==null)return;
        launchSplash=null;
        // The TV can draw the activity while the launcher still covers it.
        main.postDelayed(()->splash.animate().alpha(0f).setDuration(160)
                .withEndAction(()->shell.removeView(splash)).start(),680);
    }
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);if(intent.getBooleanExtra("playPending",false)&&app.playback!=null){PlayerActivity.Request p=app.playback;play(p.title,p.videoId,p.streams,p.index);}}
    @Override protected void onStart(){super.onStart();active=true;if(pairing&&pairPoll!=null)main.post(pairPoll);}
    @Override protected void onResume(){super.onResume();Glass.fullscreen(this);if(playerPanel!=null)playerPanel.onResume();}
    @Override protected void onStop(){super.onStop();active=false;if(playerPanel!=null)playerPanel.onStop();if(pairPoll!=null)main.removeCallbacks(pairPoll);}
    @Override protected void onDestroy(){screen++;invalidateBrowse();if(movieRatings!=null)movieRatings.close();if(playerPanel!=null)playerPanel.release();if(updates!=null)updates.close();main.removeCallbacksAndMessages(null);if(exitDialog!=null)exitDialog.dismiss();for(Dialog dialog:new ArrayList<>(browseDialogs))dialog.dismiss();browseDialogs.clear();super.onDestroy();}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(updates!=null)updates.onResult(request,result);}
    private FrameLayout newScreen(){screen++;pairing=false;pairCode="";navFocus=null;heroTitle=null;hero=null;if(pairPoll!=null)main.removeCallbacks(pairPoll);saveBrowseFocus();root=g.root();browser.removeAllViews();browser.addView(root,new FrameLayout.LayoutParams(-1,-1));return root;}

    private BrowsePage rememberListing(String key){
        BrowsePage p=new BrowsePage();p.key=key;p.page=page;p.root=root;p.rows=rows;p.navFocus=navFocus;
        p.heroTitle=heroTitle;p.heroSubtitle=heroSubtitle;p.heroDescription=heroDescription;p.heroArt=heroArt;p.hero=hero;p.catalog=selectedCatalog;
        browsePages.put(key,p);listing=p;return p;
    }
    private void invalidateBrowse(){for(BrowsePage p:browsePages.values())p.valid=false;browsePages.clear();listing=null;}
    private void saveBrowseFocus(){
        if(listing==null||root!=listing.root)return;
        listing.focus=root.findFocus();
        listing.focusedScroll.clear();
        View ancestor=listing.focus;
        while(ancestor!=null&&ancestor!=root){
            if(ancestor instanceof PosterRow)((PosterRow)ancestor).finishSlide();
            if(ancestor instanceof HorizontalScrollView||ancestor instanceof ScrollView)
                listing.focusedScroll.put(ancestor,new Point(ancestor.getScrollX(),ancestor.getScrollY()));
            ViewParent parent=ancestor.getParent();
            ancestor=parent instanceof View?(View)parent:null;
        }
    }

    private boolean restoreListing(BrowsePage p){
        if(p==null||!p.valid)return false;
        screen++;pairing=false;if(pairPoll!=null)main.removeCallbacks(pairPoll);
        saveBrowseFocus();
        listing=p;root=p.root;rows=p.rows;page=p.page;selectedCatalog=p.catalog;navFocus=p.navFocus;
        heroTitle=p.heroTitle;heroSubtitle=p.heroSubtitle;heroDescription=p.heroDescription;heroArt=p.heroArt;hero=p.hero;
        browser.removeAllViews();browser.addView(root,new FrameLayout.LayoutParams(-1,-1));
        View target=p.focus!=null?p.focus:p.navFocus;
        if(target!=null)root.post(()->{
            if(root!=p.root||!target.isAttachedToWindow())return;
            target.requestFocus();
            restoreBrowseScroll(p);
            if(p.root.isLayoutRequested()&&!p.focusedScroll.isEmpty()){
                p.root.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
                    @Override public boolean onPreDraw(){
                        p.root.getViewTreeObserver().removeOnPreDrawListener(this);
                        if(root==p.root&&target.hasFocus())restoreBrowseScroll(p);
                        return true;
                    }
                });
            }
        });
        return true;
    }

    private static void restoreBrowseScroll(BrowsePage p){
        p.focusedScroll.forEach((view,position)->view.scrollTo(position.x,position.y));
    }
    private void backToBrowse(){if(!restoreListing(listing))showHome(homeTab);}
    private <T> void browseTask(BrowsePage p,Callable<T> call,Consumer<T> success,Consumer<Exception> failure){
        browseTask(p,app.io,call,success,failure);
    }
    private <T> void browseTask(BrowsePage p,Executor worker,Callable<T> call,Consumer<T> success,Consumer<Exception> failure){
        worker.execute(()->{
            if(!p.valid)return;
            try{
                T result=call.call();
                main.post(()->{if(!isDestroyed()&&p.valid)success.accept(result);});
            }catch(Exception e){
                main.post(()->{if(!isDestroyed()&&p.valid)failure.accept(e);});
            }
        });
    }
    Glass glass(){return g;}

    void play(Title title,String id,List<Stream> streams,int index){
        if(playerPanel!=null){playerPanel.release();shell.removeView(playerPanel.view());}
        playerPanel=new PlayerPanel(this,title,id,streams,index);shell.addView(playerPanel.view(),new FrameLayout.LayoutParams(-1,-1));browser.setVisibility(View.INVISIBLE);returnToPlayer.setVisibility(View.GONE);
    }
    void miniPlayer(){if(playerPanel==null)return;backToBrowse();browser.setVisibility(View.VISIBLE);returnToPlayer.setVisibility(View.VISIBLE);playerPanel.setMini(true);}
    void restorePlayer(){if(playerPanel==null)return;browser.setVisibility(View.INVISIBLE);returnToPlayer.setVisibility(View.GONE);playerPanel.setMini(false);}
    void stopPlayer(){if(playerPanel==null)return;boolean full=!playerPanel.isMini();PlayerPanel old=playerPanel;playerPanel=null;old.release();shell.removeView(old.view());browser.setVisibility(View.VISIBLE);returnToPlayer.setVisibility(View.GONE);if(full)backToBrowse();else if(listing!=null&&root==listing.root&&listing.focus!=null)listing.focus.requestFocus();}
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        if(event.getAction()==KeyEvent.ACTION_DOWN&&listing!=null)listing.resumeLive=false;
        if(playerPanel!=null&&playerPanel.dispatchKeyEvent(event))return true;return super.dispatchKeyEvent(event);
    }
    private <T> void task(Callable<T> call,Consumer<T> success,Consumer<Exception> failure){int token=screen;app.io.execute(()->{try{T result=call.call();main.post(()->{if(!isDestroyed()&&screen==token)success.accept(result);});}catch(Exception e){main.post(()->{if(!isDestroyed()&&screen==token)failure.accept(e);});}});}
    private void toast(String text){g.notice(text);}
    private void brand(){LinearLayout row=g.row();row.addView(g.icon("logo",Glass.MINT,29));g.gap(row,10);TextView logo=g.text("luma",27,Glass.WHITE,true);logo.setLetterSpacing(.02f);row.addView(logo);row.setTag("luma.wordmark");g.at(root,row,175,48,52,30);}
    private void footer(String label){TextView hint=g.text(label,12,Glass.MUTED,false);g.at(root,hint,1100,20,56,684);}

    private void showPairing(){
        if(playerPanel!=null)stopPlayer();clearLiveCache();invalidateBrowse();newScreen();page="Connect";pairing=true;connecting=false;brand();
        TextView top=g.text(getPackageName().equals("tv.luma.debug")?"LUMA TV":"LUMA TV   /   PREVIEW",11,Glass.MUTED,true);top.setLetterSpacing(.15f);top.setGravity(Gravity.RIGHT);g.at(root,top,340,24,884,44);
        TextView eyebrow=g.text("ANDROID TV   /   "+UpdatePackage.currentVersion(this),11,Glass.MINT,true);eyebrow.setLetterSpacing(.16f);g.at(root,eyebrow,650,28,80,179);
        TextView headline=g.text("Explore Luma TV.\nPair when ready.",59,Glass.WHITE,true);headline.setLineSpacing(g.u(2),1);headline.setLetterSpacing(-.035f);g.at(root,headline,720,160,76,220);
        TextView intro=g.text("Connect Stremio to bring your library, add-ons\nand the things you’re watching to your TV.",19,Glass.MUTED,false);intro.setLineSpacing(g.u(8),1);g.at(root,intro,650,70,80,402);
        LinearLayout steps=g.row();step(steps,"01","Open your phone’s camera");g.gap(steps,28);step(steps,"02","Scan & connect");g.at(root,steps,660,44,80,504);
        TextView explore=g.button("Browse as guest   →",false,()->{newScreen();showLoading("Opening your cinema…");task(()->{app.refresh();return true;},v->showHome("Home"),e->{toast(StremioClient.readable(e));showPairing();});});g.at(root,explore,276,48,80,586);
        FrameLayout panel=new FrameLayout(this);g.material(panel,32);g.at(root,panel,342,478,850,143);
        TextView scan=g.text("CONNECT WITH STREMIO",11,Glass.MINT,true);scan.setLetterSpacing(.12f);scan.setGravity(Gravity.CENTER);g.at(panel,scan,300,30,21,27);
        FrameLayout qrShell=new FrameLayout(this);qrShell.setBackground(rounded(0xfff9fffc,20));g.at(panel,qrShell,258,258,42,75);
        pairQr=new ImageView(this);pairQr.setScaleType(ImageView.ScaleType.FIT_CENTER);pairQr.setContentDescription("Scan this QR code with your phone to connect Stremio");g.at(qrShell,pairQr,238,238,10,10);
        pairCodeView=g.text("· · · ·",24,Glass.WHITE,true);pairCodeView.setLetterSpacing(.2f);pairCodeView.setGravity(Gravity.CENTER);g.at(panel,pairCodeView,300,36,21,350);
        pairStatus=g.text(app.sessionUnreadable?"Session unavailable. Connect again.":"Creating your secure connection…",12,Glass.MUTED,false);pairStatus.setGravity(Gravity.CENTER);g.at(panel,pairStatus,304,40,19,395);
        TextView url=g.text("Or enter the code at link.stremio.com",11,Glass.MUTED,false);url.setGravity(Gravity.CENTER);g.at(root,url,360,24,842,642);
        TextView regenerate=g.button("New code",false,this::createPairCode);g.at(root,regenerate,124,40,960,82);regenerate.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,g.u(13));
        explore.setNextFocusRightId(regenerate.getId());
        explore.setNextFocusUpId(regenerate.getId());
        regenerate.setNextFocusLeftId(explore.getId());
        regenerate.setNextFocusDownId(explore.getId());
        footer("Press OK to browse without signing in. Press Right for a new pairing code.");explore.requestFocus();createPairCode();
    }
    private void step(LinearLayout parent,String number,String label){TextView n=g.text(number,12,Glass.MINT,true);n.setGravity(Gravity.CENTER);n.setBackground(g.panel(18,false));parent.addView(n,new LinearLayout.LayoutParams(g.u(36),g.u(36)));g.gap(parent,10);parent.addView(g.text(label,13,Glass.WHITE,false));}
    private void createPairCode(){
        if(!pairing||connecting)return;final int generation=++pairGeneration;pairCode="";if(pairPoll!=null)main.removeCallbacks(pairPoll);pairQr.setImageDrawable(null);pairStatus.setText("Creating your secure connection…");pairCodeView.setText("· · · ·");
        task(()->{JSONObject link=app.api.createLink();String url=text(link,"link");if(!url.startsWith("https://link.stremio.com/"))throw new IllegalStateException("Unexpected pairing link");return link;},link->{
            if(generation!=pairGeneration)return;pairCode=text(link,"code");if(pairCode.isEmpty()){pairStatus.setText("Couldn’t create a code. Select New code.");return;}
            pairCreated=System.currentTimeMillis();pairCodeView.setText(pairCode.toUpperCase(Locale.ROOT));
            try{BitMatrix matrix=new MultiFormatWriter().encode(text(link,"link"),BarcodeFormat.QR_CODE,640,640,Collections.singletonMap(EncodeHintType.MARGIN,2));Bitmap bitmap=Bitmap.createBitmap(640,640,Bitmap.Config.ARGB_8888);int[] pixels=new int[640*640];for(int y=0;y<640;y++)for(int x=0;x<640;x++)pixels[y*640+x]=matrix.get(x,y)?0xff112a2e:0xfff9fffc;bitmap.setPixels(pixels,0,640,0,0,640,640);pairQr.setImageBitmap(bitmap);}catch(Exception e){pairStatus.setText("Use the code below to connect.");}
            pairStatus.setText("●  Waiting for your phone");pairStatus.setTextColor(Glass.MINT);startPolling();
        },e->{if(generation!=pairGeneration)return;pairStatus.setText("Can’t connect. Check internet, then select New code.");pairStatus.setTextColor(Glass.MUTED);});
    }
    private void startPolling(){
        final String code=pairCode;final int token=screen;
        pairPoll=()->{
            if(!pairing||!active||screen!=token||!code.equals(pairCode)||connecting)return;
            if(System.currentTimeMillis()-pairCreated>600000){pairStatus.setText("Code expired. Select New code to continue.");return;}
            task(()->app.api.readLink(code),key->{
                if(!code.equals(pairCode))return;
                if(key.isEmpty()){main.postDelayed(pairPoll,2500);return;}
                connecting=true;pairStatus.setText("Connected. Bringing your library in…");
                task(()->{app.connect(key);return true;},v->{toast("Connected to Stremio");showHome("Home");},e->{connecting=false;pairStatus.setText("Couldn’t load your account. Select New code.");});
            },e->{if(e instanceof StremioClient.ApiException){pairStatus.setText("Code expired. Select New code to continue.");return;}pairStatus.setText("Reconnecting…");main.postDelayed(pairPoll,5000);});
        };main.postDelayed(pairPoll,1500);
    }
    private void showLoading(String message){brand();TextView t=g.text(message,28,Glass.WHITE,false);t.setGravity(Gravity.CENTER);g.at(root,t,1000,100,140,290);}
    private Drawable rounded(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(g.u(radius));return d;}

    private void header(String selected){
        FrameLayout top=new FrameLayout(this);

        LinearLayout wordmark=g.row();
        wordmark.addView(g.icon("logo",g.accent(),32));g.gap(wordmark,8);
        wordmark.addView(g.text("luma",26,Glass.WHITE,true));
        g.at(top,wordmark,152,48,50,30);
        wordmark.setTag("luma.wordmark");

        FrameLayout glass=new FrameLayout(this);
        glass.setBackground(g.panel(30,false));
        g.at(top,glass,710,58,230,26);
        View marker=new View(this);
        marker.setBackground(rounded(g.accent(),3));
        g.at(glass,marker,28,3,0,50);
        LinearLayout nav=g.row();
        g.at(glass,nav,694,44,8,6);
        for(String item:new String[]{"Search","Home","Movies","Series","Live","Library"}){
            boolean search=item.equals("Search"),current=item.equals(selected);
            FrameLayout tab=new FrameLayout(this);
            g.focus(tab,23,null);tab.setBackground(null);
            tab.setContentDescription(item);tab.setSelected(current);
            tab.setOnClickListener(v->{if(search)showSearch();else showHome(item);});
            LinearLayout line=g.row();line.setGravity(Gravity.CENTER);
            line.addView(g.icon(item.toLowerCase(Locale.ROOT),Glass.WHITE,19));
            TextView label=g.text(item,16,current?g.accent():Glass.WHITE,current);
            if(!search){g.gap(line,7);line.addView(label);}
            tab.addView(line,new FrameLayout.LayoutParams(-1,-1));
            nav.addView(tab,new LinearLayout.LayoutParams(search?g.u(54):0,-1,search?0:1));
            if(current)navFocus=tab;
            tab.setOnFocusChangeListener((v,on)->{
                v.setBackground(on?g.panel(22,true):null);
                if(on||!nav.hasFocus())marker.post(()->{
                    View anchor=nav.getFocusedChild();
                    if(anchor==null)anchor=nav.findViewWithTag("active");
                    if(anchor!=null)marker.animate().x(nav.getLeft()+anchor.getLeft()+(anchor.getWidth()-marker.getWidth())/2f).setDuration(165).start();
                });
            });
            if(current)tab.setTag("active");
        }
        TextClock clock=new TextClock(this);clock.setTextColor(Glass.WHITE);
        clock.setTextSize(TypedValue.COMPLEX_UNIT_PX,g.u(16));clock.setGravity(Gravity.CENTER);
        g.at(top,clock,122,46,962,31);
        String user=app.connected()?app.accountName.trim():"";
        TextView avatar=g.button(user.isEmpty()?"G":user.substring(0,user.offsetByCodePoints(0,1)).toUpperCase(Locale.ROOT),
                true,()->{if(app.connected())showSettings();else showPairing();});
        avatar.setContentDescription(user.isEmpty()?"Guest · Connect Stremio":"Account settings");
        avatar.setPadding(0,0,0,0);g.at(top,avatar,42,42,1096,34);
        FrameLayout settings=new FrameLayout(this);g.focus(settings,24,null);
        settings.addView(g.icon("settings",Glass.WHITE,22),new FrameLayout.LayoutParams(g.u(22),g.u(22),Gravity.CENTER));
        settings.setContentDescription("Settings and account");settings.setTag("luma.settings");
        settings.setOnClickListener(v->showSettings());g.at(top,settings,46,46,1160,32);

        top.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            final ViewTreeObserver.OnGlobalFocusChangeListener listen=(old,now)->{
                boolean dim=now instanceof PosterCard;
                if(dim!=(old instanceof PosterCard))top.animate().alpha(dim?.42f:1f).setDuration(220).start();
            };
            public void onViewAttachedToWindow(View view){view.getViewTreeObserver().addOnGlobalFocusChangeListener(listen);}
            public void onViewDetachedFromWindow(View view){view.getViewTreeObserver().removeOnGlobalFocusChangeListener(listen);}
        });
        g.at(root,top,1280,94,0,0);
    }
    private void guestLibrary(){
        // Decorative film frames give offline guests an illustrated landing page.
        for(int i=0;i<3;i++){
            FrameLayout frame=new FrameLayout(this);
            int[] tint={0xff6479ba,0xffb98184,0xff268587};
            GradientDrawable cover=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{tint[i],0xff152039,0xff0a1223});
            cover.setCornerRadius(g.u(24));cover.setStroke(g.u(2),0x65ffffff);
            frame.setBackground(cover);frame.setRotation((i-1)*13);
            g.at(root,frame,232,326,714+i*99,162+i*37);
            View glyph=g.icon(i==2?"logo":i==0?"movies":"series",Glass.WHITE,110);
            g.at(frame,glyph,110,110,61,105);
            for(int k=0;k<8;k++){
                View notch=new View(this);notch.setBackground(rounded(0x60ffffff,2));
                g.at(frame,notch,12,9,19+k*26,20);
            }
        }
        TextView section=g.text("YOUR LIBRARY",13,g.accent(),true);section.setLetterSpacing(.18f);
        g.at(root,section,510,26,68,180);
        g.at(root,g.text("All your favourites.\nOne place.",46,Glass.WHITE,true),600,138,64,227);
        TextView help=g.text("Connect Stremio to see your watchlist, saved films\nand series, and pick up where you left off.",18,Glass.MUTED,false);
        g.at(root,help,600,70,68,390);
        TextView pair=g.button("Connect Stremio",true,this::showPairing);
        g.at(root,pair,225,54,68,492);
        TextView browse=g.button("Browse movies",false,()->showHome("Movies"));
        g.at(root,browse,211,54,310,492);
        navFocus.setNextFocusDownId(pair.getId());
        pair.setNextFocusUpId(navFocus.getId());browse.setNextFocusUpId(navFocus.getId());
    }

    private void populateLibrary(BrowsePage p,List<Title> saved){
        List<Title> progress=app.libraryTitles(true);
        List<Title> films=new ArrayList<>(),series=new ArrayList<>(),watchlist=new ArrayList<>();
        for(Title t:saved){
            if("movie".equals(t.type))films.add(t);
            if("series".equals(t.type))series.add(t);
            if(PersonalRows.unstarted(t.json))watchlist.add(t);
        }
        p.rows.removeAllViews();
        libraryRow(p,"Continue watching",progress);
        libraryRow(p,"Watchlist",watchlist);
        libraryRow(p,"Movies",films);
        libraryRow(p,"Series",series);
        if(p.rows.getChildCount()==0)empty(p.rows,"Your library is ready","Save a movie or series from its details page.","Explore movies",()->showHome("Movies"));
    }
    private void libraryRow(BrowsePage p,String label,List<Title> titles){
        if(titles.isEmpty())return;
        addTitleRow(p.rows,label,titles,titles.size()>30?()->showLibraryShelf(label,titles):null,p);
        if(p.heroTarget==null)updateHero(p,titles.get(0));
    }

    private void showLibraryShelf(String label,List<Title> titles){
        newScreen();
        page="LibraryShelf";
        brand();
        g.at(root,g.text(label,32,Glass.WHITE,true),900,54,54,85);
        TextView back=g.button("←  Back",false,this::backToBrowse);
        g.at(root,back,130,46,1098,30);
        ScrollView scroll=new ScrollView(this);
        LinearLayout content=g.column();
        scroll.addView(content);
        g.at(root,scroll,1180,555,50,150);
        appendShelf(content,titles,0);
        content.getChildAt(0).requestFocus();
    }

    private void appendShelf(LinearLayout content,List<Title> titles,int offset){
        int end=Math.min(offset+32,titles.size());
        addGrid(content,titles.subList(offset,end));
        if(end<titles.size()){
            TextView more=g.button("Load more",false,()->{});
            more.setOnClickListener(v->{
                content.removeView(v);
                int first=content.getChildCount();
                appendShelf(content,titles,end);
                content.getChildAt(first).requestFocus();
            });
            content.addView(more);
        }
    }

    private void setupHero(BrowsePage p){
        p.previous=new ImageView(this);p.previous.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(p.previous,0,new FrameLayout.LayoutParams(-1,-1));
        p.logo=new ImageView(this);p.logo.setScaleType(ImageView.ScaleType.FIT_START);
        g.at(root,p.logo,395,100,56,138);
        LinearLayout buttons=g.row();p.actions=buttons;buttons.setVisibility(View.GONE);
        TextView play=g.button("Play",true,()->{
            Title t=p.hero;
            if("series".equals(t.type))showDetails(t,null);
            else findStreams(t,t.id,null,false);
        });
        TextView trailer=g.button("Trailer",false,()->openTrailer(p.hero));
        TextView details=g.button("Details",false,()->showDetails(p.hero,null));
        for(TextView button:new TextView[]{play,trailer,details}){
            button.setMinHeight(0);g.pad(button,16,4);
            buttons.addView(button,new LinearLayout.LayoutParams(g.u(126),g.u(44)));g.gap(buttons,16);
            button.setNextFocusUpId(p.navFocus.getId());
            button.setOnKeyListener((v,key,event)->{
                if(key!=KeyEvent.KEYCODE_DPAD_DOWN||event.getAction()!=KeyEvent.ACTION_DOWN)return false;
                return p.lastCard!=null&&p.lastCard.isAttachedToWindow()&&p.lastCard.requestFocus();
            });
        }
        g.at(root,buttons,520,54,56,326);
    }

    private void openTrailer(Title t){
        String id=trailerId(t.json);
        if(id!=null){launchTrailer(id);return;}
        toast("Looking for a trailer…");
        task(()->app.api.meta(app.addons,t),meta->{
            String video=trailerId(meta.json);
            if(video==null)toast("No trailer supplied for this title.");
            else launchTrailer(video);
        },e->toast("Trailer unavailable."));
    }
    private String trailerId(JSONObject metadata){
        for(String field:new String[]{"trailerStreams","trailers"})
            for(JSONObject clip:objects(metadata.optJSONArray(field))){
                String id=text(clip,"ytId");
                if(id.isEmpty()&&"Trailer".equalsIgnoreCase(text(clip,"type")))id=text(clip,"source");
                if(id.matches("[a-zA-Z0-9_-]{11}"))return id;
            }
        return null;
    }
    private void launchTrailer(String id){
        startActivity(new Intent(this,TrailerActivity.class).putExtra("video",id));
    }
    void refreshPersonalRowsOnReturn(){
        for(String tab:new String[]{"Home","Movies","Series","Library"}){
            BrowsePage p=browsePages.remove("home:"+tab);
            if(p!=null)p.valid=false;
        }
    }
    private void removeContinuing(Title t){
        modal(GlassDialog.confirm(g,"Remove from Continue watching?",
                t.name+" will be hidden on this TV. Your library and playback position stay unchanged. Watching it again brings it back on this TV.",
                "Cancel","Remove",()->{
                    app.hideFromContinue(t);
                    refreshPersonalRowsOnReturn();
                    showHome(homeTab);
                    toast("Removed from Continue watching");
                })).show();
    }
    private void showHome(String selected){
        if(!selected.equals(homeTab))invalidateBrowse();
        if(restoreListing(browsePages.get("home:"+selected)))return;
        newScreen();page=selected;homeTab=selected;header(selected);
        if("Library".equals(selected)&&!app.connected()){
            guestLibrary();
            navFocus.requestFocus();
            return;
        }
        heroArt=new ImageView(this);heroArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(heroArt,0,new FrameLayout.LayoutParams(-1,-1));
        View scrim=new View(this);scrim.setBackground(g.heroShade(false));root.addView(scrim,1,new FrameLayout.LayoutParams(-1,-1));
        View bottomFade=new View(this);bottomFade.setBackground(g.heroShade(true));FrameLayout.LayoutParams fade=new FrameLayout.LayoutParams(-1,g.u(450));fade.topMargin=g.u(270);root.addView(bottomFade,2,fade);
        String sectionName="Library".equals(selected)?app.accountName+"  /  Library":selected;
        TextView eyebrow=g.text(sectionName.toUpperCase(Locale.ROOT),12,g.accent(),true);eyebrow.setLetterSpacing(.14f);eyebrow.setSingleLine(true);g.at(root,eyebrow,650,24,56,110);
        heroTitle=g.text("Library".equals(selected)?"Your saved titles":"Live".equals(selected)?"Live TV":"Discover "+("Home".equals(selected)?"something new":selected.toLowerCase(Locale.ROOT)),40,Glass.WHITE,true);
        heroTitle.setGravity(Gravity.CENTER_VERTICAL);heroTitle.setLetterSpacing(-.025f);heroTitle.setMaxLines(2);heroTitle.setEllipsize(TextUtils.TruncateAt.END);g.at(root,heroTitle,650,108,54,136);
        heroSubtitle=g.text("",14,Glass.MINT,false);heroSubtitle.setSingleLine(true);g.at(root,heroSubtitle,680,24,56,247);
        heroDescription=g.text("",15,Glass.WHITE,false);heroDescription.setMaxLines(2);heroDescription.setEllipsize(TextUtils.TruncateAt.END);g.at(root,heroDescription,600,48,56,275);
        ScrollView scroll=new ScrollView(this);scroll.setClipChildren(true);scroll.setClipToPadding(true);scroll.setVerticalScrollBarEnabled(false);scroll.setFillViewport(false);rows=g.column();rows.setPadding(g.u(50),g.u(12),g.u(50),g.u(35));scroll.addView(rows);g.at(root,scroll,1280,291,0,386);
        if(!"Library".equals(selected))footer("Live".equals(selected)
                ?"↑  Programme guide      ← →  Channels      OK  Details"
                :"↑  Actions from first row      ← →  Titles      OK  Details      ←  View all from first title");
        if(navFocus!=null)navFocus.requestFocus();
        final BrowsePage p=rememberListing("home:"+selected);
        setupHero(p);
        if(p.navFocus!=null)p.navFocus.setOnKeyListener((view,key,event)->{
            if(key!=KeyEvent.KEYCODE_DPAD_DOWN||event.getAction()!=KeyEvent.ACTION_DOWN)return false;
            if(p.guide!=null&&p.guide.focus())return true;
            List<PosterRow> posterRows=new ArrayList<>();
            collectPosterRows(p.rows,posterRows);
            return !posterRows.isEmpty()&&posterRows.get(0).titles.get(0).requestFocus();
        });
        if(!"Library".equals(selected)){
            TextView reorder=g.button("Reorder rows",false,()->showRowOrder(p,null));
            reorder.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,g.u(14));
            reorder.setPadding(0,0,0,0);
            reorder.setVisibility(View.INVISIBLE);
            g.at(root,reorder,154,42,1040,106);
            p.reorderButton=reorder;
        }
        if("Library".equals(selected)){
            populateLibrary(p,app.libraryTitles(false));
            browseTask(p,()->{app.refresh();return app.libraryTitles(false);},items->{
                if(!p.rows.hasFocus())populateLibrary(p,items);
            },e->toast("Showing saved library. "+StremioClient.readable(e)));return;
        }
        if(app.connected()&&!app.privateViewing()&&!"Live".equals(selected)){
            PersonalRows personal=app.personalRows(selected);
            personalRow(p,"continue-watching","Continue watching",personal.continuing);
            personalRow(p,"watchlist","Watchlist",personal.watchlist);
        }
        if("Live".equals(selected)){
            p.resumeLive=app.connected()&&!app.privateViewing()&&playerPanel==null&&app.settings.getBoolean(LiveGuide.key(app,"resume"),false);
            showLive(p);return;
        }
        if(!app.addons.isEmpty()){loadCatalogRows(selected,p);return;}
        TextView loading=g.text("Finding something good…",18,Glass.MUTED,false);rows.addView(loading);
        browseTask(p,()->{app.refresh();return true;},v->{p.rows.removeView(loading);loadCatalogRows(selected,p);},
                e->{p.rows.removeView(loading);if(!app.addons.isEmpty())loadCatalogRows(selected,p);
                else empty(p.rows,"Your cinema couldn’t load",StremioClient.readable(e),"Try again",()->refreshHome(selected));});
    }

    private void personalRow(BrowsePage p,String key,String label,List<Title> items){
        if(items.isEmpty())return;
        LinearLayout section=g.column();
        p.rows.addView(section);
        p.catalogRows.put(key,new CatalogRow(null,section,key,label,"Your library"));
        addTitleRow(section,label,items,items.size()>30?()->showLibraryShelf(label,items):null,p);
        if(p.featuredRow==null){
            p.featuredRow=section;
            updateHero(p,items.get(0));
        }
    }

    private void clearLiveCache(){
        liveCache.evictAll();
        nextLiveRefresh=0;
    }

    private void refreshHome(String selected){
        task(()->{app.refresh();return true;},v->{
            liveCache.evictAll();
            nextLiveRefresh=SystemClock.elapsedRealtime()+LIVE_REFRESH_MS;
            invalidateBrowse();showHome(selected);
        },e->toast(StremioClient.readable(e)));
    }

    private void showLive(BrowsePage p){
        p.guide=new LiveGuide(g,app,p.rows,t->findStreams(t,t.id,null,false),t->{p.userSelected=true;updateHero(p,t);});
        p.liveStatus=g.column();
        p.rows.addView(p.liveStatus);
        boolean refresh=app.connected()||app.addons.isEmpty();
        long now=SystemClock.elapsedRealtime();
        boolean startRefresh=refresh&&!liveRefreshing&&now>=nextLiveRefresh;
        syncLiveRows(p,startRefresh||liveRefreshing);
        if(!startRefresh)return;

        liveRefreshing=true;
        nextLiveRefresh=now+LIVE_REFRESH_MS;
        String session=app.authKey;
        app.io.execute(()->{
            Exception error=null;
            try{app.refreshAddons();}catch(Exception failure){error=failure;}
            Exception result=error;
            main.post(()->{
                liveRefreshing=false;
                if(isDestroyed()||!session.equals(app.authKey))return;
                if(result!=null)nextLiveRefresh=0;
                BrowsePage live=browsePages.get("home:Live");
                if(live==null||!live.valid)return;
                syncLiveRows(live,false);
                if(result!=null&&live.catalogRows.isEmpty()){
                    live.liveStatus.removeAllViews();
                    empty(live.liveStatus,"Live couldn’t load",StremioClient.readable(result),"Try again",()->refreshHome("Live"));
                }
            });
        });
    }

    private void syncLiveRows(BrowsePage p,boolean refreshing){
        Map<String,Catalog> catalogs=new LinkedHashMap<>();
        for(Catalog catalog:app.api.catalogs(app.addons)){
            if(catalog.matches("Live"))catalogs.putIfAbsent(catalogKey(catalog),catalog);
        }
        p.guide.retain(catalogs.values());
        p.catalogRows.entrySet().removeIf(entry->{
            if(catalogs.containsKey(entry.getKey()))return false;
            p.rows.removeView(entry.getValue().view);
            liveCache.remove(entry.getKey());
            return true;
        });
        Set<CatalogRow> added=new HashSet<>();
        catalogs.forEach((key,catalog)->{
            if(!p.catalogRows.containsKey(key))added.add(addCatalogSection(p,catalog));
        });
        applyCatalogOrder(p);
        for(CatalogRow row:orderedRows(p)){
            if(added.contains(row))loadCatalogRow(p.page,p,row.catalog,row.view);
        }

        p.liveStatus.removeAllViews();
        if(!catalogs.isEmpty())return;
        if(refreshing){
            p.liveStatus.addView(g.text("Finding live channels…",18,Glass.MUTED,false));
            return;
        }
        empty(p.liveStatus,"Bring your channels along","Enable a live catalog in Stremio, then refresh Luma.",
                "Refresh add-ons",()->refreshHome("Live"));
    }

    private static String catalogKey(Catalog catalog){
        return StremioClient.resourceUrl(catalog.addon,"catalog",catalog.type,catalog.id,"");
    }

    private void loadCatalogRows(String selected,BrowsePage p){
        int count=0;
        for(Catalog catalog:app.api.catalogs(app.addons)){
            if(!catalog.matches(selected))continue;
            addCatalogSection(p,catalog);
            if(++count==12)break;
        }
        applyCatalogOrder(p);
        for(CatalogRow row:orderedRows(p)){
            if(row.catalog!=null)loadCatalogRow(p.page,p,row.catalog,row.view);
        }
        if(count==0)empty(p.rows,"No catalogs here yet","Add a compatible catalog in Stremio, then refresh Luma.",
                "Refresh add-ons",()->refreshHome(selected));
    }

    private CatalogRow addCatalogSection(BrowsePage p,Catalog catalog){
        String key=catalogKey(catalog);
        CatalogRow existing=p.catalogRows.get(key);
        if(existing!=null)return existing;
        LinearLayout section=g.column();
        p.rows.addView(section);
        CatalogRow row=new CatalogRow(catalog,section);
        p.catalogRows.put(key,row);
        section.addView(g.text(catalog.name+"  ·  "+catalog.addon.name,13,Glass.MUTED,false));
        g.spacer(section,18);
        return row;
    }

    private List<String> savedRowOrder(BrowsePage p){
        List<String> saved=new ArrayList<>();
        try{
            JSONArray ids=new JSONArray(app.settings.getString("catalogOrder."+p.page,"[]"));
            for(int n=0;n<ids.length();n++)saved.add(ids.getString(n));
        }catch(JSONException ignored){}
        return saved;
    }

    private List<CatalogRow> orderedRows(BrowsePage p){
        List<CatalogRow> rows=new ArrayList<>(p.catalogRows.values());
        Map<String,Integer> rank=new HashMap<>();
        for(String id:savedRowOrder(p))rank.putIfAbsent(id,rank.size());
        rows.sort(Comparator.comparingInt(row->rank.getOrDefault(row.orderId,Integer.MAX_VALUE)));
        return rows;
    }

    private void applyCatalogOrder(BrowsePage p){
        List<CatalogRow> ordered=orderedRows(p);
        if(p.guide!=null){
            List<Catalog> catalogs=new ArrayList<>();
            for(CatalogRow row:ordered)catalogs.add(row.catalog);
            p.guide.order(catalogs);
        }
        int position=p.rows.getChildCount()-ordered.size();
        View focused=p.rows.findFocus();
        for(CatalogRow row:ordered){
            if(p.rows.indexOfChild(row.view)!=position){
                p.rows.removeView(row.view);
                p.rows.addView(row.view,position);
            }
            position++;
        }
        if(focused!=null&&focused.isAttachedToWindow()&&!focused.hasFocus())focused.requestFocus();
        p.reorderButton.setVisibility(ordered.size()>1?View.VISIBLE:View.INVISIBLE);
    }

    private void showRowOrder(BrowsePage p,String selected){
        if(!p.valid)return;
        List<CatalogRow> rows=orderedRows(p);
        if(rows.size()<2)return;
        List<GlassDialog.Choice> choices=new ArrayList<>();
        int focused=0;
        for(int n=0;n<rows.size();n++){
            CatalogRow row=rows.get(n);
            choices.add(new GlassDialog.Choice((n+1)+". "+row.name,row.provider));
            if(row.orderId.equals(selected))focused=n;
        }
        modal(GlassDialog.choices(g,"Reorder "+p.page+" rows","Choose a row to move.",choices,focused,
                index->showRowMoves(p,rows.get(index)))).show();
    }

    private void showRowMoves(BrowsePage p,CatalogRow row){
        if(!p.valid)return;
        List<CatalogRow> rows=orderedRows(p);
        int index=rows.indexOf(row);
        if(index<0){showRowOrder(p,null);return;}
        List<GlassDialog.Choice> choices=new ArrayList<>();
        List<Integer> positions=new ArrayList<>();
        if(index>0){choices.add(new GlassDialog.Choice("Move up"));positions.add(index-1);}
        if(index<rows.size()-1){choices.add(new GlassDialog.Choice("Move down"));positions.add(index+1);}
        if(index>1){choices.add(new GlassDialog.Choice("Move to top"));positions.add(0);}
        if(index<rows.size()-2){choices.add(new GlassDialog.Choice("Move to bottom"));positions.add(rows.size()-1);}
        choices.add(new GlassDialog.Choice("Back to row order"));
        modal(GlassDialog.choices(g,row.name,"",choices,-1,choice->{
            if(choice<positions.size())saveRowMove(p,row,rows.get(positions.get(choice)),positions.get(choice)<index);
            showRowOrder(p,row.orderId);
        })).show();
    }

    private void saveRowMove(BrowsePage p,CatalogRow row,CatalogRow anchor,boolean before){
        if(!p.valid)return;
        List<CatalogRow> ordered=orderedRows(p);
        if(!ordered.contains(row)||!ordered.contains(anchor))return;
        ordered.remove(row);
        ordered.add(ordered.indexOf(anchor)+(before?0:1),row);
        List<String> visible=new ArrayList<>();
        for(CatalogRow moved:ordered)visible.add(moved.orderId);
        // Retain positions for providers that are temporarily absent.
        Iterator<String> remaining=visible.iterator();
        JSONArray saved=new JSONArray();
        for(String id:savedRowOrder(p)){
            if(!visible.contains(id))saved.put(id);
            else if(remaining.hasNext())saved.put(remaining.next());
        }
        while(remaining.hasNext())saved.put(remaining.next());
        app.settings.edit().putString("catalogOrder."+p.page,saved.toString()).apply();
        applyCatalogOrder(p);
    }

    private void loadCatalogRow(String selected,BrowsePage p,Catalog catalog,LinearLayout section){
        boolean live="Live".equals(selected);
        String key=catalogKey(catalog);
        LiveCatalogPage cached=live?liveCache.get(key):null;
        if(cached!=null&&SystemClock.elapsedRealtime()-cached.loadedAt<LIVE_CACHE_MS){
            renderCatalogRow(selected,p,catalog,section,cached.titles);
            return;
        }
        browseTask(p,live?app.liveCatalogIo:app.io,()->app.api.catalog(catalog,"",0),items->{
            if(section.getParent()!=p.rows)return;
            if(live&&!items.isEmpty())liveCache.put(key,new LiveCatalogPage(new ArrayList<>(items.subList(0,Math.min(30,items.size())))));
            renderCatalogRow(selected,p,catalog,section,items);
        },e->{
            if(section.getParent()!=p.rows)return;
            section.removeAllViews();
            section.addView(g.button(catalog.name+" · Retry",false,()->loadCatalogRow(selected,p,catalog,section)));
            g.spacer(section,15);
        });
    }

    private void renderCatalogRow(String selected,BrowsePage p,Catalog catalog,LinearLayout section,List<Title> items){
        if(p.guide!=null){
            p.guide.set(catalog,items);
            if(p.resumeLive&&p.valid&&root==p.root&&!p.userSelected&&playerPanel==null){
                Title last=LiveGuide.lastChannel(app,items);
                if(last!=null){
                    p.resumeLive=false;
                    main.post(()->{
                        if(p.valid&&root==p.root&&playerPanel==null&&!p.userSelected&&!app.privateViewing()
                                &&app.connected()&&(sourcesDialog==null||!sourcesDialog.isShowing())&&browseDialogs.isEmpty()&&!isDestroyed())
                            findStreams(last,last.id,null,false);
                    });
                }
            }
        }
        section.removeAllViews();
        if(items.isEmpty()){
            section.addView(g.text(catalog.name+" · Nothing here yet",14,Glass.MUTED,false));
            g.spacer(section,20);
            return;
        }
        String suffix="Home".equals(selected)?" · "+("series".equals(catalog.type)?"Series":"movie".equals(catalog.type)?"Movies":catalog.type):"";
        addTitleRow(section,catalog.name+suffix,items,()->showCatalog(catalog),p);
        // Requests complete out of order. Follow the first nonempty shelf until the viewer takes over.
        if(!p.userSelected&&(p.featuredRow==null||p.featuredRow.getParent()!=p.rows
                ||p.rows.indexOfChild(section)<p.rows.indexOfChild(p.featuredRow))){
            p.featuredRow=section;
            updateHero(p,items.get(0));
        }
    }

    private void updateHero(BrowsePage p,Title title){
        if(!p.valid||p.heroTitle==null||p.heroTarget==title)return;
        boolean first=p.heroTarget==null;
        p.heroTarget=title;
        int generation=++p.heroGeneration;
        if(p.heroLoad!=null)main.removeCallbacks(p.heroLoad);
        if(p.heroFallback!=null)main.removeCallbacks(p.heroFallback);
        if(p.hero==title)return;

        String image=title.background;
        if(liveType(title.type)){
            String currentArt=Programme.read(title.json,System.currentTimeMillis()).art;
            if(!currentArt.isEmpty())image=currentArt;
        }
        if(image.isEmpty())image=text(title.json,"landscapePoster");
        if(image.isEmpty()&&title.id.startsWith("tt"))image="https://images.metahub.space/background/large/"+StremioClient.path(title.id)+"/img";
        String artwork=image;
        p.heroLoad=()->{
            if(!p.valid||p.heroGeneration!=generation)return;
            if(artwork.isEmpty()){
                presentHero(p,title,null);
                return;
            }
            p.heroFallback=()->{
                if(p.valid&&p.heroGeneration==generation)presentHero(p,title,null);
            };
            main.postDelayed(p.heroFallback,HERO_ARTWORK_WAIT_MS);
            ArtworkLoader.load(this,artwork,g.u(1100),false,bitmap->{
                if(!p.valid||p.heroGeneration!=generation)return;
                main.removeCallbacks(p.heroFallback);
                if(p.hero!=title)presentHero(p,title,bitmap);
                else if(bitmap!=null)showHeroArtwork(p,bitmap);
            });
        };
        if(first)p.heroLoad.run();
        else main.postDelayed(p.heroLoad,HERO_SETTLE_MS);
    }

    private void presentHero(BrowsePage p,Title title,Bitmap bitmap){
        p.hero=title;
        p.heroTitle.setText(title.name);
        if(p.logo!=null){
            p.heroTitle.setVisibility(View.VISIBLE);
            p.logo.setImageDrawable(null);
            String logo=text(title.json,"logo");
            if(!logo.isEmpty())ArtworkLoader.load(this,logo,g.u(400),false,art->{
                if(!p.valid||p.hero!=title||art==null)return;
                p.logo.setImageBitmap(art);
                p.heroTitle.setVisibility(View.INVISIBLE);
            });
            boolean live=liveType(title.type);
            p.actions.setVisibility(live?View.GONE:View.VISIBLE);
            TextView action=(TextView)p.actions.getChildAt(0);
            String label="series".equals(title.type)?"Episodes":"Play";
            action.setText(label);action.setContentDescription(label);
        }
        String type="series".equals(title.type)?"SERIES":"movie".equals(title.type)?"FILM":title.type.toUpperCase(Locale.ROOT);
        String rating=imdbRating(title.json);
        String remaining=onDemand(title.type)&&!app.privateViewing()?PosterInfo.remaining(title.json.optJSONObject("state")):"";
        p.heroSubtitle.setText(type+(title.year.isEmpty()?"":"   ·   "+title.year)+(rating.isEmpty()?"":"   ·   IMDb "+rating)+(remaining.isEmpty()?"":"   ·   "+remaining));
        p.heroDescription.setText(title.description.isEmpty()?"Press OK to explore this title, find a source and settle in.":title.description);
        if(liveType(title.type)){
            Programme schedule=Programme.read(title.json,System.currentTimeMillis());
            p.heroSubtitle.setText(schedule.now.isEmpty()?"LIVE TV":"ON NOW   ·   "+schedule.now);
            if(!schedule.next.isEmpty())p.heroDescription.setText("Up next   ·   "+schedule.next);
            else if(title.description.isEmpty())p.heroDescription.setText("Open the programme guide to browse channels and save favourites.");
        }
        showHeroArtwork(p,bitmap);
    }

    private void showHeroArtwork(BrowsePage p,Bitmap bitmap){
        p.heroArt.animate().cancel();
        if(p.previous!=null){
            p.previous.animate().cancel();
            p.previous.setImageDrawable(p.heroArt.getDrawable());
            p.previous.setAlpha(p.heroArt.getAlpha());
            p.previous.animate().alpha(0f).setDuration(340).withEndAction(()->p.previous.setImageDrawable(null)).start();
        }
        if(root==p.root)g.adapt(bitmap);
        p.heroArt.setImageBitmap(bitmap);
        if(bitmap==null)p.heroArt.setImageDrawable(null);
        p.heroArt.setAlpha(0f);
        if(bitmap!=null)p.heroArt.animate().alpha(.91f).setDuration(340).start();
    }

    private void addTitleRow(LinearLayout parent,String name,List<Title> titles,Runnable more){addTitleRow(parent,name,titles,more,listing);}
    private void addTitleRow(LinearLayout parent,String name,List<Title> titles,Runnable more,BrowsePage p){
        LinearLayout label=g.row();
        TextView heading=g.text(name,20,Glass.WHITE,true);
        label.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        boolean continuing="Continue watching".equals(name);
        if(continuing)label.addView(g.text("Hold OK to remove    ",13,Glass.MUTED,false));
        TextView all=more==null?null:g.button("View all  →",false,more);
        if(all!=null){
            all.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,g.u(12));
            all.setMinHeight(0);
            all.setPadding(g.u(15),g.u(7),g.u(15),g.u(7));
            label.addView(all,new LinearLayout.LayoutParams(-2,g.u(32)));
        }
        parent.addView(label);
        g.spacer(parent,12);
        PosterRow row=new PosterRow(g);
        for(Title title:titles.subList(0,Math.min(30,titles.size()))){
            PosterCard card=titleCard(title,()->{if(p!=null){p.userSelected=true;updateHero(p,title);}});
            if(continuing)card.setOnLongClickListener(view->{removeContinuing(title);return true;});
            row.titles.add(card);
            row.cards.addView(card,new LinearLayout.LayoutParams(g.u(PosterCard.WIDTH),g.u(PosterCard.HEIGHT)));
            g.gap(row.cards,17);
            card.setOnKeyListener((view,key,event)->event.getAction()==KeyEvent.ACTION_DOWN
                    &&movePosterFocus(p,row,card,all,key));
        }
        if(all!=null&&!row.titles.isEmpty()){
            PosterCard first=row.titles.get(0);
            all.setNextFocusRightId(first.getId());
            all.setNextFocusDownId(first.getId());
        }
        parent.addView(row,new LinearLayout.LayoutParams(-1,g.u(PosterCard.HEIGHT+20)));
        g.spacer(parent,20);
    }

    private boolean movePosterFocus(BrowsePage p,PosterRow row,PosterCard card,View all,int key){
        if(key==KeyEvent.KEYCODE_DPAD_LEFT||key==KeyEvent.KEYCODE_DPAD_RIGHT){
            int offset=key==KeyEvent.KEYCODE_DPAD_LEFT?-1:1;
            int next=row.titles.indexOf(card)+offset;
            if(next>=0&&next<row.titles.size())row.focusTitle(row.titles.get(next));
            else if(next<0&&all!=null){row.finishSlide();all.requestFocus();}
            return true;
        }
        if(p==null||!p.valid||(key!=KeyEvent.KEYCODE_DPAD_UP&&key!=KeyEvent.KEYCODE_DPAD_DOWN))return false;

        row.finishSlide();
        List<PosterRow> posterRows=new ArrayList<>();
        collectPosterRows(p.rows,posterRows);
        int current=posterRows.indexOf(row);
        if(current<0)return false;
        int next=current+(key==KeyEvent.KEYCODE_DPAD_UP?-1:1);
        if(next<0){
            if(p.guide!=null&&p.guide.focus())return true;
            if(p.actions!=null&&p.hero!=p.heroTarget&&p.heroTarget!=null){
                // Do not let the remote start the previous title during the artwork debounce.
                presentHero(p,p.heroTarget,null);
            }
            if(p.actions!=null&&p.actions.getVisibility()==View.VISIBLE){
                p.lastCard=card;
                return p.actions.getChildAt(0).requestFocus();
            }
            return p.navFocus!=null&&p.navFocus.requestFocus();
        }
        if(next<posterRows.size()){
            PosterRow target=posterRows.get(next);
            int[] origin=new int[2];
            card.getLocationInWindow(origin);
            int currentCenter=origin[0]+card.getWidth()/2;
            target.cards.getLocationInWindow(origin);
            int relativeCenter=currentCenter-origin[0];
            PosterCard nearest=target.titles.get(0);
            int distance=Integer.MAX_VALUE;
            for(PosterCard candidate:target.titles){
                int candidateDistance=Math.abs(candidate.getLeft()+candidate.getWidth()/2-relativeCenter);
                if(candidateDistance<distance){
                    nearest=candidate;
                    distance=candidateDistance;
                }
            }
            return nearest.requestFocus();
        }
        return false;
    }

    private static void collectPosterRows(LinearLayout container,List<PosterRow> result){
        for(int i=0;i<container.getChildCount();i++){
            View child=container.getChildAt(i);
            if(child instanceof PosterRow){
                PosterRow row=(PosterRow)child;
                if(row.isShown()&&!row.titles.isEmpty())result.add(row);
            }else if(child instanceof LinearLayout){
                collectPosterRows((LinearLayout)child,result);
            }
        }
    }

    private void empty(LinearLayout parent,String title,String message,String action,Runnable click){LinearLayout panel=g.column();g.pad(panel,22,20);g.material(panel,22);panel.addView(g.text(title,23,Glass.WHITE,true));g.spacer(panel,10);panel.addView(g.text(message,15,Glass.MUTED,false));g.spacer(panel,18);panel.addView(g.button(action,false,click),new LinearLayout.LayoutParams(-2,g.u(45)));parent.addView(panel,new LinearLayout.LayoutParams(-1,-2));}

    private void showCatalog(Catalog catalog){
        String key="catalog:"+catalog.addon.base+":"+catalog.type+":"+catalog.id;if(restoreListing(browsePages.get(key)))return;
        newScreen();page="Catalog";selectedCatalog=catalog;catalogOffset=0;brand();TextView back=g.button("←  Back",false,()->showHome(homeTab));g.at(root,back,130,46,1098,30);g.at(root,g.text(catalog.name,38,Glass.WHITE,true),1000,55,54,113);g.at(root,g.text(catalog.addon.name+"  ·  "+catalog.type,14,Glass.MUTED,false),1000,28,56,175);
        ScrollView scroller=new ScrollView(this);rows=g.column();g.pad(rows,50,12);scroller.addView(rows);g.at(root,scroller,1280,445,0,221);rememberListing(key);loadCatalogPage(catalog,0);back.requestFocus();footer("Choose a title with your remote.");
    }
    private void loadCatalogPage(Catalog c,int offset){
        final BrowsePage p=listing;if(p==null||!p.valid||p.loading)return;p.loading=true;
        TextView loading=g.text("Loading titles…",17,Glass.MUTED,false);p.rows.addView(loading);
        browseTask(p,()->app.api.catalog(c,"",offset),items->{p.loading=false;p.rows.removeView(loading);addGrid(p.rows,items);if(items.isEmpty())p.rows.addView(g.text("You’ve reached the end.",15,Glass.MUTED,false));else if(c.supportsExtra("skip")){TextView more=g.button("Load more",false,()->{});more.setOnClickListener(v->{p.rows.removeView(more);loadCatalogPage(c,offset+items.size());});p.rows.addView(more);}},e->{p.loading=false;p.rows.removeView(loading);TextView retry=g.button("Try loading again",false,()->{});retry.setOnClickListener(v->{p.rows.removeView(retry);loadCatalogPage(c,offset);});p.rows.addView(retry);});
    }
    private void addGrid(LinearLayout parent,List<Title> titles){
        LinearLayout line=null;
        int used=0;
        int slotWidth=PosterCard.WIDTH+17;
        for(Title title:titles){
            if(line==null||used+slotWidth>1168){
                line=g.row();
                line.setGravity(Gravity.TOP);
                line.setPadding(g.u(6),g.u(8),g.u(6),g.u(16));
                parent.addView(line);
                used=0;
            }
            PosterCard card=titleCard(title,null);
            line.addView(card,new LinearLayout.LayoutParams(g.u(PosterCard.WIDTH),g.u(PosterCard.HEIGHT)));
            g.gap(line,17);
            used+=slotWidth;
        }
    }

    private PosterCard titleCard(Title title,Runnable focused){
        PosterCard card=new PosterCard(g,title,focused,selected->showDetails(title,selected));
        String id=title.imdbMovieId();
        if(!id.isEmpty()&&imdbRating(title.json).isEmpty())movieRatings.watch(card,id);
        return card;
    }

    private void showSearch(){
        if(restoreListing(browsePages.get("search")))return;newScreen();page="Search";brand();TextView back=g.button("←  Back",false,()->showHome(homeTab));g.at(root,back,130,46,1098,30);g.at(root,g.text("Find your next obsession.",36,Glass.WHITE,true),1000,55,54,110);
        EditText input=new EditText(this);input.setSingleLine();input.setTextColor(Glass.WHITE);input.setHintTextColor(Glass.MUTED);input.setHint("Search films and series");input.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,g.u(20));input.setBackground(g.panel(26,false));g.pad(input,24,12);input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH|android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);g.at(root,input,950,58,56,185);
        TextView search=g.button("Search",true,()->performSearch(input.getText().toString()));g.at(root,search,145,56,1032,185);
        input.setOnEditorActionListener((v,action,event)->{if(action==android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH||event!=null&&event.getKeyCode()==KeyEvent.KEYCODE_ENTER){((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(input.getWindowToken(),0);performSearch(input.getText().toString());search.requestFocus();return true;}return false;});
        ScrollView scroller=new ScrollView(this);rows=g.column();g.pad(rows,50,16);scroller.addView(rows);g.at(root,scroller,1280,402,0,265);rows.addView(g.text("Search across your Stremio catalog add-ons.",16,Glass.MUTED,false));rememberListing("search");footer("Type with the on-screen keyboard or your phone’s TV remote.");search.requestFocus();
    }
    private void performSearch(String query){
        final String q=query.trim();
        if(q.isEmpty())return;
        final int serial=++searchSerial;
        final BrowsePage p=listing;
        p.rows.removeAllViews();
        TextView loading=g.text("Searching for “"+q+"”…",18,Glass.MUTED,false);
        p.rows.addView(loading);
        browseTask(p,()->app.api.search(app.searchAddons(),q,batch->main.post(()->{
            if(isDestroyed()||!p.valid||serial!=searchSerial)return;
            p.rows.removeView(loading);
            addGrid(p.rows,batch);
        })),items->{
            if(serial!=searchSerial)return;
            p.rows.removeView(loading);
            if(items.isEmpty())empty(p.rows,"No matches this time","Try another title or add a search catalog in Stremio.","Back to Home",()->showHome("Home"));
        },e->{
            if(serial!=searchSerial)return;
            p.rows.removeView(loading);
            empty(p.rows,"Search couldn’t finish",StremioClient.readable(e),"Try again",()->performSearch(q));
        });
    }

    private void showDetails(Title title,PosterCard card){
        Bitmap artwork=card==null?null:card.displayedArtwork();
        if(listing!=null&&listing.hero!=null&&listing.heroArt!=null&&listing.hero.id.equals(title.id)
                &&listing.hero.type.equals(title.type)&&listing.heroArt.getDrawable() instanceof BitmapDrawable){
            artwork=((BitmapDrawable)listing.heroArt.getDrawable()).getBitmap();
        }

        newScreen();
        page="Details";
        DetailsPane pane=new DetailsPane(artwork,title.type);
        pane.show(title,false);
        pane.play.requestFocus();
        root.setAlpha(.88f);
        root.animate().alpha(1f).setDuration(160).start();
        task(()->app.api.meta(app.addons,title),meta->pane.show(meta,true),error->{
            pane.show(title,true);
            toast("Showing available title information. "+StremioClient.readable(error));
        });
    }

    private final class DetailsPane {
        final ImageView art;
        final TextView eyebrow,name,facts,description,play,season,cast,library;
        final HorizontalScrollView episodeScroller;
        final LinearLayout episodeRow;
        Title title;
        String videoId,artworkUrl;
        List<Video> videos=Collections.emptyList();
        final SortedSet<Integer> seasons=new TreeSet<>();
        int selectedSeason=-1;
        boolean seasonChosen;

        DetailsPane(Bitmap initialArtwork,String initialType){
            boolean cinema=g.theme()==Glass.Theme.CINEMA;
            int[] background=cinema?g.theme().surface:new int[]{0xff122f3a,0xff171a32,0xff0a1420};
            root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,background));
            art=g.image("",g.u(1200));
            if(initialArtwork!=null)art.setImageBitmap(initialArtwork);
            g.at(root,art,1280,720,0,0);

            int[] scrim=cinema?new int[]{0xff0c0d12,0xf00c0d12,0x780c0d12,0x380c0d12}:
                    new int[]{0xff0a1420,0xf00a1420,0xa0101423,0x850b1120};
            View shade=new View(MainActivity.this);
            shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,scrim));
            g.at(root,shade,1280,720,0,0);

            brand();
            g.at(root,g.button("←  Back",false,MainActivity.this::backFromDetails),130,46,1098,30);
            eyebrow=g.text("",12,g.accent(),true);
            eyebrow.setLetterSpacing(.12f);
            g.at(root,eyebrow,850,25,56,135);
            name=g.text("",47,Glass.WHITE,true);
            name.setLetterSpacing(-.025f);
            name.setMaxLines(2);
            name.setEllipsize(TextUtils.TruncateAt.END);
            g.at(root,name,850,122,52,178);
            facts=g.text("",14,g.accent(),false);
            g.at(root,facts,850,28,56,303);
            description=g.text("",17,Glass.MUTED,false);
            description.setMaxLines(4);
            description.setEllipsize(TextUtils.TruncateAt.END);
            description.setLineSpacing(g.u(6),1);
            g.at(root,description,800,112,56,347);

            LinearLayout actions=g.row();
            play=g.button("▶  Watch now",true,()->{
                if("series".equals(title.type)&&videoId.equals(title.id)){
                    toast("Choose an episode below when the episode list has loaded.");
                    return;
                }
                findStreams(title,videoId,null,false);
            });
            actions.addView(play,new LinearLayout.LayoutParams(-2,g.u(51)));
            g.gap(actions,14);
            TextView sources=g.button("Choose source",false,()->findStreams(title,videoId,null,true));
            actions.addView(sources,new LinearLayout.LayoutParams(-2,g.u(51)));
            if(onDemand(initialType)){
                g.gap(actions,14);
                actions.addView(g.button("Trailer",false,()->openTrailer(title)),new LinearLayout.LayoutParams(-2,g.u(51)));
            }
            if(app.connected()){
                g.gap(actions,14);
                library=g.button("",false,()->{});
                library.setOnClickListener(v->{
                    library.setEnabled(false);
                    app.toggleLibrary(title,saved->{
                        library.setEnabled(true);
                        library.setText(saved?"✓  In library":"＋  Library");
                        toast(saved?"Saved to library":"Removed from library");
                    });
                });
                actions.addView(library,new LinearLayout.LayoutParams(-2,g.u(51)));
            }else library=null;
            g.at(root,actions,1160,57,56,479);

            season=g.button("",false,this::chooseSeason);
            season.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,g.u(13));
            season.setPadding(g.u(14),g.u(4),g.u(14),g.u(4));
            season.setMinHeight(0);
            g.at(root,season,145,35,56,550);
            episodeScroller=new HorizontalScrollView(MainActivity.this);
            episodeScroller.setHorizontalScrollBarEnabled(false);
            episodeScroller.setClipToPadding(false);
            episodeRow=g.row();
            episodeRow.setPadding(g.u(6),g.u(8),g.u(10),g.u(10));
            episodeScroller.addView(episodeRow);
            g.at(root,episodeScroller,1174,98,50,591);
            cast=g.text("",13,Glass.MUTED,false);
            cast.setMaxLines(2);
            g.at(root,cast,1080,66,56,578);
        }

        void show(Title updated,boolean loaded){
            boolean first=title==null;
            title=updated;
            String nextArtwork=title.background.isEmpty()?title.landscapeArtwork():title.background;
            if(!nextArtwork.isEmpty()&&!nextArtwork.equals(artworkUrl)){
                artworkUrl=nextArtwork;
                Glass.load(art,artworkUrl,g.u(1200),true);
            }

            String kind="series".equals(title.type)?"SERIES":"movie".equals(title.type)?"FILM":title.type.toUpperCase(Locale.ROOT);
            eyebrow.setText(kind+"   /   "+(title.year.isEmpty()?"ON YOUR STREMIO":title.year));
            name.setText(title.name);
            String rating=text(title.json,"imdbRating");
            StringBuilder detailFacts=new StringBuilder(rating.isEmpty()?"":"★ "+rating+"    ");
            detailFacts.append(text(title.json,"runtime"));
            JSONArray genres=title.json.optJSONArray("genres");
            if(genres!=null)for(int i=0;i<Math.min(3,genres.length());i++)detailFacts.append("    ").append(genres.optString(i));
            facts.setText(detailFacts);
            description.setText(title.description.isEmpty()
                    ?(loaded?"Discover available sources for this title.":"Loading title information…"):title.description);

            videos=title.videos();
            videoId=defaultVideo();
            play.setText(app.resume(title.id,videoId)>0?"▶  Resume":"▶  Watch now");
            if(first&&library!=null)library.setText(app.saved(title.id)?"✓  In library":"＋  Library");
            seasons.clear();
            for(Video video:videos)seasons.add(video.season);
            if(seasons.isEmpty()){
                if(season.hasFocus()||episodeScroller.hasFocus())play.requestFocus();
                season.setVisibility(View.GONE);
                episodeScroller.setVisibility(View.GONE);
                cast.setVisibility(View.VISIBLE);
                List<String> names=new ArrayList<>();
                JSONArray credits=title.json.optJSONArray("cast");
                if(credits!=null)for(int i=0;i<Math.min(5,credits.length());i++)names.add(credits.optString(i));
                cast.setText(names.isEmpty()?"":"STARRING   "+String.join("  ·  ",names));
                return;
            }
            if(!seasonChosen||!seasons.contains(selectedSeason)){
                selectedSeason=seasons.contains(1)?1:seasons.first();
                for(Video video:videos)if(video.id.equals(videoId))selectedSeason=video.season;
            }
            cast.setVisibility(View.GONE);
            season.setVisibility(View.VISIBLE);
            episodeScroller.setVisibility(View.VISIBLE);
            updateEpisodes();
        }

        private String defaultVideo(){
            if(!"series".equals(title.type))return title.id;
            JSONObject item=app.libraryItem(title.id);
            JSONObject state=item==null?null:item.optJSONObject("state");
            String last=state==null?"":text(state,"video_id");
            if(!last.isEmpty())return last;
            for(Video video:videos)if(video.season>0&&!video.isFuture())return video.id;
            return title.id;
        }

        private void chooseSeason(){
            List<Integer> numbers=new ArrayList<>(seasons);
            String[] names=new String[numbers.size()];
            for(int i=0;i<names.length;i++)names[i]=numbers.get(i)==0?"Specials":"Season "+numbers.get(i);
            modal(GlassDialog.choices(g,"Choose a season",title.name,names,numbers.indexOf(selectedSeason),index->{
                int next=numbers.get(index);
                if(!seasons.contains(next))return;
                seasonChosen=true;
                season.requestFocus();
                if(selectedSeason==next)return;
                selectedSeason=next;
                updateEpisodes();
                episodeScroller.scrollTo(0,0);
            })).show();
        }

        private void updateEpisodes(){
            season.setText(selectedSeason==0?"Specials  ▾":"Season "+selectedSeason+"  ▾");
            Map<String,ArrayDeque<TextView>> existing=new HashMap<>();
            for(int i=0;i<episodeRow.getChildCount();i++){
                TextView button=(TextView)episodeRow.getChildAt(i);
                existing.computeIfAbsent((String)button.getTag(),id->new ArrayDeque<>()).add(button);
            }
            View focused=episodeRow.findFocus();
            int position=0;
            for(Video video:videos){
                if(video.season!=selectedSeason)continue;
                ArrayDeque<TextView> matches=existing.get(video.id);
                TextView button=matches==null||matches.isEmpty()?episodeButton(video.id):matches.removeFirst();
                button.setText((video.isFuture()?"UPCOMING  ·  ":"")+"E"+video.episode+"\n"
                        +(video.name.isEmpty()?"Episode "+video.episode:video.name));
                button.setOnClickListener(v->{
                    if(video.isFuture())toast("This episode hasn’t aired yet.");
                    else findStreams(title,video.id,video.json.optJSONArray("streams"),false);
                });
                if(episodeRow.indexOfChild(button)!=position){
                    episodeRow.removeView(button);
                    episodeRow.addView(button,position);
                }
                position++;
            }
            if(episodeRow.getChildCount()>position)
                episodeRow.removeViews(position,episodeRow.getChildCount()-position);
            if(focused!=null){
                if(focused.getParent()!=episodeRow)season.requestFocus();
                else if(!focused.hasFocus())focused.requestFocus();
            }
        }

        private TextView episodeButton(String id){
            TextView button=g.button("",false,()->{});
            button.setTag(id);
            button.setMaxLines(2);
            button.setEllipsize(TextUtils.TruncateAt.END);
            button.setGravity(Gravity.CENTER_VERTICAL);
            button.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,g.u(13));
            button.setPadding(g.u(17),g.u(10),g.u(14),g.u(10));
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(g.u(208),g.u(75));
            params.setMarginEnd(g.u(12));
            button.setLayoutParams(params);
            return button;
        }
    }

    private void backFromDetails(){backToBrowse();}
    List<Title> loadedChannels(){
        BrowsePage live=browsePages.get("home:Live");
        if(live!=null&&live.valid&&live.guide!=null)return live.guide.channels();
        Map<String,Title> channels=new LinkedHashMap<>();
        for(LiveCatalogPage group:liveCache.snapshot().values())
            for(Title t:group.titles)if(liveType(t.type))channels.putIfAbsent(t.id,t);
        return new ArrayList<>(channels.values());
    }

    private void findStreams(Title title,String videoId,JSONArray embedded,boolean forceList){
        if(!app.connected()&&app.guest){toast("Connect Stremio to use your streaming add-ons.");showPairing();return;}
        if(videoId.equals(title.id)&&"series".equals(title.type)){toast("Choose an episode first.");return;}
        if(embedded==null&&title.id.equals(videoId))embedded=title.json.optJSONArray("streams");final JSONArray included=embedded;
        final int token=++sourceRequest;
        sourcesDialog=dialog("Finding your sources","Checking your connected add-ons…");sourcesDialog.show();
        final int origin=screen;
        final boolean automatic=!forceList&&!app.settings.getBoolean("chooseSources",false);
        final PlayerActivity.Request[] started={null};
        StreamChoice preference=StreamChoice.forVideo(app,title,videoId,app.privateViewing());
        List<Stream> candidates=new ArrayList<>();
        Runnable begin=()->{
            if(isDestroyed()||token!=sourceRequest||screen!=origin||started[0]!=null||
                    sourcesDialog==null||!sourcesDialog.isShowing()||candidates.isEmpty())return;
            preference.rank(candidates);
            sourcesDialog.dismiss();
            sourcesDialog=null;
            startPlayer(title,videoId,candidates,0);
            started[0]=app.playback;
        };
        Consumer<List<Stream>> arrival=batch->main.post(()->{
            if(isDestroyed()||token!=sourceRequest)return;
            if(started[0]!=null){
                if(app.playback==started[0]&&playerPanel!=null){
                    preference.rank(batch);
                    playerPanel.appendSources(batch);
                }
                return;
            }
            if(candidates.isEmpty())main.postDelayed(begin,preference.hasLast()?3000:1250);
            candidates.addAll(batch);
            for(Stream stream:batch)if(preference.score(stream)==0){begin.run();break;}
        });
        task(()->app.api.streams(app.addons,title,videoId,included,automatic?arrival:null),result->{if(automatic)begin.run();if(token!=sourceRequest||sourcesDialog==null||!sourcesDialog.isShowing())return;sourcesDialog.dismiss();sourcesDialog=null;
            if(result.streams.isEmpty()){String explanation=result.blocked>0?"Some links were blocked. Choose a valid HTTPS source. For older HTTP links, review Allow HTTP video in Settings → Privacy.":result.torrents>0?"Your add-ons returned torrent sources. Luma plays direct video links; configure an add-on that provides playable HTTP streams in Stremio.":result.failedProviders>0?"Some add-ons didn’t respond. Check your add-on setup in Stremio and try again.":"No playable source was found. Add a streaming provider in Stremio, then refresh your add-ons in Luma Settings.";Dialog d=dialog("No playable sources",explanation);d.show();return;}
            if(automatic){preference.rank(result.streams);startPlayer(title,videoId,result.streams,0);return;}
            showSources(title,videoId,result.streams);
        },e->{if(token!=sourceRequest)return;if(sourcesDialog!=null){sourcesDialog.dismiss();sourcesDialog=null;}toast(StremioClient.readable(e));});
    }
    private GlassDialog modal(GlassDialog dialog){
        browseDialogs.add(dialog);dialog.setOnDismissListener(d->browseDialogs.remove(dialog));return dialog;
    }
    private Dialog dialog(String title,String message){return modal(GlassDialog.message(g,title,message));}
    private void showSources(Title title,String videoId,List<Stream> streams){
        List<GlassDialog.Choice> choices=new ArrayList<>();
        StreamChoice preference=StreamChoice.forVideo(app,title,videoId,app.privateViewing());
        int best=1,selected=-1;
        for(Stream stream:streams){
            int match=preference.match(stream);
            if(match>best){best=match;selected=choices.size();}
            choices.add(GlassDialog.Choice.source(stream));
        }
        modal(GlassDialog.choices(g,"Choose your source",title.name+" · "+streams.size()+" playable sources"+(selected>=0?" · Last source highlighted":""),choices,selected,index->startPlayer(title,videoId,streams,index))).show();
    }
    private void startPlayer(Title title,String videoId,List<Stream> streams,int index){
        play(title,videoId,streams,index);
    }

    private void showSettings(){showSettings(false);}

    private void showSettings(boolean focusTheme){
        newScreen();page="Settings";brand();TextView back=g.button("←  Back",false,this::backToBrowse);g.at(root,back,130,46,1098,30);g.at(root,g.text("Make yourself at home.",36,Glass.WHITE,true),1100,60,54,115);
        LinearLayout account=g.column();g.pad(account,28,25);g.material(account,28);account.addView(g.text("YOUR STREMIO",11,Glass.MINT,true));g.spacer(account,20);account.addView(g.text(app.connected()?app.accountName:"A cinema with your name on it.",25,Glass.WHITE,true));g.spacer(account,12);account.addView(g.text(app.connected()?app.addons.size()+" connected add-ons · Library sync on":"Scan a code to bring your library and add-ons.",15,Glass.MUTED,false));g.spacer(account,25);
        TextView connect=g.button(app.connected()?"Refresh Stremio":"Connect Stremio",true,()->{if(!app.connected()){showPairing();return;}toast("Refreshing your library and add-ons…");task(()->{app.refresh();return true;},v->{toast("Stremio is up to date");clearLiveCache();invalidateBrowse();showSettings();},e->toast(StremioClient.readable(e)));});account.addView(connect,new LinearLayout.LayoutParams(-2,g.u(48)));g.spacer(account,14);
        if(app.connected())account.addView(g.button("Disconnect this TV",false,()->modal(GlassDialog.confirm(g,"Disconnect Stremio?","Your account stays on Stremio. The connection and saved account data will be removed from this TV.","Keep connected","Disconnect",()->{if(playerPanel!=null)stopPlayer();invalidateBrowse();app.disconnect();showPairing();})).show()),new LinearLayout.LayoutParams(-2,g.u(48)));
        g.at(root,account,510,356,56,207);
        LinearLayout prefs=g.column();g.pad(prefs,25,23);g.material(prefs,28);prefs.addView(g.text("PLAYBACK",11,Glass.MINT,true));g.spacer(prefs,18);
        toggle(prefs,"Always choose a source","chooseSources",false);toggle(prefs,"Play the next episode","autoplay",true);toggle(prefs,"Subtitles by default","subtitles",true);
        LinearLayout languages=g.row();
        for(String kind:new String[]{"Audio","Subtitle"}){
            String code=app.settings.getString(kind.toLowerCase(Locale.ROOT)+"Language","en");
            TextView button=g.button(kind+": "+code.toUpperCase(Locale.ROOT),false,()->showLanguages(kind));
            languages.addView(button,new LinearLayout.LayoutParams(0,g.u(47),1));
            if(kind.equals("Audio"))g.gap(languages,12);
        }
        prefs.addView(languages,new LinearLayout.LayoutParams(-1,g.u(47)));g.spacer(prefs,11);
        LinearLayout formats=g.row();
        TextView quality=g.button("Quality · "+StreamChoice.QUALITY[StreamChoice.quality(app)],false,()->{
            modal(GlassDialog.choices(g,"Preferred quality","Rank labelled links and limit adaptive video when possible.",
                StreamChoice.QUALITY,StreamChoice.quality(app),index->{
                    app.settings.edit().putInt("quality",index).apply();
                    showSettings();
                })).show();
        });
        formats.addView(quality,new LinearLayout.LayoutParams(0,g.u(47),1));
        g.gap(formats,12);
        formats.addView(g.button("Add-ons",false,this::showAddons),new LinearLayout.LayoutParams(0,g.u(47),1));
        prefs.addView(formats,new LinearLayout.LayoutParams(-1,g.u(47)));
        g.at(root,prefs,595,356,590,207);
        TextView update=g.button("Check for app updates",false,()->{if(updates==null)updates=new AppUpdateScreen(this,app.updater);updates.check();});
        g.at(root,update,270,47,56,578);
        g.at(root,g.button("Live TV",false,this::livePreferences),226,47,340,578);
        TextView theme=g.button("Theme · "+g.theme().label,false,this::showThemes);
        g.at(root,theme,350,47,590,578);
        TextView privacy=g.button("Privacy",false,()->privacyMenu(0));
        g.at(root,privacy,231,47,954,578);
        TextView note=g.text("Luma TV  "+UpdatePackage.currentVersion(this),13,Glass.MUTED,false);
        g.at(root,note,1000,26,58,637);
        footer("Add or configure providers in Stremio on your phone, then refresh them here.");
        if(focusTheme) theme.requestFocus(); else connect.requestFocus();
    }
    private void livePreferences(){
        String[] keys={LiveGuide.key(app,"resume"),LiveGuide.key(app,"surf"),"live.prefetch"};
        boolean[] enabled={app.settings.getBoolean(keys[0],false),app.settings.getBoolean(keys[1],false),
                app.settings.getBoolean(keys[2],true)};
        List<GlassDialog.Choice> rows=Arrays.asList(
            new GlassDialog.Choice(switchLabel("Resume last channel",enabled[0]),"Play the last watched channel when you open Live."),
            new GlassDialog.Choice(switchLabel("Surf favourites only",enabled[1]),"CH + / − cycles through starred channels. Up opens the channel list."),
            new GlassDialog.Choice(switchLabel("Preload neighbouring links",enabled[2]),"Ask add-ons for nearby channel links without starting another video."));
        modal(GlassDialog.choices(g,"Live TV","Private viewing skips last channel resume and preloading.",rows,-1,i->{
            app.settings.edit().putBoolean(keys[i],!enabled[i]).apply();
            if(playerPanel!=null)playerPanel.refreshNeighbours();
            livePreferences();
        })).show();
    }
    private static String switchLabel(String label,boolean enabled){
        return label+"    "+(enabled?"On":"Off");
    }
    private void privacyMenu(int focus){
        boolean history=app.privateViewing();
        boolean prefetch=app.settings.getBoolean(NetworkPrivacy.PREFETCH,false);
        boolean http=app.api.legacyVideo;
        List<GlassDialog.Choice> rows=Arrays.asList(
                new GlassDialog.Choice(switchLabel("Private viewing",history),
                        "Skip new watch progress and subtitle preloading. Providers can still see requests and your IP."),
                new GlassDialog.Choice("Search providers","Choose which add-ons receive your search terms."),
                new GlassDialog.Choice(switchLabel("Preload add-on subtitles",prefetch),
                        "When off, providers only receive the title ID when you open Add-on subtitles."),
                new GlassDialog.Choice(switchLabel("Look up missing IMDb ratings",movieRatings.enabled),
                        "Ask Cinemeta for missing scores. Ratings included with posters stay visible."),
                new GlassDialog.Choice(switchLabel("Allow HTTP video",http),
                        "For older video sources only. HTTP sends unencrypted data. Applies to new streams."),
                new GlassDialog.Choice("Clear artwork cache","Delete cached posters and backdrops. Visible images stay until you leave."),
                new GlassDialog.Choice(switchLabel("Network activity",NetworkPrivacy.observing()),
                        "View the first 32 distinct hosts requested while this optional monitor runs."));
        modal(GlassDialog.choices(g,"Privacy","Settings apply to this TV.",rows,-1,index->{
            switch(index){
                case 0:
                    app.settings.edit().putBoolean(NetworkPrivacy.PRIVATE,!history).apply();
                    invalidateBrowse();
                    if(!history){
                        if(playerPanel!=null)playerPanel.makePrivate();
                        NetworkPrivacy.observe(false);
                    }
                    break;
                case 1:searchPermissions(0);return;
                case 2:app.settings.edit().putBoolean(NetworkPrivacy.PREFETCH,!prefetch).apply();break;
                case 3:
                    movieRatings.enabled=!movieRatings.enabled;
                    app.settings.edit().putBoolean(NetworkPrivacy.LOOKUP,movieRatings.enabled).apply();
                    break;
                case 4:
                    if(!http){
                        modal(GlassDialog.confirm(g,"Allow HTTP video?",
                                "People monitoring the connection could see or change unencrypted streams, including private links. Only enable this for a trusted source.",
                                "Keep HTTPS only","Allow HTTP",()->{allowHttpVideo(true);privacyMenu(4);})).show();
                        return;
                    }
                    allowHttpVideo(false);
                    break;
                case 5:
                    ArtworkLoader.clear(getApplicationContext(),ok->toast(ok?"Artwork cache cleared":"Some cached artwork could not be removed"));
                    break;
                case 6:networkActivity();return;
            }
            privacyMenu(index);
        }).focusRow(focus)).show();
    }
    private void allowHttpVideo(boolean allow){
        app.api.legacyVideo=allow;
        app.settings.edit().putBoolean(NetworkPrivacy.LEGACY,allow).apply();
    }
    private void searchPermissions(int focus){
        Map<String,Addon> providers=new LinkedHashMap<>();
        for(Catalog c:app.api.catalogs(app.addons))if(c.supportsExtra("search"))
            providers.put(c.addon.searchKey(),c.addon);
        if(providers.isEmpty()){toast("No add-ons support search");privacyMenu(1);return;}
        List<String> keys=new ArrayList<>(providers.keySet());
        List<GlassDialog.Choice> choices=new ArrayList<>();
        for(String key:keys){
            Addon a=providers.get(key);
            String host;
            try{host=new java.net.URL(a.base).getHost();}catch(Exception ignored){host="Unknown host";}
            choices.add(new GlassDialog.Choice(switchLabel(a.name,app.settings.getBoolean(key,true)),host));
        }
        modal(GlassDialog.choices(g,"Search providers","Select an add-on to turn search sharing on or off. This does not affect catalog browsing.",choices,-1,i->{
            String key=keys.get(i);
            app.settings.edit().putBoolean(key,!app.settings.getBoolean(key,true)).apply();
            searchPermissions(i);
        }).focusRow(focus)).show();
    }
    private void networkActivity(){
        boolean active=NetworkPrivacy.observing();
        List<GlassDialog.Choice> rows=new ArrayList<>();
        rows.add(new GlassDialog.Choice(active?"Stop and clear":"Start monitoring",
                "Stores hostnames in memory until you stop, disconnect or the app process exits."));
        if(active){
            rows.add(new GlassDialog.Choice("Refresh list"));
            for(String host:NetworkPrivacy.hosts())rows.add(new GlassDialog.Choice(host));
        }
        modal(GlassDialog.choices(g,"Network activity","No paths, search terms or account tokens. This list covers app requests made after you start.",rows,-1,index->{
            if(index==0)NetworkPrivacy.observe(!active);
            networkActivity();
        })).show();
    }

    private void showThemes(){
        Glass.Theme[] themes=Glass.Theme.values();
        List<GlassDialog.Choice> choices=new ArrayList<>();
        for(Glass.Theme theme:themes) choices.add(new GlassDialog.Choice(theme.label,theme.description));
        modal(GlassDialog.choices(g,"Theme","Choose how Luma looks on this TV.",choices,g.theme().ordinal(),index->{
            Glass.Theme theme=themes[index];
            app.settings.edit().putString("theme",theme.name()).apply();
            g.setTheme(theme,shell);
            showSettings(true);
        })).show();
    }
    private void showLanguages(String kind){
        String key=kind.toLowerCase(Locale.ROOT)+"Language";
        String[] codes={"en","fr","es","de","pt","hi","it"};
        modal(GlassDialog.choices(g,"Preferred "+kind.toLowerCase(Locale.ROOT)+" language","Used when a source has multiple tracks.",new String[]{"English","French","Spanish","German","Portuguese","Hindi","Italian"},Arrays.asList(codes).indexOf(app.settings.getString(key,"en")),index->{app.settings.edit().putString(key,codes[index]).apply();showSettings();})).show();
    }
    private void toggle(LinearLayout parent,String name,String key,boolean fallback){boolean enabled=app.settings.getBoolean(key,fallback);TextView button=g.button(name+"    "+(enabled?"On":"Off"),false,()->{app.settings.edit().putBoolean(key,!enabled).apply();showSettings();});button.setGravity(Gravity.CENTER_VERTICAL);button.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,g.u(14));parent.addView(button,new LinearLayout.LayoutParams(-1,g.u(47)));g.spacer(parent,11);}
    private void showAddons(){newScreen();page="Addons";brand();TextView back=g.button("←  Settings",false,this::showSettings);g.at(root,back,165,46,1063,30);g.at(root,g.text("Your connected add-ons",36,Glass.WHITE,true),1100,56,54,115);g.at(root,g.text("Manage them in Stremio. Refresh here to bring your changes across.",15,Glass.MUTED,false),1100,30,56,176);ScrollView scroller=new ScrollView(this);LinearLayout list=g.column();g.pad(list,56,12);scroller.addView(list);g.at(root,scroller,1280,433,0,225);for(Addon a:app.addons){LinearLayout box=g.column();g.pad(box,22,18);g.material(box,20);box.addView(g.text(a.name,21,Glass.WHITE,true));g.spacer(box,8);box.addView(g.text(NetworkPrivacy.display(text(a.manifest,"description")),14,Glass.MUTED,false));list.addView(box);g.spacer(list,14);}back.requestFocus();}
    private void showExitConfirmation(){
        if(exitDialog!=null&&exitDialog.isShowing())return;
        exitDialog=ExitDialog.show(g,this::finish);
    }

    @Override public void onBackPressed(){if(playerPanel!=null&&!playerPanel.isMini()){playerPanel.onBackPressed();return;}if(playerPanel!=null&&playerPanel.view().hasFocus()){restorePlayer();return;}if(pairing){showExitConfirmation();}else if("Home".equals(page)){showExitConfirmation();}else if("Details".equals(page)||"LibraryShelf".equals(page))backFromDetails();else if("Addons".equals(page))showSettings();else if("Settings".equals(page))backToBrowse();else showHome(homeTab.equals(page)?"Home":homeTab);}
}
