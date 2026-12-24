package io.github.frankalden.opentv;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONObject;
import org.json.JSONArray;
import org.junit.Test;
import static org.junit.Assert.*;

public class DanmakuTest {
    @Test public void sameRoomAsWindows(){
        String id=DanmakuData.room("星 河","2026","第02集",0);
        assertEquals("61f22dddbd8f34880d32465e41470d0ad844e2b89d4b3a738ab2fd54b8647d5d",id);
        assertEquals(id,DanmakuData.room("星河","2026年","EP02",4));
        assertNotEquals(id,DanmakuData.room("星河","2026","第3集",2));
        assertNotEquals(id,DanmakuData.room("星河","2016","第2集",1));
    }
    @Test public void controlsAndPlaybackClock()throws Exception{
        Context ctx=InstrumentationRegistry.getInstrumentation().getTargetContext();
        boolean phone=ctx.getPackageName().endsWith("mobile.debug");
        assertTrue(ctx.getPackageName().endsWith(".debug"));
        ctx.getSharedPreferences("danmaku",0).edit().putBoolean("enabled",false).apply();
        JSONObject movie=new JSONObject().put("vod_name","星河").put("vod_year","2026")
                .put("vod_play_url","第02集$http://127.0.0.1:1/sample.mp4#第03集$http://127.0.0.1:1/test.mp4");
        WatchActivity.playlist=java.util.Collections.singletonList(new Catalog.Item(movie,new Catalog.Source("Test","")));
        Class<?> screen=phone?Class.forName("io.github.frankalden.opentv.PhonePlayer"):WatchActivity.class;
        JSONArray rows=new JSONArray().put(new JSONObject().put("message","测试").put("id",1).put("ms",1000));
        try(ActivityScenario<WatchActivity> scene=ActivityScenario.launch(new Intent(ctx,screen).putExtra("line",0))){
            scene.onActivity(host->{
                host.menu(true);
                boolean found=false;
                for(int i=0;i<host.buttons.getChildCount();i++){
                    View v=host.buttons.getChildAt(i);
                    if(v instanceof TextView&&"弹幕".contentEquals(((TextView)v).getText()))found=true;
                }
                assertTrue(found);
                Danmaku dm=host.danmaku;
                assertFalse(dm.enabled);
                dm.view.layout(0,0,960,540);
                dm.rows=rows;dm.render();
                Bitmap img=Bitmap.createBitmap(960,540,Bitmap.Config.ARGB_8888);
                Bitmap blank=img.copy(img.getConfig(),false);
                Canvas canvas=new Canvas(img);
                dm.view.drawAt(canvas,3000);
                assertFalse(img.sameAs(blank));
                img.eraseColor(0);
                dm.view.drawAt(canvas,500);
                assertTrue(img.sameAs(blank));
                dm.view.drawAt(canvas,20000);
                assertTrue(img.sameAs(blank));
                String room=dm.room;
                host.episode(1);
                assertNotEquals(room,dm.room);
                assertEquals(0,dm.rows.length());
            });
        }
    }
    @Test public void optionalPublicRoomRead()throws Exception{
        String room=InstrumentationRegistry.getArguments().getString("testRoom");
        org.junit.Assume.assumeTrue(room!=null&&room.matches("[0-9a-f]{64}"));
        JSONObject result=DanmakuData.request(room,null);
        assertTrue(result.toString(),result.getJSONArray("items").toString().contains("OpenTV-QA-26000"));
    }
}
