package io.github.frankalden.opentv;
import android.content.Context;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class TvReleaseUpdateTest {
    static boolean visible(String text){
        AtomicBoolean hit=new AtomicBoolean();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
            // A dialog can already have a view tree while the previous window is
            // still receiving remote keys. Wait for the target window to own focus.
            for(View v:WindowInspector.getGlobalWindowViews()){
                TextView t=find(v,text);
                if(t!=null&&t.isShown()&&t.hasWindowFocus())hit.set(true);
            }
        });
        return hit.get();
    }
    static TextView find(View v,String text){
        if(v instanceof TextView && ((TextView)v).getText().toString().contains(text))return (TextView)v;
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int n=0;n<g.getChildCount();n++){TextView hit=find(g.getChildAt(n),text);if(hit!=null)return hit;}}
        return null;
    }
    static void shown(String text){for(int i=0;i<90;i++){if(visible(text))return;SystemClock.sleep(60);}fail("missing "+text);}
    static void key(int key){InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(key);InstrumentationRegistry.getInstrumentation().waitForIdleSync();}
    @Test public void promptOnLaunchAndRemoteSettingsNoInstallerOnDebug() throws Exception{
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();assertTrue(c.getPackageName().endsWith(".debug"));
        ReleaseUpdate.Feed old=ReleaseUpdate.feed;AtomicInteger calls=new AtomicInteger();
        final String json="[{\"draft\":false,\"prerelease\":false,\"tag_name\":\"tv-v9.0.0\",\"body\":\"本地合成说明\",\"assets\":[]}]";
        Library lib=new Library(c);
        lib.importConfig("{\"sites\":[],\"lives\":[{\"name\":\"本地回归\",\"url\":\"http://127.0.0.1:9/channel\"}]}","");
        lib.prefs.edit().putString("updateProof","保留").commit();
        try{
            ReleaseUpdate.feed=()->{calls.incrementAndGet();return json;};
            try(ActivityScenario<MainActivity> sc=ActivityScenario.launch(MainActivity.class)){
                shown("发现新版本 9.0.0");assertTrue(visible("本地合成说明"));assertTrue(visible("不能覆盖"));assertFalse(visible("下载并更新"));
                key(KeyEvent.KEYCODE_BACK);shown("设置");
                sc.onActivity(a->{assertFalse(a.isFinishing());assertTrue(a.menu[MainActivity.SETTINGS].requestFocus());});
                key(KeyEvent.KEYCODE_DPAD_CENTER);shown("检查更新");
                shown(android.os.Process.is64Bit()?"当前运行 64 位":"当前运行 32 位");
                sc.onActivity(a->assertTrue(find(a.body,"检查更新").requestFocus()));
                key(KeyEvent.KEYCODE_DPAD_CENTER);shown("发现新版本 9.0.0");key(KeyEvent.KEYCODE_BACK);
                assertEquals("保留",lib.prefs.getString("updateProof",""));assertEquals(2,calls.get());
            }
        }finally{ReleaseUpdate.feed=old;lib.prefs.edit().remove("updateProof").commit();lib.resetConfig();}
    }
}
