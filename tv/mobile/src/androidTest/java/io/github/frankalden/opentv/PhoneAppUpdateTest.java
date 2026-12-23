package io.github.frankalden.opentv;

import android.content.Context;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion=29)
public class PhoneAppUpdateTest {
    static View find(View node,String text,boolean contains){
        if(node==null||node.getVisibility()!=View.VISIBLE)return null;
        if(node instanceof TextView){
            String s=((TextView)node).getText().toString();
            if(contains?s.contains(text):s.equals(text))return node;
        }
        if(!contains&&text.equals(String.valueOf(node.getContentDescription())))return node;
        if(node instanceof ViewGroup)for(int i=0;i<((ViewGroup)node).getChildCount();i++){
            View candidate=find(((ViewGroup)node).getChildAt(i),text,contains);
            if(candidate!=null)return candidate;
        }
        return null;
    }
    static boolean locate(ActivityScenario<PhoneHome> s,String label,boolean within,boolean tap){
        AtomicReference<Boolean> result=new AtomicReference<>(false);
        s.onActivity(a->{for(View root:WindowInspector.getGlobalWindowViews()){
            View v=find(root,label,within);if(v!=null){result.set(!tap||v.performClick());break;}
        }});
        return result.get();
    }
    static void await(ActivityScenario<PhoneHome> s,String label,boolean within,boolean tap){
        long until=SystemClock.elapsedRealtime()+5500;
        do{if(locate(s,label,within,tap))return;SystemClock.sleep(60);}while(SystemClock.elapsedRealtime()<until);
        fail("phone update UI missing: "+label);
    }
    static JSONObject release(String tag,String notes)throws Exception{
        return new JSONObject().put("tag_name",tag).put("body",notes).put("draft",false)
            .put("prerelease",false).put("assets",new JSONArray());
    }
    @Test public void launchAndSettingsShowPhoneNotesOnlyAndLaterKeepsData()throws Exception{
        Context ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertEquals("io.github.frankalden.opentv.mobile.debug",ctx.getPackageName());
        Library store=new Library(ctx);
        store.importConfig(PhoneUpgradeRetentionTest.LOCAL_CONFIG,"");
        store.search("更新提示可取消",true);
        String search=store.array(Library.SEARCH).toString();
        AtomicInteger calls=new AtomicInteger();
        String fixture=new JSONArray().put(release("tv-v19.0.0","错误平台内容"))
            .put(release("mobile-v9.1.0","合成测试：新版改善触控。")).toString();
        ReleaseUpdate.Feed original=ReleaseUpdate.feed;
        ReleaseUpdate.feed=()->{calls.incrementAndGet();return fixture;};
        try(ActivityScenario<PhoneHome> screen=ActivityScenario.launch(PhoneHome.class)){
            for(int i=0;i<2;i++){
                if(i==1){
                    await(screen,"我的",false,true);await(screen,"设置",false,true);
                    await(screen,"检查更新",false,true);
                }
                await(screen,"发现新版本 9.1.0",false,false);
                await(screen,"合成测试：新版改善触控。",true,false);
                await(screen,"正式包不能覆盖",true,false);
                await(screen,"查看发布页",false,false);
                assertFalse(locate(screen,"错误平台内容",true,false));
                assertFalse(locate(screen,"下载并更新",false,false));
                await(screen,"稍后",false,true);
            }
            assertEquals(2,calls.get());
            assertEquals(search,store.array(Library.SEARCH).toString());
            assertEquals(PhoneUpgradeRetentionTest.LOCAL_CONFIG,store.config().list);
        }finally{ReleaseUpdate.feed=original;}
    }
}
