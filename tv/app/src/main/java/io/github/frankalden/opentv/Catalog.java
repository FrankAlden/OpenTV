package io.github.frankalden.opentv;

import org.json.JSONArray;
import org.json.JSONObject;
import java.net.URI;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Parsers shared by the TV screens. No scripts, web pages or source plugins are executed. */
final class Catalog {
    static final class Source {
        final String name, url;
        Source(String name, String url) { this.name = name; this.url = url; }
        @Override public String toString() { return name; }
    }

    static final class Config {
        final List<Source> sites = new ArrayList<>(), lives = new ArrayList<>();
        String original = "";
        String list = "";
    }

    static final class Line {
        final String name;
        final List<Source> episodes = new ArrayList<>();
        Line(String name) { this.name = name; }
        @Override public String toString() { return name; }
    }

    static final class Item {
        final String name, cover, description, tag, id, site, api, type, year, aliases;
        final List<Line> lines = new ArrayList<>();
        boolean loadingLines;
        Item(JSONObject o, Source s) {
            site=s.name;
            api=s.url;
            name=text(o.optString("vod_name"));
            String alternate=text(o.optString("vod_sub")+"|"+o.optString("vod_alias")+"|"+o.optString("vod_en"));
            aliases=alternate.substring(0,Math.min(512,alternate.length()));
            cover=o.optString("vod_pic","");
            id=o.optString("vod_id");
            tag=text(o.optString("vod_remarks"));
            type=text(o.optString("type_name"));
            year=BrowseYears.normalize(o.optString("vod_year",""));
            description=text(o.optString("vod_content"));
            String[] brands=o.optString("vod_play_from").split("\\$\\$\\$",-1);
            String[] groups=o.optString("vod_play_url").split("\\$\\$\\$",-1);
            for(int i=0;i<Math.min(groups.length,32);i++) {
                String label=i<brands.length?brands[i].trim():"";
                Line line=new Line(label.isEmpty()?"线路 "+(i+1):label);
                for(String raw:groups[i].split("#")) {
                    int sep=raw.indexOf('$');
                    String address=raw.substring(sep+1).trim();
                    if (!http(address)) continue;
                    String ep=sep>0?raw.substring(0,sep).trim():"";
                    line.episodes.add(new Source(ep.isEmpty()?"第 "+(line.episodes.size()+1)+" 集":ep,address));
                    if (line.episodes.size()>=2500) break;
                }
                if (!line.episodes.isEmpty()) lines.add(line);
            }
        }
        Item(String channel,String group) {
            aliases=""; year=""; name=channel; type=group; id=channel; api=""; site="电视直播"; cover=""; tag=""; description="";
        }
        String key() { return api.isEmpty()?"tv|"+name:api+"|"+id; }
        JSONObject meta() {
            try {
                return new JSONObject().put("name",name).put("id",id).put("site",site).put("api",api)
                        .put("cover",cover).put("tag",tag).put("type",type).put("key",key());
            } catch(Exception e) { throw new IllegalArgumentException(e); }
        }
        static Item restore(JSONObject o) throws Exception {
            if(o.optString("api").isEmpty()) return new Item(channelName(o.getString("name")),o.optString("type"));
            return new Item(new JSONObject().put("vod_name",o.getString("name")).put("vod_id",o.getString("id"))
                    .put("vod_pic",o.optString("cover")).put("vod_remarks",o.optString("tag")).put("type_name",o.optString("type")),
                    new Source(o.optString("site"),o.getString("api")));
        }
    }

    static final class Page {
        final List<Item> items=new ArrayList<>();
        int pages=1;
    }

