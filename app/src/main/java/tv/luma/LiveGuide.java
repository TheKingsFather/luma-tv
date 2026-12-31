package tv.luma;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;
import java.nio.charset.StandardCharsets;
import static tv.luma.Models.*;

/** A compact, remote-first guide for channels already loaded by the Live tab. */
final class LiveGuide {
    private final Glass g;
    private final LumaApp app;
    private final LinearLayout bar;
    private final Consumer<Title> tune,hero;
    private final Map<String,List<Title>> groups=new LinkedHashMap<>();
    private static final String[] LABELS={"Programme guide","Favourites","Continue watching"};

    LiveGuide(Glass glass,LumaApp application,LinearLayout parent,Consumer<Title> play,Consumer<Title> preview){
        g=glass;app=application;tune=play;hero=preview;
        bar=g.row();
        parent.addView(bar,new LinearLayout.LayoutParams(-1,g.u(46)));
        for(int i=0;i<LABELS.length;i++){
            final int mode=i;
            TextView button=g.button(LABELS[i],false,()->open(mode));
            button.setMinHeight(0);
            button.setPadding(g.u(20),0,g.u(20),0);
            button.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,g.u(14));
            bar.addView(button,new LinearLayout.LayoutParams(-2,g.u(36)));
            g.gap(bar,12);
        }
        bar.setVisibility(View.GONE);
    }
    private static String catalogId(Catalog c){
        return StremioClient.resourceUrl(c.addon,"catalog",c.type,c.id,"");
    }
    void retain(Collection<Catalog> catalogs){
        Set<String> keys=new HashSet<>();
        for(Catalog c:catalogs)keys.add(catalogId(c));
        groups.keySet().retainAll(keys);
        bar.setVisibility(groups.values().stream().allMatch(List::isEmpty)?View.GONE:View.VISIBLE);
    }
    void set(Catalog catalog,List<Title> titles){
        groups.put(catalogId(catalog),titles);
        bar.setVisibility(groups.values().stream().allMatch(List::isEmpty)?View.GONE:View.VISIBLE);
    }
    boolean focus(){return bar.isShown()&&bar.getChildAt(0).requestFocus();}

    // Store opaque identifiers only. Never retain stream URLs, headers or programme data.
    static String id(Title t){
        return UUID.nameUUIDFromBytes((t.type+"|"+t.id).getBytes(StandardCharsets.UTF_8)).toString();
    }
    static String key(LumaApp app,String kind){
        return "live."+kind+"."+UUID.nameUUIDFromBytes(app.authKey.getBytes(StandardCharsets.UTF_8));
    }
    static List<String> recent(LumaApp app){
        String saved=app.settings.getString(key(app,"recent"),"");
        return saved.isEmpty()?new ArrayList<>():new ArrayList<>(Arrays.asList(saved.split(",")));
    }
    static Set<String> stars(LumaApp app){
        return new HashSet<>(app.settings.getStringSet(key(app,"stars"),Collections.emptySet()));
    }
    static Title lastChannel(LumaApp app,List<Title> channels){
        if(app.privateViewing()||!app.connected())return null;
        List<String> ids=recent(app);
        if(!ids.isEmpty())for(Title t:channels)if(id(t).equals(ids.get(0)))return t;
        return null;
    }
    static void watched(LumaApp app,Title title){
        if(!liveType(title.type)||app.privateViewing()||!app.connected())return;
        List<String> ids=recent(app);
        ids.remove(id(title));
        ids.add(0,id(title));
        app.settings.edit().putString(key(app,"recent"),String.join(",",ids.subList(0,Math.min(30,ids.size())))).apply();
    }
    private TextView line(String value,int size,int color,boolean bold){
        TextView view=g.text(value,size,color,bold);
        view.setSingleLine();
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }
    void order(List<Catalog> catalogs){
        Map<String,List<Title>> sorted=new LinkedHashMap<>();
        for(Catalog c:catalogs){
            String key=catalogId(c);
            sorted.put(key,groups.getOrDefault(key,Collections.emptyList()));
        }
        groups.clear();
        groups.putAll(sorted);
    }
    List<Title> channels(){
        Map<String,Title> result=new LinkedHashMap<>();
        for(List<Title> group:groups.values())for(Title t:group)
            if(liveType(t.type))result.putIfAbsent(id(t),t);
        return new ArrayList<>(result.values());
    }
    private void open(int mode){
        Map<String,Title> channels=new LinkedHashMap<>();
        for(List<Title> list:groups.values())for(Title title:list)channels.putIfAbsent(id(title),title);
        String favKey=key(app,"stars");
        Set<String> stars=new HashSet<>(app.settings.getStringSet(favKey,Collections.emptySet()));
        List<Title> titles=new ArrayList<>();
        if(mode==2){
            if(app.privateViewing()){g.notice("History is hidden during private viewing.");return;}
            Set<String> history=new LinkedHashSet<>(recent(app));
            for(Title previous:app.previousChannels())history.add(id(previous));
            for(String key:history){
                Title channel=channels.get(key);
                if(channel!=null&&liveType(channel.type))titles.add(channel);
                if(titles.size()==30)break;
            }
        }else{
            for(Title t:channels.values())if(mode==0||stars.contains(id(t)))titles.add(t);
        }
        if(titles.isEmpty()){
            g.notice(mode==1?"Press Right on a channel in the guide to save it.":"No recently watched channels in this list.");
            return;
        }
        Dialog dialog=new Dialog(g.activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel=g.column();
        g.pad(panel,24,20);
        panel.setBackground(g.surface(24));
        LinearLayout head=g.row();
        head.addView(line(LABELS[mode],24,Glass.WHITE,true),new LinearLayout.LayoutParams(0,-2,1));
        head.addView(line("OK  Watch     →  Toggle favourite     Back  Close",13,Glass.MUTED,false));
        panel.addView(head);
        g.spacer(panel,16);
        LinearLayout labels=g.row();
        g.pad(labels,16,0);
        labels.addView(line("CHANNEL",12,Glass.MINT,true),g.u(320),-2);
        labels.addView(line("ON NOW",12,Glass.MINT,true),g.u(382),-2);
        labels.addView(line("UP NEXT",12,Glass.MINT,true));
        panel.addView(labels);
        g.spacer(panel,10);
        ListView list=new ListView(g.activity);
        list.setSelector(g.panel(16,true));
        list.setDivider(new ColorDrawable(Color.TRANSPARENT));
        list.setDividerHeight(g.u(6));
        list.setVerticalScrollBarEnabled(false);
        panel.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        class Row extends LinearLayout {
            final TextView star=line("",20,g.accent(),true);
            final TextView name=line("",15,Glass.WHITE,true);
            final TextView now=line("",14,Glass.WHITE,false);
            final TextView next=line("",14,Glass.MUTED,false);
            final ImageView logo=new ImageView(g.activity),art=new ImageView(g.activity);
            Row(){
                super(g.activity);
                setGravity(Gravity.CENTER_VERTICAL);
                setLayoutParams(new AbsListView.LayoutParams(-1,g.u(76)));
                g.pad(this,16,0);
                logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
                art.setScaleType(ImageView.ScaleType.CENTER_CROP);
                addView(star,g.u(30),-2);
                addView(logo,g.u(64),g.u(50));
                g.gap(this,12);
                addView(name,g.u(200),-2);
                g.gap(this,14);
                addView(art,g.u(94),g.u(54));
                g.gap(this,12);
                addView(now,g.u(260),-2);
                g.gap(this,16);
                addView(next,new LinearLayout.LayoutParams(0,-2,1));
            }
            void bind(Title t){
                Programme p=Programme.read(t.json,System.currentTimeMillis());
                star.setText(stars.contains(id(t))?"★":"☆");
                name.setText(t.name);
                String channelLogo=Programme.first(t.json,"logo","poster","background");
                Glass.load(logo,channelLogo,160);
                Glass.load(art,p.art.isEmpty()?t.background:p.art,240);
                now.setText(p.now.isEmpty()?"Schedule unavailable":p.now);
                next.setText(p.next.isEmpty()?"—":p.next);
            }
        }
        BaseAdapter adapter=new BaseAdapter(){
            public int getCount(){return titles.size();}
            public Title getItem(int position){return titles.get(position);}
            public long getItemId(int position){return position;}
            public View getView(int position,View old,ViewGroup parent){
                Row row=old instanceof Row?(Row)old:new Row();
                row.bind(getItem(position));
                return row;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent,view,i,rowId)->{
            Title t=titles.get(i);
            dialog.dismiss();
            hero.accept(t);
            tune.accept(t);
        });
        list.setOnKeyListener((view,key,event)->{
            if(key!=KeyEvent.KEYCODE_DPAD_RIGHT)return false;
            int i=list.getSelectedItemPosition();
            if(event.getAction()!=KeyEvent.ACTION_DOWN||event.getRepeatCount()!=0||i<0)return true;
            String channel=id(titles.get(i));
            if(!stars.add(channel))stars.remove(channel);
            app.settings.edit().putStringSet(favKey,new HashSet<>(stars)).apply();
            if(mode==1)titles.remove(i);
            if(titles.isEmpty())dialog.dismiss();
            else adapter.notifyDataSetChanged();
            return true;
        });
        dialog.setContentView(panel);
        Window window=dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.getDecorView().setSystemUiVisibility(g.activity.getWindow().getDecorView().getSystemUiVisibility());
        dialog.show();
        window.setLayout(g.u(1120),g.u(590));
        list.requestFocus();
        Runnable refresh=new Runnable(){
            public void run(){
                if(!dialog.isShowing())return;
                adapter.notifyDataSetChanged();
                list.postDelayed(this,60000);
            }
        };
        list.postDelayed(refresh,60000);
        dialog.setOnDismissListener(d->list.removeCallbacks(refresh));
    }
}
