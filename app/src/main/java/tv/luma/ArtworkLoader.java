package tv.luma;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Share artwork downloads and keep poster work independent of backdrop work. */
final class ArtworkLoader {
    private static final int MAX_IMAGE_BYTES=12*1024*1024;
    private static final long DISK_BYTES=48L*1024*1024;
    private static final long MAX_AGE_MS=24L*60*60*1000;
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static final ExecutorService POSTERS=Executors.newFixedThreadPool(5);
    private static final ExecutorService BACKDROPS=Executors.newFixedThreadPool(2);
    private static final LruCache<String,Bitmap> MEMORY=new LruCache<String,Bitmap>(24*1024*1024){
        @Override protected int sizeOf(String key,Bitmap bitmap){return bitmap.getByteCount();}
    };
    private static final Map<String,List<Consumer<Bitmap>>> pending=new HashMap<>();
    private static final Object diskLock=new Object();
    private static volatile int generation;

    // Called on the main thread. Existing on-screen artwork remains until the view is replaced.
    static void clear(Context context,Consumer<Boolean> done){
        int current=++generation;
        MEMORY.evictAll();
        File directory=new File(context.getCacheDir(),"artwork");
        BACKDROPS.execute(()->{
            boolean success=true;
            synchronized(diskLock){
                File[] files=directory.listFiles();
                if(files!=null)for(File file:files)if(file.isFile()&&!file.delete())success=false;
                if(files==null&&directory.exists())success=false;
            }
            boolean cleared=success;
            MAIN.post(()->{if(generation==current)MEMORY.evictAll();done.accept(cleared);});
        });
    }

    private ArtworkLoader(){}

    // Views submit requests and receive results on the main thread.
    static void load(Context context,String url,int width,boolean poster,Consumer<Bitmap> ready){
        int current=generation;
        String key=width+"@"+url;
        Bitmap cached=MEMORY.get(key);
        if(cached!=null){ready.accept(cached);return;}
        List<Consumer<Bitmap>> waiting=pending.get(key);
        if(waiting!=null){waiting.add(ready);return;}

        List<Consumer<Bitmap>> listeners=new ArrayList<>();
        listeners.add(ready);
        pending.put(key,listeners);
        File directory=new File(context.getCacheDir(),"artwork");
        (poster?POSTERS:BACKDROPS).execute(()->{
            Bitmap result=read(directory,key,url,width,current);
            MAIN.post(()->{
                pending.remove(key);
                if(result!=null&&current==generation)MEMORY.put(key,result);
                for(Consumer<Bitmap> listener:listeners)listener.accept(result);
            });
        });
    }

    private static Bitmap read(File directory,String key,String address,int width,int current){
        File file;
        try{
            String hash=android.util.Base64.encodeToString(
                    MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8)),
                    android.util.Base64.URL_SAFE|android.util.Base64.NO_WRAP|android.util.Base64.NO_PADDING);
            file=new File(directory,hash+".img");
        }catch(java.security.GeneralSecurityException e){return null;}
        if(file.isFile()&&System.currentTimeMillis()-file.lastModified()<MAX_AGE_MS){
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inJustDecodeBounds=true;
            BitmapFactory.decodeFile(file.getPath(),options);
            sample(options,width);
            Bitmap bitmap=BitmapFactory.decodeFile(file.getPath(),options);
            if(bitmap!=null)return bitmap;
        }
        HttpURLConnection connection=null;
        try{
            connection=NetworkPrivacy.open(address,false,true);
            byte[] bytes;
            try(InputStream input=connection.getInputStream();ByteArrayOutputStream output=new ByteArrayOutputStream()){
                byte[] buffer=new byte[8192];
                int count;
                while((count=input.read(buffer))!=-1){
                    if(output.size()+count>MAX_IMAGE_BYTES)return null;
                    output.write(buffer,0,count);
                }
                bytes=output.toByteArray();
            }
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inJustDecodeBounds=true;
            BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
            sample(options,width);
            Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
            String cacheControl=connection.getHeaderField("Cache-Control");
            if(bitmap!=null&&(cacheControl==null||!cacheControl.toLowerCase(java.util.Locale.ROOT).contains("no-store")))
                save(directory,file,bytes,current);
            return bitmap;
        }catch(IOException e){return null;}
        finally{if(connection!=null)connection.disconnect();}
    }

    private static void sample(BitmapFactory.Options options,int width){
        int sample=1;
        while(options.outWidth/sample>width*2||options.outHeight/sample>width*2)sample*=2;
        options.inSampleSize=sample;
        options.inJustDecodeBounds=false;
    }

    private static void save(File directory,File file,byte[] bytes,int current){
        if(!directory.isDirectory()&&!directory.mkdirs()&&!directory.isDirectory())return;
        File temporary=null;
        try{
            temporary=File.createTempFile("art-",".tmp",directory);
            try(FileOutputStream output=new FileOutputStream(temporary)){output.write(bytes);}
            synchronized(diskLock){
                if(current!=generation||!temporary.renameTo(file))return;
                File[] entries=directory.listFiles((parent,name)->name.endsWith(".img"));
                if(entries==null)return;
                long total=0;
                for(File entry:entries)total+=entry.length();
                if(total<=DISK_BYTES&&entries.length<=256)return;
                Arrays.sort(entries,Comparator.comparingLong(File::lastModified));
                int remaining=entries.length;
                for(File entry:entries){
                    if(total<=DISK_BYTES&&remaining<=256)break;
                    long size=entry.length();
                    if(entry.delete()){total-=size;remaining--;}
                }
            }
        }catch(IOException ignored){}
        finally{if(temporary!=null)temporary.delete();}
    }
}
