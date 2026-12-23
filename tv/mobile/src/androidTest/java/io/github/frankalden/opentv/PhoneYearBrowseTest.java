package io.github.frankalden.opentv;

import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import okhttp3.mockwebserver.*;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.net.InetAddress;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.Assert.*;

/** Exercises the real touch browse flow with a loopback source that deliberately ignores year. */
@RunWith(AndroidJUnit4.class)
public class PhoneYearBrowseTest {
    @org.junit.Before public void offlineReleaseChecks(){ReleaseUpdate.feed=()->"[]";}
    @org.junit.After public void resetReleaseChecks(){ReleaseUpdate.feed=null;}

    interface State { boolean matches(PhoneHome a); }
    private static void await(ActivityScenario<PhoneHome> s,State state) {
        AtomicBoolean ready=new AtomicBoolean();
        for(int i=0;i<100;i++){
            s.onActivity(a->ready.set(state.matches(a))); if(ready.get())return;
            SystemClock.sleep(100);
        }
        fail("Timed out waiting for phone browse state");
    }
    private static View find(View node,String label){
        if(node instanceof TextView && label.contentEquals(((TextView)node).getText()))return node;
        if(node!=null && label.contentEquals(String.valueOf(node.getContentDescription())))return node;
        if(node instanceof ViewGroup){
            ViewGroup group=(ViewGroup)node;
            for(int i=0;i<group.getChildCount();i++){
                View found=find(group.getChildAt(i),label);if(found!=null)return found;
            }
        }
        return null;
    }
    private static void tap(ActivityScenario<PhoneHome> s,String label) {
        await(s,a->find(a.body,label)!=null && find(a.body,label).isEnabled());
        s.onActivity(a->assertTrue(find(a.body,label).performClick()));
    }
    // AlertDialog is a separate window; enumerate this app's own windows so a locked or
    // headless emulator cannot accidentally direct an accessibility click to another app.
    private static boolean clickDialogRow(View view,String label){
        if(view instanceof android.widget.ListView){
            android.widget.ListView list=(android.widget.ListView)view;
            for(int i=0;i<list.getCount();i++){
                if(!label.equals(String.valueOf(list.getItemAtPosition(i))))continue;
                View row=list.getChildAt(i-list.getFirstVisiblePosition());
                if(row==null){list.setSelection(i);return false;}
                return list.performItemClick(row,i,list.getItemIdAtPosition(i));
            }
        }
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int j=0;j<group.getChildCount();j++)if(clickDialogRow(group.getChildAt(j),label))return true;
        }
        return false;
    }
    private static void pick(String label) {
        if(android.os.Build.VERSION.SDK_INT>=29){
            for(int i=0;i<50;i++){
                AtomicBoolean clicked=new AtomicBoolean();
                InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                    for(View window:android.view.inspector.WindowInspector.getGlobalWindowViews()){
                        if(clickDialogRow(window,label)){clicked.set(true);return;}
                    }
                });
                if(clicked.get())return;
                SystemClock.sleep(100);
            }
            fail("Missing single-choice dialog row: "+label);
        }
        for(int i=0;i<50;i++){
            AccessibilityNodeInfo root=InstrumentationRegistry.getInstrumentation().getUiAutomation().getRootInActiveWindow();
            if(root!=null)for(AccessibilityNodeInfo n:root.findAccessibilityNodeInfosByText(label)){
                if(!label.contentEquals(String.valueOf(n.getText())))continue;
                for(AccessibilityNodeInfo v=n;v!=null;v=v.getParent()){
                    if(v.isClickable() && v.performAction(AccessibilityNodeInfo.ACTION_CLICK))return;
                }
            }
            SystemClock.sleep(100);
        }
        fail("Missing dialog choice: "+label);
    }
    private static JSONObject film(String name,String year) throws Exception{
        JSONObject f=new JSONObject().put("vod_name",name).put("vod_id",name).put("type_name","剧情");
        if(year!=null)f.put("vod_year",year);return f;
    }
    @Test public void touchYearAlongsideGenreAcrossPagesAndReset() throws Exception{
        android.content.Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue("isolated debug package only",context.getPackageName().endsWith(".mobile.debug"));
        Library library=new Library(context);
        String y=String.valueOf(Calendar.getInstance().get(Calendar.YEAR)-1);
        String older=String.valueOf(Integer.parseInt(y)-1);
        List<String> queries=Collections.synchronizedList(new ArrayList<>());
        try(MockWebServer server=new MockWebServer()){
            server.setDispatcher(new Dispatcher(){
                @Override public MockResponse dispatch(RecordedRequest r) {
                    try{
                        okhttp3.HttpUrl u=r.getRequestUrl();
                        if(u==null||!"/vod".equals(u.encodedPath()))return new MockResponse().setResponseCode(404);
                        JSONObject data=new JSONObject();
                        if("list".equals(u.queryParameter("ac")))
                            data.put("class",new JSONArray().put(new JSONObject().put("type_name","剧情").put("type_id","8")));
                        else {
                            String pg=u.queryParameter("pg");
                            queries.add(u.queryParameter("t")+"/"+pg+"/"+u.queryParameter("year"));
                            JSONArray list=new JSONArray().put(film("未标明年份",null));
                            if("1".equals(pg))list.put(film("目标甲",y)).put(film("其他年份",older));
                            if("3".equals(pg))list.put(film("目标乙",y));
                            data.put("list",list).put("pagecount",3);
                        }
                        return new MockResponse().setBody(data.toString());
                    }catch(Exception ex){return new MockResponse().setResponseCode(500);}
                }
            });
            server.start(InetAddress.getByName("127.0.0.1"),0);
            String url="http://127.0.0.1:"+server.getPort()+"/vod";
            library.importConfig(new JSONObject().put("sites",new JSONArray().put(
                    new JSONObject().put("name","测试片库").put("api",url))).toString(),"");
            try(ActivityScenario<PhoneHome> s=ActivityScenario.launch(PhoneHome.class)){
                s.onActivity(a->a.menu[MainActivity.BROWSE].performClick());
                await(s,a->a.genres.size()==2 && a.feed!=null);
                tap(s,"全部分类  ▾");pick("剧情");
                await(s,a->a.type==1 && a.feed!=null);
                tap(s,"下一页");await(s,a->a.page==2 && a.feed!=null);
                tap(s,"年份：全部年份");pick(y);
                await(s,a->a.page==1 && a.type==1 && a.feed!=null && a.feed.getItemCount()==2
                        && find(a.body,"目标甲")!=null);
                assertTrue(queries.contains("8/1/"+y));
                tap(s,"下一页");await(s,a->find(a.body,"源页 2 / 3")!=null && a.feed==null);
                tap(s,"下一页");await(s,a->find(a.body,"目标乙")!=null && a.feed.getItemCount()==2);
                assertTrue(queries.contains("8/3/"+y));
                tap(s,"年份："+y);pick("全部年份");
                await(s,a->a.page==1 && a.type==1 && a.feed!=null && a.feed.getItemCount()==4);
            }
        }finally{library.resetConfig();}
    }
}
