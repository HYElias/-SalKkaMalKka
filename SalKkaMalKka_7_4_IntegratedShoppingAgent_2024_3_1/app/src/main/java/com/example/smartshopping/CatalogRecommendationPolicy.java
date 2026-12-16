package com.example.smartshopping;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Deterministic budget optimizer: no model-generated prices; no negative budget. */
public final class CatalogRecommendationPolicy {
    public static final class Offer {
        public final int productId, price;
        public final String name, day, source;
        public final double probability;
        public Offer(int id,String name,int price,String day,String source,double p){
            this.productId=id;this.name=name;this.price=price;this.day=day;this.source=source;this.probability=p;
        }
    }
    public static final class Decision {
        public final Offer offer;public final String reason;
        public Decision(Offer offer,String reason){this.offer=offer;this.reason=reason;}
    }
    /** Fixed snapshot's product ids: groceries 1-383 and 527+, household 384-526. */
    public static String category(int id){return (id>=1&&id<=383)||(id>=527&&id<=592)?"food":"household";}
    public static boolean alcohol(int id){return (id>=268&&id<=276)||(id>=288&&id<=290);}
    public static int foodGroup(int id){
        if(id<=29)return 1;if(id<=39)return 2;if(id<=70)return 3;
        if(id<=106)return 4;if(id<=155)return 5;if(id<=264)return 6;
        if(id<=326)return 7;if(id<=383)return 8;
        if(id<=541)return 9;if(id<=551)return 10;
        if(id<=572)return 11;if(id<=582)return 12;return 13;
    }
    /** Diversifies grocery recommendations. A known personal reorder score gets priority. */
    public static List<Decision> choose(List<Offer> offers,String category,String keyword,int budget,int maxItems){
        List<Offer> pool=new ArrayList<>();String key=keyword==null?"":keyword.replace(" ","").trim();
        for(Offer o:offers){
            if(o.price<=0||o.price>budget||o.name==null||alcohol(o.productId))continue;
            if(!"all".equals(category)&&!category(o.productId).equals(category))continue;
            if(!key.isEmpty()&&!o.name.replace(" ","").contains(key)){
                // Natural-language aliases for common product names.
                if(!(key.equals("생수")&&o.name.contains("삼다수"))&&
                   !(key.equals("계란")&&o.name.contains("달걀"))&&
                   !(key.equals("즉석밥")&&(o.name.contains("햇반")||o.name.contains("오뚜기밥"))))continue;
            }
            pool.add(o);
        }
        pool.sort(Comparator.comparingDouble((Offer o)->o.probability>=0?o.probability:0.35).reversed()
            .thenComparingInt(o->o.price).thenComparing(o->o.name));
        List<Decision> selected=new ArrayList<>();Set<Integer> groups=new HashSet<>();
        Set<String> names=new HashSet<>();long remaining=Math.max(0,budget);
        int n=Math.max(1,Math.min(maxItems,8));
        // First prioritize products that have genuine personal order-history evidence.
        for(Offer o:pool){
            if(selected.size()>=n)break;
            if(o.probability<0.50)continue;
            int group=groupOf(o);
            if(groups.contains(group)||o.price>remaining)continue;
            selected.add(new Decision(o,"구매 이력 기반 재구매 예측과 예산을 함께 고려했어요."));
            remaining-=o.price;groups.add(group);names.add(o.name);
        }
        if(key.isEmpty()){
            // When shopping history is missing, use an explainable staple shortlist rather than
            // filling the cart with the cheapest 100-g items or claiming it is ML personalization.
            String[] staples=category.equals("household")?
                new String[]{"치약","화장지","세제","칫솔","주방세제","샴푸","세탁"}:
                new String[]{"햇반(210g)","진라면 순한맛(5개입)","삼다수(2L)","계란(10개)","양파(","우유(1L)","고등어(","두부"};
            for(String word:staples){
                if(selected.size()>=n)break;
                Offer best=null;
                for(Offer o:pool){
                    if(!o.name.contains(word)||names.contains(o.name)||o.price>remaining)continue;
                    if(groups.contains(groupOf(o)))continue;
                    if(best==null||o.price<best.price)best=o;
                }
                if(best!=null){
                    selected.add(new Decision(best,best.probability>=0?
                        "재구매 확률과 가격을 고려했어요.":"구매 이력이 부족해 기본 생필품과 가격을 기준으로 골랐어요."));
                    names.add(best.name);groups.add(groupOf(best));remaining-=best.price;
                }
            }
        }
        // Fill any remaining spaces without duplicates, without exceeding budget.
        for(int pass=0;pass<2;pass++)for(Offer o:pool){
            if(selected.size()>=n)break;
            if(names.contains(o.name)||o.price>remaining)continue;
            int g=groupOf(o);
            if(pass==0&&groups.contains(g))continue;
            selected.add(new Decision(o,o.probability>=0?"재구매 예측과 예산을 함께 고려했어요.":
                "구매 이력이 부족해 카테고리·가격 기준으로 선정했어요."));
            remaining-=o.price;groups.add(g);names.add(o.name);
        }
        return Collections.unmodifiableList(selected);
    }
    private static int groupOf(Offer o){return category(o.productId).equals("household")?
        100+o.productId/8:foodGroup(o.productId);}
    private CatalogRecommendationPolicy(){}
}
