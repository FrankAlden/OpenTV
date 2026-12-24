package io.github.frankalden.opentv;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.View;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Time-indexed scrolling text. No timer or independent animation clock to drift during seeks. */
final class DanmakuView extends View {
    static final class Cue {
        final long ms;
        final String text;
        final int color;
        Cue(long ms, String text, int rgb) {
            this.ms=ms;
            this.text=text;
            color=0xff000000 | rgb;
        }
    }
    private static final class Placement {
        final Cue cue;
        final int lane;
        Placement(Cue cue,int lane) { this.cue=cue; this.lane=lane; }
    }
    private final WatchActivity host;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Placement> placed=new ArrayList<>();
    private List<Cue> cues=Collections.emptyList();
    private float velocity, step;
    private long duration;
    int offset;

    DanmakuView(WatchActivity host) {
        super(host);
        this.host=host;
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setStrokeJoin(Paint.Join.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    void setCues(List<Cue> cues) {
        this.cues=cues;
        layoutCues();
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {layoutCues();}
    void layoutCues() {
        placed.clear();
        if(getWidth()>0 && getHeight()>0 && !cues.isEmpty()) {
            float size=host.dp(host.touch()?17:22);
            paint.setTextSize(size);
            paint.setStrokeWidth(Math.max(2,size*.13f));
            step=size*1.42f;
            int lanes=Math.max(1,Math.min(8,(int)(getHeight()*.45f/step)));
            float[] free=new float[lanes];
            velocity=getWidth()/7500f;
            duration=0;
            for(Cue cue:cues){
                int lane=0;
                for(int i=1;i<lanes;i++)if(free[i]<free[lane])lane=i;
                if(free[lane]>cue.ms)continue;
                float width=paint.measureText(cue.text);
                placed.add(new Placement(cue,lane));
                free[lane]=cue.ms+(width+size*1.5f)/velocity;
                duration=Math.max(duration,(long)((getWidth()+width)/velocity)+1);
            }
        }
        invalidate();
    }
    @Override protected void onDraw(Canvas canvas) {
        if(host.player==null || placed.isEmpty() || !host.ready || host.failed || host.finished)return;
        drawAt(canvas,host.player.getCurrentPosition()-offset);
        if(host.player.isPlaying())postInvalidateDelayed(30);
    }
    void drawAt(Canvas canvas,long time) {
        int lo=0,hi=placed.size();
        while(lo<hi){
            int mid=(lo+hi)>>>1;
            if(placed.get(mid).cue.ms<time-duration)lo=mid+1;
            else hi=mid;
        }
        for(int i=lo;i<placed.size();i++){
            Placement p=placed.get(i);
            long age=time-p.cue.ms;
            if(age<0)break;
            float x=getWidth()-age*velocity,y=step*(1.1f+p.lane);
            paint.setColor(0xd9000000);
            paint.setStyle(Paint.Style.STROKE);
            canvas.drawText(p.cue.text,x,y,paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(p.cue.color);
            canvas.drawText(p.cue.text,x,y,paint);
        }
    }
}
