package io.github.frankalden.opentv;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class LivePolicyTest {
    @Test public void slowStartWithAndWithoutBackups(){
        LivePolicy p=new LivePolicy();
        assertEquals(2400,p.deadline(false,true,true,false));
        assertEquals(4600,p.deadline(false,true,false,false));
        assertEquals(6500,p.deadline(false,true,true,true));
        assertEquals(8500,p.deadline(false,false,false,false));
        assertEquals(6500,p.deadline(true,false,false,false));
    }
    @Test public void recurringStallsExpire(){
        LivePolicy p=new LivePolicy();
        p.stall(100);
        assertEquals(1800,p.deadline(true,true,true,false));
        p.stall(2000);
        assertEquals(1200,p.deadline(true,true,true,false));
        assertEquals(2400,p.deadline(true,true,false,false));
        p.stall(60000);
        assertEquals(1800,p.deadline(true,true,true,false));
    }
    @Test public void ageOutBadAndStaleScores(){
        assertTrue(LivePolicy.cost(LivePolicy.FAILED,60000)>LivePolicy.UNKNOWN);
        assertEquals(LivePolicy.UNKNOWN,LivePolicy.cost(LivePolicy.FAILED,600000));
        assertEquals(LivePolicy.UNKNOWN,LivePolicy.cost(500,86400000));
        assertEquals(LivePolicy.UNKNOWN,LivePolicy.cost(500,-10));
        assertTrue(LivePolicy.stableCost(8000)<LivePolicy.UNKNOWN);
    }
    @Test public void rankStableFastLinesAndSkipAttempts(){
        int[] costs={LivePolicy.FAILED,1200,700,LivePolicy.UNKNOWN};
        Set<Integer> tried=new HashSet<>();
        Map<Integer,Integer> samples=new HashMap<>();
        assertEquals(2,LivePolicy.pick(costs,tried,samples));
        tried.add(2);
        assertEquals(1,LivePolicy.pick(costs,tried,samples));
        samples.put(1,-1);
        samples.put(3,100);
        assertEquals(3,LivePolicy.pick(costs,tried,samples));
        tried.addAll(Arrays.asList(0,1,3));
        assertEquals(-1,LivePolicy.pick(costs,tried,samples));
    }
    @Test public void mergingLateChannelsKeepsFirstRouteAndSelection(){
        LinkedHashMap<String,Catalog.Item> all=new LinkedHashMap<>(),late=new LinkedHashMap<>();
        Catalog.addChannels(all,"A,https://example.org/a","早");
        Catalog.Item original=all.get("A");
        Catalog.addChannels(late,"B,https://example.org/b\nA,https://example.org/a#https://example.org/alt","晚");
        Catalog.mergeChannels(all,late,"晚");
        assertSame(original,all.values().iterator().next());
        assertEquals(2,all.size());
        assertEquals(2,original.lines.size());
        assertEquals("晚 · 2",original.lines.get(1).name);
    }
}
