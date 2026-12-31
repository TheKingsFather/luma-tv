package tv.luma;

import android.text.TextUtils;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.List;
import java.util.function.Consumer;
import static tv.luma.Models.*;

/** D-pad entry requires an explicit Watch so browsing numbers never interrupts video. */
final class ChannelPad extends LinearLayout {
    private final TextView display,preview;
    private final TextView[] keys=new TextView[12];
    private final List<Title> lineup;
    private final Consumer<Title> watch;
    private String entry="";
    ChannelPad(Glass g,List<Title> lineup,Consumer<Title> watch){
        super(g.activity);
        this.lineup=lineup;
        this.watch=watch;
        setOrientation(VERTICAL);
        setClipChildren(false);
        setVisibility(GONE);
        display=g.text("",36,g.accent(),true);
        display.setGravity(Gravity.CENTER);
        addView(display,-1,g.u(70));
        preview=g.text("",16,Glass.WHITE,true);
        preview.setSingleLine();preview.setEllipsize(TextUtils.TruncateAt.END);
        preview.setGravity(Gravity.CENTER);
        addView(preview,-1,g.u(38));
        g.spacer(this,18);
        String[] labels={"1","2","3","4","5","6","7","8","9","Delete","0","Watch"};
        for(int r=0;r<4;r++){
            LinearLayout row=g.row();
            addView(row,-1,g.u(62));
            for(int c=0;c<3;c++){
                int i=3*r+c;
                TextView key=g.button(labels[i],i==11,()->press(labels[i]));
                key.setPadding(0,0,0,0);
                key.setMinHeight(0);
                key.setTextSize(TypedValue.COMPLEX_UNIT_PX,g.u(i==9||i==11?15:21));
                keys[i]=key;
                if(c>0)g.gap(row,10);
                row.addView(key,new LayoutParams(0,g.u(58),1));
            }
            g.spacer(this,10);
        }
        for(int i=0;i<keys.length;i++){
            TextView k=keys[i];
            k.setNextFocusLeftId(keys[i%3==0?i:i-1].getId());
            k.setNextFocusRightId(keys[i%3==2?i:i+1].getId());
            k.setNextFocusDownId(keys[i<9?i+3:i].getId());
            k.setNextFocusUpId(keys[i>=3?i-3:i].getId());
        }
    }
    void open(){
        entry="";
        setVisibility(VISIBLE);
        update();
        keys[0].requestFocus();
    }
    boolean handle(int code){
        int digit=code>=KeyEvent.KEYCODE_0&&code<=KeyEvent.KEYCODE_9?code-KeyEvent.KEYCODE_0:
                code>=KeyEvent.KEYCODE_NUMPAD_0&&code<=KeyEvent.KEYCODE_NUMPAD_9?code-KeyEvent.KEYCODE_NUMPAD_0:-1;
        if(digit>=0)press(Integer.toString(digit));
        else if(code==KeyEvent.KEYCODE_DEL)press("Delete");
        else return false;
        return true;
    }
    private int number(){return entry.isEmpty()?0:Integer.parseInt(entry);}
    private void press(String key){
        if(key.equals("Watch")){
            if(number()>0&&number()<=lineup.size())watch.accept(lineup.get(number()-1));
            else preview.setText("Choose 1 to "+lineup.size());
            return;
        }
        if(key.equals("Delete")){
            if(!entry.isEmpty())entry=entry.substring(0,entry.length()-1);
        }else if(entry.length()<5)entry+=key;
        update();
    }
    private void update(){
        int number=number();
        display.setText(entry.isEmpty()?"—":entry);
        preview.setText(number>0&&number<=lineup.size()?lineup.get(number-1).name:"Choose 1 to "+lineup.size());
    }
}
