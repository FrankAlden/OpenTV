package io.github.frankalden.opentv;

import android.annotation.SuppressLint;
import android.net.Uri;
import android.os.Handler;
import android.os.SystemClock;
import androidx.media3.common.util.UriUtil;
import androidx.media3.exoplayer.hls.playlist.HlsMediaPlaylist;
import androidx.media3.exoplayer.hls.playlist.HlsMultivariantPlaylist;
import androidx.media3.exoplayer.hls.playlist.HlsPlaylist;
import androidx.media3.exoplayer.hls.playlist.HlsPlaylistParser;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Short, bounded HTTP samples for a stalled player's alternatives. Never starts another decoder. */
@SuppressLint("UnsafeOptInUsageError")
final class LiveProbe {
    private static final ThreadPoolExecutor pool=new ThreadPoolExecutor(2,2,15,TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(2),new ThreadPoolExecutor.DiscardOldestPolicy());
    private final ArrayList<Future<?>> jobs=new ArrayList<>();
    private volatile boolean cancelled;

    void check(String url,Handler ui,Tv.Result<Integer> done){
        jobs.add(pool.submit(()->{
            long start=SystemClock.elapsedRealtime();
            boolean ok=false;
            try {ok=sample(url,0,start+2100);} catch(Exception ignored){}
            int elapsed=ok?(int)(SystemClock.elapsedRealtime()-start):-1;
            if(!cancelled)ui.post(()->{if(!cancelled)done.done(elapsed);});
        }));
    }
    void cancel(){
        cancelled=true;
        for(Future<?> job:jobs)job.cancel(true);
        pool.purge();
    }
    private boolean sample(String url,int depth,long limit) throws IOException {
        long left=limit-SystemClock.elapsedRealtime();
        if(cancelled||left<=0||depth>2||!Catalog.http(url))return false;
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
        c.setRequestProperty("User-Agent",Net.AGENT);
        c.setConnectTimeout((int)Math.min(left,1200));
        c.setReadTimeout((int)Math.min(left,1200));
        c.setUseCaches(false);
        String next;
        try {
            int status=c.getResponseCode();
            if(status!=200 && status!=206)return false;
            byte[] data=new byte[32768];
            int n=0,cap=4096;
            try(InputStream in=c.getInputStream()){
                while(n<cap){
                    if(cancelled||SystemClock.elapsedRealtime()>=limit)return false;
                    int count=in.read(data,n,cap-n);
                    if(count<0)break;
                    n+=count;
                    if(n>=8 && (data[0]=='#'||data[0]==(byte)0xef))cap=data.length;
                }
            }
            if(cancelled||SystemClock.elapsedRealtime()>limit||n<12)return false;
            if(data[0]!='#' && data[0]!=(byte)0xef){
                // Reject HTML and JSON, even when an offline endpoint returns 200 OK.
                return (n>376&&data[0]==0x47&&data[188]==0x47&&data[376]==0x47)
                    || (data[0]=='F'&&data[1]=='L'&&data[2]=='V')
                    || java.util.Arrays.asList("ftyp","styp","moof","sidx","emsg","mdat").contains(
                        new String(data,4,4,java.nio.charset.StandardCharsets.US_ASCII));
            }
            if(depth==2||n==data.length)return false;
            Uri base=Uri.parse(c.getURL().toString());
            HlsPlaylist list=new HlsPlaylistParser().parse(base,new ByteArrayInputStream(data,0,n));
            if(list instanceof HlsMultivariantPlaylist){
                HlsMultivariantPlaylist master=(HlsMultivariantPlaylist)list;
                if(master.variants.isEmpty())return false;
                next=master.variants.get(0).url.toString();
            }else{
                HlsMediaPlaylist media=(HlsMediaPlaylist)list;
                if(media.segments.isEmpty())return false;
                HlsMediaPlaylist.Segment segment=media.segments.get(Math.max(0,media.segments.size()-2));
                if(segment.hasGapTag||segment.byteRangeOffset!=0||segment.fullSegmentEncryptionKeyUri!=null)return false;
                next=UriUtil.resolve(base.toString(),segment.url);
            }
        } finally {c.disconnect();}
        return sample(next,depth+1,limit);
    }
}
