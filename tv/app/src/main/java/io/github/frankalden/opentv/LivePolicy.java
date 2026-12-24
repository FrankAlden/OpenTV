package io.github.frankalden.opentv;

import java.util.Map;
import java.util.Set;

/** Times in milliseconds. Playback decisions use monotonic time, persisted scores use wall time. */
final class LivePolicy {
    static final int STABLE_SECONDS=20, MAX_TRIES=6, PROBE_DELAY=700;
    static final long STALL_WINDOW=45000;
    static final int UNKNOWN=4500, STALL=9000, FAILED=16000;
    private long lastStall=-1;
    boolean recurring;

    void stall(long now){
        recurring=lastStall>=0 && now-lastStall<STALL_WINDOW;
        lastStall=now;
    }

    // A slow backup is only a hint. Give a stream already filling its buffer more time.
    int deadline(boolean started,boolean alternative,boolean verified,boolean filling){
        if(!alternative)return started?6500:8500;
        if(filling)return 6500;
        if(started && recurring)return verified?1200:2400;
        if(verified)return started?1800:2400;
        return started?5000:4600;
    }

    static int stableCost(long startup){
        return (int)Math.min(4000,Math.max(1,startup));
    }

    static int cost(int previous,long age){
        if(age<0 || age>=24*3600000L || previous<1)return UNKNOWN;
        if(previous>=STALL){
            if(age>=600000)return UNKNOWN;
            return previous-(int)((previous-UNKNOWN)*age/600000);
        }
        return previous;
    }

    static int pick(int[] costs,Set<Integer> excluded,Map<Integer,Integer> samples){
        int best=-1,score=Integer.MAX_VALUE;
        for(int i=0;i<costs.length;i++){
            if(excluded.contains(i))continue;
            int value=costs[i];
            Integer sample=samples.get(i);
            // A successful media sample beats an untested line, but does not erase recent errors.
            if(sample!=null)value=sample<0?value+6000:value/4+sample;
            if(value<score){score=value;best=i;}
        }
        return best;
    }

    // Several addresses can be mirrors of one unresponsive server. Spread the first
    // attempts across hosts, but keep a measured, stable route ahead of unknown ones.
    static int pickBackup(Catalog.Item item,int[] costs,Set<Integer> excluded,Map<Integer,Integer> samples){
        Set<String> used=new java.util.HashSet<>();
        for(int i:excluded)used.add(host(item,i));
        int[] adjusted=costs.clone();
        for(int i=0;i<adjusted.length;i++){
            if(!excluded.contains(i)&&costs[i]>=UNKNOWN-1&&used.contains(host(item,i)))adjusted[i]+=800;
        }
        return pick(adjusted,excluded,samples);
    }
    private static String host(Catalog.Item item,int i){
        return java.net.URI.create(item.lines.get(i).episodes.get(0).url).getHost().toLowerCase(java.util.Locale.ROOT);
    }
}
