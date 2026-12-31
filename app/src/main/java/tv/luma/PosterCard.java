package tv.luma;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import org.json.JSONObject;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import java.util.function.Consumer;
import static tv.luma.Models.Title;
import static tv.luma.Models.imdbRating;

/** A fixed landscape card. Focus draws an outline inside its existing bounds. */
public final class PosterCard extends FrameLayout {
    static final int WIDTH=268;
    static final int HEIGHT=151;
    private final ImageView artwork;
    private final Glass glass;
    private final String titleName;
    private TextView ratingBadge;
    private final Paint overlay=new Paint(Paint.ANTI_ALIAS_FLAG);
    private Bitmap glowSource;
    private LinearGradient glow;
    private final float progress;

    public PosterCard(Glass g, Title title, Runnable focused, Consumer<PosterCard> click) {
        super(g.activity);
        glass=g;
        titleName=title.name;
        setFocusable(true);
        setDefaultFocusHighlightEnabled(false);
        setId(View.generateViewId());
        setContentDescription(title.name);
        setTooltipText(title.name);
        setBackground(g.panel(14,false));
        setClipToOutline(true);

        artwork=g.posterImage(title.landscapeArtwork(),g.u(WIDTH));
        artwork.setScaleType(ImageView.ScaleType.CENTER_CROP);
        artwork.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        addView(artwork,new LayoutParams(-1,-1));

        View scrim=new View(getContext());
        scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.TRANSPARENT,0x64080b13,0xf0080b13}));
        addView(scrim,new LayoutParams(-1,g.u(66),Gravity.BOTTOM));

        TextView caption=g.text(title.name,17,Glass.WHITE,true);
        caption.setMaxLines(2);
        caption.setEllipsize(TextUtils.TruncateAt.END);
        caption.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        LayoutParams captionParams=new LayoutParams(-1,-2,Gravity.BOTTOM);
        captionParams.setMargins(g.u(13),0,g.u(13),g.u(11));
        addView(caption,captionParams);
        LumaApp app=(LumaApp)g.activity.getApplication();
        JSONObject item=app.libraryItem(title.id);
        JSONObject state=item==null?null:item.optJSONObject("state");
        progress=Models.liveType(title.type)?0:PosterInfo.progress(state!=null?state:title.json.optJSONObject("state"));
        String format=PosterInfo.formats(title.json);
        String remaining=Models.onDemand(title.type)&&!app.privateViewing()
                ?PosterInfo.remaining(state!=null?state:title.json.optJSONObject("state")):"";
        if(!remaining.isEmpty())setContentDescription(title.name+", "+remaining);
        if(progress==1f||!format.isEmpty()||!remaining.isEmpty()){
            String seen=progress==1f?("series".equals(title.type)?"✓ Ep":"✓"):remaining;
            TextView badge=g.text(remaining.isEmpty()?(seen+"  "+format).trim():remaining,12,g.accent(),true);
            badge.setGravity(Gravity.CENTER);
            badge.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            badge.setPadding(g.u(8),0,g.u(8),0);
            GradientDrawable chip=new GradientDrawable();
            chip.setColor(0xe90e1017);
            chip.setCornerRadius(g.u(7));
            badge.setBackground(chip);
            LayoutParams params=new LayoutParams(-2,g.u(28),Gravity.TOP|Gravity.START);
            params.topMargin=g.u(9);
            params.setMarginStart(g.u(9));
            addView(badge,params);
        }
        if("movie".equals(title.type))showRating(imdbRating(title.json));

        GradientDrawable focusRing=new GradientDrawable();
        focusRing.setColor(Color.TRANSPARENT);
        focusRing.setCornerRadius(g.u(14));
        focusRing.setStroke(g.u(3),g.accent());
        focusRing.setAlpha(0);
        setForeground(focusRing);

        setOnClickListener(v->click.accept(this));
        setOnFocusChangeListener((v,hasFocus)->{
            focusRing.setAlpha(hasFocus?255:0);
            // Keep row geometry and pinned outline stationary while artwork zooms.
            float scale=hasFocus?1.045f:1f;
            artwork.animate().scaleX(scale).scaleY(scale).setDuration(180).start();
            setElevation(hasFocus?glass.u(6):0);
            if(!hasFocus){glowSource=null;glow=null;}
            invalidate();
            if(hasFocus&&focused!=null)focused.run();
        });
    }

    @Override protected void dispatchDraw(Canvas canvas){
        super.dispatchDraw(canvas);
        int w=getWidth(),h=getHeight();
        if(hasFocus()&&w>0){
            Bitmap bitmap=displayedArtwork();
            if(glow==null||bitmap!=glowSource){
                glowSource=bitmap;
                int rgb=(bitmap==null?glass.accent():Glass.artColor(bitmap,glass.accent()))&0xffffff;
                glow=new LinearGradient(0,0,w,0,new int[]{0x99000000|rgb,rgb,rgb,0x99000000|rgb},
                        new float[]{0f,.11f,.89f,1f},Shader.TileMode.CLAMP);
                if(android.os.Build.VERSION.SDK_INT>=28)setOutlineSpotShadowColor(0xff000000|rgb);
            }
            overlay.setColor(Color.WHITE);
            overlay.setShader(glow);
            canvas.drawRect(0,0,w,h,overlay);
            overlay.setShader(null);
        }
        if(progress>0&&progress<1){
            float start=glass.u(13),top=h-glass.u(9),bottom=h-glass.u(5);
            overlay.setColor(0x65ffffff);
            canvas.drawRoundRect(start,top,w-start,bottom,2,2,overlay);
            overlay.setColor(glass.accent());
            canvas.drawRoundRect(start,top,start+(w-2*start)*progress,bottom,2,2,overlay);
        }
    }

    void showRating(String rating){
        if(rating.isEmpty()||ratingBadge!=null)return;
        TextView badge=glass.text(rating,14,0xffffd566,true);
        ratingBadge=badge;
        badge.setGravity(Gravity.CENTER);
        badge.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        badge.setPadding(glass.u(9),0,glass.u(9),0);
        GradientDrawable background=new GradientDrawable();
        background.setColor(0xe90e1017);
        background.setCornerRadius(glass.u(7));
        badge.setBackground(background);
        LayoutParams params=new LayoutParams(-2,glass.u(28),Gravity.TOP|Gravity.END);
        params.topMargin=glass.u(9);
        params.setMarginEnd(glass.u(9));
        addView(badge,params);
        setContentDescription(titleName+", IMDb "+rating+" out of 10");
    }

    void prefetchArtwork(){Glass.prefetchPoster(artwork);}

    Bitmap displayedArtwork(){
        if(artwork.getDrawable() instanceof BitmapDrawable)
            return ((BitmapDrawable)artwork.getDrawable()).getBitmap();
        return null;
    }
}
