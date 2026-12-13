package tv.luma;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import static tv.luma.Models.Title;

/** A fixed landscape card. Focus draws an outline inside its existing bounds. */
public final class PosterCard extends FrameLayout {
    static final int WIDTH=268;
    static final int HEIGHT=151;

    public PosterCard(Glass g, Title title, Runnable focused, Runnable click) {
        super(g.activity);
        setFocusable(true);
        setDefaultFocusHighlightEnabled(false);
        setId(View.generateViewId());
        setContentDescription(title.name);
        setTooltipText(title.name);
        setBackground(g.panel(14,false));
        setClipToOutline(true);

        ImageView artwork=g.posterImage(title.landscapeArtwork(),g.u(WIDTH));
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

        GradientDrawable focusRing=new GradientDrawable();
        focusRing.setColor(Color.TRANSPARENT);
        focusRing.setCornerRadius(g.u(14));
        focusRing.setAlpha(0);
        setForeground(focusRing);

        setOnClickListener(v->click.run());
        setOnFocusChangeListener((v,hasFocus)->{
            if(hasFocus)focusRing.setStroke(g.u(3),g.accent());
            focusRing.setAlpha(hasFocus?255:0);
            if(hasFocus&&focused!=null)focused.run();
        });
    }
}
