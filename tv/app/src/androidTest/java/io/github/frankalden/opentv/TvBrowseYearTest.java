package io.github.frankalden.opentv;

import android.content.Context;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridView;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.net.InetAddress;
import java.util.Calendar;
import java.util.concurrent.atomic.AtomicBoolean;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class TvBrowseYearTest {
    static TextView find(View v,String label){
        if(v instanceof TextView && label.contentEquals(((TextView)v).getText()))return (TextView)v;
        if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){TextView hit=find(g.getChildAt(i),label);if(hit!=null)return hit;}
        }
        return null;
    }
    interface Check {boolean ok(MainActivity a);}
    static void await(ActivityScenario<MainActivity> sc,Check check){
        AtomicBoolean done=new AtomicBoolean();
        for(int i=0;i<150;i++){sc.onActivity(a->done.set(check.ok(a)));if(done.get())return;SystemClock.sleep(80);}
        fail("TV screen did not reach expected state");
    }
    static void key(int key){
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(key);
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
    }
    @Test public void yearRemoteAndSourcePages() throws Exception {
        final Context ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue(ctx.getPackageName().endsWith(".debug"));
        final String yr=Integer.toString(Calendar.getInstance().get(Calendar.YEAR));
        MockWebServer server=new MockWebServer();
        AtomicBoolean pageTwoYear=new AtomicBoolean();
        server.setDispatcher(new Dispatcher(){
            @Override public MockResponse dispatch(RecordedRequest r){
                String path=r.getPath();
                if(path.contains("pg=2")&&path.contains("year="+yr))pageTwoYear.set(true);
                String one="{\"vod_id\":\"1\",\"vod_name\":\"合成甲\",\"vod_year\":\""+yr+"\"}";
                String two="{\"vod_id\":\"2\",\"vod_name\":\"年份缺失\"}";
                return new MockResponse().setBody("{\"class\":[],\"pagecount\":2,\"list\":["+
                    (path.contains("pg=2")?two:one+","+two)+"]}");
            }
        });
        server.start(InetAddress.getByName("127.0.0.1"),0);
        Library lib=new Library(ctx);
        try{
            lib.importConfig("{\"sites\":[{\"name\":\"合成源\",\"api\":\"http://127.0.0.1:"+server.getPort()+"/vod\"}]}","");
            try(ActivityScenario<MainActivity> sc=ActivityScenario.launch(MainActivity.class)){
                await(sc,a->a.homeGrid!=null);
                sc.onActivity(a->a.menu[MainActivity.BROWSE].performClick());
                await(sc,a->a.content.getChildAt(0) instanceof GridView);
                sc.onActivity(a->assertTrue(find(a.body,"全部年份").requestFocus()));
                key(KeyEvent.KEYCODE_DPAD_CENTER);
                key(KeyEvent.KEYCODE_DPAD_DOWN);
                key(KeyEvent.KEYCODE_DPAD_CENTER);
                await(sc,a->yr.equals(a.tvYear)&&a.content.getChildAt(0) instanceof GridView);
                sc.onActivity(a->{
                    GridView grid=(GridView)a.content.getChildAt(0);
                    assertEquals(1,grid.getCount());
                    assertEquals("合成甲",((Catalog.Item)grid.getItemAtPosition(0)).name);
                    assertTrue(find(a.body,yr+" 年").hasFocus());
                    assertTrue(find(a.body,"下一页").requestFocus());
                });
                key(KeyEvent.KEYCODE_DPAD_CENTER);
                await(sc,a->find(a.body,"本页没有该年份影片，请更换年份或分类。")!=null);
                assertTrue(pageTwoYear.get());
                sc.onActivity(a->{assertFalse(find(a.body,"下一页").isEnabled());find(a.body,yr+" 年").requestFocus();});
                key(KeyEvent.KEYCODE_DPAD_CENTER);
                await(sc,a->!a.hasWindowFocus());
                key(KeyEvent.KEYCODE_BACK);
                await(sc,a->a.hasWindowFocus());
                sc.onActivity(a->{assertEquals(yr,a.tvYear);assertEquals(2,a.page);});
                key(KeyEvent.KEYCODE_DPAD_CENTER);
                await(sc,a->!a.hasWindowFocus());
                key(KeyEvent.KEYCODE_DPAD_UP);
                key(KeyEvent.KEYCODE_DPAD_CENTER);
                await(sc,a->a.tvYear.isEmpty()&&a.page==1&&a.content.getChildAt(0) instanceof GridView);
                sc.onActivity(a->assertEquals(2,((GridView)a.content.getChildAt(0)).getCount()));
            }
        }finally{lib.resetConfig();server.shutdown();}
    }
}
