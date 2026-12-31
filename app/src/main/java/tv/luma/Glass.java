package tv.luma;

import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Build;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;

/** Shared glass material, ambient light and large-screen remote affordances. */
public final class Glass {
    public static final int WHITE=0xfff4f8ff,MUTED=0xffaab9ce,MINT=0xffc0f4e1,BG=0xff080e1b;
    public enum Theme {
        LIQUID("Liquid Glass", "Pearl edges, translucent panels and cool ambient light.", 0xff080f1b,
                new int[]{0xff164254,0xff333769,0xff163541},
                new int[]{0xff24384e,0xff142034},0xffb8f6fb,0xffa1cff6,
                new int[]{0xdf426882,0xdb233f59,0xee162b42},
                new int[]{0xffefffff,0xffb8f6fb,0xffa1cff6},0x0dc4f7ff),
        OLED("Cinema OLED", "True black backgrounds with bright ivory controls.", Color.BLACK,
                new int[]{0,0,0}, new int[]{0xff101010,0xff060606},0xfff8f8f8,0xffdcdcdc,
                new int[]{0xff292929,0xff191919,0xff111111},
                new int[]{Color.WHITE,0xffdddddd,0xffbbbbbb},0),
        ADAPTIVE("Adaptive", "Light and focus colours drawn from the current artwork.", 0xff0a0e14,
                new int[]{0xff183033,0xff183a40,0xff102225},
                new int[]{0xff1d2b37,0xff111c27},MINT,0xff95dfdf,
                new int[]{0xda324955,0xdf253240,0xff172431},
                new int[]{MINT,0xffbfeaff,0xff94dbdb},0x0affffff),
        CINEMA("Cinema", "Graphite surfaces, vivid artwork and lavender focus.", 0xff0c0d12,
                new int[]{0xff0c0d12, 0xff0c0d12, 0xff0c0d12},
                new int[]{0xff1c1e28, 0xff151620},
                0xffd3c5ff, 0xffb49beb,
                new int[]{0xff28243a, 0xff222033, 0xff1b1b2a},
                new int[]{0xffd3c5ff, 0xffc6b3fa, 0xffa78eda}, 0),
        AURORA("Aurora", "Teal and violet glass.", BG,
                new int[]{0xff173d4d, 0xff332b58, 0xff103c3f},
                new int[]{0xff203c4b, 0xff192239},
                0xffd6ffef, 0xffb2e4d7,
                new int[]{0xb052737d, 0xbd364559, 0xba293849},
                new int[]{0xffd6fff0, 0xa0d3fff4, 0xffa6cfcf}, 0x0921ffbe),
        MIDNIGHT("Midnight", "Charcoal glass with a soft silver highlight.", 0xff090b10,
                new int[]{0xff252831, 0xff232437, 0xff191b25},
                new int[]{0xff30343f, 0xff1e2029},
                0xfff3f5ff, 0xffc6cede,
                new int[]{0xb05d6473, 0xbd414753, 0xba303542},
                new int[]{0xffedf1fb, 0xa0d3dbea, 0xffabb5c8}, 0x09e1e8ff),
        EMBER("Ember", "Warm bronze and plum glass.", 0xff160d16,
                new int[]{0xff513025, 0xff482341, 0xff452021},
                new int[]{0xff4a302e, 0xff322235},
                0xffffe3c3, 0xffefbe98,
                new int[]{0xb07a5048, 0xbd60403d, 0xba442f3e},
                new int[]{0xffffe3c3, 0xa0ffd2b3, 0xffdbac8c}, 0x09ffb773);

        final String label, description;
        final int background, highlight, highlightEnd, sheen;
        final int[] glow, surface, focusFill, focusStroke;

        Theme(String label, String description, int background, int[] glow, int[] surface,
              int highlight, int highlightEnd, int[] focusFill, int[] focusStroke, int sheen) {
            this.label=label;
            this.description=description;
            this.background=background;
            this.glow=glow;
            this.surface=surface;
            this.highlight=highlight;
            this.highlightEnd=highlightEnd;
            this.focusFill=focusFill;
            this.focusStroke=focusStroke;
            this.sheen=sheen;
        }

        static Theme fromPreference(String name) {
            for (Theme theme: values()) {
                if (theme.name().equals(name)) return theme;
            }
            return name==null||name.isEmpty()?LIQUID:CINEMA;
        }
    }

    public final Activity activity;
    public final float scale;
    private Theme theme=Theme.LIQUID;
    private int adaptiveAccent=MINT;
    private int adaptiveGlow=0xff183a40;
    private final java.util.WeakHashMap<Drawable,Boolean> reactive=new java.util.WeakHashMap<>();

