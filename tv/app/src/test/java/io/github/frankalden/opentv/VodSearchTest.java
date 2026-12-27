package io.github.frankalden.opentv;

import org.json.JSONObject;
import org.json.JSONArray;
import org.junit.Test;
import java.nio.file.*;
import java.util.*;
import static org.junit.Assert.*;

public class VodSearchTest {
    final Catalog.Source site=new Catalog.Source("测试","https://example.org");
    final VodSearch.Aliases dictionary;
    public VodSearchTest()throws Exception{
        dictionary=new VodSearch.Aliases(new String(Files.readAllBytes(Paths.get("src/main/assets/search-aliases.json")),java.nio.charset.StandardCharsets.UTF_8));
    }
    VodSearch plan(String q){return new VodSearch(q,dictionary);}
    Catalog.Item item(String id,String name,String year,String type)throws Exception{
        return new Catalog.Item(new JSONObject().put("vod_id",id).put("vod_name",name)
                .put("vod_year",year).put("type_name",type),site);
    }
    @Test public void variants(){
        for(String q:new String[]{"哈利波特","哈利波特剧场版","哈利 波特","哈利•波特","Harry Potter"})
            assertTrue(plan(q).requests.contains("哈利·波特"));
        assertTrue(plan("哈利波特与魔法石2026").requests.contains("哈利·波特与魔法石"));
        assertTrue(plan("動物").requests.contains("動物"));
        assertTrue(plan("全面启动").requests.contains("盗梦空间"));
        assertTrue(plan("蜘蛛侠崭新之日").requests.contains("蜘蛛侠：崭新之日"));
        assertTrue(plan("阿尔法计划").requests.contains("阿尔"));
        assertTrue(plan("。。。。").requests.isEmpty());
        assertEquals("",plan("2012").year);
        assertEquals("",plan("银翼杀手2049").year);
        assertEquals("蜘蛛侠：崭新之日",plan("蜘蛛侠：崭新之日").requests.get(0));
        assertTrue(plan("速 度 与 激 情 １０").requests.contains("速度与激情10"));
    }
    @Test public void searchAndOrder()throws Exception{
        for(String q:new String[]{"哈利波特剧场版","哈利 波特","哈利·波特与魔法石","Harry Potter","哈利波特与魔法石2001"}){
            List<String> calls=new ArrayList<>();
            List<VodSearch.Hit> hits=plan(q).search((word,ms)->{
                calls.add(word);
                Catalog.Page p=new Catalog.Page();
                p.items.add(item("0","无关条目","2026","动作片"));
                p.items.add(item("1","哈利·波特与魔法石-预告片","2026","预告片"));
                if(word.startsWith("哈利·波特")){
                    p.items.add(item("2","哈利·波特与魔法石","2001","剧情片"));
                    p.items.add(item("3","哈利·波特与魔法石2026","2026","欧美剧"));
                    p.items.add(item("4","哈利·波特与魔法石","2026","影视解说"));
                }
                return p;
            },()->true);
            Collections.sort(hits);
            assertEquals(4,hits.size());
            assertEquals(q.endsWith("2001")?"2":"3",hits.get(0).item.id);
            assertEquals("1",hits.get(2).item.id);
            assertEquals("4",hits.get(3).item.id);
            assertTrue(calls.size()<=3);
        }
    }
    @Test public void fallbackDoesNotFlood()throws Exception{
        List<String> calls=new ArrayList<>();
        List<VodSearch.Hit> hits=plan("阿尔法计划").search((word,ms)->{
            calls.add(word);
            Catalog.Page p=new Catalog.Page();
            if(word.equals("阿尔")){
                p.items.add(item("1","阿尔·法 计划","2026","科幻片"));
                p.items.add(item("2","阿尔卑斯","2019","纪录片"));
            }
            return p;
        },()->true);
        assertEquals(1,hits.size());
        assertEquals(2,calls.size());
        assertTrue(plan("旧搜索").search((w,ms)->{fail();return null;},()->false).isEmpty());
        assertEquals(1,plan("哈利波特").search((word,ms)->{
            if(word.contains("·"))throw new java.io.IOException();
            Catalog.Page p=new Catalog.Page();
            p.items.add(item("1","哈利波特","2001","剧情片"));return p;
        },()->true).size());
    }
    @Test public void sharedTypoCases()throws Exception{
        JSONArray cases=new JSONArray(new String(Files.readAllBytes(Paths.get("src/test/resources/search-typos.json")),java.nio.charset.StandardCharsets.UTF_8));
        for(int i=0;i<cases.length();i++){
            JSONArray row=cases.getJSONArray(i);
            String q=row.getString(0),name=row.getString(1);
            boolean accepted=!row.isNull(2);
            List<String> calls=new ArrayList<>();
            List<VodSearch.Hit> hits=plan(q).search((word,budget)->{
                calls.add(word);
                Catalog.Page p=new Catalog.Page();
                if(!accepted||name.contains(word))p.items.add(item("1",name,"2026","剧情片"));
                return p;
            },()->true);
            assertEquals(q+" → "+name,accepted?1:0,hits.size());
            assertEquals(q,calls.get(0));
            assertTrue(calls.size()<=3);
            assertEquals(calls.size(),new HashSet<>(calls).size());
            if(accepted)assertTrue(q+" → "+calls,calls.contains(row.getString(2)));
            if(q.equals(name))assertEquals(1,calls.size());
        }
    }
    @Test public void typoPriorityAndFallback()throws Exception{
        VodSearch search=plan("阿妈的情书");
        assertEquals(Arrays.asList("阿妈的情书","阿嬷的情书","的情书"),search.requests);
        Catalog.Page both=new Catalog.Page();
        both.items.add(item("1","给阿嬷的情书","2026","剧情片"));
        both.items.add(item("2","阿妈的情书","2026","剧情片"));
        List<VodSearch.Hit> hits=search.search((word,budget)->both,()->true);
        Collections.sort(hits);
        assertEquals(2,hits.size());
        assertEquals("2",hits.get(0).item.id);
        assertEquals(1,search.search((word,budget)->{
            if(word.equals("阿嬷的情书"))throw new java.io.IOException();
            Catalog.Page p=new Catalog.Page();
            if(word.equals("的情书"))p.items.add(both.items.get(0));
            return p;
        },()->true).size());
        VodSearch.Aliases ambiguous=new VodSearch.Aliases("[[\"春风夜雨\"],[\"春风细雨\"]]");
        assertEquals("",ambiguous.correction("春风喜雨"));
        java.util.concurrent.atomic.AtomicBoolean active=new java.util.concurrent.atomic.AtomicBoolean(true);
        assertTrue(search.search((word,budget)->{active.set(false);return both;},active::get).isEmpty());
    }
    @Test public void groupedSources()throws Exception{
        String name="哈利·波特与魔法石";
        Catalog.Item series=item("1",name+"2026","2026","欧美剧");
        Catalog.Item alt=item("2",name+"（剧版）","2026","电视剧");
        VodSearch.Results results=new VodSearch.Results();
        VodSearch.Hit a=new VodSearch.Hit(series,1,dictionary),b=new VodSearch.Hit(alt,0,dictionary);
        results.replace(Arrays.asList(a));
        List<Catalog.Item> previous=results.choices(0);
        results.replace(Arrays.asList(a,b));
        assertEquals(1,previous.size());
        assertEquals(1,results.size());
        assertEquals(2,results.choices(0).size());
        assertTrue(results.caption(0).endsWith("2 版本"));
        assertSame(alt,results.get(0));
        assertEquals(0,results.locate(series));
    }
    @Test public void crossPlatformGroups()throws Exception{
        JSONArray cases=new JSONArray(new String(Files.readAllBytes(Paths.get("src/test/resources/search-groups.json")),java.nio.charset.StandardCharsets.UTF_8));
        Map<String,Set<String>> expected=new HashMap<>();
        List<VodSearch.Hit> hits=new ArrayList<>();
        for(int i=0;i<cases.length();i++){
            JSONArray row=cases.getJSONArray(i);
            Catalog.Item v=new Catalog.Item(new JSONObject().put("vod_id",i).put("vod_name",row.getString(1))
                .put("vod_year",row.getString(2)).put("type_name",row.getString(3)).put("vod_remarks",row.getString(4)),
                new Catalog.Source("源"+i,"https://example.org/"+i));
            expected.computeIfAbsent(row.getString(0),k->new TreeSet<>()).add(v.id);
            hits.add(new VodSearch.Hit(v,0,dictionary));
        }
        VodSearch.Results results=new VodSearch.Results();
        results.replace(hits);
        for(VodSearch.Hit h:hits){
            Set<String> actual=new TreeSet<>();
            for(Catalog.Item v:results.choices(results.locate(h.item)))actual.add(v.id);
            String group=cases.getJSONArray(Integer.parseInt(h.item.id)).getString(0);
            assertEquals(group,expected.get(group),actual);
        }
    }
    @Test public void lateRemakeCannotJoinTwoYears()throws Exception{
        VodSearch.Hit a=new VodSearch.Hit(item("1","归途","2000","剧情片"),0,dictionary);
        VodSearch.Hit b=new VodSearch.Hit(item("2","归途","","剧情片"),0,dictionary);
        VodSearch.Hit c=new VodSearch.Hit(item("3","归途","2020","剧情片"),0,dictionary);
        VodSearch.Results results=new VodSearch.Results();
        results.replace(Arrays.asList(a,b));
        assertEquals(1,results.size());
        List<Catalog.Item> popup=results.choices(0);
        results.replace(Arrays.asList(c,b,a));
        assertEquals(3,results.size());
        assertEquals(2,popup.size());
        assertSame(b.item,results.get(results.locate(b.item)));
    }
    @Test public void alternateName()throws Exception{
        assertEquals(1,plan("海上日出").search((word,budget)->Catalog.parse(
            "{\"list\":[{\"vod_name\":\"另一译名\",\"vod_id\":3,\"vod_sub\":\"日出 / 海上日出\"}]}",site),()->true).size());
    }
}
