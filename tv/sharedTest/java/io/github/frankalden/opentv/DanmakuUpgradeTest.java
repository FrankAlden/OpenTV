package io.github.frankalden.opentv;

import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Run "seed" on a disposable emulator with the previous debug APK, then "verify" after
 * its same-signature in-place upgrade. Never operate on the release package or uninstall it. */
@RunWith(AndroidJUnit4.class)
public class DanmakuUpgradeTest {
    static final String PREFIX="弹幕版本验收";
    static final String LOCAL_CONFIG="#EXTM3U\n#EXTINF:-1,"+PREFIX+"台\nhttp://127.0.0.1:9/qa.m3u8";
    static Catalog.Item item() throws Exception {
        String film="{\"list\":[{\"vod_id\":\"upgrade-fixture\",\"vod_name\":\"弹幕版本验收影片\","
               +"\"vod_play_from\":\"本地\",\"vod_play_url\":\"第一集$http://127.0.0.1:9/qa.mp4\"}]}";
        return Catalog.parse(film,new Catalog.Source(PREFIX+"片库","http://127.0.0.1:9/qa")).items.get(0);
    }
    @Test public void seedOrVerifyInPlaceUpgrade() throws Exception {
        String phase=InstrumentationRegistry.getArguments().getString("danmakuUpgrade","");
        Assume.assumeTrue(phase.equals("seed")||phase.equals("stored")||phase.equals("verify"));
        Context ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue(ctx.getPackageName().matches("io[.]github[.]frankalden[.]opentv[.](mobile|tv)[.]debug"));
        String current=ctx.getPackageManager().getPackageInfo(ctx.getPackageName(),0).versionName;
        Library db=new Library(ctx);Catalog.Item film=item();
        if(phase.equals("seed")){
            assertEquals("0.1.4",current);db.importConfig(LOCAL_CONFIG,"");
            if(!db.favorite(film))db.toggle(film);
            db.save(film,0,0,174000,600000);db.search(PREFIX+"搜索词",true);
            // Instrumentation may terminate immediately, unlike normal activity stop. A sync
            // marker also flushes the earlier production SharedPreferences.apply() operations.
            assertTrue("fixture persisted",db.prefs.edit().putBoolean("qaUpgradeFixtureWritten",true).commit());
        }else{
            assertEquals(phase.equals("stored")?"0.1.4":"0.1.5",current);
            assertTrue("seed marker survived process/upgrade",db.prefs.getBoolean("qaUpgradeFixtureWritten",false));
        }
        assertEquals(LOCAL_CONFIG,db.config().list);
        assertTrue("favorite absent: "+film.id,db.favorite(film));
        assertEquals(174000,db.record(Library.RECENT,film).getLong("ms"));
        assertEquals(PREFIX+"搜索词",db.array(Library.SEARCH).getString(0));
    }
}
