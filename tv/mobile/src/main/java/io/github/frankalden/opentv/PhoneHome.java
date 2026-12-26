package io.github.frankalden.opentv;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Parcelable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.*;

public final class PhoneHome extends MainActivity {
    final PhoneUi p=new PhoneUi(this);
    final int[] sections={HOME,BROWSE,LIVE,SAVED};
    final int[] icons={R.drawable.ic_home,R.drawable.ic_grid,R.drawable.ic_tv,R.drawable.ic_user};
    final String[] navLabels={"首页","分类","直播","我的"};
    LinearLayout nav;
    int previousTab=HOME;
    PosterFeed feed;
    TextView searchTitle;
    String stationQuery="";
    int channelPosition;
    private BrowseYears phoneYears=new BrowseYears();
    private String phoneYear="", yearSite="";
    @Override boolean touch(){return true;}
    @Override Class<?> playerScreen(){return PhonePlayer.class;}
    @Override Class<?> detailScreen(){return PhoneDetail.class;}

    @Override void layout(){
        LinearLayout page=col();
        page.setBackgroundColor(BG);
        body=col();
        add(page,body,MATCH,0,1);
        nav=row();nav.setBackgroundColor(0xff0e1c2a);
        for(int i=0;i<sections.length;i++){
            int dest=sections[i];
            TextView icon=text(navLabels[i],12,SOFT,true);
            icon.setGravity(Gravity.CENTER);
            icon.setCompoundDrawablePadding(dp(3));
            icon.setOnClickListener(v->{
                if(tab==dest && feed!=null)feed.view.scrollToPosition(0);
                else if(tab!=dest)open(dest);
            });
            icon.setBackground(p.ripple(0,14));
            menu[dest]=icon;add(nav,icon,0,60,1);
        }
        add(page,nav,MATCH,64);
        p.mount(page);
        p.onBack(this::onBackPressed);
    }
    @Override void open(int dest){
        if(dest==HOME && config.sites.isEmpty() && (!config.list.isEmpty()||!config.lives.isEmpty()))dest=LIVE;
        if((dest==SETTINGS || dest==SEARCH) && tab!=SETTINGS && tab!=SEARCH)previousTab=tab;
        if(getCurrentFocus()!=null)hideKeyboard(getCurrentFocus());
        tab=dest;generation++;feed=null;refreshChannels=null;
        body.removeAllViews();
        nav.setVisibility(dest==SEARCH||dest==SETTINGS?View.GONE:View.VISIBLE);
        for(int i=0;i<sections.length;i++){
            boolean selected=dest==sections[i];
            TextView t=menu[sections[i]];
            int color=selected?MINT:0xff96aabd;
            t.setSelected(selected);t.setTextColor(color);
            t.setCompoundDrawables(null,p.glyph(icons[i],color,23),null,null);
        }
        switch(dest){
            case HOME: home();break;
            case BROWSE: browse();break;
            case LIVE: live();break;
            case SAVED: saved();break;
            case SETTINGS: settings();break;
            case SEARCH: search();break;
        }
    }
    @Override public void onBackPressed(){
        if(tab==SETTINGS||tab==SEARCH)open(previousTab);
        else if(tab==HOME||(tab==LIVE && config.sites.isEmpty()))finish();
        else open(HOME);
    }
    @Override void refreshAfterReturn(){
        if(tab==HOME&&front!=null){
            Parcelable anchor=feed==null?null:feed.view.getLayoutManager().onSaveInstanceState();
            showHome();
            if(anchor!=null)feed.view.getLayoutManager().onRestoreInstanceState(anchor);
        } else if(tab==SAVED || tab==LIVE)open(tab);
    }
    @Override void readConfig(){
        super.readConfig();
        channelPosition=0;stationQuery="";term="";
        yearSite="";phoneYear="";phoneYears=new BrowseYears();
    }
    @Override void empty(LinearLayout target,String message,Runnable retry){
        target.removeAllViews();target.setGravity(Gravity.CENTER);
        TextView hint=text(message,15,SOFT,false);
        hint.setMaxLines(5);hint.setGravity(Gravity.CENTER);inset(hint,22,12);
        add(target,hint,MATCH,WRAP);
        LinearLayout buttons=row();
        if(retry!=null){add(buttons,p.button("重试",true,retry),90,48);gap(buttons,10);}
        add(buttons,p.button("管理片源",false,()->open(SETTINGS)),112,48);
        add(target,buttons,WRAP,56);
    }
    void showFeed(LinearLayout area,List<Catalog.Item> data,View header,Pick click,Pick hold){
        area.removeAllViews();
        feed=new PosterFeed(this,data,header,click,hold);
        add(area,feed.view,MATCH,0,1);
    }
    LinearLayout section(String title){
        LinearLayout l=row();
        inset(l,5,0);
        add(l,p.label(title,18),0,54,1);
        return l;
    }
    void shortcut(LinearLayout bar){
        add(bar,p.icon("搜索影片",R.drawable.ic_search,()->open(SEARCH)),48,48);
        gap(bar,5);
    }
    @Override void home(){
        LinearLayout brand=row();
        inset(brand,16,0);
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.opentv);
        add(brand,logo,30,30);gap(brand,7);
        add(brand,p.label("OpenTV",21),WRAP,48);gap(brand,18);
        TextView search=text("搜索片名",14,SOFT,false);
        p.mark(search,R.drawable.ic_search,SOFT);inset(search,14,0);
        search.setBackground(bg(PANEL,22));search.setOnClickListener(v->open(SEARCH));
        add(brand,search,0,42,1);
        add(body,brand,MATCH,64);
        deck();
        if(front!=null)showHome();
        else if(config.sites.isEmpty())empty(content,"请先添加影视源",null);
        else {status(content,"正在更新片库…");loadHome(site,0);}
    }
    @Override void showHome(){
        List<Catalog.Item> recent=library.items(Library.RECENT);
        Catalog.Item lead=recent.isEmpty()?front.get(0):recent.get(0);
        JSONObject record=library.record(Library.RECENT,lead);
        LinearLayout header=col();
        FrameLayout hero=new FrameLayout(this);
        hero.setBackground(bg(PANEL,20));hero.setClipToOutline(true);
        hero.setOnClickListener(v->detail(lead,-1));
        put(hero,art(""),MATCH,MATCH,Gravity.CENTER);
        View shade=new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{0xff0c2433,0xd9113443,0x55153849}));
        put(hero,shade,MATCH,MATCH,Gravity.CENTER);
        LinearLayout feature=row();inset(feature,16,14);
        LinearLayout copy=col();
        add(copy,text(record==null?"今日推荐":"继续观看",13,MINT,true),MATCH,22);
        TextView name=p.label(lead.name,21);name.setMaxLines(2);
        add(copy,name,MATCH,54);
        String meta=record==null?lead.type+"   "+lead.tag:record.optString("label")+"  ·  "+time(record.optLong("ms"));
        add(copy,text(meta.trim(),12,SOFT,false),MATCH,20);
        gap(copy,9);
        TextView cta=p.button(record==null?"查看详情":"继续播放",true,()->detail(lead,-1));
        p.playIcon(cta);add(copy,cta,WRAP,48);
        add(feature,copy,0,MATCH,1);gap(feature,10);
        add(feature,art(lead.cover),98,147);
        put(hero,feature,MATCH,MATCH,Gravity.CENTER);
        LinearLayout wrap=col();inset(wrap,5,4);add(wrap,hero,MATCH,186);
        add(header,wrap,MATCH,WRAP);
        LinearLayout bar=section("最近更新");
        TextView source=text(front.get(0).site+"  ▾",13,MINT,true);
        source.setMaxWidth(dp(119));inset(source,6,0);
        source.setOnClickListener(v->sitePicker(HOME));
        add(bar,source,WRAP,48);
        add(bar,p.icon("刷新片库",R.drawable.ic_refresh,()->{front=null;open(HOME);}),48,48);
        add(header,bar,MATCH,56);
        showFeed(content,front,header,i->detail(front.get(i),i),null);
    }
    @Override void browse(){
        shortcut(p.toolbar(body,"分类",null));
        if(config.sites.isEmpty()){deck();empty(content,"当前配置仅含直播",null);return;}
        Catalog.Source origin=config.sites.get(site);
        if(!origin.url.equals(yearSite)){
            yearSite=origin.url;phoneYear="";phoneYears=new BrowseYears();
        }
        LinearLayout filters=p.strip(body);
        add(filters,p.button(origin.name+"  ▾",false,()->sitePicker(BROWSE)),0,48,1);
        gap(filters,8);
        TextView genre=p.button(type==0?"全部分类  ▾":genres.get(type).name+"  ▾",false,()->{
            if(genres.isEmpty()){notifyUser("分类正在加载");return;}
            choose("选择分类",genres,type,i->{type=i;page=1;open(BROWSE);});
        });
        add(filters,genre,0,48,1);
        gap(filters,8);
        TextView year=p.button((phoneYear.isEmpty()?"全部年份":phoneYear)+"  ▾",!phoneYear.isEmpty(),()->{
            List<String> options=phoneYears.choices(phoneYear);
            choose("选择年份",options,phoneYear.isEmpty()?0:options.indexOf(phoneYear),i->{
                String selected=i==0?"":options.get(i);
                if(!selected.equals(phoneYear)){phoneYear=selected;page=1;open(BROWSE);}
            });
        });
        year.setSingleLine(true);
        year.setContentDescription("年份："+(phoneYear.isEmpty()?"全部年份":phoneYear));
        add(filters,year,0,48,1);
        if(genres.isEmpty())load(()->Catalog.categories(Net.get(Catalog.url(origin.url,"ac","list"))),list->{
            genres.add(new Catalog.Source("全部分类",""));genres.addAll(list);
            if(list.isEmpty())genre.setText("仅全部分类");
        },()->{genre.setText("重试加载分类");genre.setOnClickListener(v->open(BROWSE));});
        final String selectedYear=phoneYear;
        String request=Catalog.url(origin.url,"ac","detail","pg",String.valueOf(page),"t",type==0?"":genres.get(type).url,"year",selectedYear);
        deck();status(content,"正在加载…");
        LinearLayout pages=p.strip(body);
        TextView prev=p.button("上一页",false,()->{if(page>1){page--;open(BROWSE);}});
        if(page==1){prev.setEnabled(false);prev.setAlpha(.45f);}
        add(pages,prev,0,48,1);
        TextView count=text("第 "+page+" 页",13,SOFT,true);count.setGravity(Gravity.CENTER);
        add(pages,count,0,48,1);
        TextView next=p.button("下一页",false,()->{page++;open(BROWSE);});
        next.setEnabled(false);next.setAlpha(.45f);add(pages,next,0,48,1);
        load(()->Catalog.parse(Net.get(request),origin),batch->{
            if(page<batch.pages){next.setEnabled(true);next.setAlpha(1);}
            count.setText((selectedYear.isEmpty()?"":"源页 ")+page+" / "+batch.pages);
            phoneYears.observe(batch.items);
            List<Catalog.Item> visible=BrowseYears.filter(batch.items,selectedYear);
            if(visible.isEmpty()){
                content.removeAllViews();
                status(content,selectedYear.isEmpty()?"暂无影片，请切换分类或片源"
                        :"本页没有标注为 "+selectedYear+" 年的影片"+(page<batch.pages?"，可查看下一页":"，可更换年份"));
                return;
            }
            LinearLayout h=col();gap(h,10);
            showFeed(content,visible,h,i->detail(visible.get(i),i),null);
        },()->empty(content,"加载失败，请重试或切换片源",()->open(BROWSE)));
    }
    @Override EditText input(String hint,String value,boolean url){
        EditText e=super.input(hint,value,url);
        e.setBackground(bg(PANEL,14));inset(e,13,0);e.setTextSize(0,dp(15));
        return e;
    }
    @Override void search(){
        LinearLayout bar=p.toolbar(body,"搜索",this::onBackPressed);
        TextView history=text("历史记录",14,MINT,true);
        history.setOnClickListener(v->{term="";results.clear();open(SEARCH);});
        add(bar,history,80,48);
        LinearLayout search=p.strip(body);
        EditText query=input("电影、电视剧、动漫",term,false);
        add(search,query,0,48,1);gap(search,8);
        Runnable submit=()->{
            String q=query.getText().toString().trim();
            if(q.isEmpty()||q.length()>80){notifyUser("请输入 1 至 80 个字");return;}
            if(config.sites.isEmpty()){notifyUser("请先添加影视源");return;}
            hideKeyboard(query);term=q;library.search(q,true);runSearch(q);
        };
        add(search,p.button("搜索",true,submit),64,48);
        query.setOnEditorActionListener((v,id,key)->{if(id==EditorInfo.IME_ACTION_SEARCH){submit.run();return true;}return false;});
        deck();
        if(!results.isEmpty()&&!term.isEmpty()){showResults();return;}
        JSONArray recent=library.array(Library.SEARCH);
        List<String> words=new ArrayList<>();
        for(int i=0;i<recent.length();i++)words.add(recent.optString(i));
        ScrollView scroll=new ScrollView(this);
        LinearLayout list=col();inset(list,16,10);
        scroll.addView(list);add(content,scroll,MATCH,MATCH);
        if(!words.isEmpty()){
            LinearLayout tools=section("搜索历史");
            add(tools,p.button("清空",false,()->confirm("清空搜索历史","观看记录和收藏会保留。",()->{
                library.clear(Library.SEARCH);open(SEARCH);
            })),64,48);
            add(list,tools,MATCH,58);
            for(String word:words){
                LinearLayout row=row();
                TextView t=text(word,15,WHITE,false);
                t.setOnClickListener(v->{query.setText(word);query.setSelection(word.length());submit.run();});
                add(row,t,0,50,1);
                TextView remove=text("×",23,SOFT,false);remove.setGravity(Gravity.CENTER);remove.setContentDescription("删除搜索词 "+word);
                remove.setOnClickListener(v->{library.search(word,false);list.removeView(row);if(list.getChildCount()==1)list.removeAllViews();});
                add(row,remove,48,50);add(list,row,MATCH,50);
            }
        } else add(list,text("会同时搜索当前的 "+config.sites.size()+" 个影视源",14,SOFT,false),MATCH,44);
        query.requestFocus();
        query.post(()->{if(query.isAttachedToWindow())getSystemService(InputMethodManager.class).showSoftInput(query,InputMethodManager.SHOW_IMPLICIT);});
    }
    @Override void runSearch(String query){
        feed=null;
        super.runSearch(query);
    }
    @Override void searchProgress(TextView pending,int remaining,int added){
        if(results.isEmpty()){super.searchProgress(pending,remaining,added);return;}
        if(feed==null)showResults();
        else if(added>0)feed.notifyDataSetChanged();
        searchTitle.setText(searchLabel(remaining));
    }
    @Override String searchLabel(int remaining){
        return "搜索结果 · "+results.size()+(remaining>0?"    还有 "+remaining+" 个源加载中":results.hasChoices()?"    长按选源":"");
    }
    @Override void showResults(){
        content.removeAllViews();
        if(results.isEmpty()){status(content,"没有找到相关影片，请检查片源或更换关键词");return;}
        searchTitle=p.label(searchLabel(0),15);
        inset(searchTitle,5,16);
        showFeed(content,results,searchTitle,i->detail(results.get(i),i),this::chooseSearchSource);
    }
    @Override void live(){
        LinearLayout top=p.toolbar(body,"电视直播",null);
        add(top,p.icon("刷新频道",R.drawable.ic_refresh,()->{channels=null;filter=0;channelPosition=0;open(LIVE);}),48,48);
        add(top,p.icon("片源设置",R.drawable.ic_settings,()->open(SETTINGS)),48,48);
        gap(top,6);
        loadChannels(top);
    }
    @Override void showChannels(LinearLayout bar){
        if(channels.isEmpty()){
            empty(content,"未获取到直播频道，请检查网络或片源",()->{channels=null;open(LIVE);});
            return;
        }
        content.removeAllViews();
        List<String> groups=new ArrayList<>(Arrays.asList("全部频道","已收藏"));
        for(Catalog.Item c:channels)if(!groups.contains(c.type))groups.add(c.type);
        if(filter>=groups.size())filter=0;
        LinearLayout filters=p.strip(content);
        TextView group=p.button(groups.get(filter)+" ▾",false,()->choose("频道分组",groups,filter,i->{
            filter=i;channelPosition=0;stationQuery="";open(LIVE);
        }));
        add(filters,group,125,48);gap(filters,8);
        EditText field=input("搜索频道",stationQuery,false);
        add(filters,field,0,48,1);
        field.setOnEditorActionListener((v,id,key)->{hideKeyboard(field);return true;});
        TextView summary=text("",13,SOFT,false);inset(summary,16,0);add(content,summary,MATCH,40);
        LinearLayout area=col();inset(area,12,0);add(content,area,MATCH,0,1);
        HashSet<String> stars=new HashSet<>();
        for(Catalog.Item fav:library.items(Library.FAV))stars.add(fav.key());
        Runnable draw=()->{
            area.removeAllViews();
            List<Catalog.Item> subset=new ArrayList<>();
            List<String> names=new ArrayList<>();
            String term=stationQuery.toLowerCase(Locale.ROOT);
            for(Catalog.Item c:channels){
                boolean star=stars.contains(c.key());
                if(filter==1&&!star||filter>=2&&!c.type.equals(groups.get(filter)))continue;
                if(!c.name.toLowerCase(Locale.ROOT).contains(term))continue;
                subset.add(c);names.add((star?"★  ":"")+c.name);
            }
            summary.setText(names.size()+" 个频道   ·   长按频道收藏或取消收藏");
            if(names.isEmpty()){status(area,filter==1?"没有符合条件的收藏频道":"没有找到相关频道");return;}
            GridView grid=labels(names,2,i->{
                channelPosition=gridIndex(area);returning=true;
                hideKeyboard(field);WatchActivity.live(this,subset,i);
            });
            grid.setOnItemLongClickListener((parent,v,i,id)->{
                channelPosition=grid.getFirstVisiblePosition();
                notifyUser(library.toggle(subset.get(i))?"已收藏":"已取消收藏");open(LIVE);return true;
            });
            add(area,grid,MATCH,0,1);grid.setSelection(Math.min(channelPosition,names.size()-1));
        };
        refreshChannels=()->{
            for(Catalog.Item c:channels)if(!groups.contains(c.type))groups.add(c.type);
            if(area.getChildAt(0) instanceof GridView)channelPosition=gridIndex(area);
            draw.run();
        };
        draw.run();
        field.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable s){stationQuery=s.toString().trim();channelPosition=0;draw.run();}
        });
    }
    int gridIndex(LinearLayout parent){
        return ((GridView)parent.getChildAt(0)).getFirstVisiblePosition();
    }
    @Override void saved(){
        LinearLayout top=p.toolbar(body,"我的",null);
        add(top,p.icon("设置",R.drawable.ic_settings,()->open(SETTINGS)),48,48);gap(top,6);
        LinearLayout choices=p.strip(body);
        add(choices,p.button("观看记录",shelf==0,()->{shelf=0;open(SAVED);}),0,48,1);
        gap(choices,8);
        add(choices,p.button("我的收藏",shelf==1,()->{shelf=1;open(SAVED);}),0,48,1);
        String key=shelf==0?Library.RECENT:Library.FAV;
        List<Catalog.Item> list=library.items(key);
        deck();
        if(list.isEmpty()){status(content,shelf==0?"看过的影片会出现在这里":"收藏影片或长按频道即可加入收藏");return;}
        LinearLayout h=row();inset(h,5,0);
        add(h,text("长按可移除单条记录",13,SOFT,false),0,54,1);
        if(shelf==0){
            TextView clear=text("清空观看记录",14,MINT,true);
            clear.setOnClickListener(v->confirm("清空观看记录","将移除续播进度，保留收藏和搜索词。",()->{library.clear(key);open(SAVED);}));
            add(h,clear,WRAP,48);
        }
        showFeed(content,list,h,i->{
            Catalog.Item entry=list.get(i);
            if(entry.api.isEmpty()&&channels==null){filter=1;stationQuery="";open(LIVE);}
            else detail(entry,i);
        },i->confirm("移除「"+list.get(i).name+"」","仅移除这条"+(shelf==0?"观看记录":"收藏")+"。",()->{
            library.remove(key,list.get(i));open(SAVED);
        }));
    }
    @Override void settings(){
        p.toolbar(body,"设置",this::onBackPressed);
        ScrollView scroll=new ScrollView(this);add(body,scroll,MATCH,0,1);
        LinearLayout form=col();inset(form,16,12);scroll.addView(form);
        add(form,p.label("片源管理",19),MATCH,34);
        String kind=library.prefs.getBoolean("custom",false)?"自定义配置":"公开配置";
        add(form,text(kind+"   ·   "+config.sites.size()+" 个影视源   ·   "+
            (config.list.isEmpty()?config.lives.size():1)+" 个直播列表",13,SOFT,false),MATCH,36);
        EditText url=input("TVBox JSON、M3U 或 TXT 订阅网址",library.prefs.getString("subscription",""),true);
        add(form,url,MATCH,52);gap(form,12);
        LinearLayout actions=row();
        add(actions,p.button("导入或更新",true,()->{
            hideKeyboard(url);
            String address=url.getText().toString().trim();
            if(!Catalog.http(address)){notifyUser("请输入完整的 HTTP 或 HTTPS 网址");return;}
            confirm("使用此订阅？","会替换当前配置，收藏和进度不受影响。仅导入可信地址。",()->importFrom(address,null));
        }),0,48,1);gap(actions,8);
        add(actions,p.button("选择文件",false,()->{
            try {startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),12);}
            catch(android.content.ActivityNotFoundException ex){notifyUser("没有文件选择器，请使用网址导入");}
        }),0,48,1);add(form,actions,MATCH,48);gap(form,12);
        add(form,p.button("查看当前片源",false,()->{
            List<String> sites=new ArrayList<>();
            for(Catalog.Source s:config.sites)sites.add(s.name+" · "+Uri.parse(s.url).getHost());
            for(Catalog.Source s:config.lives)sites.add(s.name+" · "+Uri.parse(s.url).getHost());
            if(!config.list.isEmpty())sites.add("自定义直播列表");
            choose("当前片源",sites,-1,i->{});
        }),MATCH,48);gap(form,12);
        add(form,p.button("恢复公开配置",false,()->confirm("恢复公开配置","删除自定义配置，保留收藏和观看进度。",()->{
            library.resetConfig();readConfig();open(SETTINGS);
        })),MATCH,48);
        gap(form,24);
        add(form,p.label("关于 OpenTV",18),MATCH,34);
        add(form,p.button("检查更新",false,()->ReleaseUpdate.check(this,true)),MATCH,48);gap(form,8);
        TextView note=text("安卓手机版  ·  v"+BuildConfig.VERSION_NAME+"\n\n播放时轻点画面显示控件，双击左右两侧快退或快进 10 秒。直播时双击两侧可切换频道。\n\n单独导入直播列表将进入纯直播模式。记录和收藏仅保存在本机。搜索和播放会访问第三方站点，可能消耗移动流量。请使用可信片源和有权访问的内容。",14,SOFT,false);
        note.setMaxLines(24);note.setLineSpacing(dp(4),1);add(form,note,MATCH,WRAP);gap(form,18);
    }
}
