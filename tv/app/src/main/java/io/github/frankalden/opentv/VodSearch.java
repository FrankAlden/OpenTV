package io.github.frankalden.opentv;

import org.json.JSONArray;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Offline title rules shared by both Android clients. No searches leave the configured sites. */
final class VodSearch {
    private static final Pattern PUNCT=Pattern.compile("[\\p{P}\\s\\p{Z}·•・‧⋅]+");
    private static final Pattern EDITION=Pattern.compile("(?:剧场版|电视剧版?|剧版|电影版?|新版|完整版|高清版?|预告片?|解说)$");
    private static final Pattern YEAR=Pattern.compile("^(.*?)(?:[\\s(（\\[【]*((?:19|20)\\d{2})年?[)）\\]】]*)$");
    private static final Pattern TRAILER=Pattern.compile("预告|先导片|预告片|花絮|片花|特辑|trailer|teaser",Pattern.CASE_INSENSITIVE);
    private static final Pattern REVIEW=Pattern.compile("解说|速看|盘点|混剪|拆解|影评|剧情介绍|一口气看完|分钟看完");
    private static final Pattern ROUGH=Pattern.compile("抢先版|枪版|^(?:TC|TS|CAM)(?:\\b|中字|国语|版)",Pattern.CASE_INSENSITIVE);
    private static final Pattern DRAMA=Pattern.compile("剧版|电视剧|连续剧|剧集|欧美剧|日剧|韩剧|国产剧|港台剧|美剧|海外剧|台剧|港剧|英剧|内地剧|泰剧|更新至.*集|第\\d+集");
    private static final Pattern FILM=Pattern.compile("电影|剧情片|喜剧片|科幻片|动作片|恐怖片|爱情片|奇幻片|动画片|战争片|悬疑片|犯罪片");
    private static final Pattern ALIAS_SPLIT=Pattern.compile("[/|,，、;；]+");
    private static final Pattern CUT=Pattern.compile("(?:高清版?|超清|蓝光|完整版?|全集|全\\d+集|国语版?|粤语版?|普通话版?|中字|双语|hd|bd|4k|1080p|720p|2160p)$");
    private static final Pattern SERIES_SUFFIX=Pattern.compile("(?:电视剧版|剧版)$");
    private static final Pattern MOVIE_SUFFIX=Pattern.compile("电影版$");
    private static String clean(String s) { return Normalizer.normalize(s,Normalizer.Form.NFKC).trim(); }
    static String key(String s){return PUNCT.matcher(clean(s)).replaceAll("").toLowerCase(Locale.ROOT);}
    static String kind(String text){
        if(DRAMA.matcher(text).find())return "剧集";
        if(FILM.matcher(text).find())return "电影";
        if(text.contains("动漫")||text.contains("动画")||text.contains("番剧"))return "动漫";
        if(text.contains("综艺"))return "综艺";
        return "";
    }
    private static String typeOf(Catalog.Item item){
        String type=kind(item.type);
        if(type.isEmpty())type=kind(item.name+" "+item.tag);
        return type.isEmpty()?item.type:type;
    }
    static int quality(String text,String tag){
        if(REVIEW.matcher(text).find())return 3;
        if(TRAILER.matcher(text).find())return 2;
        if(ROUGH.matcher(tag).find())return 1;
        return 0;
    }
    static String identity(Catalog.Item item){
        String type=typeOf(item);
        String name=CUT.matcher(key(item.name)).replaceFirst("");
        if(item.year.isEmpty()||type.isEmpty()||name.isEmpty())return "id|"+item.key();
        if(name.length()>4&&name.endsWith(item.year))name=name.substring(0,name.length()-4);
        if(type.equals("剧集"))name=SERIES_SUFFIX.matcher(name).replaceFirst("");
        if(type.equals("电影"))name=MOVIE_SUFFIX.matcher(name).replaceFirst("");
        int q=quality(item.type+" "+item.name+" "+item.tag,item.tag);
        return "title|"+name+"|"+item.year+"|"+type+"|"+(q>=2?q:0);
    }
    /** Adapter view of the best matches. A source picker keeps its own snapshot during late replies. */
    static final class Results extends AbstractList<Catalog.Item> {
        private final List<List<Catalog.Item>> groups=new ArrayList<>();
        private boolean multiple;
        @Override public Catalog.Item get(int index){return groups.get(index).get(0);}
        @Override public int size(){return groups.size();}
        @Override public void clear(){groups.clear();multiple=false;modCount++;}
        boolean hasChoices(){return multiple;}
        List<Catalog.Item> choices(int i){return Collections.unmodifiableList(groups.get(i));}
        void replace(Collection<Hit> hits){
            List<Hit> sorted=new ArrayList<>(hits);
            Collections.sort(sorted);
            Map<String,List<Catalog.Item>> byTitle=new LinkedHashMap<>();
            clear();
            for(Hit hit:sorted){
                List<Catalog.Item> group=byTitle.get(hit.identity);
                if(group==null){
                    group=new ArrayList<>();
                    byTitle.put(hit.identity,group);
                    groups.add(group);
                }else multiple=true;
                group.add(hit.item);
            }
        }
        int locate(Catalog.Item item){
            for(int i=0;i<size();i++)if(groups.get(i).contains(item))return i;
            return -1;
        }
        String caption(int index){
            Catalog.Item item=get(index);
            String label=typeOf(item);
            int q=quality(item.type+" "+item.name+" "+item.tag,item.tag);
            if(q>=2)label=q==3?"解说":"预告";
            List<Catalog.Item> group=groups.get(index);
            String source=item.site;
            if(group.size()>1){
                Set<String> sites=new HashSet<>();
                for(Catalog.Item option:group)sites.add(option.api);
                source=sites.size()>1?sites.size()+" 源":group.size()+" 版本";
            }
            return (item.year.isEmpty()?"":item.year+" ")+(label.isEmpty()?"":label+" · ")+source;
        }
    }
    static final class Aliases {
        final Map<String,String> names=new LinkedHashMap<>();
        Aliases(){}
        Aliases(String json) throws Exception {
            JSONArray groups=new JSONArray(json);
            for(int i=0;i<groups.length();i++){
                JSONArray group=groups.getJSONArray(i);
                for(int j=0;j<group.length();j++)names.put(key(group.getString(j)),group.getString(0));
            }
        }
        String expand(String base){
            String best="";
            for(String name:names.keySet())if(name.length()>best.length()&&base.startsWith(name))best=name;
            return best.isEmpty()?"":names.get(best)+base.substring(best.length());
        }
    }
    final List<String> requests=new ArrayList<>();
    final Set<String> needles=new LinkedHashSet<>();
    final String year,format,canonical;
    final int desired;
    final boolean rewrite;
    VodSearch(String input,Aliases dict){
        String raw=input.trim();
        String simple=key(raw);
        // Only treat a trailing year as a hint when a title remains. "2012" is a title.
        String stem=EDITION.matcher(simple).replaceFirst("");
        Matcher m=YEAR.matcher(stem);
        year=m.matches()&&!m.group(1).isEmpty()&&Integer.parseInt(m.group(2))<=Calendar.getInstance().get(Calendar.YEAR)+1?m.group(2):"";
        if(!year.isEmpty())stem=m.group(1);
        stem=EDITION.matcher(stem).replaceFirst("");
        if(stem.isEmpty())stem=simple;
        format=kind(raw);
        desired=quality(raw,"");
        canonical=dict.expand(stem);
        needles.add(simple);needles.add(stem);
        if(!canonical.isEmpty())needles.add(key(canonical));
        needles.remove("");
        rewrite=!canonical.isEmpty()&&!raw.equals(canonical);
        if(needles.isEmpty())return;
        LinkedHashSet<String> variants=new LinkedHashSet<>();
        variants.add(raw);
        if(rewrite)variants.add(canonical);
        variants.add(stem);
        // A prefix can find names split by punctuation even when there is no alias entry.
        String prefix=canonical.isEmpty()?stem:key(canonical);
        if(prefix.matches("[\\u3400-\\u9fff].{2,}")){
            int n=prefix.length()>=6?3:2;
            if(!Character.isHighSurrogate(prefix.charAt(n-1)))variants.add(prefix.substring(0,n));
        }else if(raw.indexOf(' ')>=3)variants.add(raw.substring(0,raw.indexOf(' ')));
        for(String q:variants)if(requests.size()<3&&!q.isEmpty())requests.add(q);
    }

