package io.github.frankalden.opentv;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Year selector for a VOD source. Never use update times, titles or a missing year as release dates. */
final class BrowseYears {
    private static final Pattern FIELD=Pattern.compile("^([12][0-9]{3})(?:年)?$");
    private final Set<String> observed=new TreeSet<>(Collections.reverseOrder());

    static String normalize(String metadata){
        if(metadata==null)return "";
        Matcher m=FIELD.matcher(metadata.trim());
        return m.matches()?m.group(1):"";
    }
    void observe(List<Catalog.Item> items){
        for(Catalog.Item item:items)if(!item.year.isEmpty())observed.add(item.year);
    }
    void clear(){observed.clear();}
    List<String> choices(String selected){
        Set<String> sorted=new TreeSet<>(Collections.reverseOrder());
        sorted.addAll(observed);
        String keep=normalize(selected);
        if(!keep.isEmpty())sorted.add(keep);
        // Source APIs need not advertise all years. Offer historical years even before a page exposes them.
        for(int y=Calendar.getInstance().get(Calendar.YEAR);y>=1888;y--)sorted.add(Integer.toString(y));
        List<String> values=new ArrayList<>(sorted.size()+1);
        values.add("全部年份");values.addAll(sorted);return values;
    }
    static List<Catalog.Item> filter(List<Catalog.Item> items,String year){
        if(year==null||year.isEmpty())return items;
        List<Catalog.Item> result=new ArrayList<>();
        for(Catalog.Item item:items)if(year.equals(item.year))result.add(item);
        return result;
    }
}
