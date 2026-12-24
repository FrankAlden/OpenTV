package io.github.frankalden.opentv;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.*;
import okhttp3.mockwebserver.*;
import okio.Buffer;
import static org.junit.Assert.*;

/** Only loopback media and the bundled sample. Exercises both real player activities. */
public class LivePlaybackTest {
    final Context app=InstrumentationRegistry.getInstrumentation().getTargetContext();
    final MockWebServer server=new MockWebServer();
    final java.util.concurrent.atomic.AtomicInteger denials=new java.util.concurrent.atomic.AtomicInteger();
    final boolean phone=app.getPackageName().endsWith("mobile.debug");
    String base;
    Library library;
    @Before public void setup() throws Exception {
        assertTrue(app.getPackageName().endsWith(".debug"));
        ReleaseUpdate.feed=()->"[]";
        library=new Library(app);
        byte[] clip=Net.read(InstrumentationRegistry.getInstrumentation().getContext()
                .getAssets().open("sample.mp4"),100000);
        // First five seconds of sample.mp4 remuxed to MPEG-TS, no new codecs.
        byte[] ts=Net.read(InstrumentationRegistry.getInstrumentation().getContext()
                .getAssets().open("live.ts"),100000);
        server.setDispatcher(new Dispatcher(){
            public MockResponse dispatch(RecordedRequest r){
                String path=r.getPath();
                if(path.equals("/bad"))return new MockResponse().setResponseCode(404);
                if(path.equals("/forbidden.m3u8"))return new MockResponse().setBody(
                        "#EXTM3U\n#EXT-X-TARGETDURATION:5\n#EXTINF:5,\ndenied.ts\n#EXT-X-ENDLIST\n");
                if(path.equals("/denied.ts")){
                    denials.incrementAndGet();
                    return new MockResponse().setResponseCode(403);
                }
                if(path.equals("/channel"))return new MockResponse().setHeader("Content-Type","application/vnd.apple.mpegurl")
                        .setBody("#EXTM3U\n#EXT-X-TARGETDURATION:5\n#EXTINF:5,\nlarge.ts\n#EXT-X-ENDLIST\n");
                if(path.equals("/large.ts")){
                    // Pad with standard null packets to exceed 4 MiB and 4 Mbit/s in a 5 s segment.
                    Buffer body=new Buffer();
                    byte[] padding=new byte[188];
                    padding[0]=0x47;padding[1]=0x1f;padding[2]=(byte)0xff;padding[3]=0x10;
                    for(int offset=0;offset<ts.length;offset+=188){
                        body.write(ts,offset,188);
                        for(int n=0;n<150;n++)body.write(padding);
                    }
                    return new MockResponse().setHeader("Content-Type","video/mp2t").setBody(body);
                }
                if(path.equals("/fast"))return new MockResponse().setBody("A,"+base+"/good.mp4");
                if(path.equals("/late"))return new MockResponse().setBody("A,"+base+"/extra.mp4\nB,"+base+"/good.mp4")
                        .setBodyDelay(3,TimeUnit.SECONDS);
                if(path.equals("/offline.m3u8"))return new MockResponse().setBody("<html>unavailable</html>");
                if(path.equals("/list.m3u8"))return new MockResponse().setBody(
                        "#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXTINF:6,\ngood.mp4\n");
                MockResponse response=new MockResponse().setHeader("Content-Type","video/mp4")
                        .setBody(new Buffer().write(clip));
                if(path.equals("/slow.mp4"))return response.setBodyDelay(7,TimeUnit.SECONDS);
                if(path.equals("/stall.mp4"))return response.throttleBody(17000,10,TimeUnit.SECONDS);
                return response;
            }
        });
        server.start(InetAddress.getByName("127.0.0.1"),0);
        base="http://127.0.0.1:"+server.getPort();
    }
    @After public void close() throws Exception {
        library.resetConfig();
        WatchActivity.playlist=null;
        server.shutdown();
    }
    interface Check<T>{boolean ready(T activity);}
    <T extends android.app.Activity> void await(ActivityScenario<T> s,Check<T> check,long ms){
        long end=SystemClock.elapsedRealtime()+ms;
        AtomicBoolean ok=new AtomicBoolean();
        do{
            s.onActivity(a->ok.set(check.ready(a)));
            if(ok.get())return;
            SystemClock.sleep(80);
        }while(SystemClock.elapsedRealtime()<end);
        s.onActivity(a->{
            if(a instanceof WatchActivity){
                WatchActivity w=(WatchActivity)a;
                android.util.Log.i("OpenTV-test","timeout line="+w.line+" ready="+w.ready+
                    " failed="+w.failed+" state="+w.player.getPlaybackState()+" samples="+w.samples);
            }
        });
        fail("Expected state not reached within "+ms+" ms");
    }
    ActivityScenario<WatchActivity> launch(String path) throws Exception {
        LinkedHashMap<String,Catalog.Item> all=new LinkedHashMap<>();
        Catalog.addChannels(all,"Test,"+base+path+"#"+base+"/offline.m3u8#"+base+"/good.mp4","test");
        WatchActivity.playlist=new ArrayList<>(all.values());
        library.clear("quality:"+all.get("TEST").key());
        Class<?> player=phone?Class.forName("io.github.frankalden.opentv.PhonePlayer"):WatchActivity.class;
        return ActivityScenario.launch(new Intent(app,player).putExtra("live",true));
    }
    @Test public void deniedSegmentFallsBackWithoutRepeatingRequest() throws Exception {
        try(ActivityScenario<WatchActivity> s=launch("/forbidden.m3u8")){
            await(s,a->a.line==2&&a.player.isPlaying(),6000);
            assertEquals(1,denials.get());
        }
    }
    @Test public void extensionlessHlsReadsPastFourMiB() throws Exception {
        try(ActivityScenario<WatchActivity> s=launch("/channel")){
            await(s,a->a.line==0&&a.player.isPlaying()&&a.player.getBufferedPosition()>=4800,8500);
            s.onActivity(a->assertEquals(1,a.tried.size()));
        }
    }
    @Test public void oldFavoriteStillWorksWhenRoutesMerge() throws Exception {
        String old=library.prefs.getString(Library.FAV,"[]");
        try{
            Catalog.Item entry=new Catalog.Item("CCTV-17 HD (1080p)","Education");
            library.prefs.edit().putString(Library.FAV,new org.json.JSONArray().put(entry.meta()).toString()).apply();
            Catalog.Item merged=new Catalog.Item("CCTV17","央视频道");
            assertTrue(library.favorite(merged));
            assertEquals(merged.key(),library.items(Library.FAV).get(0).key());
            assertFalse(library.toggle(merged));
            assertTrue(library.items(Library.FAV).isEmpty());
        }finally{library.prefs.edit().putString(Library.FAV,old).apply();}
    }
    @Test public void slowStartSkipsHtmlAndRemembersFailure() throws Exception {
        try(ActivityScenario<WatchActivity> s=launch("/slow.mp4")){
            long[] start={0};
            s.onActivity(a->start[0]=a.connecting);
            await(s,a->a.line==2&&a.ready&&a.player.isPlaying(),6500);
            android.util.Log.i("OpenTV-test","slow-start recovery ms="+(SystemClock.elapsedRealtime()-start[0]));
            s.onActivity(a->assertNotEquals(0,library.best(a.item())));
        }
    }
    @Test public void recoversFromMidStreamStall() throws Exception {
        try(ActivityScenario<WatchActivity> s=launch("/stall.mp4")){
            await(s,a->a.line==0&&a.player.isPlaying(),5000);
            await(s,a->a.line==0&&a.ready&&a.player.getPlaybackState()==androidx.media3.common.Player.STATE_BUFFERING,10000);
            long start=SystemClock.elapsedRealtime();
            await(s,a->a.line==2&&a.player.isPlaying(),6500);
            android.util.Log.i("OpenTV-test","stall recovery ms="+(SystemClock.elapsedRealtime()-start));
        }
    }
    @Test public void lateBackupCanRescueFirstChannel() throws Exception {
        LinkedHashMap<String,Catalog.Item> all=new LinkedHashMap<>();
        Catalog.addChannels(all,"Early,"+base+"/bad","first");
        Catalog.Item early=all.get("EARLY");
        early.loadingLines=true;
        WatchActivity.playlist=new ArrayList<>(all.values());
        Class<?> player=phone?Class.forName("io.github.frankalden.opentv.PhonePlayer"):WatchActivity.class;
        try(ActivityScenario<WatchActivity> s=ActivityScenario.launch(new Intent(app,player).putExtra("live",true))){
            await(s,a->a.failed,2000);
            assertEquals(1,server.getRequestCount());
            s.onActivity(a->{
                Catalog.addChannels(all,"Early,"+base+"/good.mp4","late");
                early.loadingLines=false;
            });
            await(s,a->a.line==1&&a.ready&&a.player.isPlaying(),4000);
        }
    }
    @Test public void verifiesHlsSegment() throws Exception {
        LiveProbe probe=new LiveProbe();
        java.util.concurrent.ArrayBlockingQueue<Integer> result=new java.util.concurrent.ArrayBlockingQueue<>(1);
        probe.check(base+"/list.m3u8",Net.ui,result::offer);
        Integer elapsed=result.poll(4,TimeUnit.SECONDS);
        probe.cancel();
        assertNotNull(elapsed);
        assertTrue(elapsed>=0);
        assertEquals(2,server.getRequestCount());
    }
    @Test public void firstListDoesNotWaitForLast() throws Exception {
        library.importConfig("{\"lives\":[{\"url\":\""+base+"/late\"},{\"url\":\""+base+"/fast\"}]}","");
        Class<?> home=phone?Class.forName("io.github.frankalden.opentv.PhoneHome"):MainActivity.class;
        try(ActivityScenario<MainActivity> s=ActivityScenario.launch(new Intent(app,home))){
            s.onActivity(a->{if(a.tab!=MainActivity.LIVE)a.open(MainActivity.LIVE);});
            await(s,a->a.channels!=null&&a.channels.size()==1,2500);
            await(s,a->a.channels.size()==2&&a.channels.get(0).lines.size()==2,5000);
        }
    }
}
