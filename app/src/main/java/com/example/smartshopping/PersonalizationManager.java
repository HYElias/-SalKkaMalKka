package com.example.smartshopping;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Replays confirmed-complete orders in temporal order to perform on-device online SGD.
 * Each supervised example predicts order N using only orders < N; no label leakage.
 * Rebuilding from the immutable purchase history also handles undo deterministically.
 * Unmarked, partial and legacy orders are NEVER interpreted as negative labels.
 */
public final class PersonalizationManager {
    public static final String ENABLED_KEY="personal_learning_enabled_v5";
    private static final String CACHE_KEY="personal_model_cache_v5";
    private static final String RESET_AFTER_KEY="personal_reset_after_order_v5";
    private static final int MAX_COMPLETED_ORDERS=1500;
    private static final int MAX_TRACKED_PRODUCTS=250;
    private static final int MAX_TRAINING_EXAMPLES=30000;

    public static final class Snapshot {
        public final int completeOrders, examples;
        public final double influence, baselineLoss, adaptiveLoss, bias;
        public final boolean enabled;
        public final long updatedAt;
        public final double[] delta;
        private Snapshot(int orders,int n,double influence,double baseLoss,double personalLoss,
                         double bias,double[] delta,boolean enabled,long updatedAt) {
            this.completeOrders=orders;this.examples=n;this.influence=influence;
            this.baselineLoss=baseLoss;this.adaptiveLoss=personalLoss;this.bias=bias;
            this.delta=delta.clone();this.enabled=enabled;this.updatedAt=updatedAt;
        }
    }
    public static final class Prediction {
        public final double base, adjusted;
        public final boolean personalized;
        private Prediction(double base,double adjusted,boolean personalized) {
            this.base=base;this.adjusted=adjusted;this.personalized=personalized;
        }
    }
    public static boolean enabled(SharedPreferences prefs) {
        return prefs.getBoolean(ENABLED_KEY,true);
    }
    /** Read the last trained model without doing expensive work on the UI thread. */
    public static Snapshot getSnapshot(SharedPreferences prefs) {
        JSONObject cache=ShoppingAgentEngine.parseObject(prefs.getString(CACHE_KEY,"{}"));
        JSONArray weights=cache.optJSONArray("delta");
        double[] d=new double[3];
        if(weights!=null && weights.length()==3)
            for(int i=0;i<3;i++)d[i]=weights.optDouble(i,0.0);
        int n=cache.optInt("examples",0);
        double influence=n<8?0:Math.min(0.35,(n-4)*0.35/26.0);
        if(!enabled(prefs)) influence=0;
        return new Snapshot(cache.optInt("complete_orders",0),n,influence,
            cache.optDouble("base_loss",0),cache.optDouble("adapt_loss",0),
            cache.optDouble("bias",0),d,enabled(prefs),cache.optLong("updated_at",0));
    }
    /** Learn only if the order history changed, while keeping base weights untouched. */
    public static synchronized Snapshot sync(Context context,ReorderPredictor base) {
        SharedPreferences prefs=context.getSharedPreferences(ShoppingAgentEngine.PREFS,Context.MODE_PRIVATE);
        String ordersText=prefs.getString("shopping_orders_v2","[]");
        long cutoff=prefs.getLong(RESET_AFTER_KEY,0L);
        String fingerprint=ordersText.length()+":"+ordersText.hashCode()+":"+cutoff+":v5_1";
        JSONObject existing=ShoppingAgentEngine.parseObject(prefs.getString(CACHE_KEY,"{}"));
        if(fingerprint.equals(existing.optString("source_fingerprint")))return getSnapshot(prefs);
        JSONArray orders=ShoppingAgentEngine.parseArray(ordersText);
        OnlineReorderLearner learner=new OnlineReorderLearner();
        Map<String,Integer> count=new LinkedHashMap<>();
        Map<String,Integer> lastSeen=new HashMap<>();
        int completed=0;
        int observed=0;
        for(int oi=0;oi<orders.length() && completed<MAX_COMPLETED_ORDERS;oi++) {
            JSONObject order=orders.optJSONObject(oi);
            if(order==null || !order.optBoolean("complete_for_learning",false))continue;
            Set<String> thisOrder=new LinkedHashSet<>();
            JSONArray items=order.optJSONArray("items");
            if(items==null)continue;
            for(int j=0;j<items.length() && j<MAX_TRACKED_PRODUCTS;j++) {
                JSONObject item=items.optJSONObject(j);
                if(item!=null) {
                    String name=item.optString("name","").trim();
                    if(!name.isEmpty())thisOrder.add(name);
                }
            }
            // The model predicts re-orders only for previously observed products.
            // The current order is the label and is NOT included in feature counts yet.
            if(completed>=3 && order.optLong("id",0)>cutoff) {
                for(Map.Entry<String,Integer> e:count.entrySet()) {
                    if(observed>=MAX_TRAINING_EXAMPLES)break;
                    int since=completed-1-lastSeen.get(e.getKey());
                    double[] features=ReorderPredictor.normalizedFeatures(e.getValue(),completed,since);
                    learner.observe(base.baseLogit(features),features,thisOrder.contains(e.getKey())?1:0);
                    observed++;
                }
            }
            for(String product:thisOrder) {
                if(!count.containsKey(product) && count.size()>=MAX_TRACKED_PRODUCTS)continue;
                count.put(product,count.containsKey(product)?count.get(product)+1:1);
                lastSeen.put(product,completed);
            }
            completed++;
        }
        try {
            JSONObject saved=new JSONObject();
            saved.put("source_fingerprint",fingerprint);
            saved.put("complete_orders",completed);
            saved.put("examples",learner.examples());
            saved.put("base_loss",learner.baselineMeanLoss());
            saved.put("adapt_loss",learner.personalMeanLoss());
            saved.put("bias",learner.bias());
            JSONArray delta=new JSONArray();
            for(double w:learner.deltas())delta.put(w);
            saved.put("delta",delta);
            saved.put("updated_at",System.currentTimeMillis());
            // commit() guarantees the recomputed model is stored before the new plan is saved.
            prefs.edit().putString(CACHE_KEY,saved.toString()).commit();
        } catch(Exception ignored) { }
        return getSnapshot(prefs);
    }
    public static Prediction predict(ReorderPredictor base,SharedPreferences prefs,
                                     String name,Snapshot snapshot) {
        ShoppingOrderHistory.Stats clean=ShoppingOrderHistory.completedStats(prefs,name);
        ShoppingOrderHistory.Stats chosen=clean.canPredict()?clean:ShoppingOrderHistory.stats(prefs,name);
        if(!chosen.canPredict())return new Prediction(-1,-1,false);
        double[] f=ReorderPredictor.normalizedFeatures(chosen.purchaseOrders,
            chosen.priorOrders,chosen.ordersSinceLast);
        double logit=base.baseLogit(f);
        double baseProbability=OnlineReorderLearner.sigmoid(logit);
        boolean active=clean.canPredict() && snapshot!=null && snapshot.enabled && snapshot.influence>0;
        double correction=0;
        if(active) {
            correction=snapshot.bias;
            for(int i=0;i<3;i++)correction+=snapshot.delta[i]*f[i];
        }
        double adjusted=active?OnlineReorderLearner.sigmoid(logit+snapshot.influence*correction):baseProbability;
        return new Prediction(baseProbability,adjusted,active);
    }
    /** Reset the adaptation but leave orders/spending intact. Old labels will not be replayed. */
    public static void reset(SharedPreferences prefs) {
        JSONArray orders=ShoppingOrderHistory.getOrders(prefs);
        long newest=0;
        for(int i=0;i<orders.length();i++) {
            JSONObject order=orders.optJSONObject(i);
            if(order!=null)newest=Math.max(newest,order.optLong("id",0));
        }
        prefs.edit().putLong(RESET_AFTER_KEY,newest).remove(CACHE_KEY).commit();
    }
    private PersonalizationManager(){}
}
