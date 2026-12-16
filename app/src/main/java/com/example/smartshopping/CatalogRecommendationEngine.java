package com.example.smartshopping;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Builds actionable, budget-bounded cart suggestions from the actual built-in product catalog.
 *  The price provenance is always carried along. It never fabricates SKUs or calls checkout.
 */
public final class CatalogRecommendationEngine {
    public static final class Result {
        public final NaturalShoppingIntent intent;
        public final List<CatalogRecommendationPolicy.Decision> selected;
        public final int available, total, catalogSize, eligible;
        public final boolean usedVirtual;
        public final String priceDay;
        Result(NaturalShoppingIntent i,List<CatalogRecommendationPolicy.Decision> rows,int available,
               int total,int catalogSize,int eligible,boolean virtual,String day){
            intent=i;selected=rows;this.available=available;this.total=total;
            this.catalogSize=catalogSize;this.eligible=eligible;usedVirtual=virtual;priceDay=day;
        }
    }
    private CatalogRecommendationEngine(){}
    public static Result build(Context context,NaturalShoppingIntent intent){
        SharedPreferences prefs=context.getSharedPreferences(ShoppingAgentEngine.PREFS,Context.MODE_PRIVATE);
        long totalCart=SmartCart.total(prefs);
        int monthRemaining=Math.max(0,prefs.getInt("budget",100000)-monthSpent(prefs));
        int requestBudget=intent.maximumSpend>0?Math.min(monthRemaining,intent.maximumSpend):monthRemaining;
        int cap=(int)Math.max(0,Math.min(Integer.MAX_VALUE,(long)requestBudget-totalCart));
        Set<String> alreadyInCart=new HashSet<>();
        JSONArray old=SmartCart.list(prefs);
        for(int i=0;i<old.length();i++){JSONObject o=old.optJSONObject(i);if(o!=null)alreadyInCart.add(o.optString("name"));}
        Map<String,DemoPriceStore.Product> virtualPrices=new HashMap<>();
        if(EmbeddedDemoManager.enabled(context))try(DemoPriceStore demo=new DemoPriceStore(context)){
            for(DemoPriceStore.Product row:demo.products(false)){
                if(!row.id.startsWith("category:") && row.simulated>0)virtualPrices.put(row.name,row);
            }
        }catch(Exception ignored){}
        ArrayList<CatalogRecommendationPolicy.Offer> all=new ArrayList<>();
        String latest="";
        try(ConsumerPriceStore store=new ConsumerPriceStore(context)){
            for(ConsumerPriceStore.CatalogQuote row:store.latestCatalog(1000)){
                latest=row.day;
                if(alreadyInCart.contains(row.name))continue;
                DemoPriceStore.Product demo=virtualPrices.get(row.name);
                int price=demo!=null?demo.simulated:row.price;
                String source=demo!=null?"가상 가격":"공공 조사 가격";
                String day=demo!=null?"가상 가격 · 원본 "+row.day:row.day;
                all.add(new CatalogRecommendationPolicy.Offer(row.id,row.name,price,day,source,-1));
            }
        }catch(Exception e){throw new IllegalStateException("상품 가격 DB를 읽지 못했습니다.",e);}
        // Avoid repeated parsing of the full order history for hundreds of catalog rows.
        ReorderPredictor base=null;
        try{base=new ReorderPredictor(context);}catch(Exception ignored){}
        PersonalizationManager.Snapshot snapshot=PersonalizationManager.getSnapshot(prefs);
        List<CatalogRecommendationPolicy.Offer> considered=new ArrayList<>();
        for(CatalogRecommendationPolicy.Offer offer:all){
            if(offer.price<=0||offer.price>cap)continue;
            if(!"all".equals(intent.category)&&!CatalogRecommendationPolicy.category(offer.productId).equals(intent.category))continue;
            if(CatalogRecommendationPolicy.alcohol(offer.productId))continue;
            double p=-1;
            if(base!=null && ShoppingOrderHistory.completedStats(prefs,offer.name).canPredict()){
                try{p=PersonalizationManager.predict(base,prefs,offer.name,snapshot).adjusted;}
                catch(Exception ignored){}
            }
            considered.add(new CatalogRecommendationPolicy.Offer(offer.productId,offer.name,
                offer.price,offer.day,offer.source,p));
        }
        List<CatalogRecommendationPolicy.Decision> chosen=CatalogRecommendationPolicy.choose(
            considered,intent.category,intent.keyword,cap,intent.maximumItems);
        int sum=0;boolean usedVirtual=false;
        for(CatalogRecommendationPolicy.Decision d:chosen){sum+=d.offer.price;
            if(d.offer.source.contains("가상"))usedVirtual=true;
        }
        return new Result(intent,chosen,cap,sum,all.size(),considered.size(),usedVirtual,latest);
    }
    private static int monthSpent(SharedPreferences prefs){
        String month=LocalDate.now().toString().substring(0,7);
        JSONArray purchases=ShoppingAgentEngine.parseArray(prefs.getString("purchases","[]"));
        long n=0;
        for(int i=0;i<purchases.length();i++){
            JSONObject row=purchases.optJSONObject(i);
            if(row!=null&&row.optString("date","").startsWith(month))n+=Math.max(0,row.optInt("price"));
        }
        return (int)Math.min(Integer.MAX_VALUE,n);
    }
}
