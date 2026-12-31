package tv.luma;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.datasource.*;
import androidx.media3.exoplayer.*;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.exoplayer.source.MediaSource;
import androidx.media3.exoplayer.source.MergingMediaSource;
import androidx.media3.exoplayer.source.SingleSampleMediaSource;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;
import org.json.*;
import java.util.*;
import java.util.function.IntConsumer;
import static tv.luma.Models.*;

@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
public final class PlayerPanel {
    private static final float[] PLAYBACK_SPEEDS={0.75f,1f,1.25f,1.5f,1.75f,2f};
    private static final String[] SPEED_LABELS={"0.75×","1× (Normal)","1.25×","1.5×","1.75×","2×"};
    private static final int[] PICTURE_MODES={
        AspectRatioFrameLayout.RESIZE_MODE_FIT,
        AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
        AspectRatioFrameLayout.RESIZE_MODE_FILL
    };

    private final MainActivity activity;
    private final CaptionClock captionClock;
    private Title previousChannel,pendingChannel;
    private ChannelOverlay channels;
    private final List<Title> lineup=new ArrayList<>();
    private final Set<String> lineupKeys=new HashSet<>();
    private String digits="";
    private boolean bannerDue;
    private int preloadGeneration;
    private final Map<String,List<Stream>> neighbours=new HashMap<>();
    private final List<java.util.concurrent.Future<?>> preloads=new ArrayList<>();
    private final Runnable enterNumber=this::submitNumber;
    private final Runnable warm=this::preload;
    private final Runnable discard=this::discardNeighbours;
    private int tuneGeneration,reconnects;
    private boolean cancelNext,seekingHeld;
    private long lastSeek;
    private boolean closed,mini,backgroundWasPlaying;
    private final List<Dialog> dialogs=new ArrayList<>();
    private PlayerMenuDialog menu;
    private FrameLayout miniBar;
    private TextView miniPlay,qualityLabel,miniQuality;
    private boolean isFinishing(){return closed||activity.isFinishing()||activity.isDestroyed();}
    private void finish(){activity.stopPlayer();}
    public FrameLayout view(){return root;}
    public boolean isMini(){return mini;}

    private LumaApp app;private Glass g;private PlayerActivity.Request request;private ExoPlayer player;private PlayerView video;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private FrameLayout root,controls;private TextView titleLabel,status,timeLabel,endTimeLabel,playButton,sourceLabel;
    private PlayerScrubber scrubber;
    private ProgressBar spinner;
    private TextView upNextTime,upNextTitle,miniMute;
    private SeekBar volume;
    private TextView nextAction,playbackAction,moreAction,volumeLabel;
    private String externalLanguage="und";
    private Dialog failedSource;
    void appendSources(List<Stream> batch){
        boolean firstBackup=sourceIndex+1==request.streams.size();
        request.streams.addAll(batch);
        if(firstBackup&&player!=null&&player.getPlaybackState()==Player.STATE_BUFFERING)watchBuffer();
        if(failedSource!=null&&failedSource.isShowing()){
            failedSource.dismiss();
            failedSource=null;
            // Dialog dismissal posts its listener. Allow it to clear dialogOpen first.
            int attempt=serial;
            handler.post(()->{if(!isFinishing()&&attempt==serial)failover();});
        }
    }
    void avoidFocus(View focus){
        android.graphics.Rect card=new android.graphics.Rect(),window=new android.graphics.Rect();
        if(!mini||!focus.getGlobalVisibleRect(card)||!root.getGlobalVisibleRect(window))return;
        if(!android.graphics.Rect.intersects(card,window))return;
        FrameLayout.LayoutParams params=(FrameLayout.LayoutParams)root.getLayoutParams();
        params.gravity=Gravity.RIGHT|(card.centerY()>activity.getWindow().getDecorView().getHeight()/2?Gravity.TOP:Gravity.BOTTOM);
        params.topMargin=g.u(92);
        root.setLayoutParams(params);
    }
    private int lastVolume=100;
    private FrameLayout upNext;
    private ImageView upNextArt;
    private Video upcoming;
    private boolean countedLive,upNextLoaded,stopped;

