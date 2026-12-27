package io.github.frankalden.opentv;

import android.content.Context;
import android.content.Intent;
import android.app.Instrumentation;
import android.app.Activity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.os.SystemClock;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import java.net.InetAddress;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.TimeUnit;
import okhttp3.mockwebserver.*;
import org.junit.*;
import static org.junit.Assert.*;

public class SearchFlowTest {
    private final Context app=InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final MockWebServer server=new MockWebServer();
    private final AtomicBoolean slow=new AtomicBoolean();
    private Library db;
    @Before public void setup() throws Exception {
        assertTrue(app.getPackageName().endsWith(".debug"));
        ReleaseUpdate.feed=()->"[]";
        server.setDispatcher(new Dispatcher(){
            public MockResponse dispatch(RecordedRequest request){
                String q=request.getRequestUrl().queryParameter("wd");
                String list="{\"vod_id\":\"0\",\"vod_name\":\"无关结果\"}";
                MockResponse response=new MockResponse();
                if("哈利·波特".equals(q)){
                    list+=",{\"vod_id\":\"1\",\"vod_name\":\"哈利·波特与魔法石\",\"vod_year\":\"2001\",\"type_name\":\"剧情片\"}"
                         +",{\"vod_id\":\"2\",\"vod_name\":\"哈利•波特与魔法石-预告片\",\"vod_year\":\"2026\",\"type_name\":\"预告片\"}"
                         +",{\"vod_id\":\"3\",\"vod_name\":\"哈利·波特与魔法石2026\",\"vod_year\":\"2026\",\"type_name\":\"欧美剧\",\"vod_remarks\":\"更新至02集\"}";
                    if(request.getPath().startsWith("/second")){
                        response.setBodyDelay(500,TimeUnit.MILLISECONDS);
                        list=list.replace("哈利·波特与魔法石2026","哈利波特与魔法石（剧版）[HD国语]")
                                 .replace("\"vod_year\":\"2026\",\"type_name\":\"欧美剧\"","\"type_name\":\"美剧\"")
                                 .replace("剧情片","奇幻片");
                    }
                }
                if("旧搜索".equals(q)){
                    slow.set(true);
                    response.setBodyDelay(850,TimeUnit.MILLISECONDS);
                    list="{\"vod_id\":\"4\",\"vod_name\":\"旧搜索\"}";
                }
                boolean second=request.getPath().startsWith("/second");
                if((!second&&"阿嬷的情书".equals(q))||(second&&"的情书".equals(q))){
                    list="{\"vod_id\":\"5\",\"vod_name\":\"给阿嬷的情书\",\"vod_year\":\"2026\",\"type_name\":\"剧情片\"}"
                        +",{\"vod_id\":\"6\",\"vod_name\":\"陌生人的情书\"}";
                }
                return response.setBody("{\"list\":["+list+"]}");
            }
        });
        server.start(InetAddress.getByName("127.0.0.1"),0);
        db=new Library(app);
        db.resetConfig();
        assertEquals(8,db.config().sites.size());
        assertEquals(3,db.config().lives.size());
        db.importConfig("{\"sites\":[{\"name\":\"A\",\"api\":\""+server.url("/one")+"\"},{\"name\":\"B\",\"api\":\""+server.url("/second")+"\"}]}","");
    }
    @After public void close() throws Exception {
        if(db!=null)db.resetConfig();
        ReleaseUpdate.feed=null;
        server.shutdown();
    }
    @Test public void correctedAndFragmentQueriesShareOnePoster() throws Exception {
        String activity=app.getPackageName().endsWith("mobile.debug")?"PhoneHome":"MainActivity";
        Intent intent=new Intent(app,Class.forName("io.github.frankalden.opentv."+activity));
        try(ActivityScenario<MainActivity> screen=ActivityScenario.launch(intent)){
            screen.onActivity(a->{a.open(MainActivity.SEARCH);a.term="阿妈的情书";a.runSearch(a.term);});
            AtomicBoolean done=new AtomicBoolean();
            for(int i=0;i<120&&!done.get();i++){
                screen.onActivity(a->done.set(a.results.size()==1&&a.results.choices(0).size()==2));
                SystemClock.sleep(50);
            }
            screen.onActivity(a->{
                assertEquals("阿妈的情书",a.term);
                assertEquals(1,a.results.size());
                assertEquals("给阿嬷的情书",a.results.get(0).name);
                assertEquals("2026 电影 · 2 源",a.results.caption(0));
            });
        }
    }
    @Test public void staleQueryAndRankedResults() throws Exception {
        String activity=app.getPackageName().endsWith("mobile.debug")?"PhoneHome":"MainActivity";
        Intent intent=new Intent(app,Class.forName("io.github.frankalden.opentv."+activity));
        try(ActivityScenario<MainActivity> screen=ActivityScenario.launch(intent)){
            screen.onActivity(a->{a.open(MainActivity.SEARCH);a.term="旧搜索";a.runSearch(a.term);});
            for(int i=0;i<100&&!slow.get();i++)SystemClock.sleep(40);
            assertTrue(slow.get());
            screen.onActivity(a->{a.term="哈利 波特剧场版";a.runSearch(a.term);});
            AtomicBoolean done=new AtomicBoolean();
            for(int i=0;i<140&&!done.get();i++){
                screen.onActivity(a->done.set(a.results.size()==3&&a.results.choices(0).size()==2));
                SystemClock.sleep(60);
            }
            SystemClock.sleep(950);
            screen.onActivity(a->{
                assertEquals(3,a.results.size());
                assertEquals("3",a.results.get(0).id);
                assertEquals("1",a.results.get(1).id);
                assertEquals("2",a.results.get(2).id);
                assertEquals("2026 剧集 · 2 源",a.results.caption(0));
                assertEquals("2001 电影 · 2 源",a.results.caption(1));
                assertEquals("2026 预告 · 2 源",a.results.caption(2));
                assertEquals("B",a.results.choices(0).get(1).site);
                assertTrue(a.searchLabel(0).contains("长按"));
                if(a.searchGrid!=null){
                    assertEquals(3,a.searchGrid.getCount());
                    a.searchGrid.requestFocus();
                    assertTrue(a.searchGrid.getOnItemLongClickListener().onItemLongClick(a.searchGrid,a.searchGrid.getChildAt(0),0,0));
                }else assertTrue(holdPoster(a.content,a.results.get(0).name));
            });
            Instrumentation inst=InstrumentationRegistry.getInstrumentation();
            String detail=activity.equals("PhoneHome")?"PhoneDetail":"DetailActivity";
            Instrumentation.ActivityMonitor monitor=inst.addMonitor("io.github.frankalden.opentv."+detail,null,false);
            try{
                inst.waitForIdleSync();
                inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN);
                inst.sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_CENTER);
                Activity launched=inst.waitForMonitorWithTimeout(monitor,5000);
                assertNotNull(launched);
                assertEquals("B",new org.json.JSONObject(launched.getIntent().getStringExtra("item")).getString("site"));
                inst.runOnMainSync(launched::finish);
            }finally{inst.removeMonitor(monitor);}
        }
    }
    private static boolean holdPoster(View view,String name){
        if(view instanceof TextView&&name.contentEquals(((TextView)view).getText()))
            return ((View)view.getParent()).performLongClick();
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)if(holdPoster(group.getChildAt(i),name))return true;
        }
        return false;
    }
}
