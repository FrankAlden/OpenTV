package io.github.frankalden.opentv;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.SystemClock;
import androidx.media3.exoplayer.DefaultLivePlaybackSpeedControl;
import java.util.HashMap;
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
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy;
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
    int index,line,ep,started;
    LivePolicy policy;
    LiveProbe probes;
    final HashMap<Integer,Integer> samples=new HashMap<>();
    long connecting, startupMs, bufferingSince, initialBuffer;
    boolean retriedLive;
    int visibleRoutes;
    final Runnable probeTask=this::probeAlternatives;
    final Runnable liveTimeout=this::checkBuffer;
    long resume;
    boolean isLive,ready,showActions,failed,paused,finished;
    ExoPlayer player;
    Player.Listener playbackEvents;
    int attempt;
    PlayerView video;
    Danmaku danmaku;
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
            if(isLive&&visibleRoutes!=item().lines.size()){
                visibleRoutes=item().lines.size();
                prepareControls();
            }
            updateClock();
            if(player.isPlaying()){
                started++;
                if(started%5==0)save();
                if(isLive && !failed && started==LivePolicy.STABLE_SECONDS) {
                    library.quality(item(),line,LivePolicy.stableCost(startupMs));
                    retriedLive=false;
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
        if(!isLive){
            danmaku=new Danmaku(this);
            put(root,danmaku.view,MATCH,MATCH,Gravity.CENTER);
        }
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
    boolean hasAlternative(){
        return tried.size()<Math.min(LivePolicy.MAX_TRIES,item().lines.size());
    }
    void stopWaiting(){
        ui.removeCallbacks(timeout);
        ui.removeCallbacks(probeTask);
        ui.removeCallbacks(liveTimeout);
        if(probes!=null){probes.cancel();probes=null;}
    }
    void beginWait(){
        stopWaiting();
        if(paused)return;
        if(!isLive){ui.postDelayed(timeout,18000);return;}
        bufferingSince=SystemClock.elapsedRealtime();
        initialBuffer=player.getTotalBufferedDuration();
        samples.clear();
        ui.postDelayed(probeTask,ready?400:LivePolicy.PROBE_DELAY);
        ui.postDelayed(liveTimeout,1200);
    }
    void probeAlternatives(){
        if(!hasAlternative())return;
        probes=new LiveProbe();
        int[] costs=library.costs(item());
        HashSet<Integer> skip=new HashSet<>(tried);
        for(int k=0;k<2;k++){
            int i=LivePolicy.pickBackup(item(),costs,skip,samples);
            if(i<0)break;
            skip.add(i);
            probes.check(item().lines.get(i).episodes.get(0).url,ui,ms->{
                samples.put(i,ms);
                checkBuffer();
            });
        }
    }
    void checkBuffer(){
        ui.removeCallbacks(liveTimeout);
        if(player==null||failed||paused||player.getPlaybackState()!=Player.STATE_BUFFERING)return;
        long elapsed=SystemClock.elapsedRealtime()-bufferingSince;
        boolean verified=false;
        for(int ms:samples.values())if(ms>=0){verified=true;break;}
        boolean filling=player.getTotalBufferedDuration()>initialBuffer+300;
        int limit=policy.deadline(ready,hasAlternative(),verified,filling);
        if(elapsed>=limit){failure("连接超时");return;}
        // Other lists can append backup routes while the first channel is already playing.
        if(probes==null&&hasAlternative())probeAlternatives();
        ui.postDelayed(liveTimeout,Math.min(500,limit-elapsed));
    }
    void start(){ start(false); }
    private void start(boolean forceHls){
        attempt++;
        if(isLive&&player!=null){
            // Keep the same video surface and audio session across live switches.
            ui.removeCallbacks(tick);ui.removeCallbacks(hide);stopWaiting();
            player.removeListener(playbackEvents);
            player.stop();
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }else release();
        failed=false;ready=false;finished=false;started=0;
        policy=new LivePolicy();
        connecting=SystemClock.elapsedRealtime();
        samples.clear();
        tried.add(line);
        showActions=false;buttons.setVisibility(View.GONE);
        String uri=route().episodes.get(ep).url;
        title.setText(item().name+"   ·   "+(isLive?route().name:route().episodes.get(ep).name));
        if(help!=null) help.setText(isLive?"上下换台     左右切换线路     确认打开菜单     返回退出":"左右快进快退 10 秒     确认暂停或播放     上下选集和线路     返回退出");
        visibleRoutes=item().lines.size();
        prepareControls();
        if(isLive) library.prefs.edit().putString("lastChannel",item().key()).apply();
        state.setText("正在连接 "+route().name+"…");
        wait.setVisibility(View.VISIBLE);
        lower.setVisibility(View.VISIBLE);
        DefaultHttpDataSource.Factory data=new DefaultHttpDataSource.Factory().setUserAgent(Net.AGENT)
                .setConnectTimeoutMs(5500).setReadTimeoutMs(10000);
        DefaultMediaSourceFactory sources=new DefaultMediaSourceFactory(data);
        if(isLive)sources.setLoadErrorHandlingPolicy(new DefaultLoadErrorHandlingPolicy(){
            @Override public long getRetryDelayMsFor(LoadErrorInfo info){
                // Stop on access denials even if the playlist loaded. A segment 404 can be temporary.
                if(info.exception instanceof HttpDataSource.InvalidResponseCodeException){
                    HttpDataSource.InvalidResponseCodeException error=
                            (HttpDataSource.InvalidResponseCodeException)info.exception;
                    int code=error.responseCode;
                    if(code==401||code==403||((code==404||code==410)&&uri.equals(error.dataSpec.uri.toString())))
                        return C.TIME_UNSET;
                }
                return super.getRetryDelayMsFor(info);
            }
        });
        if(player==null){
            DefaultLoadControl buffers=new DefaultLoadControl.Builder()
                .setBufferDurationsMs(isLive?16000:15000,isLive?40000:45000,isLive?900:1200,isLive?2800:2300)
                .build();
            ExoPlayer.Builder builder=new ExoPlayer.Builder(this).setLoadControl(buffers);
            // Allow adaptive live streams to move farther from the live edge after a rebuffer.
            if(isLive)builder.setLivePlaybackSpeedControl(new DefaultLivePlaybackSpeedControl.Builder()
                    .setTargetLiveOffsetIncrementOnRebufferMs(1500).build());
            player=builder.build();
            player.setAudioAttributes(AudioAttributes.DEFAULT,true);
            video.setPlayer(player);
        }
        ExoPlayer current=player;
        if(danmaku!=null)danmaku.start();
        int session=attempt;
        String path=uri.toLowerCase(java.util.Locale.ROOT);
        boolean hls=forceHls||path.contains(".m3u8");
        playbackEvents=new Player.Listener(){
            @Override public void onPositionDiscontinuity(Player.PositionInfo before,Player.PositionInfo after,int reason){
                if(danmaku!=null)danmaku.view.invalidate();
            }
            @Override public void onPlaybackStateChanged(int playbackState){
                if(danmaku!=null)danmaku.view.invalidate();
                if(player!=current||session!=attempt||failed)return;
                stopWaiting();
                if(playbackState==Player.STATE_BUFFERING){
                    wait.setVisibility(View.VISIBLE);
                    if(ready)state.setText("缓冲中…");
                    if(isLive&&ready&&!paused){
                        started=0;
                        policy.stall(SystemClock.elapsedRealtime());
                        library.quality(item(),line,LivePolicy.STALL);
                    }
                    beginWait();
                }else if(playbackState==Player.STATE_READY){
                    if(isLive&&!ready)startupMs=SystemClock.elapsedRealtime()-connecting;
                    samples.clear();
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
                if(danmaku!=null)danmaku.view.invalidate();
                if(player!=current||session!=attempt)return;
                if(playing){
                    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    reveal();
                } else {
                    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    if(ready&&!failed)lower.setVisibility(View.VISIBLE);
                }
            }
            @Override public void onPlayerError(PlaybackException err){
                if(player!=current||session!=attempt||failed)return;
                // Some HTTP endpoints return a playlist without a .m3u8 suffix.
                // Retry once only if progressive sniffing failed, never on an access denial.
                if(isLive&&!ready&&!hls&&!path.contains(".mpd")&&
                        err.errorCode==PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED){
                    ui.post(()->{if(player==current&&session==attempt&&!failed)start(true);});
                    return;
                }
                failure(isLive?liveError(err):"此线路暂时无法播放");
            }
        };
        current.addListener(playbackEvents);
        MediaItem.Builder media=new MediaItem.Builder().setUri(uri);
        if(hls)media.setMimeType(MimeTypes.APPLICATION_M3U8);
        else if(path.contains(".mpd"))media.setMimeType(MimeTypes.APPLICATION_MPD);
        current.setMediaSource(sources.createMediaSource(media.build()));
        if(!isLive&&resume>0)current.seekTo(resume);
        current.prepare();
        current.setPlayWhenReady(!paused);
        ui.post(tick);
    }
    void prepareControls(){}
    private static String liveError(PlaybackException error){
        for(Throwable t=error;t!=null;t=t.getCause()){
            if(t instanceof HttpDataSource.InvalidResponseCodeException){
                int code=((HttpDataSource.InvalidResponseCodeException)t).responseCode;
                if(code==401||code==403)return "直播源拒绝访问（HTTP "+code+"）";
                if(code==404||code==410)return "直播地址已失效（HTTP "+code+"）";
                return "直播源响应异常（HTTP "+code+"）";
            }
            if(t instanceof javax.net.ssl.SSLException)return "无法与直播源建立安全连接";
            if(t instanceof java.net.SocketTimeoutException)return "直播源连接超时";
        }
        return "此线路暂时无法播放";
    }
    void failure(String why){
        if(failed)return;
        failed=true;stopWaiting();
        if(ready&&!isLive)resume=player.getCurrentPosition();
        if(isLive)library.quality(item(),line,LivePolicy.FAILED);
        recover(why,SystemClock.elapsedRealtime()+4000);
    }
    void recover(String why,long deadline){
        int session=attempt;
        int max=item().lines.size(),next=-1;
        if(isLive){
            if(hasAlternative())next=LivePolicy.pickBackup(item(),library.costs(item()),tried,samples);
            else if(!ready&&item().loadingLines&&tried.size()<LivePolicy.MAX_TRIES
                    &&SystemClock.elapsedRealtime()<deadline){
                // A fast playlist can contain a dead link while another playlist is still arriving.
                state.setText("正在等待备用线路…");
                ExoPlayer previous=player;
                ui.postDelayed(()->{if(player==previous&&session==attempt)recover(why,deadline);},200);
                return;
            }else if(ready&&!retriedLive){
                // Re-open the live edge once when a working stream drops and no backup remains.
                retriedLive=true;next=line;
            }
        }else{
            for(int n=1;n<max && tried.size()<6;n++){
                int i=(line+n)%max;
                if(!tried.contains(i)&&ep<item().lines.get(i).episodes.size()){next=i;break;}
            }
        }
        if(next>=0){
            int target=next;
            ExoPlayer previous=player;
            ui.post(()->{if(player==previous&&session==attempt){line=target;start();}});
            return;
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
        if(failed||finished){resume=0;paused=false;retriedLive=false;tried.clear();start();return;}
        paused=player.getPlayWhenReady();
        if(paused){stopWaiting();player.pause();}
        else {
            player.play();
            if(player.getPlaybackState()==Player.STATE_BUFFERING)beginWait();
        }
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
        if(danmaku!=null)action(buttons,"弹幕",danmaku::open);
        action(buttons,library.favorite(item())?"取消收藏":"收藏",()->{
            notifyUser(library.toggle(item())?"已收藏":"已取消收藏");menu(false);
        });
        action(buttons,"返回",this::finish);
        first.requestFocus();
    }
    void channel(int i){
        index=(i+items.size())%items.size();
        line=library.best(item());ep=0;resume=0;paused=false;
        retriedLive=false;tried.clear();start();
    }
    void episode(int i){
        save();ep=i;resume=0;paused=false;
        retriedLive=false;tried.clear();start();
    }
    void switchLine(int i){
        int next=(i+item().lines.size())%item().lines.size();
        if(ep>=item().lines.get(next).episodes.size()){notifyUser("这条线路没有当前集数");return;}
        if(!isLive&&player!=null&&ready&&!failed)resume=player.getCurrentPosition();
        line=next;paused=false;retriedLive=false;tried.clear();start();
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
        if(danmaku!=null)danmaku.stop();
        ui.removeCallbacks(tick);ui.removeCallbacks(hide);stopWaiting();
        if(player!=null){
            ExoPlayer old=player;player=null;
            old.removeListener(playbackEvents);
            playbackEvents=null;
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
