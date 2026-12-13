package tv.luma;

import android.app.Dialog;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.*;
import android.widget.*;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStreamReader;
import java.io.FileOutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import static org.junit.Assert.*;

/** Safe on an owner's TV: only generated views on a debug-only activity. */
@RunWith(AndroidJUnit4.class)
public class PosterExitUiTest {
    private final Instrumentation i=InstrumentationRegistry.getInstrumentation();
    private UiFixtureActivity activity;
    private Glass g;
    private Dialog dialog;
    @Before public void setup(){
        activity=(UiFixtureActivity)i.startActivitySync(new Intent().setClassName(i.getTargetContext(),"tv.luma.UiFixtureActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        onMain(()->g=new Glass(activity));
    }
    @After public void cleanup(){onMain(()->{if(dialog!=null)dialog.dismiss();activity.finish();});}
    private void onMain(Runnable action){i.runOnMainSync(action);i.waitForIdleSync();}
    private void waitFor(BooleanSupplier condition)throws Exception{
        long end=System.currentTimeMillis()+5000;AtomicBoolean value=new AtomicBoolean();
        while(System.currentTimeMillis()<end){i.runOnMainSync(()->value.set(condition.getAsBoolean()));if(value.get())return;Thread.sleep(40);}fail("UI condition timed out");
    }
    private PosterCard card(String name,String type,int color)throws Exception{
        Models.Title title=new Models.Title(new JSONObject().put("id",name).put("name",name).put("type",type));
        PosterCard card=new PosterCard(g,title,null,selected->{});
        Bitmap art=Bitmap.createBitmap(640,360,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(art);canvas.drawColor(color);
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(0x80c5ddea);canvas.drawCircle(450,105,53,paint);
        paint.setColor(0x80202738);canvas.drawRect(0,245,640,360,paint);
        ((ImageView)card.getChildAt(0)).setImageBitmap(art);
        return card;
    }

    @Test public void focusKeepsLandscapeCardsAndTheirNeighborsInPlace()throws Exception{
        final PosterCard[] cards=new PosterCard[3];
        final int[] left=new int[cards.length];
        onMain(()->{try{
            LinearLayout row=g.row();g.at(activity.surface,row,1000,200,60,100);
            cards[0]=card("Blue Horizon","movie",0xff225b70);
            cards[1]=card("Kindred","series",0xff645276);
            cards[2]=card("Live Now","tv",0xff467564);
            for(PosterCard card:cards){
                row.addView(card,new LinearLayout.LayoutParams(g.u(PosterCard.WIDTH),g.u(PosterCard.HEIGHT)));
                g.gap(row,17);
            }
        }catch(Exception e){throw new AssertionError(e);}});
        onMain(()->{
            for(int n=0;n<cards.length;n++)left[n]=cards[n].getLeft();
            assertTrue(cards[0].requestFocus());
        });
        i.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT);
        waitFor(()->cards[1].hasFocus());
        capture("landscape-cards-fixture.png");
        onMain(()->{
            for(int n=0;n<cards.length;n++){
                assertEquals(left[n],cards[n].getLeft());
                assertEquals(g.u(PosterCard.WIDTH),cards[n].getWidth());
                assertEquals(g.u(PosterCard.HEIGHT),cards[n].getHeight());
                assertEquals(1f,cards[n].getScaleX(),0f);
                assertEquals(n==1?255:0,cards[n].getForeground().getAlpha());
            }
            assertTrue(cards[1].getRight()<cards[2].getLeft());
        });
    }

    @Test public void dpadScrollsTheTrailingLandscapeCardIntoView()throws Exception{
        final PosterCard[] last=new PosterCard[1];
        final HorizontalScrollView[] scroll=new HorizontalScrollView[1];
        onMain(()->{try{
            scroll[0]=new HorizontalScrollView(activity);
            LinearLayout row=g.row();scroll[0].addView(row);g.at(activity.surface,scroll[0],600,200,60,100);
            for(int n=0;n<4;n++){
                PosterCard card=card("Title "+n,"movie",0xff225b70);
                row.addView(card,new LinearLayout.LayoutParams(g.u(PosterCard.WIDTH),g.u(PosterCard.HEIGHT)));
                g.gap(row,17);
                if(n==0)card.requestFocus();
                last[0]=card;
            }
        }catch(Exception e){throw new AssertionError(e);}});
        for(int n=0;n<3;n++)i.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_RIGHT);
        waitFor(()->last[0].hasFocus()&&last[0].getRight()-scroll[0].getScrollX()<=scroll[0].getWidth());
        onMain(()->assertTrue(scroll[0].getScrollX()>0));
    }
    @Test public void artworkWarmsTheNextCardAndSharesDuplicateDownloads()throws Exception{
        Bitmap sample=Bitmap.createBitmap(20,12,Bitmap.Config.ARGB_8888);
        ByteArrayOutputStream png=new ByteArrayOutputStream();
        sample.compress(Bitmap.CompressFormat.PNG,100,png);
        sample.recycle();
        byte[] image=png.toByteArray();
        Map<String,Integer> requests=new ConcurrentHashMap<>();
        try(ServerSocket server=new ServerSocket(0,8,InetAddress.getByName("127.0.0.1"))){
            Thread handler=new Thread(()->{
                while(!server.isClosed()){
                    try(Socket client=server.accept()){
                        BufferedReader input=new BufferedReader(new InputStreamReader(client.getInputStream(),StandardCharsets.US_ASCII));
                        String first=input.readLine();
                        if(first==null)continue;
                        requests.merge(first.split(" ")[1],1,Integer::sum);
                        String line;
                        while((line=input.readLine())!=null&&!line.isEmpty()){}
                        client.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: image/png\r\nContent-Length: "+image.length+"\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                        client.getOutputStream().write(image);
                    }catch(java.io.IOException e){if(!server.isClosed())throw new AssertionError(e);}
                }
            },"artwork-fixture");
            handler.start();
            String host="http://127.0.0.1:"+server.getLocalPort();
            ImageView[] artwork=new ImageView[4];
            HorizontalScrollView[] viewport=new HorizontalScrollView[1];
            onMain(()->{
                viewport[0]=new HorizontalScrollView(activity);
                LinearLayout row=g.row();viewport[0].addView(row);
                g.at(activity.surface,viewport[0],535,160,60,100);
                String[] resources={"/shared","/shared","/near","/far"};
                for(int n=0;n<resources.length;n++){
                    artwork[n]=g.posterImage(host+resources[n],g.u(PosterCard.WIDTH));
                    row.addView(artwork[n],new LinearLayout.LayoutParams(g.u(PosterCard.WIDTH),g.u(PosterCard.HEIGHT)));
                    g.gap(row,17);
                }
            });
            waitFor(()->artwork[0].getDrawable()!=null&&artwork[1].getDrawable()!=null&&artwork[2].getDrawable()!=null);
            assertEquals(Integer.valueOf(1),requests.get("/shared"));
            assertEquals(Integer.valueOf(1),requests.get("/near"));
            assertFalse(requests.containsKey("/far"));
            onMain(()->viewport[0].scrollTo(g.u(570),0));
            waitFor(()->artwork[3].getDrawable()!=null);
            assertEquals(Integer.valueOf(1),requests.get("/far"));
        }
    }

    @Test public void exitDialogDefaultsToStayAndBackDoesNotExit()throws Exception{
        AtomicBoolean exited=new AtomicBoolean();onMain(()->dialog=ExitDialog.show(g,()->exited.set(true)));
        waitFor(()->dialog.getCurrentFocus() instanceof TextView);
        onMain(()->assertEquals("Stay",((TextView)dialog.getCurrentFocus()).getText().toString()));
        capture("exit-dialog-fixture.png");i.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);i.waitForIdleSync();
        onMain(()->{assertFalse(dialog.isShowing());assertFalse(exited.get());assertFalse(activity.isFinishing());});
    }
    @Test public void exitActionRunsOnlyAfterConfirmation(){
        AtomicBoolean exited=new AtomicBoolean();onMain(()->{dialog=ExitDialog.show(g,()->exited.set(true));assertFalse(exited.get());TextView exit=find(dialog.getWindow().getDecorView(),"Exit Luma");assertNotNull(exit);exit.performClick();assertTrue(exited.get());assertFalse(dialog.isShowing());});
    }
    private static TextView find(View view,String text){if(view instanceof TextView&&text.contentEquals(((TextView)view).getText()))return (TextView)view;if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int n=0;n<group.getChildCount();n++){TextView result=find(group.getChildAt(n),text);if(result!=null)return result;}}return null;}
    private void capture(String name)throws Exception{Thread.sleep(300);Bitmap image=i.getUiAutomation().takeScreenshot();assertNotNull(image);try(FileOutputStream out=new FileOutputStream(new File(i.getTargetContext().getCacheDir(),name))){image.compress(Bitmap.CompressFormat.PNG,100,out);}finally{image.recycle();}}
}
