package com.example.smartshopping;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Collects watched products, runs the locally trained ML model, saves an actionable plan. */
public final class ShoppingAgentEngine {
    public interface Callback { void finished(Result result); }
    public static final String PREFS="shopping_preferences";
    public static final String PLAN_KEY="agent_plan_v1";
    public static final String LOG_KEY="agent_activity_v1";
    public static final String SNOOZE_KEY="agent_snooze_v1";
    private static final ExecutorService EXECUTOR=Executors.newSingleThreadExecutor();
    private static final AtomicBoolean RUNNING=new AtomicBoolean(false);
    private static final long SIX_HOURS=21600000L;

    public static final class Result {
        public final boolean success, changed;
        public final int selected, total;
        public final String message;
        Result(boolean success, boolean changed, int selected, int total, String message) {
            this.success=success;this.changed=changed;this.selected=selected;this.total=total;this.message=message;
        }
    }
    public static void runAsync(Context context, boolean unattended, Callback callback) {
        Context app=context.getApplicationContext();
        EXECUTOR.execute(()->{
            Result result=runBlocking(app,unattended);
            if(callback!=null)callback.finished(result);
        });
    }
    public static void onOpen(Context context, Callback callback) {
        SharedPreferences prefs=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
        long last=prefs.getLong("agent_last_run",0L);
        if(last!=0 && System.currentTimeMillis()-last<SIX_HOURS)return;
        runAsync(context,false,callback);
    }
    public static Result runBlocking(Context context, boolean unattended) {
        if(!RUNNING.compareAndSet(false,true))
            return new Result(false,false,0,0,"이미 다른 분석 작업을 실행 중이에요.");
        try {
            SharedPreferences prefs=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
            JSONArray watched=parseArray(prefs.getString("official_watch","[]"));
            JSONObject snoozes=parseObject(prefs.getString(SNOOZE_KEY,"{}"));
            List<AgentPlanner.Candidate> candidates=new ArrayList<>();
            ReorderPredictor model=new ReorderPredictor(context);
            PersonalizationManager.Snapshot personal=PersonalizationManager.sync(context,model);
            long now=System.currentTimeMillis();
            try(ConsumerPriceStore prices=new ConsumerPriceStore(context)) {
                for(int i=0;i<watched.length() && i<200;i++) {
                    JSONObject item=watched.optJSONObject(i);if(item==null)continue;
                    String name=item.optString("name","").trim();if(name.isEmpty())continue;
                    String day=prices.latestDateFor(name);
                    ConsumerPriceStore.PriceSummary summary=prices.summary(name,day);
                    if(summary==null)continue;
                    PersonalizationManager.Prediction predicted=
                        PersonalizationManager.predict(model,prefs,name,personal);
                    candidates.add(new AgentPlanner.Candidate(name,day,summary.minimum,
                        item.optInt("target",0),predicted.adjusted,snoozes.optLong(name,0L)>now));
                }
            }
            int spent=monthlySpent(prefs);
            int budget=prefs.getInt("budget",100000);
            AgentPlanner.Plan plan=AgentPlanner.create(candidates,Math.max(0,budget-spent),LocalDate.now());
            JSONObject saved=new JSONObject();
            JSONArray rows=new JSONArray();
            StringBuilder signature=new StringBuilder();
            for(AgentPlanner.Decision d: plan.decisions) {
                JSONObject row=new JSONObject();
                row.put("name",d.item.name);row.put("day",d.item.surveyDate);
                row.put("price",d.item.price);row.put("target",d.item.target);
                row.put("probability",d.item.probability);
                PersonalizationManager.Prediction modelScores=
                    PersonalizationManager.predict(model,prefs,d.item.name,personal);
                row.put("base_probability",modelScores.base);
                row.put("personalized",modelScores.personalized);
                row.put("selected",d.selected);row.put("reason",d.reason);
                rows.put(row);
                if(d.selected)signature.append(d.item.name.length()).append(':')
                    .append(d.item.name).append('@').append(d.item.price).append(';');
            }
            saved.put("generated_at",now);saved.put("items",rows);
            saved.put("total",plan.estimatedTotal);
            saved.put("available",plan.remainingBefore);
            saved.put("remaining",plan.remainingAfter);
            saved.put("selected_count",plan.selectedCount());
            saved.put("personal_examples",personal.examples);
            saved.put("personal_complete_orders",personal.completeOrders);
            saved.put("personal_influence",personal.influence);
            boolean hadPreviousPlan=prefs.contains("agent_last_signature");
            String previous=prefs.getString("agent_last_signature","");
            String newSignature=signature.toString();
            boolean changed=!previous.equals(newSignature);
            prefs.edit().putString(PLAN_KEY,saved.toString())
                .putString("agent_last_signature",newSignature)
                .putLong("agent_last_run",now).commit();
            int imported=prefs.getBoolean("agent_cart_auto_v6",false)?SmartCart.importPlan(prefs,saved):0;
            String message="관심 상품 "+candidates.size()+"종 분석, 쇼핑 목록 "+plan.selectedCount()
                +"종 생성 · 예상 합계 "+money(plan.estimatedTotal)
                +" · 개인화 학습 예제 "+personal.examples+"개"+(imported>0?" · 장바구니 "+imported+"종 자동 추가":"");
            appendActivity(prefs,now,message);
            if(unattended && changed && plan.selectedCount()>0 && hadPreviousPlan) {
                AgentNotifications.show(context,plan.selectedCount(),plan.estimatedTotal);
            }
            return new Result(true,changed,plan.selectedCount(),plan.estimatedTotal,message);
        } catch(Exception e) {
            SharedPreferences prefs=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
            appendActivity(prefs,System.currentTimeMillis(),"분석 실패: "+e.getClass().getSimpleName());
            return new Result(false,false,0,0,"AI 계획을 생성하지 못했어요: "+e.getClass().getSimpleName());
        } finally { RUNNING.set(false); }
    }
    private static int monthlySpent(SharedPreferences prefs) {
        JSONArray purchases=parseArray(prefs.getString("purchases","[]"));
        String month=LocalDate.now().toString().substring(0,7);
        long sum=0;
        for(int i=0;i<purchases.length();i++) {
            JSONObject row=purchases.optJSONObject(i);
            if(row!=null && row.optString("date","").startsWith(month))
                sum+=Math.max(0,row.optInt("price",0));
        }
        return (int)Math.min(Integer.MAX_VALUE,sum);
    }
    public static JSONObject getPlan(Context context) {
        return parseObject(context.getSharedPreferences(PREFS,Context.MODE_PRIVATE)
            .getString(PLAN_KEY,"{}"));
    }
    public static JSONArray getActivity(Context context) {
        return parseArray(context.getSharedPreferences(PREFS,Context.MODE_PRIVATE)
            .getString(LOG_KEY,"[]"));
    }
    public static void snooze(Context context, String product) {
        SharedPreferences prefs=context.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
        JSONObject obj=parseObject(prefs.getString(SNOOZE_KEY,"{}"));
        try {obj.put(product,System.currentTimeMillis()+7L*86400000L);}
        catch(Exception ignored){}
        prefs.edit().putString(SNOOZE_KEY,obj.toString()).apply();
    }
    public static void clearSnooze(Context context) {
        context.getSharedPreferences(PREFS,Context.MODE_PRIVATE).edit().remove(SNOOZE_KEY).apply();
    }
    private static void appendActivity(SharedPreferences prefs,long now,String message) {
        JSONArray old=parseArray(prefs.getString(LOG_KEY,"[]"));
        JSONArray updated=new JSONArray();
        try {
            JSONObject row=new JSONObject();row.put("when",now);row.put("message",message);updated.put(row);
            for(int i=0;i<old.length() && i<29;i++)updated.put(old.get(i));
            prefs.edit().putString(LOG_KEY,updated.toString()).apply();
        }catch(Exception ignored){}
    }
    static JSONArray parseArray(String value){try{return new JSONArray(value);}catch(Exception e){return new JSONArray();}}
    static JSONObject parseObject(String value){try{return new JSONObject(value);}catch(Exception e){return new JSONObject();}}
    private static String money(int n){return String.format(Locale.KOREA,"%,d원",n);}
    private ShoppingAgentEngine(){}
}