    Theme theme(){return theme;}
    int accent(){return theme==Theme.ADAPTIVE?adaptiveAccent:theme.highlight;}

    // Sample 63 pixels at most. A dominant hue bin avoids muddy mixed colours.
    static int artColor(Bitmap bitmap,int fallback){
        if(bitmap==null||bitmap.isRecycled()||bitmap.getConfig()==Bitmap.Config.HARDWARE)return fallback;
        float[] hsv=new float[3],weights=new float[24];
        int best=0;
        try{
            int w=bitmap.getWidth(),h=bitmap.getHeight();
            for(int y=1;y<14;y+=2)for(int x=1;x<18;x+=2){
                int pixel=bitmap.getPixel(x*w/18,y*h/14);
                if(Color.alpha(pixel)<160)continue;
                Color.colorToHSV(pixel,hsv);
                if(hsv[1]<.16f||hsv[2]<.20f)continue;
                int bin=Math.round(hsv[0]/15f)%24;
                weights[bin]+=hsv[1]*hsv[2];
                if(weights[bin]>weights[best])best=bin;
            }
        }catch(IllegalStateException unavailable){return fallback;}
        if(weights[best]==0)return fallback;
        return Color.HSVToColor(new float[]{best*15f,.36f,1f});
    }

    void adapt(Bitmap bitmap){
        if(theme!=Theme.ADAPTIVE)return;
        int color=artColor(bitmap,MINT);
        if(color==adaptiveAccent)return;
        adaptiveAccent=color;
        float[] hsv=new float[3];
        Color.colorToHSV(color,hsv);
        hsv[1]=.72f;
        hsv[2]=.36f;
        adaptiveGlow=Color.HSVToColor(hsv);
        for(Drawable d:reactive.keySet())d.invalidateSelf();
    }

    void setTheme(Theme value, View root) {
        theme=value;
        if(root!=null) redraw(root);
    }

