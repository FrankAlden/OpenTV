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
    private static final Pattern DRAMA=Pattern.compile("剧版|电视剧|连续剧|剧集|欧美剧|日本?剧|韩国?剧|日韩剧|国产剧|港台剧|美剧|海外剧|台湾?剧|香港剧|港剧|英剧|内地剧|大陆剧|泰国?剧|更新至.*集|第\\d+集");
    private static final Pattern FILM=Pattern.compile("电影|剧情片|喜剧片|科幻片|动作片|恐怖片|爱情片|奇幻片|动画片|战争片|悬疑片|犯罪片|冒险片|惊悚片|武侠片|灾难片|家庭片|历史片|传记片|古装片");
    private static final Pattern FEATURE=Pattern.compile("^(?:更新至)?(?:正片|高清|超清|蓝光|HD|BD|4K|1080P|2160P)",Pattern.CASE_INSENSITIVE);
    private static final Pattern EPISODES=Pattern.compile("\\d+\\s*集|连载|第[一二三四五六七八九十\\d]+季");
    private static final Pattern UNKNOWN=Pattern.compile("未知|其他|其它|未分类|暂无|其他片|综合|null|0|-",Pattern.CASE_INSENSITIVE);
    private static final Pattern ALIAS_SPLIT=Pattern.compile("[/|,，、;；]+");
    private static final Pattern CUT=Pattern.compile("(?:高清版?|超清版?|蓝光版?|完整版|全集|全\\d+集|国粤双语版?|国粤语版?|国语版?|粤语版?|普通话版?|中文版|英语版|日语版|原声版|原版配音|国配|中英双字|中文字幕|中字|双语版?|hd|bd|4k版?|1080p|720p|2160p)$");
    private static final Pattern BRACKET_YEAR=Pattern.compile("[(\\[【]\\s*((?:18|19|20)\\d{2})年?\\s*[)\\]】]$");
    private static final Pattern SEASON=Pattern.compile("第([一二三四五六七八九十]{1,3}|\\d{1,2})季$|s(\\d{1,2})$");
    private static final Pattern NUMBER=Pattern.compile("\\d+$");
    private static final Pattern SERIES_SUFFIX=Pattern.compile("(?:电视剧版|剧版)$");
    private static final Pattern MOVIE_SUFFIX=Pattern.compile("电影版$");
    private static final Pattern FUZZY_TITLE=Pattern.compile("[\\u3400-\\u9fff0-9]{4,32}");
    private static final String PART="零〇一二三四五六七八九十百千万两上下中前后终季集部篇章";
    private static boolean editable(char c){return c>='\u3400'&&c<='\u9fff'&&PART.indexOf(c)<0;}
    // Keep the same substitution rule as the Windows worker. Never use it to
    // decide which films share a poster or which season to play.
    private static boolean oneTypo(String a,String b){
        if(a.length()!=b.length())return false;
        boolean changed=false;
        for(int i=0;i<a.length();i++){
            char x=a.charAt(i),y=b.charAt(i);
            if(x==y)continue;
            if(changed||!editable(x)||!editable(y))return false;
            changed=true;
        }
        return changed;
    }
    private static String clean(String s) { return Normalizer.normalize(s,Normalizer.Form.NFKC).trim(); }
    static String key(String s){return PUNCT.matcher(clean(s)).replaceAll("").toLowerCase(Locale.ROOT);}
    static String kind(String text){
        if(text.contains("纪录片")||text.contains("记录片"))return "纪录片";
        if(text.contains("短剧"))return "短剧";
        if(DRAMA.matcher(text).find())return "剧集";
        if(FILM.matcher(text).find())return "电影";
        if(text.contains("动漫")||text.contains("动画")||text.contains("番剧"))return "动漫";
        if(text.contains("综艺"))return "综艺";
        return "";
    }
    private static String typeOf(Catalog.Item item){
        String type=kind(item.type);
        if(type.equals("动漫")||item.type.equals("动画片")){
            if(EPISODES.matcher(item.tag+" "+item.name).find())return "动漫";
            if(FEATURE.matcher(item.tag).find()||item.name.contains("剧场版"))return "电影";
        }
        if(type.isEmpty()){
            if(item.name.contains("剧版"))return "剧集";
            if(item.name.contains("电影版"))return "电影";
            type=kind(item.tag);
        }
        return type.isEmpty()&&!UNKNOWN.matcher(item.type).matches()?item.type:type;
    }
    static int quality(String text,String tag){
        if(REVIEW.matcher(text).find())return 3;
        if(TRAILER.matcher(text).find())return 2;
        if(ROUGH.matcher(tag).find())return 1;
        return 0;
    }
    private static String season(String name){
        Matcher m=SEASON.matcher(name);
        if(!m.find()||m.start()==0)return name;
        String n=m.group(1);
        if(n==null){
            char before=name.charAt(m.start()-1);
            if(before>='a'&&before<='z')return name;
            n=m.group(2);
        }
        if(Character.isDigit(n.charAt(0)))n=Integer.toString(Integer.parseInt(n));
        else{
            String digits="零一二三四五六七八九";
            int tens=n.indexOf('十');
            if(tens<0&&n.length()!=1||tens>1||n.length()>tens+2)return name;
            int hi=tens<0?0:tens==0?1:digits.indexOf(n.charAt(0));
            n=Integer.toString(hi*10+(n.endsWith("十")?0:digits.indexOf(n.charAt(n.length()-1))));
        }
        return name.substring(0,m.start())+"第"+n+"季";
    }
    private static String searchYear(Catalog.Item item){
        if(!item.year.isEmpty())return item.year;
        Matcher m=BRACKET_YEAR.matcher(clean(item.name));
        return m.find()&&m.start()>0?m.group(1):"";
    }
    private static String titleKey(Catalog.Item item,String type,String year,Aliases aliases){
        String name=key(item.name);
        for(int i=0;i<6&&!name.isEmpty();i++){
            String shorter=CUT.matcher(name).replaceFirst("");
            if(!year.isEmpty()&&shorter.endsWith(year+"年"))shorter=shorter.substring(0,shorter.length()-1);
            if(!year.isEmpty()&&shorter.length()>4&&shorter.endsWith(year)){
                shorter=shorter.substring(0,shorter.length()-4);year="";
            }
            if(type.equals("剧集"))shorter=SERIES_SUFFIX.matcher(shorter).replaceFirst("");
            if(type.equals("电影"))shorter=MOVIE_SUFFIX.matcher(shorter).replaceFirst("");
            if(shorter.isEmpty()||shorter.equals(name))break;
            name=shorter;
        }
        if(name.isEmpty())return "id|"+item.key();
        name=season(name);
        name=aliases.title(name);
        int q=quality(item.type+" "+item.name+" "+item.tag,item.tag);
        return "title|"+name+"|"+(q>=2?q:0);
    }

    // Record all known editions before filling gaps. A late remake can make an earlier
    // match ambiguous. Never use an inferred value as evidence for another result.
    private static final class Editions {
        final Map<String,String> years=new HashMap<>(),types=new HashMap<>();
        private static void record(Map<String,String> values,String key,String value){
            if(value.isEmpty())return;
            String old=values.get(key);
            values.put(key,old==null||old.equals(value)?value:"");
        }
        void add(Hit h){
            record(years,"",h.year);record(types,"",h.type);
            if(!h.type.isEmpty())record(years,h.type,h.year);
            if(!h.year.isEmpty())record(types,h.year,h.type);
        }
        private static String unique(Map<String,String> values,String key){
            String value=values.get(key);
            if(value==null)value=values.get("");
            return value==null?"":value;
        }
        String identify(Hit h){
            String year=h.year.isEmpty()?unique(years,h.type):h.year;
            String type=h.type.isEmpty()?unique(types,h.year):h.type;
            return h.title+"|"+year+"|"+type;
        }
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
            Map<String,Editions> titles=new HashMap<>();
            for(Hit hit:sorted){
                Editions editions=titles.get(hit.title);
                if(editions==null)titles.put(hit.title,editions=new Editions());
                editions.add(hit);
            }
            Map<String,List<Catalog.Item>> byTitle=new HashMap<>();
            clear();
            for(Hit hit:sorted){
                String id=titles.get(hit.title).identify(hit);
                List<Catalog.Item> group=byTitle.get(id);
                if(group==null){
                    group=new ArrayList<>();
                    byTitle.put(id,group);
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
            String label=typeOf(item),year=searchYear(item);
            int q=quality(item.type+" "+item.name+" "+item.tag,item.tag);
            if(q>=2)label=q==3?"解说":"预告";
            List<Catalog.Item> group=groups.get(index);
            String source=item.site;
            if(group.size()>1){
                Set<String> sites=new HashSet<>();
                for(Catalog.Item option:group){
                    sites.add(option.api);
                    if(year.isEmpty())year=searchYear(option);
                    if(label.isEmpty())label=typeOf(option);
                }
                source=sites.size()>1?sites.size()+" 源":group.size()+" 版本";
            }
            return (year.isEmpty()?"":year+" ")+(label.isEmpty()?"":label+" · ")+source;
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
        String correction(String stem){
            String candidate="";
            for(String name:names.keySet()){
                if(!oneTypo(stem,name))continue;
                if(!candidate.isEmpty()&&!names.get(name).equals(names.get(candidate)))return "";
                candidate=name;
            }
            return candidate;
        }
        // Unlike query expansion, a partial franchise prefix is not proof of identity.
        String title(String name){
            String exact=names.get(name);
            if(exact!=null)return key(exact);
            Matcher suffix=NUMBER.matcher(name);
            if(!suffix.find())return name;
            String base=names.get(name.substring(0,suffix.start()));
            return base==null?name:key(base)+suffix.group();
        }
    }
    private final Aliases aliases;
    final List<String> requests=new ArrayList<>();
    final Set<String> needles=new LinkedHashSet<>();
    final String year,format,canonical;
    private static final int CORRECTED=3, NEAR=4;
    private final String fuzzyStem,full,fullKey;
    final int desired;
    final boolean rewrite;
    VodSearch(String input,Aliases dict){
        aliases=dict;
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
        fuzzyStem=FUZZY_TITLE.matcher(stem).matches()&&stem.replaceAll("[0-9]","").length()>=4?stem:"";
        String guess=!fuzzyStem.isEmpty()&&canonical.isEmpty()?dict.correction(stem):"";
        full=guess.isEmpty()?"":dict.names.get(guess);
        fullKey=key(full);
        if(needles.isEmpty())return;
        LinkedHashSet<String> variants=new LinkedHashSet<>();
        variants.add(raw);
        if(rewrite)variants.add(canonical);
        variants.add(guess.isEmpty()?stem:guess.equals(fullKey)?full:guess);
        // Use both ends when no correction is known. A typo can spoil only one
        // of these disjoint fragments; neither fragment is a match by itself.
        String prefix=canonical.isEmpty()?stem:key(canonical);
        if(prefix.matches("[\\u3400-\\u9fff].{2,}")){
            int n=prefix.length()>=6?3:2;
            if(guess.isEmpty()&&!Character.isHighSurrogate(prefix.charAt(n-1)))variants.add(prefix.substring(0,n));
            if(!fuzzyStem.isEmpty())variants.add(stem.substring(Math.max(n,stem.length()-3)));
        }else if(raw.indexOf(' ')>=3)variants.add(raw.substring(0,raw.indexOf(' ')));
        for(String q:variants)if(requests.size()<3&&!q.isEmpty())requests.add(q);
    }

    private int match(String value){
        int score=Integer.MAX_VALUE;
        for(String n:needles){
            if(value.equals(n))return 0;
            if(value.startsWith(n))score=1;
            else if(value.contains(n))score=Math.min(score,2);
        }
        if(score!=Integer.MAX_VALUE)return score;
        if(!full.isEmpty()&&(value.startsWith(fullKey)||full.equals(aliases.names.get(value))))return CORRECTED;
        if(!fuzzyStem.isEmpty()&&oneTypo(fuzzyStem,value))return NEAR;
        return Integer.MAX_VALUE;
    }
    private Hit rank(Catalog.Item v) {
        String title=key(v.name);
        int match=match(title);
        if(!v.year.isEmpty()&&title.endsWith(v.year))match=Math.min(match,match(title.substring(0,title.length()-4)));
        match=Math.min(match,match(EDITION.matcher(title).replaceFirst("")));
        if(match>0&&!v.aliases.isEmpty()){
            for(String alias:ALIAS_SPLIT.split(v.aliases,20))match=Math.min(match,match(key(alias)));
        }
        if(!fuzzyStem.isEmpty()&&match==Integer.MAX_VALUE)match=match(CUT.matcher(title).replaceFirst(""));
        if(match==Integer.MAX_VALUE)return null;
        String text=v.name+" "+v.type+" "+v.tag;
        int quality=quality(text,v.tag);
        if(desired>=2)quality=quality==desired?0:4;
        int hint=(!year.isEmpty()&&!year.equals(v.year)?2:0)+(!format.isEmpty()&&!format.equals(typeOf(v))?1:0);
        return new Hit(v,quality*100+hint*10+match,aliases);
    }
    static final class Hit implements Comparable<Hit> {
        final Catalog.Item item;
        final int rank;
        final String title,type,year;
        Hit(Catalog.Item item,int rank,Aliases aliases){
            this.item=item;this.rank=rank;type=typeOf(item);year=searchYear(item);
            title=titleKey(item,type,year,aliases);
        }
        public int compareTo(Hit other){
            int c=Integer.compare(rank,other.rank);
            if(c==0)c=other.year.compareTo(year);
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
            catch(Exception e){if(i==0)throw e;continue;}
            if(!current.call())return new ArrayList<>();
            for(Catalog.Item v:page.items){
                Hit hit=rank(v);
                if(hit==null)continue;
                if(hit.rank<=1||hit.rank==CORRECTED)found=true;
                hits.put(v.key(),hit);
            }
            if(found&&!(i==0&&rewrite))break;
        }
        return new ArrayList<>(hits.values());
    }
}
