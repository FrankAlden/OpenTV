package io.github.frankalden.opentv;
import org.json.JSONObject;
import org.junit.Test;
import java.util.LinkedHashMap;
import java.util.List;
import static org.junit.Assert.*;

public class CatalogTest {
    static final Catalog.Source site=new Catalog.Source("片库","https://tv.example/api");
    @Test public void mediaUrlsOnly(){
        assertTrue(Catalog.http("https://tv.example/a/b.m3u8?t=abc%3D"));
        assertTrue(Catalog.http("http://127.0.0.1:9000/list"));
        for(String raw:new String[]{null,"", "file:///tmp/ex", "content://local/private", "javascript:alert(1)","https://x:y@tv.example/","http://bad host"})
            assertFalse(Catalog.http(raw));
    }
    @Test public void preserveQueryWhileEncodingKeyword(){
        assertEquals("https://example.org/api?type=2&wd=%E6%B5%B7%26%E5%A4%A9&pg=3",
            Catalog.url("https://example.org/api?type=2","wd","海&天","t","","pg","3"));
    }
    @Test public void mergeChannelWithoutMixingVariants(){
        LinkedHashMap<String,Catalog.Item> items=new LinkedHashMap<>();
        Catalog.addChannels(items,"\uFEFF#EXTM3U\r\n#EXTINF:-1 group-title=\"央视频道\",CCTV-5\r\nhttps://tv.example/a.m3u8\r\n#EXTINF:0,CCTV-5+\nhttps://tv.example/plus","甲");
        Catalog.addChannels(items,"体育,#genre#\nCCTV5,https://tv.example/a.m3u8#https://tv.example/b\nCCTV5+,https://tv.example/plus\n坏地址,file:///tmp/test","乙");
        assertEquals(2,items.size());
        assertEquals(2,items.get("CCTV5").lines.size());
        assertEquals("央视频道",items.get("CCTV5").type);
        assertEquals(1,items.get("CCTV5+").lines.size());
    }
    @Test public void directJsonLinesAndNonPlayableEntries() throws Exception {
        String sample="{\"pagecount\":\"5\",\"list\":[{\"vod_id\":9,\"vod_name\":\"海岸\",\"vod_play_from\":\"A$$$B\",\"vod_play_url\":\"1$https://tv.example/1.m3u8#2$https://tv.example/2.m3u8$$$3$https://tv.example/3.mp4#坏$file:///private\"}]}";
        Catalog.Page page=Catalog.parse(sample,site);
        Catalog.Item item=page.items.get(0);
        assertEquals(5,page.pages);
        assertEquals(2,item.lines.size());
        assertEquals(2,item.lines.get(0).episodes.size());
        assertEquals(1,item.lines.get(1).episodes.size());
        assertEquals(item.key(),Catalog.Item.restore(item.meta()).key());
    }
    @Test public void noRemoteCodeExecutionViaSiteConfig() throws Exception {
        Catalog.Config c=Catalog.config("{\"sites\":[{\"type\":3,\"api\":\"https://example.org/script.js\"},{\"type\":1,\"api\":\"https://example.org/vod\"}],\"lives\":[{\"url\":\"https://example.org/tv.txt\"}]}");
        assertEquals(1,c.sites.size());
        assertEquals(1,c.lives.size());
    }
    @Test public void skipBadSources() {
        for(String s:new String[]{"{\"sites\":[]}","error","<html>Not a playlist</html>","频道,ftp://localhost/a"})
            assertThrows(Exception.class,()->Catalog.config(s));
    }
    @Test public void importChannelsAndCategories() throws Exception {
        assertFalse(Catalog.config("频道,http://example.org/tv.m3u8").list.isEmpty());
        List<Catalog.Source> cats=Catalog.categories("{\"class\":[{\"type_name\":\"剧情\",\"type_id\":1}]}");
        assertEquals("1",cats.get(0).url);
    }
}
