package com.example.smartshopping;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Offline fuzzy candidate search; never silently treats differently sized products as identical. */
public final class ProductNameMatcher {
    private static String normalize(String s){
        return s==null?"":s.toLowerCase(Locale.KOREA).replaceAll("[^\\p{IsAlphabetic}\\p{IsDigit}]","");
    }
    public static List<String> suggest(Iterable<String> candidates,String query,int limit){
        String q=normalize(query);if(q.isEmpty())return Collections.emptyList();
        Set<String> distinct=new LinkedHashSet<>();for(String s:candidates)if(s!=null&&!s.trim().isEmpty())distinct.add(s);
        List<String> found=new ArrayList<>();
        for(String x:distinct){String n=normalize(x);if(n.contains(q)||q.contains(n))found.add(x);}
        found.sort(Comparator.comparingInt((String x)->Math.abs(normalize(x).length()-q.length())).thenComparing(x->x));
        return new ArrayList<>(found.subList(0,Math.min(Math.max(0,limit),found.size())));
    }
    private ProductNameMatcher(){}
}
