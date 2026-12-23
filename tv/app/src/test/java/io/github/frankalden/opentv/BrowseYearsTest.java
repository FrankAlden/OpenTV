package io.github.frankalden.opentv;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class BrowseYearsTest {
    @Test public void explicitMetadataAndExactMatching() throws Exception {
        Catalog.Source source=new Catalog.Source("test","https://example.invalid/vod");
        Catalog.Page p=Catalog.parse("{\"pagecount\":2,\"list\":[{\"vod_id\":1,\"vod_name\":\"2023故事\",\"vod_year\":\"2024年\"},{\"vod_id\":2,\"vod_name\":\"2024故事\",\"vod_time\":\"2024-01-01\"},{\"vod_id\":3,\"vod_name\":\"旧片\",\"vod_year\":1878}]}",source);
        BrowseYears y=new BrowseYears();y.observe(p.items);
        assertEquals("全部年份",y.choices("").get(0));assertTrue(y.choices("").contains("1878"));
        assertEquals("2024",p.items.get(0).year);assertEquals("",p.items.get(1).year);
        assertEquals(1,BrowseYears.filter(p.items,"2024").size());
        assertEquals(3,BrowseYears.filter(p.items,"").size());assertEquals(0,BrowseYears.filter(p.items,"2023").size());
        y.clear();assertFalse(y.choices("").contains("1878"));
        assertEquals("",BrowseYears.normalize("2023/2024"));assertEquals("",BrowseYears.normalize(null));
        assertTrue(Catalog.url(source.url,"ac","detail","pg","2","t","7","year","2024").endsWith("pg=2&t=7&year=2024"));
    }
}
