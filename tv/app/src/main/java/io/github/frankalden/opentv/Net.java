package io.github.frankalden.opentv;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

final class Net {
    static final String AGENT="OpenTV/"+BuildConfig.VERSION_NAME+" ("+BuildConfig.DEVICE_TYPE+")";
    static final ExecutorService IO=Executors.newFixedThreadPool(6);
    static final Handler ui=new Handler(Looper.getMainLooper());
    static final int LIMIT=4*1024*1024;
    private static final ThreadPoolExecutor images=new ThreadPoolExecutor(4,4,20,TimeUnit.SECONDS,
            new LinkedBlockingDeque<>(32),new ThreadPoolExecutor.DiscardOldestPolicy());
    private static final LruCache<String,Bitmap> covers=new LruCache<String,Bitmap>(12*1024*1024) {
        @Override protected int sizeOf(String k,Bitmap b){ return b.getByteCount(); }
    };
    static byte[] read(InputStream in,int cap) throws IOException {
        try (InputStream stream=in;ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
            byte[] buf=new byte[16384];
            int n;
            while((n=stream.read(buf))!=-1){
                if(bytes.size()+n>cap)throw new IOException("响应过大");
                bytes.write(buf,0,n);
            }
            return bytes.toByteArray();
        }
    }
    static String get(String url) throws IOException {
        return new String(fetch(url,LIMIT),StandardCharsets.UTF_8);
    }
    private static byte[] fetch(String spec,int cap) throws IOException {
        return fetch(spec,cap,8500);
    }
    static String query(String url,int budgetMs) throws IOException {
        return new String(fetch(url,LIMIT,budgetMs),StandardCharsets.UTF_8);
    }
    private static byte[] fetch(String spec,int cap,int budgetMs) throws IOException {
        if(!Catalog.http(spec))throw new IOException("仅支持 HTTP 和 HTTPS");
        HttpURLConnection c=(HttpURLConnection)new URL(spec).openConnection();
        try {
            c.setConnectTimeout(Math.min(5500,budgetMs));
            c.setReadTimeout(Math.min(8500,budgetMs));
            c.setRequestProperty("User-Agent",AGENT);
            c.setInstanceFollowRedirects(true);
            int status=c.getResponseCode();
            if(status<200||status>=300)throw new IOException("HTTP "+status);
            return read(c.getInputStream(),cap);
        } finally { c.disconnect(); }
    }
    static void image(ImageView view,String url){
        view.setTag(url);
        view.setImageResource(R.drawable.shore);
        if(!Catalog.http(url))return;
        Bitmap cached=covers.get(url);
        if(cached!=null){view.setImageBitmap(cached);return;}
        images.execute(()->{
            try{
                byte[] bytes=fetch(url,3*1024*1024);
                BitmapFactory.Options options=new BitmapFactory.Options();
                options.inJustDecodeBounds=true;
                BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
                options.inJustDecodeBounds=false;
                options.inSampleSize=1;
                while(options.outWidth/options.inSampleSize>600||options.outHeight/options.inSampleSize>850)
                    options.inSampleSize*=2;
                Bitmap poster=BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
                if(poster==null)return;
                covers.put(url,poster);
                ui.post(()->{if(url.equals(view.getTag()))view.setImageBitmap(poster);});
            }catch(Exception ignored){ /* Keep the illustrated cover when the source has no artwork. */ }
        });
    }
    private Net(){}
}
