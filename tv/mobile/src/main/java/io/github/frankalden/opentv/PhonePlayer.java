package io.github.frankalden.opentv;

import android.annotation.SuppressLint;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;

@SuppressLint("UnsafeOptInUsageError")
public final class PhonePlayer extends WatchActivity {
    final PhoneUi p=new PhoneUi(this);
    SeekBar seek;
    ImageButton playPause;
    boolean dragging;
    @Override boolean touch(){return true;}

    @SuppressLint("ClickableViewAccessibility")
    @Override void controls(FrameLayout root){
        View touch=new View(this);
        touch.setContentDescription("显示或隐藏播放控件");
        touch.setOnClickListener(v->toggleChrome());
        GestureDetector gestures=new GestureDetector(this,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent event){return true;}
            @Override public boolean onSingleTapConfirmed(MotionEvent event){return touch.performClick();}
            @Override public boolean onDoubleTap(MotionEvent event){
                float fraction=event.getX()/Math.max(1,touch.getWidth());
                if(fraction<.34f)step(-1);
                else if(fraction>.66f)step(1);
                else toggle();
                return true;
            }
        });
        touch.setOnTouchListener((v,event)->gestures.onTouchEvent(event));
        put(root,touch,MATCH,MATCH,Gravity.CENTER);
        lower=col();
        lower.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xdd030911,0x16030911,0x20030911,0xe8030911}));
        inset(lower,18,6);
        LinearLayout top=row();
        add(top,p.icon("退出播放",R.drawable.ic_back,this::finish),48,48);
        title=p.label("",16);add(top,title,0,48,1);
        clock=text("",13,MINT,true);add(top,clock,WRAP,48);
        add(lower,top,MATCH,48);
        add(lower,new Space(this),1,0,1);
        if(!isLive){
            seek=new SeekBar(this);
            progress=seek;seek.setMax(1000);
            seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                @Override public void onStartTrackingTouch(SeekBar s){dragging=true;ui.removeCallbacks(hide);}
                @Override public void onProgressChanged(SeekBar s,int value,boolean user){
                    if(user&&player!=null&&player.getDuration()>0)
                        clock.setText(time(player.getDuration()*value/1000)+" / "+time(player.getDuration()));
                }
                @Override public void onStopTrackingTouch(SeekBar s){
                    dragging=false;
                    if(player!=null&&player.getDuration()>0){
                        long duration=player.getDuration();
                        player.seekTo(Math.min(duration-1,duration*s.getProgress()/1000));
                    }
                    reveal();
                }
            });
            add(lower,seek,MATCH,44);
        }
        LinearLayout bottom=row();
        playPause=p.icon("暂停",R.drawable.ic_pause,this::toggle);
        add(bottom,playPause,48,48);
        if(isLive){
            add(bottom,p.icon("上一台",R.drawable.ic_prev,()->step(-1)),48,48);
            add(bottom,p.icon("下一台",R.drawable.ic_next,()->step(1)),48,48);
        } else {
            add(bottom,p.button("−10s",false,()->step(-1)),64,48);gap(bottom,6);
            add(bottom,p.button("+10s",false,()->step(1)),64,48);
        }
        gap(bottom,8);
        HorizontalScrollView scroll=new HorizontalScrollView(this);
        scroll.setFillViewport(true);scroll.setHorizontalScrollBarEnabled(false);
        buttons=row();buttons.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        scroll.addView(buttons);add(bottom,scroll,0,48,1);
        add(lower,bottom,MATCH,48);
        put(root,lower,MATCH,MATCH,Gravity.CENTER);
    }
    void step(int dir){
        if(player==null)return;
        if(isLive){channel(index+dir);return;}
        if(failed||finished)return;
        long target=Math.max(0,player.getCurrentPosition()+dir*10000L);
        if(player.getDuration()>0)target=Math.min(target,player.getDuration()-1);
        player.seekTo(target);updateClock();reveal();
    }
    void toggleChrome(){
        if(lower.getVisibility()!=View.VISIBLE||failed||finished)reveal();
        else lower.setVisibility(View.INVISIBLE);
    }
    void option(String name,Runnable tap){
        if(buttons.getChildCount()>0)gap(buttons,8);
        add(buttons,p.button(name,false,()->{reveal();tap.run();}),WRAP,48);
    }
    @Override void prepareControls(){
        dragging=false;
        if(seek!=null)seek.setProgress(0);
        clock.setText("");
        buttons.removeAllViews();buttons.setVisibility(View.VISIBLE);
        if(danmaku!=null)option("弹幕",danmaku::open);
        if(isLive)option("选台",()->{
            List<String> labels=new ArrayList<>();
            for(Catalog.Item channel:items)labels.add(channel.name);
            choose("选择频道",labels,index,this::channel);
        });
        else if(route().episodes.size()>1){
            option("选集",()->choose("选择剧集",route().episodes,ep,this::episode));
            if(ep+1<route().episodes.size())option("下一集",()->episode(ep+1));
        }
        if(item().lines.size()>1)option("线路",()->choose("选择线路",item().lines,line,this::switchLine));
        option(library.favorite(item())?"已收藏":"收藏",()->{
            notifyUser(library.toggle(item())?"已收藏":"已取消收藏");
            prepareControls();updateClock();
        });
        syncIcon();
    }
    void syncIcon(){
        boolean play=paused||finished||failed;
        playPause.setContentDescription(failed?"重试":finished?"重播":paused?"播放":"暂停");
        playPause.setImageResource(play?R.drawable.ic_play:R.drawable.ic_pause);
    }
    @Override void updateClock(){if(!dragging)super.updateClock();}
    @Override void reveal(){super.reveal();syncIcon();if(dragging)ui.removeCallbacks(hide);}
    @Override void menu(boolean show){if(show)reveal();else lower.setVisibility(View.INVISIBLE);}
    @Override public void onBackPressed(){finish();}
}