    private int match(String value){
        int score=3;
        for(String n:needles){
            if(value.equals(n))return 0;
            if(value.startsWith(n))score=1;
            else if(value.contains(n))score=Math.min(score,2);
        }
        return score;
    }
    private Hit rank(Catalog.Item v) {
        String title=key(v.name);
        int match=match(title);
        if(!v.year.isEmpty()&&title.endsWith(v.year))match=Math.min(match,match(title.substring(0,title.length()-4)));
        match=Math.min(match,match(EDITION.matcher(title).replaceFirst("")));
        if(match>0&&!v.aliases.isEmpty()){
            for(String alias:ALIAS_SPLIT.split(v.aliases,20))match=Math.min(match,match(key(alias)));
        }
        if(match>2)return null;
        String text=v.name+" "+v.type+" "+v.tag;
        int quality=quality(text,v.tag);
        if(desired>=2)quality=quality==desired?0:4;
        int hint=(!year.isEmpty()&&!year.equals(v.year)?2:0)+(!format.isEmpty()&&!format.equals(typeOf(v))?1:0);
        return new Hit(v,quality*100+hint*10+match);
    }
    static final class Hit implements Comparable<Hit> {
        final Catalog.Item item;
        final int rank;
        final String identity;
        Hit(Catalog.Item item,int rank){this.item=item;this.rank=rank;this.identity=identity(item);}
        public int compareTo(Hit other){
            int c=Integer.compare(rank,other.rank);
            if(c==0)c=other.item.year.compareTo(item.year);
            if(c==0)c=item.name.compareTo(other.item.name);
            if(c==0)c=item.key().compareTo(other.item.key());
            return c;
        }
    }
    interface Fetch { Catalog.Page get(String word,int timeoutMs) throws Exception; }
    List<Hit> search(Fetch fetch,java.util.concurrent.Callable<Boolean> current) throws Exception {
        long start=System.nanoTime();
        Map<String,Hit> hits=new LinkedHashMap<>();
        boolean found=false;
        for(int i=0;i<requests.size()&&current.call();i++){
            int remaining=9000-(int)((System.nanoTime()-start)/1000000L);
            if(remaining<500)break;
            Catalog.Page page;
            try{page=fetch.get(requests.get(i),i==0?remaining:Math.min(3200,remaining));}
            catch(Exception e){if(i==0)throw e;break;}
            for(Catalog.Item v:page.items){
                Hit hit=rank(v);
                if(hit==null)continue;
                if(hit.rank<=1)found=true;
                hits.put(v.key(),hit);
            }
            if(found&&!(i==0&&rewrite))break;
        }
        return new ArrayList<>(hits.values());
    }
}
