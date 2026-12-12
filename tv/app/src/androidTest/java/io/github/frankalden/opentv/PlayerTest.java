package io.github.frankalden.opentv;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import java.io.FileOutputStream;
import java.net.InetAddress;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okio.Buffer;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class PlayerTest {
    private final MockWebServer server=new MockWebServer();
    private final Context app=InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final Context test=InstrumentationRegistry.getInstrumentation().getContext();
    private String base;
    private Library library;
    private byte[] movie;
    private String catalog;
    private final String[] names={"暮色来信","风吹过的夏天","月球彼岸","纸上星河","回到山野","深蓝之下"};

    @Before public void start() throws Exception {
        assertTrue(app.getPackageName().endsWith(".debug"));
        library=new Library(app);
        movie=Net.read(test.getAssets().open("sample.mp4"),100000);
        server.setDispatcher(new Dispatcher(){
            @Override public MockResponse dispatch(RecordedRequest r) {
                String path=r.getPath();
                if(path.startsWith("/vod"))return new MockResponse().setBody(catalog);
                if(path.equals("/film.mp4"))return new MockResponse().setHeader("Content-Type","video/mp4").setBody(new Buffer().write(movie));
                if(path.startsWith("/poster")){
                    try{return new MockResponse().setBody(new Buffer().write(Net.read(test.getAssets().open(path.substring(1)),300000)));}
                    catch(Exception ignored){}
                }
                return new MockResponse().setResponseCode(404);
            }
        });
        server.start(InetAddress.getByName("127.0.0.1"),0);
        base="http://127.0.0.1:"+server.getPort();
        JSONArray videos=new JSONArray();
        for(int n=0;n<names.length;n++)videos.put(new JSONObject().put("vod_name",names[n])
            .put("vod_id",""+(n+1)).put("type_name","剧情片").put("vod_remarks","高清")
            .put("vod_pic",base+"/poster"+n+".jpg").put("vod_play_from","蓝线")
            .put("vod_play_url","第1集$"+base+"/film.mp4#第2集$"+base+"/film.mp4"));
        catalog=new JSONObject().put("list",videos).put("pagecount",1).toString();
    }
    @After public void stop() throws Exception {
        if(library!=null) {
            library.resetConfig();
            for(String kind:Arrays.asList(Library.RECENT,Library.FAV,Library.SEARCH))library.clear(kind);
        }
        WatchActivity.playlist=null;
        server.shutdown();
    }
    interface Check<T>{boolean yes(T activity);}
    private <T extends android.app.Activity> void until(ActivityScenario<T> scenario,Check<T> check){
        AtomicBoolean ok=new AtomicBoolean();
        for(int i=0;i<100;i++){
            scenario.onActivity(a->ok.set(check.yes(a)));
            if(ok.get())return;
            SystemClock.sleep(140);
        }
        fail("Activity did not reach the expected state");
    }
    @Test public void posterGridAndSeparateHistory() throws Exception {
        library.importConfig("{\"sites\":[{\"api\":\""+base+"/vod\",\"name\":\"示例片库\"}]}","");
        try(ActivityScenario<MainActivity> screen=ActivityScenario.launch(MainActivity.class)){
            until(screen,a->a.homeGrid!=null&&a.homeGrid.getChildCount()==6);
            SystemClock.sleep(1500);
            screen.onActivity(a->{
                View root=a.getWindow().getDecorView();
                Bitmap b=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888);
                root.draw(new Canvas(b));
                try(FileOutputStream out=new FileOutputStream(new File(a.getFilesDir(),"home.png"))){
                    b.compress(Bitmap.CompressFormat.PNG,100,out);
                }catch(Exception e){throw new AssertionError(e);}
                a.library.save(a.front.get(0),0,0,9000,30000);
                a.library.search("海岸",true);
                a.library.search("山野",true);
                a.library.search("海岸",false);
                assertEquals(1,a.library.array(Library.SEARCH).length());
                a.library.clear(Library.SEARCH);
                assertEquals(9000,a.library.record(Library.RECENT,a.front.get(0)).optLong("ms"));
            });
        }
    }
    @Test public void brokenLineFallsBackThenRemoteChangesChannel(){
        Catalog.Item first=new Catalog.Item("A","TV");
        Catalog.Item second=new Catalog.Item("B","TV");
        add(first,"/dead");add(first,"/film.mp4");add(second,"/film.mp4");
        WatchActivity.playlist=Arrays.asList(first,second);
        Intent i=new Intent(app,WatchActivity.class).putExtra("live",true);
        try(ActivityScenario<WatchActivity> screen=ActivityScenario.launch(i)){
            until(screen,a->a.ready&&a.line==1&&a.player.isPlaying());
            screen.onActivity(a->a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_DOWN)));
            until(screen,a->a.ready&&a.index==1&&a.player.isPlaying());
            screen.onActivity(a->{
                a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_CENTER));
                assertTrue(a.showActions);
                assertTrue(a.buttons.getChildAt(0).isFocused());
            });
        }
    }
    private void add(Catalog.Item item,String path) {
        Catalog.Line route=new Catalog.Line("line "+item.lines.size());
        route.episodes.add(new Catalog.Source(item.name,base+path));
        item.lines.add(route);
    }
    @Test public void pauseResumeNextEpisode() throws Exception {
        Catalog.Item v=Catalog.parse(catalog,new Catalog.Source("示例片库",base+"/vod")).items.get(0);
        WatchActivity.playlist=Collections.singletonList(v);
        Intent i=new Intent(app,WatchActivity.class).putExtra("start",7000L);
        try(ActivityScenario<WatchActivity> screen=ActivityScenario.launch(i)){
            until(screen,a->a.ready&&a.player.getCurrentPosition()>=7000&&a.player.isPlaying());
            screen.onActivity(a->{
                a.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_CENTER));
                assertFalse(a.player.getPlayWhenReady());
                a.save();
                assertTrue(a.library.record(Library.RECENT,v).optLong("ms")>=7000);
                assertTrue(a.library.toggle(v));assertTrue(a.library.favorite(v));
                a.episode(1);
            });
            until(screen,a->a.ready&&a.ep==1&&a.player.isPlaying());
        }
    }
}
