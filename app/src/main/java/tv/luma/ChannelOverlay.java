package tv.luma;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.*;
import android.widget.*;
import android.text.*;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import java.util.*;
import java.util.function.Consumer;
import static tv.luma.Models.*;

/** Lightweight player overlays. Channel browsing reuses visible rows and never pauses playback. */
final class ChannelOverlay {
    private final Glass g;
    private final FrameLayout banner;
    private final ImageView logo;
    private final TextView name,now,next,digits;
    private final ProgressBar progress;
    private final Runnable hide;
    ChannelOverlay(Glass glass,FrameLayout root){
        g=glass;
        banner=new FrameLayout(g.activity);
        banner.setBackground(g.surface(10));
        banner.setVisibility(View.GONE);
        banner.setElevation(g.u(4));
        g.at(root,banner,326,65,44,38);
        hide=()->banner.setVisibility(View.GONE);
        logo=new ImageView(g.activity);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        g.at(banner,logo,43,41,10,12);
        name=line("",9,g.accent(),true);
        now=line("",11,Glass.WHITE,true);
        next=line("",8,Glass.MUTED,false);
        g.at(banner,name,251,13,63,6);
        g.at(banner,now,251,17,63,19);
        g.at(banner,next,251,13,63,36);
        progress=new ProgressBar(g.activity,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(g.accent()));
        g.at(banner,progress,251,7,63,51);
        digits=line("",27,Glass.WHITE,true);
        digits.setBackground(g.surface(16));
        digits.setGravity(Gravity.CENTER);
        digits.setVisibility(View.GONE);
        g.at(root,digits,192,63,1044,38);
    }
    private TextView line(String title,int size,int color,boolean bold){
        TextView t=g.text(title,size,color,bold);
        t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER_VERTICAL);return t;
    }
    void input(String value){
        digits.setText("CH  "+value);
        digits.setVisibility(value.isEmpty()?View.GONE:View.VISIBLE);
    }
    void clear(){
        banner.removeCallbacks(hide);
        hide.run();input("");
    }
    void show(Title t,int number,boolean star){
        Programme p=Programme.read(t.json,System.currentTimeMillis());
        String artwork=Programme.first(t.json,"logo","poster");
        Glass.load(logo,artwork,180);
        boolean hasLogo=!artwork.isEmpty();
        for(View v:new View[]{name,now,next,progress}){
            FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)v.getLayoutParams();
            lp.leftMargin=g.u(hasLogo?63:11);
            lp.width=g.u(hasLogo?251:303);
            v.setLayoutParams(lp);
        }
        name.setText("LIVE    "+number+"   ·   "+t.name+(star?"   ★":""));
        now.setText(p.now.isEmpty()?"Schedule unavailable":p.now);
        next.setText(p.next.isEmpty()?"↑ Channels     ↓ Guide     CH + / − Switch":"Next   "+p.next);
        progress.setVisibility(p.progress<0?View.GONE:View.VISIBLE);
        progress.setProgress(Math.round(1000*p.progress));
        banner.removeCallbacks(hide);
        banner.setVisibility(View.VISIBLE);
        banner.postDelayed(hide,5000);
    }
    private TextView tool(LinearLayout parent,String label){
        TextView t=g.button(label,false,()->{});
        t.setPadding(0,0,0,0);t.setMinHeight(0);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,g.u(15));
        if(parent.getChildCount()>0)g.gap(parent,9);
        parent.addView(t,new LinearLayout.LayoutParams(0,g.u(43),1));
        return t;
    }
    Dialog list(LumaApp app,List<Title> all,int current,Consumer<Title> tune,Runnable changed,boolean privateMode,boolean focusTools){
        Dialog dialog=new Dialog(g.activity,android.R.style.Theme_Material_NoActionBar_Fullscreen);
        LinearLayout panel=g.column();
        panel.setBackground(g.surface(24));g.pad(panel,22,22);
        TextView heading=line("Channels",25,Glass.WHITE,true);
        panel.addView(heading);
        g.spacer(panel,12);
        LinearLayout tools=g.row();
        panel.addView(tools);
        TextView search=tool(tools,"Search");
        TextView recent=privateMode?null:tool(tools,"Recent");
        TextView keypad=tool(tools,"123");
        keypad.setContentDescription("Channel number pad");
        String help="← Filter     → Star     OK Watch     Back Close";
        TextView hint=line(help,13,Glass.MUTED,false);
        g.spacer(panel,10);
        panel.addView(hint);
        g.spacer(panel,10);
        EditText query=new EditText(g.activity);
        query.setSingleLine();
        query.setHint("Channel or programme");
        query.setBackground(g.panel(16,false));
        query.setTextColor(Glass.WHITE);
        query.setHintTextColor(Glass.MUTED);
        query.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,g.u(16));
        query.setImeOptions(EditorInfo.IME_ACTION_SEARCH|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        query.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        g.pad(query,15,6);
        query.setVisibility(View.GONE);
        panel.addView(query,-1,g.u(48));
        ChannelPad pad=new ChannelPad(g,all,t->{dialog.dismiss();tune.accept(t);});
        panel.addView(pad);
        TextView empty=line("",14,Glass.MUTED,false);
        empty.setSingleLine(false);empty.setMaxLines(3);empty.setGravity(Gravity.CENTER);
        empty.setVisibility(View.GONE);
        panel.addView(empty,-1,g.u(100));
        ChannelIndex index=new ChannelIndex(all);
        InputMethodManager keyboard=g.activity.getSystemService(InputMethodManager.class);
        ListView list=new ListView(g.activity);
        list.setId(View.generateViewId());
        list.setSelector(new ColorDrawable(Color.TRANSPARENT));
        list.setOnFocusChangeListener((view,focused)->list.setSelector(
                focused?g.panel(14,true):new ColorDrawable(Color.TRANSPARENT)));
        list.setDivider(new ColorDrawable(Color.TRANSPARENT));
        list.setDividerHeight(g.u(6));
        list.setVerticalScrollBarEnabled(false);
        list.setClipToOutline(true);list.setOutlineProvider(ViewOutlineProvider.BOUNDS);
        panel.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        Set<String> stars=LiveGuide.stars(app);
        class Row extends LinearLayout {
            final TextView number=line("",15,g.accent(),true),channel=line("",16,Glass.WHITE,true),
                    programme=line("",13,Glass.MUTED,false),star=line("",18,g.accent(),true);
            Row(){
                super(g.activity);
                setGravity(Gravity.CENTER_VERTICAL);
                setLayoutParams(new AbsListView.LayoutParams(-1,g.u(62)));
                g.pad(this,12,0);
                addView(number,g.u(53),-2);
                LinearLayout text=g.column();
                text.addView(channel);text.addView(programme);
                addView(text,new LinearLayout.LayoutParams(0,-2,1));
                addView(star,g.u(24),-2);
            }
        }
        class Channels extends BaseAdapter {
            final List<Integer> positions=new ArrayList<>();
            boolean only,history,searching;
            int anchor=current;
            void render(String title,int selected,String message){
                heading.setText(title+"   ·   "+positions.size());
                empty.setText(message);
                empty.setVisibility(positions.isEmpty()?View.VISIBLE:View.GONE);
                notifyDataSetChanged();
                if(!positions.isEmpty())list.setSelection(Math.max(0,positions.indexOf(selected)));
            }
            void fill(boolean filter,int selected){
                positions.clear();
                only=filter;history=false;searching=false;
                for(int n=0;n<all.size();n++)if(!only||stars.contains(LiveGuide.id(all.get(n))))positions.add(n);
                if(positions.isEmpty()){
                    g.notice("Press Right to star a channel");
                    fill(false,selected);return;
                }
                hint.setText(help);
                render(only?"Favourites":"Channels",selected,"");
            }
            void hideInput(){
                if(keyboard!=null)keyboard.hideSoftInputFromWindow(query.getWindowToken(),0);
                query.setVisibility(View.GONE);
            }
            void restore(){
                hideInput();
                pad.setVisibility(View.GONE);
                tools.setVisibility(View.VISIBLE);list.setVisibility(View.VISIBLE);
                fill(false,anchor);
                list.requestFocus();
            }
            void remember(){
                int row=list.getSelectedItemPosition();
                if(row>=0&&row<positions.size())anchor=positions.get(row);
            }
            void history(){
                if(history){restore();return;}
                remember();hideInput();
                searching=false;only=false;history=true;
                positions.clear();
                if(!privateMode&&!app.privateViewing())positions.addAll(index.recent(LiveGuide.recent(app)));
                hint.setText("Most recent first     OK Watch     Back All");
                render("Recent",-1,"Recently watched channels appear here when they are in your Live list.");
                if(!positions.isEmpty()){list.requestFocus();list.setSelection(0);}
            }
            void results(){
                if(!searching)return;
                positions.clear();
                positions.addAll(index.search(query.getText().toString(),System.currentTimeMillis()));
                render("Search",-1,"No matches. Try a channel name or number.");
            }
            void search(){
                remember();
                only=false;history=false;searching=true;
                hint.setText("Search this list     ↓ Results     Back All");
                query.setVisibility(View.VISIBLE);
                query.setText("");
                query.requestFocus();
                query.post(()->{
                    if(keyboard!=null&&query.isShown()&&query.hasFocus())keyboard.showSoftInput(query,InputMethodManager.SHOW_IMPLICIT);
                });
            }
            void numberPad(){
                remember();hideInput();
                history=false;searching=false;only=false;
                tools.setVisibility(View.GONE);list.setVisibility(View.GONE);empty.setVisibility(View.GONE);
                heading.setText("Channel number");
                hint.setText("Choose digits, then Watch     Back All");
                pad.open();
            }
            void focusResults(){
                if(keyboard!=null)keyboard.hideSoftInputFromWindow(query.getWindowToken(),0);
                if(!positions.isEmpty()){list.requestFocus();list.setSelection(0);}
            }
            public int getCount(){return positions.size();}
            public Title getItem(int i){return all.get(positions.get(i));}
            public long getItemId(int i){return positions.get(i);}
            public View getView(int i,View recycled,ViewGroup parent){
                Row row=recycled instanceof Row?(Row)recycled:new Row();
                int n=positions.get(i);
                Title title=all.get(n);
                row.number.setText(String.valueOf(n+1));
                row.channel.setText(title.name);
                row.channel.setTextColor(n==current?g.accent():Glass.WHITE);
                String airing=Programme.read(title.json,System.currentTimeMillis()).now;
                row.programme.setText(n==current?"Playing now":airing.isEmpty()?"Live TV":airing);
                row.star.setText(stars.contains(LiveGuide.id(title))?"★":"");
                return row;
            }
        }
        Channels adapter=new Channels();
        list.setAdapter(adapter);
        search.setOnClickListener(v->adapter.search());
        if(recent!=null)recent.setOnClickListener(v->adapter.history());
        keypad.setOnClickListener(v->adapter.numberPad());
        query.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence text,int start,int count,int after){}
            public void onTextChanged(CharSequence text,int start,int before,int count){adapter.results();}
            public void afterTextChanged(Editable e){}
        });
        query.setOnEditorActionListener((v,action,event)->{
            if(action!=EditorInfo.IME_ACTION_SEARCH&&action!=EditorInfo.IME_ACTION_DONE&&
                    (event==null||event.getKeyCode()!=KeyEvent.KEYCODE_ENTER))return false;
            adapter.focusResults();return true;
        });
        query.setOnKeyListener((v,code,event)->{
            if(code!=KeyEvent.KEYCODE_DPAD_DOWN)return false;
            if(event.getAction()==KeyEvent.ACTION_DOWN)adapter.focusResults();
            return true;
        });
        dialog.setOnKeyListener((d,code,event)->{
            if(code==KeyEvent.KEYCODE_BACK&&(adapter.searching||adapter.history||pad.isShown())){
                if(event.getAction()==KeyEvent.ACTION_UP&&!event.isCanceled())adapter.restore();
                return true;
            }
            if(code==KeyEvent.KEYCODE_MENU&&!pad.isShown()){
                if(event.getAction()==KeyEvent.ACTION_DOWN)search.requestFocus();
                return true;
            }
            if(pad.isShown()&&event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)return pad.handle(code);
            return false;
        });
        list.setOnItemClickListener((parent,v,i,id)->{dialog.dismiss();tune.accept(adapter.getItem(i));});
        list.setOnKeyListener((v,code,event)->{
            if(code==KeyEvent.KEYCODE_DPAD_UP&&list.getSelectedItemPosition()==0){
                if(event.getAction()==KeyEvent.ACTION_DOWN){
                    if(adapter.searching)query.requestFocus();else search.requestFocus();
                }
                return true;
            }
            if(code!=KeyEvent.KEYCODE_DPAD_LEFT&&code!=KeyEvent.KEYCODE_DPAD_RIGHT)return false;
            int i=list.getSelectedItemPosition();
            if(event.getAction()!=KeyEvent.ACTION_DOWN||event.getRepeatCount()!=0||i<0||i>=adapter.getCount())return true;
            int n=adapter.positions.get(i);
            if(code==KeyEvent.KEYCODE_DPAD_LEFT){
                if(adapter.searching||adapter.history)adapter.restore();
                else adapter.fill(!adapter.only,n);
                return true;
            }
            String id=LiveGuide.id(all.get(n));
            if(!stars.add(id))stars.remove(id);
            app.settings.edit().putStringSet(LiveGuide.key(app,"stars"),new HashSet<>(stars)).apply();
            changed.run();
            if(adapter.only)adapter.fill(true,n);else adapter.notifyDataSetChanged();
            return true;
        });
        dialog.setContentView(panel);
        Window w=dialog.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);
        w.setLayout(g.u(414),ViewGroup.LayoutParams.MATCH_PARENT);
        w.setDimAmount(.12f);
        w.getDecorView().setPadding(g.u(18),g.u(18),0,g.u(18));
        w.getDecorView().setSystemUiVisibility(g.activity.getWindow().getDecorView().getSystemUiVisibility());
        adapter.fill(false,current);
        dialog.setOnShowListener(d->{
            if(focusTools)search.requestFocus();
            else {
                list.requestFocus();
                list.setSelection(Math.max(0,current));
            }
        });
        return dialog;
    }
}
