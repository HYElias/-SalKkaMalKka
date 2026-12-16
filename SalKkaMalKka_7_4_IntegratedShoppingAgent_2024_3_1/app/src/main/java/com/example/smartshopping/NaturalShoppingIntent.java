package com.example.smartshopping;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Converts user-stated constraints into a bounded plan. This does not depend on Gemini. */
public final class NaturalShoppingIntent {
    private static final Pattern MONEY=Pattern.compile("([0-9][0-9,]*)\\s*(만원|만\\s*원|천원|천\\s*원|원)");
    public final int maximumSpend; // 0 if no explicit price cap
    public final String category;  // food, household, all
    public final String keyword;
    public final int maximumItems;
    private NaturalShoppingIntent(int maximumSpend,String category,String keyword,int count){
        this.maximumSpend=maximumSpend;this.category=category;this.keyword=keyword;this.maximumItems=count;
    }
    public static NaturalShoppingIntent parse(String message){
        String s=message==null?"":message;
        Matcher m=MONEY.matcher(s);int cap=0;
        if(m.find()){
            try{
                long n=Long.parseLong(m.group(1).replace(",",""));
                String u=m.group(2).replace(" ","");
                long v=n*(u.startsWith("만")?10000L:u.startsWith("천")?1000L:1L);
                if(v>0&&v<=10_000_000L)cap=(int)v;
            }catch(Exception ignored){}
        }
        String category="all";
        if(containsAny(s,"식품","식료품","식재료","먹을","음식","간식","식사","식품류","음료","라면","우유","즉석밥"))category="food";
        else if(containsAny(s,"생활용품","생필품","청소용품","세제","화장지","샴푸","치약"))category="household";
        String keyword="";
        String[] keywords={"진라면","신라면","햇반","라면","삼다수","생수","우유","계란","달걀","쌀","과자","참치","세제","화장지","샴푸","치약"};
        for(String k:keywords)if(s.contains(k)){keyword=k;break;}
        int count=5;
        Matcher c=Pattern.compile("([1-9][0-9]?)\\s*(개|종)\\s*(만|이내|추천|담|골라)").matcher(s);
        if(c.find())try{count=Math.min(8,Integer.parseInt(c.group(1)));}catch(Exception ignored){}
        return new NaturalShoppingIntent(cap,category,keyword,count);
    }
    public NaturalShoppingIntent withExplicit(int cap,String cat,String query){
        int chosen=maximumSpend>0?maximumSpend:Math.max(0,Math.min(10_000_000,cap));
        String c=category;
        if(c.equals("all") && ("food".equals(cat)||"household".equals(cat)))c=cat;
        String k=keyword; // User-derived search words only; never trust an invented LLM search term.
        if(k.length()>35)k="";
        return new NaturalShoppingIntent(chosen,c,k,maximumItems);
    }
    public static boolean shoppingPlanRequest(String s){
        return s!=null && containsAny(s,"추천","골라","계획","뭐 살","장보기","쇼핑 목록","구성","담아줘") &&
            (containsAny(s,"원","예산","식품","식료품","생활용품","생필품","추천","골라","쇼핑"));
    }
    private static boolean containsAny(String s,String... needles){for(String n:needles)if(s.contains(n))return true;return false;}
    public String description(){return (category.equals("food")?"식품":category.equals("household")?"생활용품":"전체 상품")+
        (maximumSpend>0?" · 요청 상한 "+String.format(Locale.KOREA,"%,d원",maximumSpend):" · 현재 예산 적용")+
        (keyword.isEmpty()?"":" · 검색: "+keyword);}
}
