package tv.luma;

import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.util.List;
import java.util.function.IntConsumer;

/** One window per playback menu, with nested pages that preserve their scroll and focus. */
final class PlayerMenuDialog extends Dialog {
    private final Glass g;
    private final FrameLayout pages;

    @android.annotation.SuppressLint("RtlHardcoded") // The slide animation uses the physical right edge.
    PlayerMenuDialog(Glass g){
        super(g.activity);
        this.g=g;
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        pages=new FrameLayout(g.activity);
        int[] colors=g.theme().surface.clone();
        for(int i=0;i<colors.length;i++)colors[i]=0xe8000000|(colors[i]&0x00ffffff);
        GradientDrawable glass=new GradientDrawable(GradientDrawable.Orientation.TL_BR,colors);
        glass.setCornerRadius(g.u(28));
        glass.setStroke(g.u(1),0x55ffffff);
        pages.setBackground(glass);
        pages.setClipToOutline(true);
        setContentView(pages);
        setCanceledOnTouchOutside(false);

        Window window=getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
        window.setLayout(g.u(400),ViewGroup.LayoutParams.MATCH_PARENT);
        window.setWindowAnimations(R.style.PlayerMenuAnimation);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(.22f);
        View decor=window.getDecorView();
        decor.setSystemUiVisibility(g.activity.getWindow().getDecorView().getSystemUiVisibility());
        decor.setPadding(0,g.u(18),g.u(18),g.u(18));
    }

    View currentPage(){return pages.getChildAt(pages.getChildCount()-1);}

    void push(String title,String message,List<GlassDialog.Choice> items,int selected,IntConsumer action){
        boolean nested=pages.getChildCount()>0;
        if(nested){
            View parent=pages.getChildAt(pages.getChildCount()-1);
            parent.setTag(parent.findFocus());
            parent.setVisibility(View.INVISIBLE);
        }
        LinearLayout page=g.column();
        g.pad(page,22,26);
        LinearLayout brand=g.row();
        brand.addView(g.icon("logo",g.accent(),24));
        g.gap(brand,10);
        TextView wordmark=g.text("LUMA",11,g.accent(),true);
        wordmark.setLetterSpacing(.2f);
        brand.addView(wordmark);
        g.gap(brand,12);
        brand.addView(g.text(nested?" /  TRACKS & OPTIONS":" /  PLAYER",11,Glass.MUTED,true));
        page.addView(brand);
        g.spacer(page,22);
        page.addView(g.text(title,26,Glass.WHITE,true));
        if(!message.isEmpty()){
            g.spacer(page,8);
            TextView hint=g.text(message,14,Glass.MUTED,false);
            hint.setMaxLines(3);
            hint.setEllipsize(TextUtils.TruncateAt.END);
            page.addView(hint);
        }
        g.spacer(page,16);
        View line=new View(g.activity);
        line.setBackgroundColor(0x30ffffff);
        page.addView(line,new LinearLayout.LayoutParams(-1,g.u(1)));
        g.spacer(page,12);
        ScrollView scroll=new ScrollView(g.activity);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFocusable(false);
        LinearLayout list=g.column();
        list.setPadding(g.u(3),g.u(3),g.u(3),g.u(3));
        scroll.addView(list);
        page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        g.spacer(page,16);
        TextView close=g.button(nested?"←  Back":"Close",false,this::onBackPressed);
        page.addView(close,new LinearLayout.LayoutParams(-1,g.u(50)));

        View initial=close,previous=null;
        for(int n=0;n<items.size();n++){
            int index=n;
            View row=choice(items.get(n),n==selected);
            row.setOnClickListener(v->{
                if(!isShowing()||page.getVisibility()!=View.VISIBLE)return;
                // Keep the parent in place if the action opens a submenu.
                v.requestFocus();
                action.accept(index);
                if(page.getVisibility()==View.VISIBLE)dismiss();
            });
            if(previous!=null){
                previous.setNextFocusDownId(row.getId());
                row.setNextFocusUpId(previous.getId());
                g.spacer(list,8);
            }else row.setNextFocusUpId(row.getId());
            if(n==0||n==selected)initial=row;
            list.addView(row,new LinearLayout.LayoutParams(-1,-2));
            previous=row;
        }
        if(previous!=null){
            previous.setNextFocusDownId(close.getId());
            close.setNextFocusUpId(previous.getId());
        }
        close.setNextFocusDownId(close.getId());
        pages.addView(page,new FrameLayout.LayoutParams(-1,-1));
        initial.requestFocus();
        if(nested)reveal(page);
    }

    private View choice(GlassDialog.Choice item,boolean checked){
        LinearLayout row=g.row();
        g.pad(row,16,12);
        row.setMinimumHeight(g.u(55));
        g.focus(row,16,null);
        row.setSelected(checked);
        row.setNextFocusLeftId(row.getId());
        row.setNextFocusRightId(row.getId());
        row.setOnFocusChangeListener((view,focused)->view.setBackground(g.panel(16,focused)));
        boolean detail=!item.description.isEmpty();
        row.setContentDescription(item.title+(checked?", selected":"")+(detail?", "+item.description:""));
        LinearLayout labels=g.column();
        TextView label=g.text(item.title.replace('\n',' '),16,checked?g.accent():Glass.WHITE,true);
        label.setMaxLines(2);
        label.setEllipsize(TextUtils.TruncateAt.END);
        labels.addView(label);
        if(detail){
            g.spacer(labels,4);
            TextView description=g.text(item.description.replace('\n',' '),13,Glass.MUTED,false);
            description.setMaxLines(3);
            description.setEllipsize(TextUtils.TruncateAt.END);
            labels.addView(description);
        }
        row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        if(checked){
            g.gap(row,10);
            row.addView(g.icon("check",g.accent(),22));
        }
        return row;
    }

    private void reveal(View page){
        page.setTranslationX(g.u(12));
        page.setAlpha(0f);
        page.animate().translationX(0).alpha(1f).setDuration(120).start();
    }

    @Override public void onBackPressed(){
        int last=pages.getChildCount()-1;
        if(last<=0){dismiss();return;}
        pages.removeViewAt(last);
        View parent=pages.getChildAt(last-1);
        parent.setVisibility(View.VISIBLE);
        View opener=(View)parent.getTag();
        if(opener!=null)opener.requestFocus();
        reveal(parent);
    }
}