    private static void redraw(View view) {
        view.invalidate();
        if(view instanceof ViewGroup) {
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++) redraw(group.getChildAt(i));
        }
    }
    public Glass(Activity a){activity=a;scale=Math.min(a.getResources().getDisplayMetrics().widthPixels/1280f,a.getResources().getDisplayMetrics().heightPixels/720f);}
    public int u(float n){return Math.round(n*scale);}
    public TextView text(String value,float size,int color,boolean bold){
        TextView v=new TextView(activity);v.setText(value);v.setTextColor(color);v.setTextSize(TypedValue.COMPLEX_UNIT_PX,u(size));
        if(bold)v.setTypeface(activity.getResources().getFont(R.font.montserrat_bold));
        v.setFontFeatureSettings("kern");v.setIncludeFontPadding(false);v.setLineSpacing(u(4),1);return v;
    }
    public FrameLayout root(){FrameLayout root=new FrameLayout(activity);root.setBackground(new Ambient());root.setClipChildren(true);return root;}
    public LinearLayout column(){LinearLayout l=new LinearLayout(activity);l.setOrientation(LinearLayout.VERTICAL);l.setClipChildren(false);l.setClipToPadding(false);return l;}
    public LinearLayout row(){LinearLayout l=new LinearLayout(activity);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);l.setClipChildren(false);l.setClipToPadding(false);return l;}
    public void at(FrameLayout parent,View child,float w,float h,float x,float y){FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(w<0?(int)w:u(w),h<0?(int)h:u(h));p.leftMargin=u(x);p.topMargin=u(y);parent.addView(child,p);}
    public void pad(View v,int horizontal,int vertical){v.setPadding(u(horizontal),u(vertical),u(horizontal),u(vertical));}
    public Drawable panel(int radius,boolean active){return new Material(u(radius),active,false);}
    /** The player bar and popup windows share one translucent navy surface. */
    public Drawable surface(int radius){
        GradientDrawable background=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xee04101d,0xe610202d,0xee030d18});
        background.setCornerRadius(u(radius));
        background.setStroke(Math.max(1,u(1)),0x45b8d9ed);
        return background;
    }
    void overlay(View view,int radius){
        view.setBackground(surface(radius));
        view.setClipToOutline(true);
    }
    Drawable heroShade(boolean bottom){
        return new GradientDrawable(){
            private Theme applied;
            @Override public void draw(Canvas canvas){
                if(applied!=theme){
                    int base=theme.background&0xffffff;
                    setOrientation(bottom?Orientation.TOP_BOTTOM:Orientation.LEFT_RIGHT);
                    setColors(bottom?new int[]{base,base|0x90000000,base|0xff000000}:
                            new int[]{base|0xf5000000,base|0xe2000000,base|0xb8000000,base|0x33000000,base});
                    applied=theme;
                }
                super.draw(canvas);
            }
        };
    }
    public void notice(String message){GlassNotice.show(this,message);}
    public void material(View v,int radius){v.setBackground(panel(radius,false));v.setClipToOutline(true);}
    public TextView button(String label,boolean primary,Runnable action){
        TextView b=text(label,16,primary?BG:WHITE,true);b.setGravity(Gravity.CENTER);b.setMinHeight(u(50));b.setPadding(u(24),u(12),u(24),u(12));b.setBackground(new Material(u(25),false,primary));
        b.setFocusable(true);b.setClickable(true);b.setDefaultFocusHighlightEnabled(false);b.setId(View.generateViewId());b.setContentDescription(label);b.setOnClickListener(v->action.run());
        b.setOnFocusChangeListener((v,focused)->{v.setBackground(new Material(u(25),focused,primary));v.animate().scaleX(focused?1.04f:1).scaleY(focused?1.04f:1).setDuration(150).start();v.setElevation(focused?u(12):u(2));});return b;
    }
    public void focus(View v,int radius,Runnable changed){
        v.setId(View.generateViewId());v.setFocusable(true);v.setClickable(true);v.setDefaultFocusHighlightEnabled(false);v.setBackground(panel(radius,false));
        v.setOnFocusChangeListener((view,focused)->{view.setBackground(panel(radius,focused));view.animate().scaleX(focused?1.045f:1).scaleY(focused?1.045f:1).setDuration(160).start();view.setElevation(focused?u(12):0);if(focused&&changed!=null)changed.run();});
    }
    public void spacer(LinearLayout l,int h){Space s=new Space(activity);l.addView(s,new LinearLayout.LayoutParams(1,u(h)));}
    public void gap(LinearLayout l,int w){Space s=new Space(activity);l.addView(s,new LinearLayout.LayoutParams(u(w),1));}
    public ImageView image(String url,int width){
        return remoteImage(url,width,false);
    }
    ImageView posterImage(String url,int width){
        return remoteImage(url,Math.min(width,640),true);
    }
    private ImageView remoteImage(String url,int width,boolean poster){
        ImageView image=new RemoteImage(activity,poster);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        load(image,url,width);
        return image;
    }
    public static void load(ImageView view,String url,int width){
        load(view,url,width,false);
    }
    static void load(ImageView view,String url,int width,boolean keepPrevious){
        if(view instanceof RemoteImage){
            ((RemoteImage)view).remote(url,width,keepPrevious);
            return;
        }
        if(!keepPrevious)view.setImageDrawable(null);
        Object request=new Object();
        view.setTag(request);
        fetch(view,url,width,false,request);
    }
    private static void fetch(ImageView view,String url,int width,boolean poster,Object request){
        if(url==null||url.isEmpty())return;
        ArtworkLoader.load(view.getContext(),url,width,poster,bitmap->{
            if(bitmap!=null&&request==view.getTag())view.setImageBitmap(bitmap);
        });
    }

    static void prefetchPoster(ImageView image){
        ((RemoteImage)image).requestArtwork();
    }

    private static final class RemoteImage extends ImageView {
        private final boolean poster;
        private final Rect visible=new Rect();
        private final int[] imageOrigin=new int[2],rowOrigin=new int[2];
        private String url="";
        private int width;
        private HorizontalScrollView row;
        private boolean requested;
        private ViewTreeObserver.OnPreDrawListener watcher;

        RemoteImage(Context context,boolean poster){super(context);this.poster=poster;}

        void remote(String url,int width,boolean keepPrevious){
            this.url=url==null?"":url;
            this.width=width;
            requested=false;
            setTag(new Object());
            if(!keepPrevious)setImageDrawable(null);
            unwatch();
            watch();
        }
        private boolean shouldFetch(){
            if(!isShown()||getWidth()==0)return false;
            if(row==null)return getGlobalVisibleRect(visible);
            if(!row.getLocalVisibleRect(visible))return false;
            visible.offset(-row.getScrollX(),-row.getScrollY());
            getLocationInWindow(imageOrigin);
            row.getLocationInWindow(rowOrigin);
            int left=imageOrigin[0]-rowOrigin[0];
            int top=imageOrigin[1]-rowOrigin[1];
            if(row.getLayoutDirection()==LAYOUT_DIRECTION_RTL)visible.left-=getWidth();
            else visible.right+=getWidth();
            return top<visible.bottom&&top+getHeight()>visible.top
                    &&left<visible.right&&left+getWidth()>visible.left;
        }
        private void requestArtwork(){
            if(requested||url.isEmpty())return;
            requested=true;
            unwatch();
            fetch(this,url,width,poster,getTag());
        }
        private void watch(){
            if(row instanceof PosterRow||!isAttachedToWindow()||watcher!=null||url.isEmpty()||requested)return;
            watcher=()->{
                if(shouldFetch())requestArtwork();
                return true;
            };
            getViewTreeObserver().addOnPreDrawListener(watcher);
            invalidate();
        }
        private void unwatch(){
            if(watcher!=null&&getViewTreeObserver().isAlive())getViewTreeObserver().removeOnPreDrawListener(watcher);
            watcher=null;
        }
        @Override protected void onAttachedToWindow(){
            super.onAttachedToWindow();
            if(poster){
                for(ViewParent parent=getParent();parent!=null;parent=parent.getParent()){
                    if(parent instanceof HorizontalScrollView){row=(HorizontalScrollView)parent;break;}
                }
            }
            watch();
        }
        @Override protected void onDetachedFromWindow(){unwatch();row=null;super.onDetachedFromWindow();}
    }
    public View icon(String shape,int color,int size){if("logo".equals(shape)){ImageView logo=new ImageView(activity);logo.setImageResource(tv.luma.R.drawable.icon);logo.setLayoutParams(new LinearLayout.LayoutParams(u(size),u(size)));return logo;}Icon v=new Icon(activity,shape,color);v.setLayoutParams(new LinearLayout.LayoutParams(u(size),u(size)));return v;}
    public static void fullscreen(Activity a){a.getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LAYOUT_STABLE);}
    private final class Ambient extends Drawable {
        Ambient(){reactive.put(this,true);}
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        @Override public void draw(Canvas c){Rect b=getBounds();float w=b.width(),h=b.height();c.drawColor(theme.background);
            if(theme==Theme.CINEMA||theme==Theme.OLED||w==0||h==0)return;
            if(theme==Theme.ADAPTIVE){
                glow(c,w*.12f,h*.54f,w*.62f,adaptiveGlow);
                glow(c,w*.84f,h*.24f,w*.54f,adaptiveGlow);
                return;
            }
            glow(c,w*.07f,h*.48f,w*.65f,theme.glow[0]);glow(c,w*.86f,h*.3f,w*.55f,theme.glow[1]);glow(c,w*.67f,h*1.08f,w*.55f,theme.glow[2]);
            p.setShader(new LinearGradient(0,0,w,h,new int[]{0x061fffff,0x001fffff,theme.sheen},null,Shader.TileMode.CLAMP));c.drawRect(b,p);p.setShader(null);
        }
        void glow(Canvas c,float x,float y,float radius,int color){p.setShader(new RadialGradient(x,y,radius,new int[]{color,Color.TRANSPARENT},null,Shader.TileMode.CLAMP));c.drawRect(getBounds(),p);}
        @Override public void setAlpha(int a){}@Override public void setColorFilter(ColorFilter f){}@Override public int getOpacity(){return PixelFormat.OPAQUE;}
    }
    private final class Material extends Drawable {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final float radius;final boolean focus,primary;
        Material(float radius,boolean focus,boolean primary){this.radius=radius;this.focus=focus;this.primary=primary;if(focus||primary)reactive.put(this,true);}
        @Override public void draw(Canvas c){RectF r=new RectF(getBounds());float stroke=focus?Math.max(3f,3f*scale):1.3f;
            float inset=Math.max(1.5f,stroke/2f);
            r.inset(inset,inset);
            if(focus){
                // Use a dark inner edge so the ring stays visible over bright buttons.
                p.setStyle(Paint.Style.FILL);
                p.setShader(new LinearGradient(r.left,r.top,r.right,r.bottom,
                        primary?new int[]{accent(),theme.highlightEnd}:theme.focusFill,
                        null,Shader.TileMode.CLAMP));
                c.drawRoundRect(r,radius,radius,p);
                p.setShader(null);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(stroke);
                p.setColor(accent());
                c.drawRoundRect(r,radius,radius,p);
                float edge=Math.max(1f,1.5f*scale);
                float offset=(stroke+edge)/2f;
                r.inset(offset,offset);
                float innerRadius=Math.max(0,radius-offset);
                p.setStrokeWidth(edge);
                p.setColor(0xcc080e1b);
                c.drawRoundRect(r,innerRadius,innerRadius,p);
                p.setStyle(Paint.Style.FILL);
                return;
            }
            if(theme==Theme.CINEMA||theme==Theme.OLED){
                p.setColor(primary?theme.highlight:theme.surface[0]);
                c.drawRoundRect(r,radius,radius,p);
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(stroke);
                p.setColor(0x20d3c5ff);
                c.drawRoundRect(r,radius,radius,p);p.setStyle(Paint.Style.FILL);
                return;
            }
            p.setStyle(Paint.Style.FILL);p.setShader(new LinearGradient(r.left,r.top,r.right,r.bottom,primary?new int[]{accent(),theme.highlightEnd}:theme==Theme.LIQUID?new int[]{0xa1516578,0xbc223347,0xc217283e}:new int[]{0x75435168,0x78263549,0x851b2b3b},null,Shader.TileMode.CLAMP));c.drawRoundRect(r,radius,radius,p);p.setShader(null);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(stroke);p.setShader(new LinearGradient(r.left,r.top,r.right,r.bottom,new int[]{0x60f0ffff,0x12ffffff,0x30ffffff},null,Shader.TileMode.CLAMP));c.drawRoundRect(r,radius,radius,p);p.setShader(null);p.setStyle(Paint.Style.FILL);
        }
        @Override public void getOutline(Outline outline){outline.setRoundRect(getBounds(),radius);}
        @Override public void setAlpha(int a){}@Override public void setColorFilter(ColorFilter f){}@Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    public static final class Icon extends View {
        final Path path=new Path();final String shape;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final int color;
        Icon(Context c,String shape,int color){super(c);this.shape=shape;this.color=color;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(Canvas c){float s=Math.min(getWidth(),getHeight());c.save();c.translate((getWidth()-s)/2,(getHeight()-s)/2);c.scale(s/24,s/24);p.setColor(color);p.setStrokeWidth(1.6f);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
            path.reset();switch(shape){
                case "home":
                    path.moveTo(3,10);path.lineTo(12,3);path.lineTo(21,10);path.lineTo(21,20);
                    path.lineTo(15,20);path.lineTo(15,14);path.lineTo(9,14);path.lineTo(9,20);
                    path.lineTo(3,20);path.close();c.drawPath(path,p);break;
                case "movies":
                    c.drawRoundRect(3,5,21,20,2,2,p);c.drawLine(3,10,21,10,p);
                    for(int x=6;x<20;x+=6)c.drawLine(x,10,x+3,5,p);break;
                case "series":
                    c.drawRoundRect(2,7,22,20,3,3,p);c.drawLine(6,3,18,3,p);
                    path.moveTo(10,11);path.lineTo(15,13.5f);path.lineTo(10,16);path.close();
                    p.setStyle(Paint.Style.FILL);c.drawPath(path,p);break;
                case "live":
                    c.drawCircle(12,12,1.5f,p);
                    for(int r=6;r<=10;r+=4)for(int a=-45;a<=135;a+=180)
                        c.drawArc(12-r,12-r,12+r,12+r,a,90,false,p);break;
                case "library":
                    path.moveTo(5,4);path.lineTo(19,4);path.lineTo(19,21);path.lineTo(12,16);
                    path.lineTo(5,21);path.close();c.drawPath(path,p);break;
                case "search":c.drawCircle(10,10,6,p);c.drawLine(14.5f,14.5f,21,21,p);break;
                case "play":p.setStyle(Paint.Style.FILL);path.moveTo(7,4);path.lineTo(21,12);path.lineTo(7,20);path.close();c.drawPath(path,p);break;
                case "logo":p.setStrokeWidth(3);path.moveTo(6,4);path.lineTo(6,20);path.lineTo(20,20);c.drawPath(path,p);c.drawLine(12,4,21,13,p);break;
                case "settings":c.drawCircle(12,12,4,p);for(int i=0;i<8;i++){double a=i*Math.PI/4;c.drawLine(12+(float)Math.cos(a)*8,12+(float)Math.sin(a)*8,12+(float)Math.cos(a)*10,12+(float)Math.sin(a)*10,p);}c.drawCircle(12,12,8,p);break;
                case "check":path.moveTo(4,12);path.lineTo(9,17);path.lineTo(20,6);c.drawPath(path,p);break;
                default:c.drawCircle(12,12,9,p);c.drawLine(12,7,12,13,p);c.drawPoint(12,17,p);
            }c.restore();}
    }
}