    private SeekBar seek;private int sourceIndex,serial=0,episodeCount=0;private boolean started,controlsVisible=true,dialogOpen,stopAtEnd=false,changingSource;
    // Looking up a successor must not invalidate the current ExoPlayer listener.
    private int episodeLookup;
    private int sleepChoice;
    private long watchedSinceSync,lastSample,lastPosition,sleepAt;
    private boolean privateSession,subtitleLoading;
    private View pendingSubtitlePage;
    private String externalSub="";private final List<JSONObject> addonSubtitles=new ArrayList<>();
    private final Runnable stablePlayback=()->{
        if(player==null||!player.isPlaying()||isFinishing())return;
        reconnects=0;
        if(!privateSession){
            Stream current=request.streams.get(sourceIndex);
            StreamChoice.recovered(current);
            StreamChoice.remember(app,request.title,request.videoId,current);
        }
    };
    private final Runnable hide=()->showControls(false);
    private long lastBufferMs;
    private void watchBuffer(){
        handler.removeCallbacks(watchdog);
        lastBufferMs=player.getTotalBufferedDuration();
        handler.postDelayed(watchdog,sourceIndex+1<request.streams.size()||liveType(request.title.type)?12000:25000);
    }
    private final Runnable watchdog=()->{if(stopped||player==null||player.getPlaybackState()!=Player.STATE_BUFFERING)return;
        if(player.getTotalBufferedDuration()>lastBufferMs+500)watchBuffer();
        else failover();};
    private final Runnable ticker=new Runnable(){@Override public void run(){if(player==null)return;long now=SystemClock.elapsedRealtime();long pos=player.getCurrentPosition(),duration=player.getDuration();
        if(!privateSession&&!liveType(request.title.type)&&player.isPlaying()&&lastSample>0){long delta=pos-lastPosition;if(delta>0&&delta<3000)watchedSinceSync+=delta;}
        lastPosition=pos;lastSample=now;
        if(controlsVisible)updateTimeline(pos,duration);
        if(player.getPlaybackState()==Player.STATE_BUFFERING&&status.getVisibility()==View.VISIBLE)
            status.setText("Buffering…  "+player.getTotalBufferedDuration()/1000+"s ready");
        updateOverlays(pos,duration);
        if(watchedSinceSync>=15000)sync(false);
        if(sleepAt>0&&now>=sleepAt){episodeLookup++;backgroundWasPlaying=false;status.setVisibility(View.GONE);sleepAt=0;sleepChoice=0;player.pause();showControls(true);g.notice("Sleep timer finished");}
        handler.postDelayed(this,1000);
    }};
    public PlayerPanel(MainActivity activity,Title title,String id,List<Stream> streams,int index){
        this.activity=activity;captionClock=new CaptionClock(activity);app=(LumaApp)activity.getApplication();request=new PlayerActivity.Request(title,id,streams,index);app.playback=request;g=activity.glass();sourceIndex=index;
        privateSession=app.privateViewing();
        build();prepare(liveType(title.type)?C.TIME_UNSET:app.resume(title.id,id));prefetchSubtitles();handler.post(ticker);
    }
    public void setMini(boolean value){
        if(value&&menu!=null)menu.dismiss();
        if(channels!=null){cancelNumber();channels.clear();}
        scrubber.clear();
        upNext.setVisibility(View.GONE);
        spinner.setTranslationY(g.u(value?-42:-54));
        mini=value;handler.removeCallbacks(hide);controls.setVisibility(value?View.GONE:View.VISIBLE);miniBar.setVisibility(value?View.VISIBLE:View.GONE);controlsVisible=!value;
        FrameLayout.LayoutParams p=value?new FrameLayout.LayoutParams(g.u(416),g.u(282)):new FrameLayout.LayoutParams(-1,-1);
        if(value){p.gravity=Gravity.BOTTOM|Gravity.RIGHT;p.rightMargin=g.u(30);p.bottomMargin=g.u(40);}
        root.setLayoutParams(p);root.setElevation(value?g.u(30):0);root.setClipToOutline(value);if(value)g.overlay(root,20);else root.setBackgroundColor(Color.BLACK);
        FrameLayout.LayoutParams v=new FrameLayout.LayoutParams(-1,-1);v.bottomMargin=value?g.u(48):0;video.setLayoutParams(v);applyPictureMode();
        FrameLayout.LayoutParams st=new FrameLayout.LayoutParams(-1,g.u(value?50:72));st.gravity=Gravity.CENTER;status.setLayoutParams(st);status.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,g.u(value?12:18));
        if(value){
            root.clearFocus();
            root.post(()->{
                View focused=activity.getCurrentFocus();
                if(mini&&!closed&&focused!=null&&!root.hasFocus())avoidFocus(focused);
            });
        }else showControls(true);
    }
    private void build(){
        root=new FrameLayout(activity);root.setBackgroundColor(Color.BLACK);video=new PlayerView(activity);video.setUseController(false);applyCaptions();video.setFocusable(false);video.setFocusableInTouchMode(false);root.addView(video,new FrameLayout.LayoutParams(-1,-1));applyPictureMode();
        status=g.text("Opening your source…",18,g.accent(),true);
        status.setGravity(Gravity.CENTER);
        g.at(root,status,1020,72,130,305);
        spinner=new ProgressBar(activity);
        spinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(g.accent()));
        spinner.setTranslationY(g.u(-54));
        root.addView(spinner,new FrameLayout.LayoutParams(g.u(36),g.u(36),Gravity.CENTER));
        if(liveType(request.title.type)){
            channels=new ChannelOverlay(g,root);
            bannerDue=true;
        }
        buildTransport();
        buildUpNext();
        miniBar=new FrameLayout(activity);g.overlay(miniBar,18);FrameLayout.LayoutParams bar=new FrameLayout.LayoutParams(-1,g.u(48));bar.gravity=Gravity.BOTTOM;root.addView(miniBar,bar);miniBar.setVisibility(View.GONE);
        miniPlay=g.button("Ⅱ",false,()->{playbackKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);});miniPlay.setPadding(0,0,0,0);miniPlay.setContentDescription("Pause or resume");g.at(miniBar,miniPlay,50,40,6,4);
        TextView rewind=g.button("−10",false,()->seekBy(-10000));rewind.setPadding(0,0,0,0);g.at(miniBar,rewind,54,40,62,4);
        TextView forward=g.button("+10",false,()->seekBy(10000));forward.setPadding(0,0,0,0);g.at(miniBar,forward,54,40,122,4);
        miniMute=g.button("Mute",false,this::toggleMute);
        miniMute.setPadding(0,0,0,0);g.at(miniBar,miniMute,62,40,182,4);
        miniQuality=resolutionBadge(12,"luma.resolution.mini");g.at(miniBar,miniQuality,68,40,250,4);
        TextView restore=g.button("↗",false,activity::restorePlayer);restore.setPadding(0,0,0,0);restore.setContentDescription("Restore full player");g.at(miniBar,restore,40,40,324,4);
        TextView close=g.button("×",false,this::finish);close.setPadding(0,0,0,0);close.setContentDescription("Stop mini player");g.at(miniBar,close,40,40,370,4);
        playButton.requestFocus();delayHide();
    }
    private void buildTransport(){
        controls=new FrameLayout(activity);
        controls.setTag("luma.player.transport");
        controls.setClipChildren(false);
        FrameLayout.LayoutParams panel=new FrameLayout.LayoutParams(g.u(960),g.u(144),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        panel.bottomMargin=g.u(26);
        root.addView(controls,panel);
        controls.setBackground(g.surface(25));
        controls.setElevation(g.u(6));

        String title=request.title.name;
        for(Video video:request.title.videos()){
            if(video.id.equals(request.videoId)){title+="  ·  S"+video.season+" E"+video.episode;break;}
        }
        titleLabel=transportLabel(title,18,Glass.WHITE,Gravity.START);
        g.at(controls,titleLabel,380,30,24,12);
        sourceLabel=transportLabel("",14,Glass.MUTED,Gravity.START);
        g.at(controls,sourceLabel,362,30,418,12);
        qualityLabel=resolutionBadge(14,"luma.resolution.full");
        GradientDrawable badge=new GradientDrawable();
        badge.setColor(0x302fcba9);badge.setCornerRadius(g.u(10));
        qualityLabel.setBackground(badge);
        g.at(controls,qualityLabel,74,26,792,14);
        TextView brand=transportLabel("LUMA",12,Glass.MUTED,Gravity.END);
        brand.setLetterSpacing(.22f);
        g.at(controls,brand,62,30,874,12);

        timeLabel=transportLabel("00:00",14,Glass.WHITE,Gravity.START);
        endTimeLabel=transportLabel("--:--",14,Glass.WHITE,Gravity.END);
        g.at(controls,timeLabel,74,40,24,41);
        g.at(controls,endTimeLabel,74,40,862,41);

        seek=new SeekBar(activity);
        seek.setId(View.generateViewId());
        seek.setContentDescription("Seek");
        seek.setMax(1000);
        seek.setProgressTintList(android.content.res.ColorStateList.valueOf(g.accent()));
        seek.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x609aa5bd));
        seek.setSecondaryProgressTintList(android.content.res.ColorStateList.valueOf(0xa09aa5bd));
        seek.setThumbTintList(android.content.res.ColorStateList.valueOf(g.accent()));
        seek.setPadding(g.u(12),0,g.u(12),0);
        seek.setFocusable(true);
        g.at(controls,seek,792,40,84,41);
        scrubber=new PlayerScrubber(g,controls,video,handler,seek);
        seek.setKeyProgressIncrement(5);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar bar){handler.removeCallbacks(hide);}
            public void onStopTrackingTouch(SeekBar bar){delayHide();}
            public void onProgressChanged(SeekBar bar,int progress,boolean fromUser){
                if(fromUser&&player!=null&&player.isCurrentMediaItemSeekable()&&player.getDuration()>0){
                    seekToPreview(player.getDuration()*progress/1000);
                    delayHide();
                }
            }
        });

        TextView rewind=transportButton("−10s","Back 10 seconds",false,()->seekBy(-10000),22,62);
        playButton=transportButton("Ⅱ  Pause",null,true,()->{
            playbackKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);delayHide();
        },92,96);
        TextView forward=transportButton("+10s","Forward 10 seconds",false,()->seekBy(10000),196,62);
        TextView audio=transportButton("Audio & subtitles",null,false,this::trackMenu,266,164);
        TextView sources=transportButton("Sources",null,false,this::sourceMenu,450,94);
        TextView playback=transportButton("Playback",null,false,this::playbackMenu,552,100);
        boolean live=liveType(request.title.type);
        TextView next=transportButton(live?"Go live":"Next  →",live?"Go live":"Next episode",false,()->{
            if(live){if(player!=null){player.seekToDefaultPosition();player.play();}}
            else nextEpisode(false);
        },660,84);
        TextView more=transportButton("More","More options",false,this::moreMenu,752,76);
        nextAction=next;moreAction=more;playbackAction=playback;
        volume=new SeekBar(activity);
        volume.setId(View.generateViewId());
        volume.setFocusable(true);
        volume.setContentDescription("Player volume");
        volume.setMax(100);volume.setProgress(100);volume.setKeyProgressIncrement(5);
        volume.setPadding(g.u(12),0,g.u(12),0);
        volume.setProgressTintList(android.content.res.ColorStateList.valueOf(Glass.MINT));
        volume.setThumbTintList(android.content.res.ColorStateList.valueOf(Glass.MINT));
        volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar bar){handler.removeCallbacks(hide);}
            public void onStopTrackingTouch(SeekBar bar){delayHide();}
            public void onProgressChanged(SeekBar bar,int value,boolean fromUser){
                if(value>0)lastVolume=value;
                if(player!=null)player.setVolume(value/100f);
                volumeLabel.setText(value+"%");
                miniMute.setText(value==0?"Sound":"Mute");
            }
        });
        volume.setOnClickListener(v->toggleMute());
        volumeLabel=transportLabel("100%",12,Glass.WHITE,Gravity.CENTER);
        g.at(controls,volumeLabel,44,42,830,86);
        g.at(controls,volume,76,42,872,86);

        View[] buttons={rewind,playButton,forward,audio,sources,playback,next,more,volume};
        for(int n=0;n<buttons.length;n++){
            View button=buttons[n];
            button.setNextFocusLeftId(buttons[Math.max(0,n-1)].getId());
            button.setNextFocusRightId(buttons[Math.min(buttons.length-1,n+1)].getId());
            button.setNextFocusUpId(seek.getId());
            button.setNextFocusDownId(button.getId());
        }
        volume.setNextFocusDownId(more.getId());
        seek.setNextFocusUpId(seek.getId());
        seek.setNextFocusDownId(playButton.getId());
    }

    private void toggleMute(){
        volume.setProgress(volume.getProgress()==0?lastVolume:0);
    }

    private TextView transportLabel(String label,int size,int color,int gravity){
        TextView text=g.text(label,size,color,false);
        text.setGravity(gravity|Gravity.CENTER_VERTICAL);
        text.setSingleLine();text.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return text;
    }

    private TextView transportButton(String label,String description,boolean primary,Runnable action,int x,int width){
        TextView button=g.button(label,primary,action);
        button.setId(View.generateViewId());
        button.setPadding(0,0,0,0);
        button.setSingleLine(true);
        if(description!=null)button.setContentDescription(description);
        button.setMinHeight(0);
        button.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,g.u(15));
        button.setTypeface(android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.NORMAL));
        styleTransport(button,primary,false);
        button.setOnFocusChangeListener((v,focused)->styleTransport(button,primary,focused));
        g.at(controls,button,width,42,x,86);
        return button;
    }

    private void styleTransport(TextView button,boolean primary,boolean focused){
        GradientDrawable fill=new GradientDrawable();
        fill.setCornerRadius(g.u(21));
        fill.setColor(primary?0xffcef7e9:focused?0xff345361:0x651e2d3b);
        fill.setStroke(Math.max(1,g.u(focused?3:1)),focused?Color.WHITE:0x507f9bad);
        button.setBackground(fill);
        button.setScaleX(focused?1.04f:1f);button.setScaleY(focused?1.06f:1f);
    }

    private void moreMenu(){
        boolean live=liveType(request.title.type);
        String[] options=live?new String[]{"Programme guide","Previous channel","Channels",surfOnly()?"Surf favourites · On":"Surf favourites · Off","Mini player","Sleep timer","Playback statistics","Back to title"}
                :new String[]{"Mini player","Sleep timer","Playback statistics","Back to title"};
        showMenu("Player options",live?"CH + / −  Switch channels   ·   Guide  Browse":"",options,-1,index->{
            if(live&&index==0){channelGuide();return;}
            if(live&&index==1){previous();return;}
            if(live&&index==2){handler.post(()->quickChannels(true));return;}
            if(live&&index==3){
                boolean on=!surfOnly();
                if(on&&LiveGuide.stars(app).isEmpty()){g.notice("Open Channels and press Right to star a channel");return;}
                app.settings.edit().putBoolean(LiveGuide.key(app,"surf"),on).apply();
                refreshNeighbours();
                g.notice(on?"CH + / −  ·  Favourites":"CH + / −  ·  All channels");
                return;
            }
            switch(live?index-4:index){
                case 0:activity.miniPlayer();break;
                case 1:sleepMenu();break;
                case 2:statistics();break;
                default:finish();
            }
        });
    }
    private void statistics(){
        Format f=player.getVideoFormat();
        VideoSize size=player.getVideoSize();
        androidx.media3.exoplayer.DecoderCounters counters=player.getVideoDecoderCounters();
        if(counters!=null)counters.ensureUpdated();
        String data=f==null?"Waiting for video":PlayerReadout.stats(f.codecs,f.sampleMimeType,-1,f.frameRate);
        String frames=counters==null?"Unknown":String.valueOf(counters.droppedBufferCount);
        List<GlassDialog.Choice> rows=Arrays.asList(
            new GlassDialog.Choice("Resolution",size.height>0?size.width+" × "+size.height:"Unknown"),
            new GlassDialog.Choice("Video format",data.isEmpty()?"Unknown":data),
            new GlassDialog.Choice("Track bitrate",f!=null&&f.bitrate>0?String.format(Locale.US,"%.2f Mbps",f.bitrate/1e6):"Unavailable"),
            new GlassDialog.Choice("Dropped frames",frames),
            new GlassDialog.Choice("Buffered",player.getTotalBufferedDuration()/1000+" seconds"));
        showMenu("Playback statistics","Current source  ·  OK closes this snapshot",rows,-1,i->{});
    }
    private List<Title> channelList(){
        // Keep numbers stable as additional catalogues finish loading.
        List<Title> available=activity.loadedChannels();
        if(lineup.isEmpty()&&channelIndex(available,request.title)<0)available.add(0,request.title);
        for(Title t:available)if(lineupKeys.add(t.type+"|"+t.id))lineup.add(t);
        return new ArrayList<>(lineup);
    }
    private boolean surfOnly(){return app.settings.getBoolean(LiveGuide.key(app,"surf"),false);}
    private Title adjacent(int delta,Title base){
        List<Title> all=channelList();
        int start=channelIndex(all,base);
        Set<String> stars=surfOnly()?LiveGuide.stars(app):null;
        for(int n=1;n<all.size();n++){
            Title candidate=all.get(Math.floorMod(start+n*delta,all.size()));
            if(stars==null||stars.contains(LiveGuide.id(candidate)))return candidate;
        }
        return null;
    }
    private void quickChannels(){quickChannels(false);}
    private void quickChannels(boolean focusTools){
        if(isFinishing()||channels==null||mini||stopped)return;
        cancelNumber();channels.clear();
        if(preloads.isEmpty())refreshNeighbours();
        List<Title> all=channelList();
        showControls(false);
        show(channels.list(app,all,channelIndex(all,request.title),this::tune,this::refreshNeighbours,privateSession||app.privateViewing(),focusTools));
    }
    private void channelInfo(){
        if(channels==null||mini||stopped||dialogOpen)return;
        int number=channelIndex(channelList(),request.title)+1;
        channels.show(request.title,number,LiveGuide.stars(app).contains(LiveGuide.id(request.title)));
    }
    private void cancelNumber(){
        handler.removeCallbacks(enterNumber);digits="";
        if(channels!=null)channels.input("");
    }
    private void submitNumber(){
        if(digits.isEmpty())return;
        int n=Integer.parseInt(digits);
        cancelNumber();
        List<Title> all=channelList();
        if(n<1||n>all.size()){g.notice("Choose a channel from 1 to "+all.size());return;}
        tune(all.get(n-1));
    }
    private boolean numberKey(int code,int repeat){
        int digit=code>=KeyEvent.KEYCODE_0&&code<=KeyEvent.KEYCODE_9?code-KeyEvent.KEYCODE_0:
                code>=KeyEvent.KEYCODE_NUMPAD_0&&code<=KeyEvent.KEYCODE_NUMPAD_9?code-KeyEvent.KEYCODE_NUMPAD_0:-1;
        if(digit>=0){
            if(repeat!=0)return true;
            if(digits.isEmpty()){++tuneGeneration;pendingChannel=null;}
            if(digits.length()==5)digits="";
            digits+=digit;
            channels.input(digits);
            handler.removeCallbacks(enterNumber);
            handler.postDelayed(enterNumber,1400);
            return true;
        }
        if(digits.isEmpty())return false;
        if(code==KeyEvent.KEYCODE_ENTER||code==KeyEvent.KEYCODE_NUMPAD_ENTER||code==KeyEvent.KEYCODE_DPAD_CENTER){
            submitNumber();return true;
        }
        if(code!=KeyEvent.KEYCODE_BACK)cancelNumber();
        return false;
    }
    private boolean canPreload(){
        return channels!=null&&!privateSession&&!app.privateViewing()&&app.connected()
                &&!isFinishing()&&!stopped&&app.settings.getBoolean("live.prefetch",true);
    }
    private void discardNeighbours(){
        ++preloadGeneration;
        handler.removeCallbacks(warm);handler.removeCallbacks(discard);
        for(java.util.concurrent.Future<?> job:preloads)job.cancel(true);
        preloads.clear();neighbours.clear();
    }
    void refreshNeighbours(){
        discardNeighbours();
        if(canPreload())handler.postDelayed(warm,1100);
    }
    private void preload(){
        if(!canPreload()||player==null||!player.isPlaying()||pendingChannel!=null)return;
        int generation=preloadGeneration;
        Set<String> seen=new HashSet<>();
        for(int delta:new int[]{1,-1}){
            Title target=adjacent(delta,request.title);
            if(target==null||!seen.add(LiveGuide.id(target)))continue;
            List<Addon> addons=app.addons;
            preloads.add(app.liveCatalogIo.submit(()->{
                try{
                    StreamResult found=app.api.streams(addons,target,target.id,target.json.optJSONArray("streams"));
                    if(found.streams.isEmpty()||Thread.currentThread().isInterrupted())return;
                    handler.post(()->{
                        if(generation==preloadGeneration&&canPreload()&&app.addons==addons)
                            neighbours.put(LiveGuide.id(target),found.streams);
                    });
                }catch(Exception ignored){ /* The normal tune path can still resolve this channel. */ }
            }));
        }
        handler.postDelayed(discard,45000);
    }
    private int channelIndex(List<Title> channels,Title selected){
        for(int i=0;i<channels.size();i++)if(channels.get(i).id.equals(selected.id)&&channels.get(i).type.equals(selected.type))return i;
        return -1;
    }
    private void channelGuide(){
        if(preloads.isEmpty())refreshNeighbours();
        List<Title> channels=channelList();
        List<GlassDialog.Choice> rows=new ArrayList<>();
        int number=0;
        for(Title channel:channels){
            Programme p=Programme.read(channel.json,System.currentTimeMillis());
            String now=p.now.isEmpty()?"Schedule unavailable":p.now;
            rows.add(new GlassDialog.Choice((++number)+"   "+channel.name,now+(p.next.isEmpty()?"":"  ·  Next  "+p.next)));
        }
        showMenu("Programme guide","Now and next  ·  OK to switch",rows,channelIndex(channels,request.title),i->tune(channels.get(i)));
    }
    private void previous(){
        if(previousChannel==null)g.notice("No previous channel yet");
        else tune(previousChannel);
    }
    private void stepChannel(int delta){
        Title next=adjacent(delta,pendingChannel==null?request.title:pendingChannel);
        if(next==null){g.notice(surfOnly()?"Star more channels or turn off Surf favourites":"Open Live to load more channels");return;}
        tune(next);
    }
    private void tune(Title target){
        int generation=++tuneGeneration;
        pendingChannel=null;
        if(target.id.equals(request.title.id)&&target.type.equals(request.title.type)){
            handler.post(()->{if(!isFinishing()&&generation==tuneGeneration)channelInfo();});
            return;
        }
        List<Stream> ready=canPreload()?neighbours.get(LiveGuide.id(target)):null;
        pendingChannel=target;
        channels.clear();
        if(ready==null)handler.postDelayed(()->{
            if(generation==tuneGeneration&&pendingChannel==target&&!isFinishing())g.notice("Tuning  ·  "+target.name);
        },700);
        handler.postDelayed(()->{
            if(isFinishing()||generation!=tuneGeneration)return;
            StreamChoice preference=StreamChoice.forTitle(app,target,privateSession);
            List<Stream> candidates=new ArrayList<>();
            PlayerActivity.Request[] tuned={null};
            Runnable switchNow=()->{
                if(isFinishing()||generation!=tuneGeneration||tuned[0]!=null||pendingChannel!=target)return;
                pendingChannel=null;
                if(candidates.isEmpty()){g.notice("No playable link for "+target.name);refreshNeighbours();return;}
                preference.rank(candidates);
                discardNeighbours();
                bannerDue=true;
                previousChannel=request.title;
                request=new PlayerActivity.Request(target,target.id,candidates,0);
                tuned[0]=request;
                app.playback=request;
                sourceIndex=0;reconnects=0;countedLive=false;
                externalSub="";captionClock.delayMs=0;addonSubtitles.clear();
                subtitleLoading=false;pendingSubtitlePage=null;
                titleLabel.setText(target.name);
                if(menu!=null)menu.dismiss();
                if(failedSource!=null)failedSource.dismiss();
                prepare(C.TIME_UNSET);
                prefetchSubtitles();
            };
            if(ready!=null&&canPreload()&&neighbours.get(LiveGuide.id(target))==ready){
                candidates.addAll(ready);
                switchNow.run();return;
            }
            app.io.execute(()->{
                try{
                    app.api.streams(app.addons,target,target.id,target.json.optJSONArray("streams"),batch->handler.post(()->{
                        if(isFinishing()||generation!=tuneGeneration)return;
                        if(tuned[0]!=null){
                            if(tuned[0]==request){preference.rank(batch);appendSources(batch);}
                            return;
                        }
                        if(candidates.isEmpty())handler.postDelayed(switchNow,1250);
                        candidates.addAll(batch);
                        for(Stream item:batch)if(preference.score(item)==0){switchNow.run();break;}
                    }));
                }catch(Exception ignored){ /* No usable links leaves the current channel on screen. */ }
                handler.post(switchNow);
            });
        },ready==null?200:65);
    }

    private TextView resolutionBadge(float size,String tag){
        TextView badge=g.text("—",size,Glass.MINT,true);badge.setTag(tag);badge.setGravity(Gravity.CENTER);badge.setMaxLines(1);badge.setFocusable(false);badge.setContentDescription("Video resolution unavailable");return badge;
    }
    private void updateResolution(VideoSize size){
        boolean known=size.width>0&&size.height>0;
        String label=known?size.height+"p":"—";
        String detail=known?size.width+" × "+size.height+" · Current video resolution":"Video resolution unavailable";
        for(TextView badge:new TextView[]{qualityLabel,miniQuality}){if(!label.contentEquals(badge.getText()))badge.setText(label);badge.setContentDescription(detail);}
    }
    private void prepare(long position){prepare(position,true);}
    private void reloadSelection(){
        boolean play=player==null||player.getPlayerError()!=null||player.getPlayWhenReady();
        prepare(liveType(request.title.type)?C.TIME_UNSET:player==null?0:player.getCurrentPosition(),play);
    }
    private void prepare(long position,boolean play){
        if(isFinishing())return;int token=++serial;episodeLookup++;handler.removeCallbacks(watchdog);changingSource=true;handler.removeCallbacks(hide);
        handler.removeCallbacks(stablePlayback);
        root.setKeepScreenOn(false);
        if(player!=null){video.setPlayer(null);player.release();player=null;}
        scrubber.clear();


        upNext.setVisibility(View.GONE);
        upNextLoaded=false;
        upcoming=liveType(request.title.type)?null:nextVideo();
        boolean hasAction=liveType(request.title.type)||upcoming!=null;
        nextAction.setVisibility(hasAction?View.VISIBLE:View.GONE);
        playbackAction.setNextFocusRightId((hasAction?nextAction:moreAction).getId());
        moreAction.setNextFocusLeftId((hasAction?nextAction:playbackAction).getId());
        FrameLayout.LayoutParams layout=(FrameLayout.LayoutParams)playbackAction.getLayoutParams();
        layout.width=g.u(hasAction?100:192);
        playbackAction.setLayoutParams(layout);
        spinner.setVisibility(View.VISIBLE);
        updateResolution(VideoSize.UNKNOWN);
        timeLabel.setText("00:00");
        endTimeLabel.setText(liveType(request.title.type)?"LIVE":"--:--");
        seek.setProgress(0);seek.setSecondaryProgress(0);
        Stream stream=request.streams.get(sourceIndex);sourceLabel.setText(stream.provider+"  ·  "+stream.name.replace('\n',' '));status.setText("Opening your source…");status.setVisibility(View.VISIBLE);
        DataSource.Factory data;
        if(NetworkPrivacy.allowLocalFixtures&&stream.url.startsWith("file:")){
            data=new FileDataSource.Factory();
        }else{
            PlaybackHttp policy=new PlaybackHttp(stream.url,stream.headers,app.api.legacyVideo);
            data=()->new LumaHttpDataSource(policy::open);
        }
        player=new ExoPlayer.Builder(activity,captionClock).setMediaSourceFactory(new DefaultMediaSourceFactory(data)).build();player.setAudioAttributes(new AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),true);player.setHandleAudioBecomingNoisy(true);player.setVolume(volume.getProgress()/100f);video.setPlayer(player);applyPlaybackSpeed();
        int maxHeight=StreamChoice.HEIGHT[StreamChoice.quality(app)];
        TrackSelectionParameters prefs=player.getTrackSelectionParameters().buildUpon()
                .setMaxVideoSize(Integer.MAX_VALUE,maxHeight==0?Integer.MAX_VALUE:maxHeight).setPreferredAudioLanguage(app.settings.getString("audioLanguage","en")).setPreferredTextLanguage(externalSub.isEmpty()?app.settings.getString("subtitleLanguage","en"):externalLanguage).setTrackTypeDisabled(C.TRACK_TYPE_TEXT,externalSub.isEmpty()&&!app.settings.getBoolean("subtitles",true)).build();player.setTrackSelectionParameters(prefs);
        player.addListener(new Player.Listener(){
            @Override public void onPlaybackStateChanged(int state){if(token!=serial)return;
                spinner.setVisibility(state==Player.STATE_BUFFERING?View.VISIBLE:View.GONE);
                if(state==Player.STATE_READY){started=true;changingSource=false;status.setVisibility(View.GONE);handler.removeCallbacks(watchdog);}
                else if(state==Player.STATE_BUFFERING){status.setText("Buffering…");status.setVisibility(View.VISIBLE);watchBuffer();}
                else if(state==Player.STATE_ENDED){if(menu!=null)menu.dismiss();updateResolution(VideoSize.UNKNOWN);sync(true);if(liveType(request.title.type)){if(player.isCurrentMediaItemLive())failover();else finish();return;}if(stopAtEnd){finish();return;}if(!cancelNext&&app.settings.getBoolean("autoplay",true)&&nextVideo()!=null)nextEpisode(true);else{showControls(true);status.setText("That’s a wrap.");status.setVisibility(View.VISIBLE);}}
            }
            @Override public void onRenderedFirstFrame(){
                if(token==serial&&!isFinishing())scrubber.rendered();
            }
            @Override public void onVideoSizeChanged(VideoSize size){if(token==serial&&!isFinishing())updateResolution(size);}
            @Override public void onTracksChanged(Tracks tracks){if(token==serial&&!isFinishing()&&!tracks.isTypeSelected(C.TRACK_TYPE_VIDEO))updateResolution(VideoSize.UNKNOWN);}
            @Override public void onIsPlayingChanged(boolean playing){
                if(token!=serial||isFinishing())return;
                handler.removeCallbacks(stablePlayback);
                if(playing)handler.postDelayed(stablePlayback,10000);
                root.setKeepScreenOn(playing);
                if(playing&&!privateSession&&!app.privateViewing()&&onDemand(request.title.type)
                        &&app.hiddenFromContinue(request.title)){
                    app.restoreContinuing(request.title);
                    activity.refreshPersonalRowsOnReturn();
                }
                if(playing&&channels!=null){
                    if(bannerDue){bannerDue=false;channelInfo();}
                    if(neighbours.isEmpty()&&preloads.isEmpty())refreshNeighbours();
                }
                if(playing&&!privateSession&&!countedLive&&liveType(request.title.type)){
                    countedLive=true;
                    LiveGuide.watched(app,request.title);
                }
                if(!playing)upNext.setVisibility(View.GONE);
                playButton.setText(playing?"Ⅱ  Pause":"▶  Play");playButton.setContentDescription(playing?"Pause":"Play");if(miniPlay!=null)miniPlay.setText(playing?"Ⅱ":"▶");
                delayHide();
            }
            @Override public void onPlayerError(PlaybackException error){if(token==serial){updateResolution(VideoSize.UNKNOWN);failover();}}
        });
        MediaItem.Builder item=new MediaItem.Builder().setUri(stream.url).setMediaMetadata(new MediaMetadata.Builder().setTitle(request.title.name).build());
        MediaSource media=new DefaultMediaSourceFactory(data).createMediaSource(item.build());
        if(!externalSub.isEmpty()){String lower=externalSub.toLowerCase(Locale.ROOT).split("\\?")[0];String mime=lower.endsWith(".vtt")?MimeTypes.TEXT_VTT:lower.endsWith(".ass")||lower.endsWith(".ssa")?MimeTypes.TEXT_SSA:MimeTypes.APPLICATION_SUBRIP;
            MediaItem.SubtitleConfiguration sub=new MediaItem.SubtitleConfiguration.Builder(android.net.Uri.parse(externalSub)).setMimeType(mime).setLanguage(externalLanguage).setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build();item.setSubtitleConfigurations(Collections.singletonList(sub));}
        if(!externalSub.isEmpty()){
            // Add-on playback headers belong to the video provider, never a subtitle host.
            PlaybackHttp subtitlePolicy=new PlaybackHttp(externalSub,Collections.emptyMap(),false);
            DataSource.Factory subtitles=()->new LumaHttpDataSource(subtitlePolicy::open);
            MediaSource subtitle=new SingleSampleMediaSource.Factory(subtitles).createMediaSource(item.build().localConfiguration.subtitleConfigurations.get(0),C.TIME_UNSET);
            media=new MergingMediaSource(media,subtitle);
        }
        player.setMediaSource(media);
        // A live channel should tune to the live edge, not the start of its DVR window.
        if(position!=C.TIME_UNSET)player.seekTo(Math.max(0,position));
        player.prepare();
        if(stopped)backgroundWasPlaying=play;
        player.setPlayWhenReady(play&&!stopped);
        lastSample=0;
        lastPosition=position;
    }
    private void failover(){
        handler.removeCallbacks(watchdog);
        spinner.setVisibility(View.GONE);
        if(isFinishing()||(dialogOpen&&menu==null))return;
        if(menu!=null)menu.dismiss();
        long position=liveType(request.title.type)?C.TIME_UNSET:player==null?0:player.getCurrentPosition();
        updateResolution(VideoSize.UNKNOWN);
        Stream bad=request.streams.get(sourceIndex);
        if(!privateSession)StreamChoice.failed(bad);
        if(sourceIndex+1<request.streams.size()){sourceIndex++;g.notice("Trying the next source…");prepare(position);return;}
        if(liveType(request.title.type)&&bad.url.startsWith("http")&&reconnects<2){
            int attempt=++reconnects,token=serial;
            status.setText("Reconnecting live TV…  "+attempt+" / 2");
            status.setVisibility(View.VISIBLE);
            handler.postDelayed(()->{
                if(isFinishing()||token!=serial||stopped||player==null)return;
                if(player.isPlaying())return;
                if(player.getPlaybackState()==Player.STATE_BUFFERING&&!player.getPlayWhenReady())return;
                prepare(C.TIME_UNSET);
            },attempt*1500L);
            return;
        }
        if(player!=null)player.pause();status.setVisibility(View.GONE);showControls(true);
        failedSource=new GlassDialog(g,"This source couldn’t play","Try another source, or check the provider in Stremio.")
                .action("Back to title",false,this::finish,false).action("Retry",false,this::reloadSelection,false).action("Choose source",true,this::sourceMenu,true);
        show(failedSource);
    }
    private void sourceMenu(){
        List<GlassDialog.Choice> choices=new ArrayList<>();
        for(Stream stream:request.streams){
            choices.add(GlassDialog.Choice.source(stream));
        }
        showMenu("Choose a source",request.title.name,choices,sourceIndex,index->{
            if(index==sourceIndex&&player!=null&&player.getPlayerError()==null
                    &&player.getPlaybackState()==Player.STATE_READY)return;
            sourceIndex=index;reconnects=0;
            reloadSelection();
        });
    }
    private void playbackMenu() {
        if(liveType(request.title.type)) {
            pictureMenu();
            return;
        }
        showMenu("Playback","",new String[]{"Playback speed","Picture size"},-1,index->{
            if(index==0) speedMenu(); else pictureMenu();
        });
    }

    private int speedChoice() {
        int saved=app.settings.getInt("playbackSpeed",1);
        return saved>=0&&saved<PLAYBACK_SPEEDS.length?saved:1;
    }

    private void applyPlaybackSpeed() {
        if(player!=null) {
            player.setPlaybackSpeed(liveType(request.title.type)?1f:PLAYBACK_SPEEDS[speedChoice()]);
        }
    }

    private void speedMenu() {
        showMenu("Playback speed","Luma remembers this speed for movies and episodes.",
                SPEED_LABELS,speedChoice(),index->{
                    app.settings.edit().putInt("playbackSpeed",index).apply();
                    applyPlaybackSpeed();
                });
    }

    private int pictureChoice() {
        int saved=app.settings.getInt("pictureSize",0);
        return saved>=0&&saved<PICTURE_MODES.length?saved:0;
    }

    private void applyPictureMode() {
        video.setResizeMode(PICTURE_MODES[mini?0:pictureChoice()]);
    }

    private void pictureMenu() {
        List<GlassDialog.Choice> choices=Arrays.asList(
                new GlassDialog.Choice("Fit","Keep the whole picture at its original proportions."),
                new GlassDialog.Choice("Zoom","Fill the screen and crop the edges if needed."),
                new GlassDialog.Choice("Stretch","Fill the screen by changing the picture proportions."));
        showMenu("Picture size","Applies to the full-screen player.",choices,
                pictureChoice(),index->{
                    app.settings.edit().putInt("pictureSize",index).apply();
                    applyPictureMode();
                });
    }

    private void trackMenu(){
        List<GlassDialog.Choice> tracks=Arrays.asList(
            new GlassDialog.Choice("Audio tracks",activeTrack(C.TRACK_TYPE_AUDIO)),
            new GlassDialog.Choice("Embedded subtitles",activeTrack(C.TRACK_TYPE_TEXT)),
            new GlassDialog.Choice("Add-on subtitles",externalSub.isEmpty()?"Find subtitles online":"External track active"),
            new GlassDialog.Choice("Subtitle settings","Timing, size and background"));
        showMenu("Audio & subtitles","",tracks,-1,index->{
            if(index==0)chooseTrack(C.TRACK_TYPE_AUDIO);else if(index==1)chooseTrack(C.TRACK_TYPE_TEXT);else if(index==2)chooseExternalSubtitle();else captionOptions();
        });
    }
    private static final String[] SIZES={"Small","Medium","Large","Extra large"};
    private static final String[] BACKGROUNDS={"Transparent","Dim","Black"};
    private void applyCaptions(){
        androidx.media3.ui.SubtitleView captions=video.getSubtitleView();
        if(captions==null)return;
        int size=app.settings.getInt("captionSize",1);
        int bg=app.settings.getInt("captionBg",1);
        captions.setApplyEmbeddedFontSizes(false);
        captions.setFractionalTextSize(new float[]{.040f,.0533f,.068f,.084f}[size]);
        captions.setStyle(new androidx.media3.ui.CaptionStyleCompat(Color.WHITE,
                new int[]{Color.TRANSPARENT,0x99000000,Color.BLACK}[bg],Color.TRANSPARENT,
                androidx.media3.ui.CaptionStyleCompat.EDGE_TYPE_OUTLINE,Color.BLACK,null));
    }
    private void captionOptions(){
        showMenu("Subtitle settings","Timing applies to this video. Size and background are saved.",
            new String[]{"Timing  ·  "+captionClock.delayMs+" ms","Size  ·  "+SIZES[app.settings.getInt("captionSize",1)],
                "Background  ·  "+BACKGROUNDS[app.settings.getInt("captionBg",1)]},-1,i->{
            if(i==0){
                String[] values=new String[41];
                for(int n=0;n<values.length;n++)values[n]=n==20?"In sync":Math.abs(n-20)*250+" ms "+(n<20?"earlier":"later");
                showMenu("Subtitle timing","Adjust in quarter seconds",values,20+captionClock.delayMs/250,index->{
                    captionClock.delayMs=(index-20)*250;
                    if(player.isCurrentMediaItemSeekable())player.seekTo(player.getCurrentPosition());
                });
            }else{
                String key=i==1?"captionSize":"captionBg";
                showMenu(i==1?"Subtitle size":"Subtitle background","",i==1?SIZES:BACKGROUNDS,app.settings.getInt(key,1),index->{
                    app.settings.edit().putInt(key,index).apply();applyCaptions();
                });
            }
        });
    }
    private String activeTrack(int type){
        for(Tracks.Group group:player.getCurrentTracks().getGroups())if(group.getType()==type){
            for(int n=0;n<group.length;n++)if(group.isTrackSelected(n)){
                Format format=group.getTrackFormat(n);
                String name=format.label;
                if(name==null||name.isEmpty())name=format.language==null?"Default":Locale.forLanguageTag(format.language).getDisplayLanguage();
                return name+(format.channelCount>0?"  ·  "+format.channelCount+" channels":"");
            }
        }
        return type==C.TRACK_TYPE_TEXT?"Off":"No audio selected";
    }
    private void chooseTrack(int type){
        if(player==null)return;
        List<GlassDialog.Choice> choices=new ArrayList<>();List<TrackSelectionOverride> overrides=new ArrayList<>();
        int selected=-1;boolean disabled=player.getTrackSelectionParameters().disabledTrackTypes.contains(type);
        if(type==C.TRACK_TYPE_TEXT){choices.add(new GlassDialog.Choice("Off","Hide subtitles for this video."));overrides.add(null);if(disabled||!player.getCurrentTracks().isTypeSelected(type))selected=0;}
        for(Tracks.Group group:player.getCurrentTracks().getGroups())if(group.getType()==type)for(int n=0;n<group.length;n++){
            if(!group.isTrackSupported(n))continue;Format format=group.getTrackFormat(n);
            String language=format.language==null?"Unknown language":new Locale(format.language).getDisplayLanguage();
            String label=format.label!=null?format.label:language;
            choices.add(new GlassDialog.Choice(label,language+(format.channelCount>0?" · "+format.channelCount+" channels":"")));
            overrides.add(new TrackSelectionOverride(group.getMediaTrackGroup(),n));
            if(!disabled&&group.isTrackSelected(n))selected=choices.size()-1;
        }
        if(choices.isEmpty()){menuMessage("Audio tracks","No supported audio tracks are available from this source.");return;}
        showMenu(type==C.TRACK_TYPE_TEXT?"Embedded subtitles":"Audio tracks","Tracks included with your current source.",choices,selected,index->{
            if(player==null)return;TrackSelectionParameters.Builder builder=player.getTrackSelectionParameters().buildUpon().clearOverridesOfType(type);
            TrackSelectionOverride override=overrides.get(index);builder.setTrackTypeDisabled(type,override==null);
            if(override!=null)builder.setOverrideForType(override);player.setTrackSelectionParameters(builder.build());
        });
    }
    private void prefetchSubtitles(){
        if(!privateSession&&app.settings.getBoolean(NetworkPrivacy.PREFETCH,false))loadSubtitles();
    }
    private void loadSubtitles(){
        if(subtitleLoading)return;
        subtitleLoading=true;
        PlayerActivity.Request snapshot=request;
        app.io.execute(()->{
            List<JSONObject> result=new ArrayList<>();
            try{result.addAll(app.api.subtitles(app.addons,snapshot.title.type,snapshot.videoId));}
            catch(Exception ignored){}
            handler.post(()->{
                if(isFinishing()||request!=snapshot)return;
                subtitleLoading=false;
                addonSubtitles.clear();
                addonSubtitles.addAll(result);
                View page=pendingSubtitlePage;
                pendingSubtitlePage=null;
                if(page!=null&&menu!=null&&menu.isShowing()&&menu.currentPage()==page){
                    menu.onBackPressed();
                    showExternalSubtitles();
                }
            });
        });
    }
    private void chooseExternalSubtitle(){
        if(!addonSubtitles.isEmpty()){showExternalSubtitles();return;}
        menuMessage("Add-on subtitles","Checking your subtitle providers…");
        pendingSubtitlePage=menu.currentPage();
        loadSubtitles();
    }
    static String subtitleCode(String raw){
        Locale locale=Locale.forLanguageTag(raw.replace('_','-'));
        String lang=locale.getLanguage();
        if(lang.length()==3){
            for(String code:Locale.getISOLanguages()){
                try{if(new Locale(code).getISO3Language().equals(lang))return code;}
                catch(MissingResourceException ignored){}
            }
        }
        return locale.toLanguageTag();
    }
    private void showExternalSubtitles(){
        if(addonSubtitles.isEmpty()){menuMessage("Add-on subtitles","No add-on subtitles found yet. Try embedded subtitles or check your Stremio subtitle add-ons.");return;}
        List<GlassDialog.Choice> choices=new ArrayList<>();List<JSONObject> subtitles=new ArrayList<>(addonSubtitles);
        String preferred=app.settings.getString("subtitleLanguage","en");
        subtitles.sort(Comparator.comparing(sub->!Locale.forLanguageTag(subtitleCode(text(sub,"lang"))).getLanguage().equals(preferred)));
        choices.add(new GlassDialog.Choice("Use embedded subtitles","Switch back to the tracks included in this source."));int selected=externalSub.isEmpty()?0:-1;
        for(JSONObject sub:subtitles){String language=text(sub,"lang");choices.add(new GlassDialog.Choice(Locale.forLanguageTag(subtitleCode(language)).getDisplayLanguage(),NetworkPrivacy.display(text(sub,"id"))));if(externalSub.equals(text(sub,"url")))selected=choices.size()-1;}
        showMenu("Add-on subtitles","Subtitles from your connected Stremio add-ons.",choices,selected,index->{
            if(player==null)return;
            String url=index==0?"":text(subtitles.get(index-1),"url");
            if(url.equals(externalSub))return;
            externalLanguage=index==0?"und":subtitleCode(text(subtitles.get(index-1),"lang"));
            externalSub=url;
            reloadSelection();
        });
    }
    private void sleepMenu(){
        showMenu("Sleep timer","Choose when playback should stop.",new String[]{"Off","After this episode","In 30 minutes","In 60 minutes"},sleepChoice,index->{
            sleepChoice=index;sleepAt=index>=2?SystemClock.elapsedRealtime()+(index==2?1800000L:3600000L):0;stopAtEnd=index==1;g.notice(index==0?"Sleep timer off":"Sleep timer set");
        });
    }
    private Video nextVideo(){List<Video> videos=request.title.videos();for(int i=0;i<videos.size()-1;i++)if(videos.get(i).id.equals(request.videoId)){for(int j=i+1;j<videos.size();j++)if(!videos.get(j).isFuture())return videos.get(j);break;}return null;}
    private void nextEpisode(boolean automatic){Video next=nextVideo();if(next==null){g.notice("You’re all caught up");return;}
        if(automatic&&episodeCount>=2){show(new GlassDialog(g,"Still watching?","Your next episode is ready when you are.").action("Back to title",false,this::finish,false).action("Keep watching",true,()->{episodeCount=0;nextEpisode(false);},true));return;}
        status.setText("Finding the next episode…");
        status.setVisibility(View.VISIBLE);
        int token=++episodeLookup;
        Title title=request.title;
        app.io.execute(()->{
            try{
                StreamResult result=app.api.streams(app.addons,title,next.id,next.json.optJSONArray("streams"));
                handler.post(()->{
                    if(isFinishing()||token!=episodeLookup)return;
                    if(result.streams.isEmpty()){
                        episodeError("No source for the next episode. Try it from the title page.");
                        return;
                    }
                    sync(false);
                    StreamChoice.forVideo(app,title,next.id,privateSession).rank(result.streams);
                    cancelNext=false;
                    captionClock.delayMs=0;
                    request=new PlayerActivity.Request(title,next.id,result.streams,0);
                    app.playback=request;
                    sourceIndex=0;
                    episodeCount++;
                    watchedSinceSync=0;
                    externalSub="";
                    addonSubtitles.clear();
                    subtitleLoading=false;
                    pendingSubtitlePage=null;
                    privateSession=app.privateViewing();
                    titleLabel.setText(title.name+" · S"+next.season+" E"+next.episode);
                    prepare(app.resume(title.id,next.id));
                    prefetchSubtitles();
                });
            }catch(Exception e){
                handler.post(()->{
                    if(token==episodeLookup&&!isFinishing())episodeError(StremioClient.readable(e));
                });
            }
        });
    }
    private void episodeError(String message){
        status.setVisibility(View.GONE);
        g.notice(message);
        showControls(true);
    }
    private void playbackKey(int code){
        if(player==null)return;
        boolean ended=player.getPlaybackState()==Player.STATE_ENDED;
        boolean play=code==KeyEvent.KEYCODE_MEDIA_PLAY||
                (code==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE&&(ended||!player.getPlayWhenReady()));
        if(play&&ended){
            episodeLookup++;
            status.setVisibility(View.GONE);
            player.seekTo(0);
        }
        player.setPlayWhenReady(play);
    }
    void makePrivate(){discardNeighbours();previousChannel=null;privateSession=true;watchedSinceSync=0;}
    private void sync(boolean ended){if(player==null||request==null||privateSession)return;app.progress(request.title,request.videoId,player.getCurrentPosition(),player.getDuration(),watchedSinceSync,ended);watchedSinceSync=0;}
    private void updateTimeline(long pos,long duration){
        if(duration<=0)return;
        String elapsed=clock(pos),end=liveType(request.title.type)?"LIVE":clock(duration);
        if(!elapsed.contentEquals(timeLabel.getText()))timeLabel.setText(elapsed);
        if(!end.contentEquals(endTimeLabel.getText()))endTimeLabel.setText(end);
        if(!seek.isPressed())seek.setProgress((int)(pos*1000/duration));
        seek.setSecondaryProgress((int)Math.min(1000,player.getBufferedPosition()*1000/duration));
    }
    private void showControls(boolean show){if(show)upNext.setVisibility(View.GONE);if(mini){controlsVisible=false;return;}if(dialogOpen&&!show)return;
        if(show&&!controlsVisible&&player!=null)updateTimeline(player.getCurrentPosition(),player.getDuration());
        controlsVisible=show;controls.setVisibility(show?View.VISIBLE:View.INVISIBLE);if(show){playButton.requestFocus();delayHide();}}
    private void delayHide(){handler.removeCallbacks(hide);if(isFinishing())return;if(!mini&&controlsVisible&&!dialogOpen&&player!=null&&player.isPlaying())handler.postDelayed(hide,6000);}
    public boolean dispatchKeyEvent(KeyEvent event){
        int code=event.getKeyCode();
        boolean arrow=code==KeyEvent.KEYCODE_DPAD_LEFT||code==KeyEvent.KEYCODE_DPAD_RIGHT;
        if(event.getAction()==KeyEvent.ACTION_UP&&arrow&&seekingHeld){seekingHeld=false;return true;}
        if(event.getAction()!=KeyEvent.ACTION_DOWN||dialogOpen)return false;
        if(!mini&&liveType(request.title.type)){
            if(numberKey(code,event.getRepeatCount()))return true;
            if(code==KeyEvent.KEYCODE_INFO){channelInfo();return true;}
            if(code==KeyEvent.KEYCODE_MENU){if(event.getRepeatCount()==0)quickChannels(true);return true;}
            if(!controlsVisible&&code==KeyEvent.KEYCODE_DPAD_UP){if(event.getRepeatCount()==0)quickChannels();return true;}
            if(code==KeyEvent.KEYCODE_CHANNEL_UP||code==KeyEvent.KEYCODE_CHANNEL_DOWN){
                if(event.getRepeatCount()%4==0)stepChannel(code==KeyEvent.KEYCODE_CHANNEL_UP?1:-1);
                return true;
            }
            if(code==KeyEvent.KEYCODE_LAST_CHANNEL){if(event.getRepeatCount()==0)previous();return true;}
            if(code==KeyEvent.KEYCODE_GUIDE||(!controlsVisible&&code==KeyEvent.KEYCODE_DPAD_DOWN)){
                if(event.getRepeatCount()==0)channelGuide();return true;
            }
        }
        if(upNext.isShown()&&(code==KeyEvent.KEYCODE_DPAD_CENTER||code==KeyEvent.KEYCODE_ENTER)){
            upNext.setVisibility(View.GONE);nextEpisode(false);return true;
        }
        if(arrow&&event.getRepeatCount()==0)seekingHeld=false;
        if(!mini&&arrow&&player!=null&&(!controlsVisible||seekingHeld||seek.hasFocus())){
            long now=SystemClock.elapsedRealtime();
            if(event.getRepeatCount()==0||now-lastSeek>=280){
                int repeats=event.getRepeatCount();
                long step=repeats>=20?60000:repeats>=6?30000:10000;
                lastSeek=now;seekingHeld=true;
                if(!controlsVisible)showControls(true);
                seekBy(code==KeyEvent.KEYCODE_DPAD_LEFT?-step:step);
            }
            return true;
        }
        if(code==KeyEvent.KEYCODE_P||code==KeyEvent.KEYCODE_WINDOW){if(mini)activity.restorePlayer();else activity.miniPlayer();return true;}
        if(code==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE||code==KeyEvent.KEYCODE_MEDIA_PLAY||code==KeyEvent.KEYCODE_MEDIA_PAUSE){if(player!=null){playbackKey(code);showControls(true);}return true;}
        if(mini)return false;
        if(!controlsVisible){if(code==KeyEvent.KEYCODE_DPAD_LEFT||code==KeyEvent.KEYCODE_DPAD_RIGHT){if(player!=null)seekBy(code==KeyEvent.KEYCODE_DPAD_LEFT?-10000:10000);showControls(true);return true;}if(code==KeyEvent.KEYCODE_DPAD_CENTER||code==KeyEvent.KEYCODE_DPAD_UP||code==KeyEvent.KEYCODE_DPAD_DOWN||code==KeyEvent.KEYCODE_ENTER){showControls(true);return true;}}
        delayHide();return false;
    }
    private void menuMessage(String title,String message){
        showMenu(title,message,Collections.emptyList(),-1,null);
    }
    private void showMenu(String title,String message,String[] labels,int selected,IntConsumer action){
        List<GlassDialog.Choice> choices=new ArrayList<>();
        for(String label:labels)choices.add(new GlassDialog.Choice(label));
        showMenu(title,message,choices,selected,action);
    }
    private void showMenu(String title,String message,List<GlassDialog.Choice> choices,int selected,IntConsumer action){
        if(isFinishing())return;
        if(menu!=null&&menu.isShowing()){
            menu.push(title,message,choices,selected,action);
            return;
        }
        View opener=controls.findFocus();
        menu=new PlayerMenuDialog(g);
        menu.push(title,message,choices,selected,action);
        // Retain D-pad focus without covering the video with the playback controls.
        controls.setAlpha(0f);
        show(menu,opener);
    }
    private void show(Dialog dialog){show(dialog,null);}
    private void show(Dialog dialog,View opener){
        if(isFinishing())return;handler.removeCallbacks(hide);dialogs.add(dialog);dialogOpen=true;
        dialog.setOnDismissListener(d->{
            dialogs.remove(dialog);
            dialogOpen=!dialogs.isEmpty();
            if(isFinishing())return;
            if(dialog==menu){
                menu=null;
                pendingSubtitlePage=null;
                controls.setAlpha(1f);
                if(!mini&&controlsVisible&&opener!=null)opener.requestFocus();
            }
            delayHide();
        });
        dialog.show();
    }
    private void seekBy(long delta){
        if(player!=null)seekToPreview(player.getCurrentPosition()+delta);
    }
    private void seekToPreview(long position){
        if(!player.isCurrentMediaItemSeekable())return;
        long duration=player.getDuration();
        position=Math.max(0,position);
        if(duration>0){
            position=Math.min(position,duration);
            if(!mini)scrubber.target((float)position/duration,clock(position));
        }
        player.seekTo(position);
        delayHide();
    }
    private void buildUpNext(){
        upNext=new FrameLayout(activity);
        g.overlay(upNext,22);
        g.at(root,upNext,449,108,793,323);
        upNextArt=new ImageView(activity);
        upNextArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
        g.material(upNextArt,16);
        g.at(upNext,upNextArt,146,84,12,12);
        upNextTime=g.text("",15,g.accent(),true);
        g.at(upNext,upNextTime,262,24,175,14);
        upNextTitle=g.text("",17,Glass.WHITE,true);
        upNextTitle.setMaxLines(2);
        upNextTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        g.at(upNext,upNextTitle,261,54,175,43);
        upNext.setVisibility(View.GONE);
    }
    private void updateOverlays(long pos,long duration){
        int seconds=PlayerReadout.countdown(duration>0?duration-pos:0,player.getPlaybackParameters().speed);
        boolean visible=!controlsVisible&&!cancelNext&&duration>0&&seconds>0&&upcoming!=null&&!mini&&!stopped&&!stopAtEnd&&!dialogOpen&&episodeCount<2
                &&player.isPlaying()&&app.settings.getBoolean("autoplay",true);
        upNext.setVisibility(visible?View.VISIBLE:View.GONE);
        if(!visible)return;
        if(!upNextLoaded){
            String image=text(upcoming.json,"thumbnail");
            if(image.isEmpty())image=request.title.landscapeArtwork();
            Glass.load(upNextArt,image,320);
            upNextTitle.setText("S"+upcoming.season+" E"+upcoming.episode+"   "+upcoming.name);
            upNextLoaded=true;
        }
        upNextTime.setText(seconds+"s  ·  OK next  ·  Back cancel");
    }
    public void onBackPressed(){
        if(!digits.isEmpty()){cancelNumber();return;}
        if(pendingChannel!=null){++tuneGeneration;pendingChannel=null;g.notice("Channel change cancelled");return;}
        if(upNext.isShown()){cancelNext=true;upNext.setVisibility(View.GONE);g.notice("Autoplay cancelled for this episode");return;}
        if(controlsVisible&&player!=null&&player.isPlaying())showControls(false);else finish();}
    public void onResume(){stopped=false;if(player==null)return;if(backgroundWasPlaying){backgroundWasPlaying=false;player.play();}if(player.getPlaybackState()==Player.STATE_BUFFERING){watchBuffer();}delayHide();}
    public void onStop(){discardNeighbours();cancelNumber();if(channels!=null)channels.clear();stopped=true;seekingHeld=false;++tuneGeneration;pendingChannel=null;scrubber.clear();if(player!=null){backgroundWasPlaying=player.getPlayWhenReady();sync(false);player.pause();lastSample=0;handler.removeCallbacks(hide);handler.removeCallbacks(watchdog);}}
    public void release(){if(closed)return;discardNeighbours();if(channels!=null)channels.clear();scrubber.clear();sync(false);closed=true;serial++;for(Dialog dialog:new ArrayList<>(dialogs))if(dialog.isShowing())dialog.dismiss();dialogs.clear();dialogOpen=false;handler.removeCallbacksAndMessages(null);if(player!=null){video.setPlayer(null);player.release();player=null;}updateResolution(VideoSize.UNKNOWN);root.setKeepScreenOn(false);app.playback=null;}
    private static String clock(long ms){long sec=Math.max(0,ms/1000);return sec>=3600?String.format(Locale.US,"%d:%02d:%02d",sec/3600,sec/60%60,sec%60):String.format(Locale.US,"%02d:%02d",sec/60,sec%60);}
}
