package io.github.frankalden.opentv;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;

public class MainActivity extends Tv {
    static final int HOME=0, BROWSE=1, SEARCH=2, LIVE=3, SAVED=4, SETTINGS=5;
    final String[] tabs={"首页","分类","搜索","电视直播","我的","设置"};
    final TextView[] menu=new TextView[tabs.length];
    LinearLayout body,content;
    Catalog.Config config;
    int tab,site,page=1,type,filter,shelf;
    String term="";
    final BrowseYears tvYears=new BrowseYears();
    String tvYear="";
    boolean returnToYear;
    List<Catalog.Source> genres=new ArrayList<>();
    List<Catalog.Item> front, channels;
    int channelRequest;
    Runnable refreshChannels;
    final VodSearch.Results results=new VodSearch.Results();
    VodSearch.Aliases searchAliases;
    GridView searchGrid;
    TextView searchStatus;
    boolean returning;
    int previousItem;
    TextView leadAction;
    GridView homeGrid;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        layout();
        readConfig();
        open(HOME);
        if(saved==null)ReleaseUpdate.check(this,false);
    }
    void layout(){
        LinearLayout root=col();
        root.setBackgroundColor(BG);
        root.setPadding(dp(32),dp(17),dp(32),dp(16));
        LinearLayout top=row();
        ImageView logo=new ImageView(this);
        logo.setImageResource(R.drawable.opentv);
        add(top,logo,31,31);
        gap(top,7);
        add(top,text("OpenTV",21,WHITE,true),125,42);
        for(int i=0;i<tabs.length;i++){
            int dest=i;
            menu[i]=action(top,tabs[i],()->open(dest));
        }
        add(top,new Space(this),0,1,1);
        TextClock clock=new TextClock(this);
        clock.setTextColor(SOFT);
        clock.setTextSize(0,dp(17));
        clock.setFormat12Hour("HH:mm");
        clock.setFormat24Hour("HH:mm");
        add(top,clock,WRAP,40);
        add(root,top,MATCH,46);
        gap(root,14);
        body=col();
        add(root,body,MATCH,0,1);
        setContentView(root);
    }
    void readConfig(){
        try{config=library.config();}
        catch(Exception invalid){config=new Catalog.Config();notifyUser("配置不可用，可在设置中恢复公开配置");}
        site=library.prefs.getInt("site",0);
        if(site>=config.sites.size())site=0;
        tvYear="";tvYears.clear();returnToYear=false;
        front=null;channels=null;filter=0;genres.clear();page=1;type=0;results.clear();
    }
    void open(int dest){
        generation++;tab=dest;refreshChannels=null;
        body.removeAllViews();
        for(int i=0;i<menu.length;i++)menu[i].setActivated(i==dest);
        menu[tab].requestFocus();
        switch(tab) {
            case HOME: home();break;
            case BROWSE: browse();break;
            case SEARCH: search();break;
            case LIVE: live();break;
            case SAVED: saved();break;
            case SETTINGS: settings();break;
        }
    }
    void heading(LinearLayout bar,String s){
        add(bar,text(s,21,WHITE,true),0,40,1);
    }
    LinearLayout bar(){
        LinearLayout bar=row();
        add(body,bar,MATCH,44);
        gap(body,9);
        return bar;
    }
    void deck(){
        content=col();add(body,content,MATCH,0,1);
    }
    void empty(LinearLayout target,String message,Runnable retry){
        target.removeAllViews();
        target.setGravity(Gravity.CENTER);
        TextView t=text(message,17,SOFT,false);
        t.setMaxLines(3);t.setGravity(Gravity.CENTER);
        add(target,t,MATCH,64);
        LinearLayout buttons=row();
        if(retry!=null)action(buttons,"重试",retry);
        action(buttons,"管理片源",()->open(SETTINGS));
        add(target,buttons,WRAP,45);
    }
    void detail(Catalog.Item item,int index){
        previousItem=index;returning=true;
        if(item.api.isEmpty()) {
            if(channels==null){filter=0;open(LIVE);return;}
            for(int i=0;i<channels.size();i++) if(channels.get(i).key().equals(item.key())){
                WatchActivity.live(this,channels,i);return;
            }
            notifyUser("当前直播列表中找不到此频道");
            return;
        }
        startActivity(new Intent(this,detailScreen()).putExtra("item",item.meta().toString())
                .putExtra("resume",tab==HOME && index<0));
    }
    Class<?> detailScreen(){return DetailActivity.class;}
    void home() {
        if(front!=null){showHome();return;}
        deck();
        if(config.sites.isEmpty()) {
            if(!config.list.isEmpty()||!config.lives.isEmpty()){open(LIVE);return;}
            empty(content,"请添加可用的影视配置",null);
            return;
        }
        status(content,"正在更新片库…");
        loadHome(site,0);
    }
    void loadHome(int idx,int attempt){
        Catalog.Source source=config.sites.get(idx);
        load(()->Catalog.parse(Net.get(Catalog.url(source.url,"ac","detail","pg","1")),source).items,list->{
            if(list.isEmpty()){nextHome(idx,attempt);return;}
            front=list;
            showHome();
        },()->nextHome(idx,attempt));
    }
    void nextHome(int idx,int attempt){
        if(attempt+1<Math.min(3,config.sites.size())) loadHome((idx+1)%config.sites.size(),attempt+1);
        else empty(content,"暂时无法加载片库。可切换影视源，或从「我的」查看记录。",()->open(HOME));
    }
    void showHome(){
        body.removeAllViews();
        List<Catalog.Item> recent=library.items(Library.RECENT);
        Catalog.Item lead=recent.isEmpty()?front.get(0):recent.get(0);
        JSONObject record=library.record(Library.RECENT,lead);
        FrameLayout feature=new FrameLayout(this);
        feature.setBackground(bg(PANEL,14));feature.setClipToOutline(true);
        ImageView coast=art("");
        put(feature,coast,478,MATCH,Gravity.END);
        View shade=new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xff0b2131,0xff0d2835,0xff0e2a37,0xd50e2938,0x56112534,0x06071523}));
        put(feature,shade,MATCH,MATCH,Gravity.CENTER);
        LinearLayout copy=col();
        inset(copy,22,8);
        String eyebrow=record==null?"今日更新   /   "+lead.type:"继续观看   /   "+record.optString("label")+"   "+time(record.optLong("ms"));
        add(copy,text(eyebrow,14,MINT,true),MATCH,24);
        add(copy,text(lead.name,28,WHITE,true),MATCH,49);
        gap(copy,6);
        LinearLayout buttons=row();
        leadAction=action(buttons,record==null?"查看详情":"继续观看",()->detail(lead,-1));
        action(buttons,"搜索影片",()->open(SEARCH));
        action(buttons,"电视直播",()->open(LIVE));
        add(copy,buttons,MATCH,42);
        put(feature,copy,550,MATCH,Gravity.START);
        add(body,feature,MATCH,155);
        gap(body,10);
        LinearLayout options=bar();
        heading(options,"最近更新");
        action(options,front.get(0).site,()->sitePicker(HOME));
        action(options,"刷新",()->{front=null;open(HOME);});
        homeGrid=posters(front,true,i->detail(front.get(i),i));
        add(body,homeGrid,MATCH,0,1);
    }
    void sitePicker(int dest){
        choose("影视源",config.sites,site,i->{
            site=i;page=1;type=0;genres.clear();front=null;tvYear="";tvYears.clear();returnToYear=false;
            library.prefs.edit().putInt("site",site).apply();
            open(dest);
        });
    }
    void browse(){
        if(config.sites.isEmpty()){deck();empty(content,"当前配置只有直播，请添加影视源。",null);return;}
        Catalog.Source source=config.sites.get(site);
        LinearLayout options=bar();
        action(options,source.name,()->sitePicker(BROWSE)).setMaxWidth(dp(165));
        TextView genre=action(options,type>0?genres.get(type).name:"全部分类",()->{
            if(genres.isEmpty()){notifyUser("分类载入中，稍后再试");return;}
            choose("选择分类",genres,type,i->{if(type!=i)tvYears.clear();type=i;page=1;open(BROWSE);});
        });
        genre.setMaxWidth(dp(145));
        TextView yearButton=action(options,tvYear.isEmpty()?"全部年份":tvYear+" 年",()->{
            List<String> years=tvYears.choices(tvYear);
            choose("选择上映年份",years,tvYear.isEmpty()?0:years.indexOf(tvYear),i->{
                String value=i==0?"":years.get(i);
                if(value.equals(tvYear))return;
                tvYear=value; page=1; returnToYear=true; open(BROWSE);
            });
        });
        if(returnToYear){yearButton.requestFocus();returnToYear=false;}
        add(options,new Space(this),0,1,1);
        action(options,"上一页",()->{if(page>1){page--;open(BROWSE);}else notifyUser("已是第一页");});
        TextView p=text(" 第 "+page+" 页 ",15,SOFT,false);
        add(options,p,WRAP,42);
        TextView next=action(options,"下一页",()->{page++;open(BROWSE);});
        next.setEnabled(false);
        if(genres.isEmpty())load(()->Catalog.categories(Net.get(Catalog.url(source.url,"ac","list"))),values->{
            genres.add(new Catalog.Source("全部分类",""));genres.addAll(values);
            if(values.isEmpty())genre.setText("无分类");
        },()->genre.setText("无分类"));
        String category=type==0?"":genres.get(type).url;
        String url=Catalog.url(source.url,"ac","detail","pg",String.valueOf(page),"t",category,"year",tvYear);
        deck();
        status(content,"正在获取第 "+page+" 页…");
        load(()->Catalog.parse(Net.get(url),source),batch->{
            content.removeAllViews();
            p.setText("  "+page+" / "+batch.pages+"  ");
            next.setEnabled(page<batch.pages);
            tvYears.observe(batch.items);
            List<Catalog.Item> visible=BrowseYears.filter(batch.items,tvYear);
            if(!tvYear.isEmpty())p.setText(" 源页 "+page+" / "+batch.pages+" ");
            if(visible.isEmpty()&&!tvYear.isEmpty()){
                status(content,page<batch.pages?"本页没有该年份影片，可翻到下一页或更换年份。":"本页没有该年份影片，请更换年份或分类。");
                return;
            }
            if(batch.items.isEmpty()){status(content,"这个分类暂无内容，请切换分类或影视源。");return;}
            GridView g=posters(visible,false,i->detail(visible.get(i),i));
            add(content,g,MATCH,0,1);
            if(menu[BROWSE].hasFocus())focusGrid(g,0);
        },()->empty(content,"当前片源没有响应，可在上方切换影视源。",()->open(BROWSE)));
    }
    EditText input(String hint,String value,boolean url) {
        EditText e=new EditText(this);
        e.setSingleLine(true);e.setTextSize(0,dp(17));e.setTextColor(WHITE);
        e.setHintTextColor(SOFT);e.setHint(hint);e.setText(value);
        e.setInputType(InputType.TYPE_CLASS_TEXT|(url?InputType.TYPE_TEXT_VARIATION_URI:InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));
        e.setImeOptions(url?EditorInfo.IME_ACTION_DONE:EditorInfo.IME_ACTION_SEARCH);
        e.setSelection(e.length());
        return e;
    }
    void hideKeyboard(View v){
        ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(v.getWindowToken(),0);
    }
    void search(){
        LinearLayout options=bar();
        EditText field=input("输入电影、剧集或动漫名称",term,false);
        add(options,field,0,44,1);
        Runnable go=()->{
            String q=field.getText().toString().trim();
            if(q.isEmpty()||q.length()>80){notifyUser("请输入 1 至 80 个字");return;}
            if(config.sites.isEmpty()){notifyUser("请先添加影视源");return;}
            hideKeyboard(field);
            term=q;library.search(q,true);
            runSearch(q);
        };
        field.setOnEditorActionListener((v,i,key)->{if(i==EditorInfo.IME_ACTION_SEARCH||i==EditorInfo.IME_ACTION_DONE){go.run();return true;}return false;});
        action(options,"全站搜索",go);
        action(options,"历史记录",()->{term="";results.clear();open(SEARCH);});
        deck();
        if(!results.isEmpty()&&!term.isEmpty())showResults();
        else {
            JSONArray history=library.array(Library.SEARCH);
            if(history.length()==0){status(content,"按确认键唤起电视键盘，输入后选择「全站搜索」。");}
            else {
                LinearLayout h=row();heading(h,"搜索历史");
                action(h,"清空搜索历史",()->confirm("清空搜索历史","只清除搜索词，保留收藏和观看记录。",()->{library.clear(Library.SEARCH);open(SEARCH);}));
                add(content,h,MATCH,43);
                List<String> labels=new ArrayList<>();
                for(int i=0;i<history.length();i++)labels.add(history.optString(i));
                GridView g=labels(labels,4,i->{field.setText(labels.get(i));go.run();});
                g.setOnItemLongClickListener((a,v,i,id)->{library.search(labels.get(i),false);open(SEARCH);return true;});
                add(content,g,MATCH,0,1);
                add(content,text("长按确认键可删除单条搜索历史",13,SOFT,false),MATCH,27);
            }
        }
    }
    void runSearch(String query){
        int ticket=++generation;
        searchGrid=null;
        results.clear();
        content.removeAllViews();
        try {
            if(searchAliases==null)searchAliases=new VodSearch.Aliases(new String(
                    Net.read(getAssets().open("search-aliases.json"),65536),StandardCharsets.UTF_8));
        } catch(Exception badAssets){searchAliases=new VodSearch.Aliases();}
        VodSearch plan=new VodSearch(query,searchAliases);
        if(plan.requests.isEmpty()){status(content,"请输入片名中的文字或数字。");return;}
        TextView pending=status(content,"正在搜索 "+config.sites.size()+" 个影视源…");
        final int[] left={config.sites.size()};
        // Each callback runs on the UI thread and belongs to only this search generation.
        LinkedHashMap<String,VodSearch.Hit> hits=new LinkedHashMap<>();
        for(Catalog.Source s:config.sites) {
            load(()->plan.search((word,budget)->Catalog.parse(
                    Net.query(Catalog.url(s.url,"ac","detail","wd",word,"pg","1"),budget),s),
                    ()->ticket==generation),
                batch->{
                    if(!batch.isEmpty()){
                        Catalog.Item selected=searchGrid!=null&&searchGrid.hasFocus()?
                                (Catalog.Item)searchGrid.getSelectedItem():null;
                        for(VodSearch.Hit hit:batch)hits.put(hit.item.key(),hit);
                        results.replace(hits.values());
                        searchProgress(pending,--left[0],batch.size());
                        if(selected!=null){
                            int pos=results.locate(selected);
                            if(pos>=0)searchGrid.setSelection(pos);
                        }
                    }else searchProgress(pending,--left[0],0);
                },
                ()->searchProgress(pending,--left[0],0));
        }
    }
    void searchProgress(TextView pending,int remaining,int added){
        if(results.isEmpty()){
            if(remaining==0)showResults();
            else pending.setText("正在搜索，还有 "+remaining+" 个影视源…");
            return;
        }
        if(searchGrid==null)showResults();
        else if(added>0)((BaseAdapter)searchGrid.getAdapter()).notifyDataSetChanged();
        searchStatus.setText(searchLabel(remaining));
    }
    String searchLabel(int remaining){
        return "“"+term+"”   ·   共 "+results.size()+" 条结果"+(remaining>0?"   ·   还有 "+remaining+" 个影视源加载中":"")
                +(results.hasChoices()?"   ·   长按确认键选源":"");
    }
    void chooseSearchSource(int index){
        List<Catalog.Item> options=results.choices(index);
        if(options.size()<2){notifyUser("当前只有一个影视源");return;}
        List<String> names=new ArrayList<>();
        String first=options.get(0).name;
        for(Catalog.Item item:options){
            String edition=item.name.equals(first)?"":" · "+item.name;
            names.add(item.site+(item.tag.isEmpty()?"":" · "+item.tag)+edition);
        }
        choose("选择影视源",names,0,i->{
            Catalog.Item item=options.get(i);
            int pos=results.locate(item);
            if(pos>=0)detail(item,pos);
        });
    }
    void showResults(){
        content.removeAllViews();
        if(results.isEmpty()){status(content,"没有找到相关结果。请更换关键词或检查影视源。");return;}
        searchStatus=text(searchLabel(0),15,SOFT,false);
        add(content,searchStatus,MATCH,35);
        searchGrid=posters(results,false,i->detail(results.get(i),i));
        searchGrid.setOnItemLongClickListener((parent,view,i,id)->{chooseSearchSource(i);return true;});
        add(content,searchGrid,MATCH,0,1);
        if(!menu[SEARCH].hasFocus())focusGrid(searchGrid,0);
    }

    void live() {
        LinearLayout options=bar();
        heading(options,"电视直播");
        action(options,"重新拉取",()->{channels=null;filter=0;open(LIVE);});
        action(options,"配置源",()->open(SETTINGS));
        loadChannels(options);
    }
    void loadChannels(LinearLayout options){
        deck();
        refreshChannels=null;
        if(channels!=null){showChannels(options);return;}
        if(config.lives.isEmpty() && config.list.isEmpty()){
            empty(content,"当前配置没有直播频道，请导入 M3U、TXT 或带 lives 的配置。",null);return;
        }
        status(content,"正在获取直播频道…");
        if(!config.list.isEmpty()){
            String list=config.list;
            load(()->{
                LinkedHashMap<String,Catalog.Item> map=new LinkedHashMap<>();
                Catalog.addChannels(map,list,"自定义");
                return new ArrayList<>(map.values());
            },items->{channels=items;showChannels(options);},()->empty(content,"无法解析直播列表",null));
            return;
        }
        int request=++channelRequest;
        int[] left={config.lives.size()};
        Catalog.Config current=config;
        LinkedHashMap<String,Catalog.Item> all=new LinkedHashMap<>();
        for(Catalog.Source source:current.lives){
            Net.IO.execute(()->{
                LinkedHashMap<String,Catalog.Item> batch=new LinkedHashMap<>();
                try{Catalog.addChannels(batch,Net.get(source.url),source.name);}
                catch(Exception unavailable){batch.clear();}
                ui.post(()->{
                    if(request!=channelRequest||current!=config||isFinishing()||isDestroyed())return;
                    left[0]--;
                    if(batch.isEmpty()&&left[0]>0)return;
                    boolean first=channels==null;
                    Catalog.mergeChannels(all,batch,source.name);
                    for(Catalog.Item ch:all.values())ch.loadingLines=left[0]>0;
                    if(!first&&batch.isEmpty())return;
                    channels=new ArrayList<>(all.values());
                    if(tab!=LIVE)return;
                    if(first)showChannels(options);
                    else if(refreshChannels!=null)refreshChannels.run();
                });
            });
        }
    }
    void showChannels(LinearLayout bar){
        if(channels.isEmpty()) {
            empty(content,"暂未获取到频道，请检查网络或配置。",()->{channels=null;open(LIVE);});
            return;
        }
        List<String> groups=new ArrayList<>(Arrays.asList("全部频道","我的收藏"));
        for(Catalog.Item item:channels)if(!groups.contains(item.type))groups.add(item.type);
        if(filter>=groups.size())filter=0;
        content.removeAllViews();
        List<Catalog.Item> subset=new ArrayList<>();
        List<String> names=new ArrayList<>();
        java.util.HashSet<String> stars=new java.util.HashSet<>();
        for(Catalog.Item it:library.items(Library.FAV))stars.add(it.key());
        String last=Catalog.channelKey(library.prefs.getString("lastChannel",""));
        action(bar,groups.get(filter),()->choose("频道分组",groups,filter,i->{filter=i;open(LIVE);}));
        TextView summary=text("",14,SOFT,false);
        add(content,summary,MATCH,29);
        GridView g=labels(names,5,i->{
            previousItem=i;returning=true;
            WatchActivity.live(this,new ArrayList<>(subset),i);
        });
        g.setOnItemLongClickListener((a,v,i,id)->{
            notifyUser(library.toggle(subset.get(i))?"已收藏":"已取消收藏");
            open(LIVE);return true;
        });
        add(content,g,MATCH,0,1);
        refreshChannels=()->{
            names.clear();subset.clear();
            for(Catalog.Item ch:channels){
                if(!groups.contains(ch.type))groups.add(ch.type);
                boolean fav=stars.contains(ch.key());
                if(filter==1&&!fav||filter>=2&&!ch.type.equals(groups.get(filter)))continue;
                subset.add(ch);
                names.add((fav?"★ ":"")+ch.name+(ch.lines.size()>1?"  · "+ch.lines.size()+"线":""));
            }
            summary.setText(names.isEmpty()?"播放直播时按菜单键或确认键，可收藏频道。":
                    "共 "+names.size()+" 个频道    ·    长按确认键收藏    ·    播放中按上下键换台");
            ((BaseAdapter)g.getAdapter()).notifyDataSetChanged();
        };
        refreshChannels.run();
        int pos=0;
        for(int i=0;i<subset.size();i++)if(subset.get(i).key().equals(last))pos=i;
        if(!names.isEmpty()&&menu[LIVE].hasFocus())focusGrid(g,pos);
    }

    void saved(){
        LinearLayout options=bar();
        TextView recent=action(options,"观看记录",()->{shelf=0;open(SAVED);});
        TextView fav=action(options,"收藏",()->{shelf=1;open(SAVED);});
        recent.setActivated(shelf==0);fav.setActivated(shelf==1);
        add(options,new Space(this),0,1,1);
        String key=shelf==0?Library.RECENT:Library.FAV;
        if(shelf==0)action(options,"清空观看记录",()->confirm("清空观看记录","将移除续播进度，保留搜索历史和收藏。",()->{library.clear(Library.RECENT);open(SAVED);}));
        List<Catalog.Item> list=library.items(key);
        deck();
        if(list.isEmpty()){status(content,shelf==0?"播放影片后，这里会显示观看进度。":"在详情页或直播播放菜单中添加收藏。");return;}
        add(content,text("长按确认键可移除单条记录",14,SOFT,false),MATCH,28);
        GridView g=posters(list,false,i->{
            Catalog.Item item=list.get(i);
            if(item.api.isEmpty()&&channels==null){filter=1;open(LIVE);}
            else detail(item,i);
        });
        g.setOnItemLongClickListener((a,v,i,id)->{
            confirm("移除“"+list.get(i).name+"”","仅移除这条"+(shelf==0?"观看记录":"收藏")+"。",()->{library.remove(key,list.get(i));open(SAVED);});
            return true;
        });
        add(content,g,MATCH,0,1);
        if(returning)focusGrid(g,previousItem);
    }
    void settings() {
        LinearLayout h=bar();
        heading(h,"配置源");
        String runtime=android.os.Process.is64Bit()?"64 位":"32 位";
        add(h,text("OpenTV 电视版   v"+BuildConfig.VERSION_NAME+"   ·   当前运行 "+runtime,15,MINT,true),WRAP,36);
        action(h,"检查更新",()->ReleaseUpdate.check(this,true));
        boolean user=library.prefs.getBoolean("custom",false);
        String info=(user?"自定义配置":"公开配置")+"     "+config.sites.size()+" 个影视源    ·    "+
                (config.list.isEmpty()?config.lives.size():1)+" 个直播列表";
        add(body,text(info,16,SOFT,false),MATCH,32);
        EditText entry=input("输入 TVBox JSON、M3U 或 TXT 订阅网址",library.prefs.getString("subscription",""),true);
        add(body,entry,MATCH,50);
        LinearLayout buttons=bar();
        action(buttons,"导入或更新",()->{
            hideKeyboard(entry);
            String address=entry.getText().toString().trim();
            if(!Catalog.http(address)){notifyUser("请输入完整的 HTTP 或 HTTPS 网址");return;}
            confirm("使用此订阅？","同步后将替换当前片源。仅导入可信配置，保留收藏和观看进度。",()->importFrom(address,null));
        });
        action(buttons,"选择文件",()->{
            Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            try{startActivityForResult(intent,12);}
            catch(android.content.ActivityNotFoundException e){notifyUser("设备没有文件选择器，请使用网址导入");}
        });
        action(buttons,"恢复公开配置",()->confirm("恢复公开配置","删除自定义配置，保留收藏和观看进度。",()->{
            library.resetConfig();readConfig();open(SETTINGS);notifyUser("已恢复");
        }));
        action(buttons,"查看片源",()->{
            List<String> infoList=new ArrayList<>();
            for(Catalog.Source origin:config.sites)infoList.add(origin.name+"   "+Uri.parse(origin.url).getHost());
            for(Catalog.Source origin:config.lives)infoList.add(origin.name+"   "+Uri.parse(origin.url).getHost());
            if(!config.list.isEmpty())infoList.add("自定义直播列表");
            choose("当前配置",infoList,-1,i->{});
        });
        TextView help=text("收录方式\\n支持苹果 CMS JSON 接口与 HTTP(S) 直播列表，配置中不执行脚本或插件。导入直播列表将切换到纯直播模式。\\n\\n隐私与内容\\n观看记录、搜索历史和收藏只保存在设备上。搜索词会发送到当前影视源。节目和频道由第三方提供，播放会连接对应站点，请仅使用有权访问的内容。\\n\\n使用遥控器\\n方向键移动，确认键选择，返回键回上一级。播放时按菜单键查看操作。".replace("\\n","\n"),15,SOFT,false);
        help.setLineSpacing(dp(3),1);help.setMaxLines(12);help.setGravity(Gravity.TOP);inset(help,16,13);help.setBackground(bg(PANEL,10));
        add(body,help,MATCH,0,1);
    }
    void importFrom(String address,Uri file){
        generation++;
        body.removeAllViews();status(body,"正在验证配置…");
        load(()->{
            String raw=file==null?Net.get(address):new String(Net.read(getContentResolver().openInputStream(file),Net.LIMIT),StandardCharsets.UTF_8);
            Catalog.config(raw);
            return raw;
        },raw->{
            try{
                library.importConfig(raw,address);
                readConfig();open(config.sites.isEmpty()?LIVE:HOME);notifyUser("已导入配置");
            }catch(Exception e){open(SETTINGS);notifyUser("保存失败，原配置仍可用");}
        },()->{open(SETTINGS);notifyUser("无法导入，请检查网络、文件格式和大小（最多 4 MB）");});
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code==12&&result==RESULT_OK&&data!=null&&data.getData()!=null)
            confirm("导入配置文件","这会切换当前片源，收藏和进度不受影响。",()->importFrom("",data.getData()));
    }
    @Override protected void onResume(){
        super.onResume();
        if(!returning)return;
        refreshAfterReturn();
        returning=false;
    }
    void refreshAfterReturn(){
        if(tab==SAVED)open(SAVED);
        else if(tab==HOME&&front!=null){
            showHome();
            if(previousItem>=0)focusGrid(homeGrid,previousItem);
            else leadAction.requestFocus();
        }else if(tab==LIVE&&channels!=null)open(LIVE);
    }
    @Override public void onBackPressed(){
        if(!menu[tab].hasFocus()){menu[tab].requestFocus();return;}
        if(tab!=HOME && !(tab==LIVE && config.sites.isEmpty())){open(HOME);return;}
        super.onBackPressed();
    }
}