    private static final Pattern TAGS=Pattern.compile("<[^>]*>|&[a-zA-Z]+;|\\s+");
    private static final Pattern RESTRICTED=Pattern.compile("成人|情色|伦理|福利姬|里番|无码|三级片|18\\+|adult|xxx|porn",Pattern.CASE_INSENSITIVE);
    static String text(String s) { return TAGS.matcher(s).replaceAll(" ").trim(); }
    static boolean safeGroup(String s) { return !RESTRICTED.matcher(s).find(); }
    static boolean http(String s) {
        if(s==null || s.length()>8192) return false;
        try {
            URI uri=URI.create(s);
            return ("http".equalsIgnoreCase(uri.getScheme())||"https".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost()!=null && uri.getRawUserInfo()==null;
        } catch (Exception e) {return false;}
    }
    static String url(String api, String... args) {
        if (!http(api)) throw new IllegalArgumentException("接口格式不正确");
        StringBuilder out=new StringBuilder(api);
        String join=api.contains("?")?"&":"?";
        for(int i=0;i<args.length;i+=2) {
            if(args[i+1]==null || args[i+1].isEmpty()) continue;
            try { out.append(join).append(args[i]).append("=").append(URLEncoder.encode(args[i+1],"UTF-8")); }
            catch(Exception e) {throw new IllegalArgumentException(e);}
            join="&";
        }
        return out.toString();
    }

    static Config config(String raw) throws Exception {
        raw=raw.replace("\uFEFF","").trim();
        Config conf=new Config();
        if(raw.startsWith("{")) {
            JSONObject obj=new JSONObject(raw);
            conf.original=raw;
            for(String field:new String[]{"sites","lives"}) {
                JSONArray items=obj.optJSONArray(field);
                if(items==null) continue;
                boolean vod=field.equals("sites");
                for(int i=0;i<items.length() && i<80;i++) {
                    JSONObject o=items.optJSONObject(i);
                    if(o==null) continue;
                    String u=o.optString(vod?"api":"url").trim();
                    String label=text(o.optString("name","自定义源 "+(i+1)));
                    if(!http(u)||!safeGroup(label)) continue;
                    String kind=o.optString("type","cms");
                    if(vod && !kind.equalsIgnoreCase("cms") && !kind.equals("1") && !kind.equals("0")) continue;
                    if(vod && conf.sites.size()<16) conf.sites.add(new Source(label,u));
                    if(!vod && conf.lives.size()<8) conf.lives.add(new Source(label,u));
                }
            }
        } else {
            LinkedHashMap<String,Item> test=new LinkedHashMap<>();
            addChannels(test,raw,"频道");
            if(!test.isEmpty()) conf.list=raw;
        }
        if(conf.sites.isEmpty() && conf.lives.isEmpty() && conf.list.isEmpty())
            throw new IllegalArgumentException("没有识别到兼容的影视源或频道");
        return conf;
    }

    static Page parse(String raw,Source site) throws Exception {
        JSONObject data=new JSONObject(raw.replace("\uFEFF",""));
        Page page=new Page();
        page.pages=Math.max(1,data.optInt("pagecount",1));
        JSONArray list=data.getJSONArray("list");
        for(int i=0;i<list.length() && i<80;i++) {
            JSONObject o=list.optJSONObject(i);
            if(o==null||!safeGroup(o.optString("type_name")+" "+o.optString("vod_name")))continue;
            Item item=new Item(o,site);
            if(!item.name.isEmpty() && !item.id.isEmpty()) page.items.add(item);
        }
        return page;
    }
    static List<Source> categories(String raw) throws Exception {
        JSONArray a=new JSONObject(raw).getJSONArray("class");
        List<Source> result=new ArrayList<>();
        for(int i=0;i<a.length() && result.size()<100;i++) {
            JSONObject o=a.getJSONObject(i);
            String name=text(o.optString("type_name"));
            if(!name.isEmpty() && safeGroup(name)) result.add(new Source(name,o.optString("type_id")));
        }
        return result;
    }

    private static final Pattern GROUP=Pattern.compile("group-title=\"([^\"]+)\"",Pattern.CASE_INSENSITIVE);
    // Strip only known presentation qualifiers. CCTV5+, CCTV4K and regional feeds are distinct.
    private static final Pattern CCTV=Pattern.compile(
            "^CCTV[- ]?(4K|8K|[1-9]|1[0-7])(\\+?)(?:\\s*(?:HD|SD|高清|综合|频道|\\(\\d{3,4}[pi]\\)|\\[(?:Geo-blocked|Not 24/7)\\]))*$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern SATELLITE=Pattern.compile(
            "^(\\w+) Satellite TV(?: (?:HD|SD|\\(\\d{3,4}[pi]\\)|\\[(?:Geo-blocked|Not 24/7)\\]))*$",Pattern.CASE_INSENSITIVE);
    static String channelName(String label){
        java.util.regex.Matcher station=SATELLITE.matcher(label);
        if(station.matches()){
            switch(station.group(1).toLowerCase(Locale.ROOT)){
                case "beijing":return "北京卫视";
                case "bingtuan":return "兵团卫视";
                case "guangdong":return "广东卫视";
                case "jiangsu":return "江苏卫视";
                case "shandong":return "山东卫视";
                case "shenzhen":return "深圳卫视";
                case "sichuan":return "四川卫视";
                case "yanbian":return "延边卫视";
                case "yunnan":return "云南卫视";
                case "zhejiang":return "浙江卫视";
                case "hunan":return "湖南卫视";
            }
        }
        java.util.regex.Matcher m=CCTV.matcher(label);
        return m.matches()?"CCTV"+m.group(1).toUpperCase(Locale.ROOT)+m.group(2):label;
    }
    static String channelKey(String key){
        return key.startsWith("tv|")?"tv|"+channelName(key.substring(3)):key;
    }
    static void addChannels(LinkedHashMap<String,Item> items,String body,String origin) {
        String group="其他频道", name=null, m3uGroup=group;
        for(String entry:body.replace("\uFEFF","").split("\n")) {
            String row=entry.trim();
            if(row.isEmpty())continue;
            if(row.startsWith("#EXTINF")) {
                int comma=row.lastIndexOf(',');
                name=comma<0?"":row.substring(comma+1).trim();
                java.util.regex.Matcher match=GROUP.matcher(row);
                m3uGroup=match.find()?match.group(1).trim():"其他频道";
                continue;
            }
            if(row.startsWith("#"))continue;
            String label=name, kind=m3uGroup;
            name=null;
            if(label==null) {
                int comma=row.indexOf(',');
                if(comma<1)continue;
                label=row.substring(0,comma).trim();
                row=row.substring(comma+1).trim();
                if(row.startsWith("#genre#")) {group=label;continue;}
                kind=group;
            }
            if(!safeGroup(kind+" "+label)||label.isEmpty()||label.length()>90||kind.contains("更新时间")||label.contains("更新时间"))continue;
            label=channelName(label);
            if(kind.equals("📺央视频道")||("IPTV-org".equals(origin)&&CCTV.matcher(label).matches()))kind="央视频道";
            if(label.endsWith("卫视")&&("IPTV-org".equals(origin)||kind.endsWith("卫视频道")))kind="卫视频道";
            for(String src:row.split("#")) {
                String u=src.split("\\|",2)[0].trim();
                if(!http(u))continue;
                String key=label.toUpperCase(Locale.ROOT);
                Item ch=items.get(key);
                if(ch==null) {
                    if(items.size()>=1800)continue;
                    items.put(key,ch=new Item(label,kind));
                }
                appendLine(ch,origin,u);
            }
        }
    }
    private static void appendLine(Item ch,String origin,String u){
        if(ch.lines.size()>=15)return;
        for(Line l:ch.lines)if(l.episodes.get(0).url.equals(u))return;
        Line line=new Line(origin+" · "+(ch.lines.size()+1));
        line.episodes.add(new Source(ch.name,u));
        ch.lines.add(line);
    }
    // Merge parsed batches on the UI thread. Never reorder a channel or route already selected.
    static void mergeChannels(LinkedHashMap<String,Item> all,LinkedHashMap<String,Item> batch,String origin){
        for(String key:batch.keySet()){
            Item ch=all.get(key), incoming=batch.get(key);
            if(ch==null){
                if(all.size()<1800)all.put(key,incoming);
            }else{
                for(Line line:incoming.lines)appendLine(ch,origin,line.episodes.get(0).url);
            }
        }
    }
    private Catalog() {}
}
