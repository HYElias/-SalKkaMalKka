package com.example.smartshopping;
import java.util.*;
public class ShoppingIntentAndRecommendationTest {
    static int checks=0;
    static void check(boolean okay,String why){checks++;if(!okay)throw new AssertionError(why);}
    public static void main(String[] args){
        NaturalShoppingIntent p=NaturalShoppingIntent.parse("2만 원 이내 식품류 추천해 줘");
        check(p.maximumSpend==20000,"20k parse");
        check(p.category.equals("food"),"food parse");
        check(p.keyword.isEmpty(),"broad intent not a product search");
        check(NaturalShoppingIntent.shoppingPlanRequest("2만원 이내 식품류 추천해 줘"),"plan detection");
        check(!NaturalShoppingIntent.shoppingPlanRequest("햇반 담아줘"),"specific add is not plan");
        check(NaturalShoppingIntent.parse("30,000원 이내 생활용품 추천").maximumSpend==30000,"comma price");
        check(NaturalShoppingIntent.parse("3만원 이내 생수 추천").keyword.equals("생수"),"keyword parse");
        check(NaturalShoppingIntent.parse("라면 3개만 추천").maximumItems==3,"count parse");
        check(NaturalShoppingIntent.parse("10만원 예산").maximumSpend==100000,"ten man");
        check(NaturalShoppingIntent.parse("2만 원 이내 식품 추천").withExplicit(20000,"household","식품").category.equals("food"),"llm override should not contradict user");
        check(NaturalShoppingIntent.parse("식품 추천").withExplicit(0,"food","식품").keyword.equals(""),"invented broad keyword ignored");
        check(CatalogRecommendationPolicy.category(383).equals("food"),"last grocery");
        check(CatalogRecommendationPolicy.category(384).equals("household"),"first household");
        check(CatalogRecommendationPolicy.category(527).equals("food"),"fresh produce");
        check(CatalogRecommendationPolicy.alcohol(271),"alcohol excluded");
        List<CatalogRecommendationPolicy.Offer> rows=Arrays.asList(
            new CatalogRecommendationPolicy.Offer(86,"햇반(210g)",1500,"2026-10-23","공공 조사 가격",0.83),
            new CatalogRecommendationPolicy.Offer(38,"진라면 순한맛(5개입)",3190,"2026-10-23","공공 조사 가격",-1),
            new CatalogRecommendationPolicy.Offer(284,"삼다수(500ml)",900,"2026-10-23","공공 조사 가격",-1),
            new CatalogRecommendationPolicy.Offer(519,"화장지(30롤)",16900,"2026-10-23","공공 조사 가격",-1),
            new CatalogRecommendationPolicy.Offer(271,"맥주",1100,"2026-10-23","공공 조사 가격",-1),
            new CatalogRecommendationPolicy.Offer(573,"계란(10개)",4000,"2026-10-23","공공 조사 가격",-1),
            new CatalogRecommendationPolicy.Offer(37,"진라면 매운맛",2500,"2026-10-23","가상 가격",-1)
        );
        var result=CatalogRecommendationPolicy.choose(rows,"food","",10000,5);
        check(result.size()>0,"nonempty without training data");
        int total=0;Set<String> names=new HashSet<>();
        for(var x:result){total+=x.offer.price;check(!x.offer.name.equals("화장지(30롤)"),"category filter");
            check(!x.offer.name.equals("맥주"),"excluded alcohol");check(names.add(x.offer.name),"no duplicates");}
        check(total<=10000,"budget under cap");
        check(CatalogRecommendationPolicy.choose(rows,"food","라면",20000,5).stream().allMatch(x->x.offer.name.contains("라면")),"keyword");
        check(CatalogRecommendationPolicy.choose(rows,"food","",0,5).size()==0,"zero budget");
        check(CatalogRecommendationPolicy.choose(rows,"household","",20000,5).size()==1,"household filter");
        System.out.println("PASS: "+checks+" checks");
    }
}
