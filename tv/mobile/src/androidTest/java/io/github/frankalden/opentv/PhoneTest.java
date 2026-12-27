package io.github.frankalden.opentv;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import java.net.InetAddress;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import okhttp3.mockwebserver.*;
import okio.Buffer;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class PhoneTest {
    @org.junit.Before public void offlineReleaseChecks(){ReleaseUpdate.feed=()->"[]";}
    @org.junit.After public void resetReleaseChecks(){ReleaseUpdate.feed=null;}

    final Context app=InstrumentationRegistry.getInstrumentation().getTargetContext();
    final Context test=InstrumentationRegistry.getInstrumentation().getContext();
    final MockWebServer server=new MockWebServer();
    String base,body;
    Library library;
    Catalog.Item movie;

    @Before public void fixture() throws Exception {
        assertTrue(app.getPackageName().endsWith("mobile.debug"));
        library=new Library(app);
        byte[] clip=Net.read(test.getAssets().open("sample.mp4"),1000000);
        server.setDispatcher(new Dispatcher(){
            @Override public MockResponse dispatch(RecordedRequest req){
                String path=req.getPath();
                if(path.startsWith("/vod"))return new MockResponse().setBody(body);
                if(path.equals("/sample.mp4"))return new MockResponse().setHeader("Content-Type","video/mp4").setBody(new Buffer().write(clip));
                if(path.startsWith("/poster")){
                    try{return new MockResponse().setBody(new Buffer().write(Net.read(test.getAssets().open(path.substring(1)),300000)));}
                    catch(Exception ignored){}
                }
                return new MockResponse().setResponseCode(404);
            }
        });
        server.start(InetAddress.getByName("127.0.0.1"),0);
        base="http://127.0.0.1:"+server.getPort();
        String[] names={"暮色来信","风吹过的夏天","月球彼岸","纸上星河","回到山野","深蓝之下"};
        JSONArray items=new JSONArray();
        for(int i=0;i<names.length;i++){
            items.put(new JSONObject().put("vod_id",""+(i+1)).put("vod_name",names[i])
                    .put("vod_sub","影片"+i).put("vod_content","傍晚的海边，一封信开启了一次重逢。")
                    .put("type_name","剧情片").put("vod_remarks","高清")
                    .put("vod_pic",base+"/poster"+i+".jpg").put("vod_play_from","线路一")
                    .put("vod_play_url","第1集$"+base+"/sample.mp4#第2集$"+base+"/sample.mp4"));
        }
        body=new JSONObject().put("list",items).put("class",new JSONArray()).put("pagecount",1).toString();
        movie=Catalog.parse(body,new Catalog.Source("示例片库",base+"/vod")).items.get(0);
        library.importConfig("{\"sites\":[{\"name\":\"示例片库\",\"api\":\""+base+"/vod\"}]}","");
    }
    @After public void stop() throws Exception {
        if(library!=null){
            library.resetConfig();
            for(String key:Arrays.asList(Library.SEARCH,Library.RECENT,Library.FAV))library.clear(key);
        }
        server.shutdown();
        WatchActivity.playlist=null;
    }
    interface Ready<T>{boolean check(T t);}
    <T extends android.app.Activity> void waitFor(ActivityScenario<T> screen,Ready<T> ready){
        AtomicBoolean ok=new AtomicBoolean();
        for(int i=0;i<130;i++){
            screen.onActivity(a->ok.set(ready.check(a)));
            if(ok.get())return;
            SystemClock.sleep(120);
        }
        fail("Timed out waiting for activity");
    }
    View find(View v,String text){
        if(text.contentEquals(String.valueOf(v.getContentDescription())) ||
            (v instanceof TextView&&text.contentEquals(((TextView)v).getText())))return v;
        if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){
                View match=find(g.getChildAt(i),text);
                if(match!=null)return match;
            }
        }
        return null;
    }
    @Test public void tabsAndHistory() throws Exception {
        try(ActivityScenario<PhoneHome> s=ActivityScenario.launch(PhoneHome.class)){
            waitFor(s,a->a.feed!=null&&a.feed.view.getChildCount()>=4);
            SystemClock.sleep(700);
            s.onActivity(a->{
                assertEquals(7,a.feed.getItemCount());
                a.menu[MainActivity.BROWSE].performClick();
            });
            waitFor(s,a->a.feed!=null&&a.tab==MainActivity.BROWSE);
            s.onActivity(a->{
                library.save(movie,0,0,7000,30000);
                library.search("海岸",true);library.search("山野",true);
                a.open(MainActivity.SEARCH);
                find(a.body,"删除搜索词 海岸").performClick();
                assertEquals(1,library.array(Library.SEARCH).length());
                assertEquals(7000,library.record(Library.RECENT,movie).optLong("ms"));
                find(a.body,"山野").performClick();
            });
            waitFor(s,a->a.feed!=null&&a.results.size()==1&&a.results.get(0).name.equals("回到山野"));
            s.onActivity(a->{a.onBackPressed();assertEquals(MainActivity.BROWSE,a.tab);a.open(MainActivity.SAVED);assertEquals(2,a.feed.getItemCount());});
        }
    }
    @Test public void multiSourceResults() throws Exception {
        library.importConfig("{\"sites\":[{\"name\":\"A\",\"api\":\""+base+"/vod1\"},{\"name\":\"B\",\"api\":\""+base+"/vod2\"}]}","");
        try(ActivityScenario<PhoneHome> s=ActivityScenario.launch(PhoneHome.class)){
            s.onActivity(a->{a.open(MainActivity.SEARCH);a.term="影片";a.runSearch(a.term);});
            waitFor(s,a->a.results.size()==6 && a.results.hasChoices() && a.feed!=null && a.feed.getItemCount()==7);
            s.onActivity(a->{
                assertEquals("搜索结果 · 6    长按选源",a.searchTitle.getText().toString());
                for(int i=0;i<6;i++)assertEquals(2,a.results.choices(i).size());
            });
        }
    }
    @Test public void liveFilter() throws Exception {
        library.importConfig("测试,#genre#\n频道一,"+base+"/sample.mp4\n频道二,"+base+"/sample.mp4","");
        try(ActivityScenario<PhoneHome> s=ActivityScenario.launch(PhoneHome.class)){
            waitFor(s,a->a.channels!=null && find(a.body,"频道二")!=null);
            s.onActivity(a->{
                LinearLayout filters=(LinearLayout)a.content.getChildAt(0);
                ((EditText)filters.getChildAt(filters.getChildCount()-1)).setText("二");
            });
            waitFor(s,a->find(a.body,"频道一")==null && find(a.body,"频道二")!=null);
        }
    }
    @Test public void detail() {
        Intent i=new Intent(app,PhoneDetail.class).putExtra("item",movie.meta().toString());
        try(ActivityScenario<PhoneDetail> s=ActivityScenario.launch(i)){
            waitFor(s,a->a.favorite!=null);
            s.onActivity(a->{a.favorite.performClick();assertTrue(library.favorite(movie));});
        }
    }
    @Test public void playback(){
        WatchActivity.playlist=Collections.singletonList(movie);
        try(ActivityScenario<PhonePlayer> s=ActivityScenario.launch(new Intent(app,PhonePlayer.class).putExtra("start",7000L))){
            waitFor(s,a->a.ready&&a.player.isPlaying()&&a.player.getCurrentPosition()>=7000);
            s.onActivity(a->{
                a.playPause.performClick();assertFalse(a.player.getPlayWhenReady());
                a.save();assertTrue(library.record(Library.RECENT,movie).optLong("ms")>=7000);
                a.step(-1);assertTrue(a.player.getCurrentPosition()<7000);
                find(a.buttons,"下一集").performClick();
            });
            waitFor(s,a->a.ready&&a.ep==1&&a.player.isPlaying());
        }
    }
    @Test public void liveFallbackAndSwitch(){
        LinkedHashMap<String,Catalog.Item> channels=new LinkedHashMap<>();
        Catalog.addChannels(channels,"测试,#genre#\n频道一,"+base+"/missing\n频道一,"+base+"/sample.mp4\n频道二,"+base+"/sample.mp4","测试");
        WatchActivity.playlist=new ArrayList<>(channels.values());
        try(ActivityScenario<PhonePlayer> s=ActivityScenario.launch(new Intent(app,PhonePlayer.class).putExtra("live",true))){
            waitFor(s,a->a.ready&&a.line==1&&a.player.isPlaying());
            s.onActivity(a->find(a.lower,"下一台").performClick());
            waitFor(s,a->a.ready&&a.index==1&&a.player.isPlaying());
        }
    }
}
