package io.github.frankalden.opentv;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.HashSet;

@SuppressLint("UnsafeOptInUsageError")
public class WatchActivity extends Tv {
    // Keep large channel lists out of Android's binder and activity state bundles.
    static List<Catalog.Item> playlist;
    static void live(Tv c,List<Catalog.Item> channels,int index){
        playlist=channels;
        c.startActivity(new Intent(c,c.playerScreen()).putExtra("index",index).putExtra("live",true));
    }
    static void vod(Tv c,Catalog.Item item,int line,int ep,long start) {
        playlist=Collections.singletonList(item);
        c.startActivity(new Intent(c,c.playerScreen()).putExtra("line",line)
                .putExtra("ep",ep).putExtra("start",start));
    }
    List<Catalog.Item> items;
    int index,line,ep,started,stalls;
    long resume;
    boolean isLive,ready,showActions,failed,paused,finished;
    ExoPlayer player;
    PlayerView video;
    TextView title,help,state,clock;
    ProgressBar progress,wait;
    LinearLayout lower,buttons;
    final HashSet<Integer> tried=new HashSet<>();
    long lastInput;
    final Runnable hide=()->{if(!showActions&&!failed&&player!=null&&player.isPlaying())lower.setVisibility(View.INVISIBLE);};
    final Runnable timeout=()->{
        if(player!=null&&!paused&&!failed&&player.getPlaybackState()==Player.STATE_BUFFERING)
            failure("连接超时");
    };
    final Runnable tick=new Runnable(){
        public void run(){
            if(player==null)return;
            updateClock();
            if(player.isPlaying()){
                started++;
                if(started%5==0)save();
                if(isLive && started==12) {
                    library.prefer(item(),line);
                    tried.clear();
                    tried.add(line);
                }
            }
            ui.postDelayed(this,1000);
        }
    };

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        items=playlist;
        if(items==null||items.isEmpty()){finish();return;}
        isLive=getIntent().getBooleanExtra("live",false);
        Bundle source=saved==null?getIntent().getExtras():saved;
        index=source.getInt("index",0);
        line=source.getInt("line",isLive?library.best(item()):0);
        ep=source.getInt("ep",0);
        resume=source.getLong("start",0);
        paused=source.getBoolean("paused",false);
        FrameLayout root=new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        video=new PlayerView(this);
        video.setUseController(false);
        video.setFocusable(false);
        video.setDescendantFocusability(android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        put(root,video,MATCH,MATCH,Gravity.CENTER);
        LinearLayout center=col();
        center.setGravity(Gravity.CENTER);
        wait=new ProgressBar(this);
        add(center,wait,45,45);
        state=text("",18,WHITE,true);
        state.setMaxLines(3);state.setGravity(Gravity.CENTER);state.setShadowLayer(5,1,2,Color.BLACK);
        add(center,state,MATCH,70);
        put(root,center,MATCH,WRAP,Gravity.CENTER);
        controls(root);
        setContentView(root);
    }
    void controls(FrameLayout root){
        lower=col();
        inset(lower,34,21);
        lower.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00081119,0xd9081119,0xff081119}));
        gap(lower,30);
        LinearLayout meta=row();
        title=text("",22,WHITE,true);
        clock=text("",16,MINT,true);
        add(meta,title,0,36,1);add(meta,clock,WRAP,36);
        add(lower,meta,MATCH,40);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(1000);
        if(!isLive)add(lower,progress,MATCH,14);
        help=text("",15,SOFT,false);
        add(lower,help,MATCH,35);
        buttons=row();
        add(lower,buttons,MATCH,47);
        buttons.setVisibility(View.GONE);
        put(root,lower,MATCH,WRAP,Gravity.BOTTOM);
        root.setOnClickListener(v->menu(!showActions));
    }
    Catalog.Item item(){return items.get(index);}
    Catalog.Line route(){return item().lines.get(line);}
    @Override protected void onStart(){
        super.onStart();
        if(!isFinishing())start();
    }
    void start(){
        release();
        failed=false;ready=false;finished=false;started=0;stalls=0;
        tried.add(line);
        showActions=false;buttons.setVisibility(View.GONE);
        String uri=route().episodes.get(ep).url;
        title.setText(item().name+"   ·   "+(isLive?route().name:route().episodes.get(ep).name));
        if(help!=null) help.setText(isLive?"上下换台     左右切换线路     确认打开菜单     返回退出":"左右快进快退 10 秒     确认暂停或播放     上下选集和线路     返回退出");
        prepareControls();
        if(isLive) library.prefs.edit().putString("lastChannel",item().key()).apply();
        state.setText("正在连接 "+route().name+"…");
        wait.setVisibility(View.VISIBLE);
        lower.setVisibility(View.VISIBLE);
        DefaultHttpDataSource.Factory data=new DefaultHttpDataSource.Factory().setUserAgent(Net.AGENT)
                .setConnectTimeoutMs(5500).setReadTimeoutMs(10000);
        DefaultLoadControl buffers=new DefaultLoadControl.Builder()
            .setBufferDurationsMs(isLive?9000:15000,isLive?30000:45000,isLive?900:1200,2300)
            .build();
        ExoPlayer current=new ExoPlayer.Builder(this).setLoadControl(buffers)
            .setMediaSourceFactory(new DefaultMediaSourceFactory(data)).build();
        player=current;
        player.setAudioAttributes(AudioAttributes.DEFAULT,true);
        video.setPlayer(current);
        current.addListener(new Player.Listener(){
            @Override public void onPlaybackStateChanged(int playbackState){
                if(player!=current||failed)return;
                ui.removeCallbacks(timeout);
                if(playbackState==Player.STATE_BUFFERING){
                    wait.setVisibility(View.VISIBLE);
                    if(ready)state.setText("缓冲中…");
                    if(isLive&&ready&&++stalls>=3&&tried.size()<item().lines.size()){
                        ui.post(()->{if(player==current)failure("多次缓冲");});
                    } else ui.postDelayed(timeout,isLive?8500:18000);
                }else if(playbackState==Player.STATE_READY){
                    ready=true;wait.setVisibility(View.GONE);
                    state.setText("");reveal();
                }else if(playbackState==Player.STATE_ENDED){
                    if(isLive){failure("直播已结束");return;}
                    finished=true;save();
                    if(ep+1<route().episodes.size()) episode(ep+1);
                    else {state.setText("播放完毕");menu(true);}
                }
            }
            @Override public void onIsPlayingChanged(boolean playing){
                if(player!=current)return;
                if(playing){
                    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    reveal();
                } else {
                    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    if(ready&&!failed)lower.setVisibility(View.VISIBLE);
                }
            }
            @Override public void onPlayerError(PlaybackException err){
                if(player==current)failure("此线路暂时无法播放");
            }
        });
        MediaItem.Builder media=new MediaItem.Builder().setUri(uri);
        String path=uri.toLowerCase(java.util.Locale.ROOT);
        if(path.contains(".m3u8"))media.setMimeType(MimeTypes.APPLICATION_M3U8);
        else if(path.contains(".mpd"))media.setMimeType(MimeTypes.APPLICATION_MPD);
        current.setMediaItem(media.build());
        if(!isLive&&resume>0)current.seekTo(resume);
        current.prepare();
        current.setPlayWhenReady(!paused);
        ui.post(tick);
    }
    void prepareControls(){}
    void failure(String why){
        if(failed)return;
        failed=true;ui.removeCallbacks(timeout);
        if(ready&&!isLive)resume=player.getCurrentPosition();
        int max=item().lines.size();
        for(int n=1;n<max && tried.size()<6;n++){
            int next=(line+n)%max;
            if(!tried.contains(next)&&ep<item().lines.get(next).episodes.size()){
                line=next;
                ExoPlayer previous=player;
                ui.post(()->{if(player==previous)start();});
                return;
            }
        }
        wait.setVisibility(View.GONE);
        state.setText(why+"。请重试、切换线路或返回选择其他片源。");
        if(player!=null)player.stop();
        menu(true);
    }
    void reveal(){
        lower.setVisibility(View.VISIBLE);
        ui.removeCallbacks(hide);
        if(!showActions)ui.postDelayed(hide,4200);
    }
    void updateClock(){
        if(player==null)return;
        long pos=player.getCurrentPosition(),len=player.getDuration();
        if(isLive)clock.setText("直播    "+(line+1)+" / "+item().lines.size()+" 线");
        else {
            clock.setText(time(pos)+" / "+(len>0?time(len):"--:--"));
            progress.setProgress(len>0?(int)(pos*1000/len):0);
        }
    }
    void toggle(){
        if(player==null)return;
        if(failed||finished){resume=0;paused=false;tried.clear();start();return;}
        paused=player.getPlayWhenReady();
        if(paused)player.pause();else player.play();
        reveal();
    }
    void menu(boolean show){
        showActions=show;
        buttons.removeAllViews();
        buttons.setVisibility(show?View.VISIBLE:View.GONE);
        reveal();
        if(!show)return;
        TextView first=action(buttons,failed?"重试":finished?"重播":paused?"播放":"暂停",()->{menu(false);toggle();});
        if(isLive)action(buttons,"选台",()->{
            List<String> list=new ArrayList<>();
            for(Catalog.Item ch:items)list.add(ch.name);
            choose("选择频道",list,index,this::channel);
        });
        else if(route().episodes.size()>1) {
            action(buttons,"选集",()->choose("选择剧集",route().episodes,ep,this::episode));
            if(ep+1<route().episodes.size())action(buttons,"下一集",()->episode(ep+1));
        }
        if(item().lines.size()>1)action(buttons,"切换线路",()->choose("选择线路",item().lines,line,this::switchLine));
        action(buttons,library.favorite(item())?"取消收藏":"收藏",()->{
            notifyUser(library.toggle(item())?"已收藏":"已取消收藏");menu(false);
        });
        action(buttons,"返回",this::finish);
        first.requestFocus();
    }
    void channel(int i){
        index=(i+items.size())%items.size();
        line=library.best(item());ep=0;resume=0;paused=false;
        tried.clear();start();
    }
    void episode(int i){
        save();ep=i;resume=0;paused=false;
        tried.clear();start();
    }
    void switchLine(int i){
        int next=(i+item().lines.size())%item().lines.size();
        if(ep>=item().lines.get(next).episodes.size()){notifyUser("这条线路没有当前集数");return;}
        if(!isLive&&player!=null&&ready&&!failed)resume=player.getCurrentPosition();
        line=next;paused=false;tried.clear();start();
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        if(player==null)return super.dispatchKeyEvent(event);
        int key=event.getKeyCode();
        if(key==KeyEvent.KEYCODE_BACK)return super.dispatchKeyEvent(event);
        if(event.getAction()!=KeyEvent.ACTION_DOWN)return super.dispatchKeyEvent(event);
        if(key==KeyEvent.KEYCODE_MENU){if(event.getRepeatCount()==0)menu(!showActions);return true;}
        if(showActions)return super.dispatchKeyEvent(event);
        switch(key){
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if(event.getRepeatCount()==0) {if(isLive)menu(true);else toggle();}
                return true;
            case KeyEvent.KEYCODE_MEDIA_PLAY:
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                if(event.getRepeatCount()==0&&
                   (key==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE||(key==KeyEvent.KEYCODE_MEDIA_PLAY)==paused))toggle();
                return true;
            case KeyEvent.KEYCODE_CHANNEL_UP:
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_CHANNEL_DOWN:
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if(event.getRepeatCount()==0) {
                    if(isLive)channel(index+((key==KeyEvent.KEYCODE_DPAD_DOWN||key==KeyEvent.KEYCODE_CHANNEL_UP)?1:-1));
                    else menu(true);
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                int sign=key==KeyEvent.KEYCODE_DPAD_LEFT?-1:1;
                if(isLive){
                    if(event.getRepeatCount()==0){
                        if(item().lines.size()==1){notifyUser("该频道只有一条线路");reveal();}
                        else switchLine(line+sign);
                    }
                }else if(event.getEventTime()-lastInput>130||event.getRepeatCount()==0){
                    lastInput=event.getEventTime();
                    long target=Math.max(0,player.getCurrentPosition()+sign*10000L);
                    if(player.getDuration()>0)target=Math.min(target,player.getDuration()-1);
                    player.seekTo(target);updateClock();reveal();
                }
                return true;
            default:return super.dispatchKeyEvent(event);
        }
    }
    void save(){
        if(!isLive&&player!=null&&ready&&!failed){
            long ms=player.getCurrentPosition();
            if(ms>=500||finished)library.save(item(),line,ep,finished?0:ms,Math.max(0,player.getDuration()));
        }
    }
    void release(){
        ui.removeCallbacks(tick);ui.removeCallbacks(hide);ui.removeCallbacks(timeout);
        if(player!=null){
            ExoPlayer old=player;player=null;
            video.setPlayer(null);
            old.release();
        }
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
    @Override public void onBackPressed(){if(showActions&&!failed&&!finished)menu(false);else finish();}
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);
        out.putInt("index",index);out.putInt("ep",ep);out.putInt("line",line);
        out.putLong("start",player!=null&&ready&&!finished?player.getCurrentPosition():resume);
        out.putBoolean("paused",paused);
    }
    @Override protected void onPause(){save();super.onPause();}
    @Override protected void onStop(){
        if(player!=null&&ready&&!finished&&!isLive)resume=player.getCurrentPosition();
        release();super.onStop();
    }
    @Override protected void onDestroy(){
        if(isFinishing()&&playlist==items)playlist=null;
        super.onDestroy();
    }
}
