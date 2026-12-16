package com.example.smartshopping;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Random;

/** App-wide foreground demonstration controller.
 * Does not touch official quote tables, real shopping cart, purchase history, or ML training labels.
 * Preserves price-demo_v7_1 cache compatibility with the older separate demo screen.
 */
public final class EmbeddedDemoManager {
    public static final String PREF = DemoAgentCoordinator.PREF;
    public static final String KEY_ENABLED = "auto";
    public static final String KEY_INTERVAL = "interval";
    public static final String KEY_VOLATILITY = "demo_volatility";
    public static final String KEY_NOTIFY = "notify";
    public static final String KEY_LAST = "last_step";
    private static final Random RNG = new Random();

    public static SharedPreferences settings(Context c){return c.getSharedPreferences(PREF,Context.MODE_PRIVATE);}
    public static boolean enabled(Context c){return settings(c).getBoolean(KEY_ENABLED,false);}
    public static int interval(Context c){
        int s=settings(c).getInt(KEY_INTERVAL,30);return s==10||s==30||s==60?s:30;
    }
    public static int volatility(Context c){
        int v=settings(c).getInt(KEY_VOLATILITY,1);return Math.max(0,Math.min(2,v));
    }
    /** Product names come from real online API cache, real survey cache, or API category cache.
     *  Any category-only reference price is generated and clearly labeled as simulated.
     */
    public static int prepare(Context c){
        try(DemoPriceStore store=new DemoPriceStore(c)){
            int oldCount=store.count();
            int n=0;
            // Add newly discovered real online product names without overwriting existing demo edits.
            try{n=store.seedFromOnline(c);}catch(Exception ignored){}
            if(store.count()==0)try{n+=store.seedFromSurvey(c);}catch(Exception ignored){}
            if(store.count()==0)try{n+=store.seedFromApiCategories(c);}catch(Exception ignored){}
            if(store.count()>0 && (n>0 || oldCount==0))try{
                DemoAgentCoordinator.analyze(c,store,"가상 가격 자동 관리 시작");}
                catch(Exception e){store.log("ERROR","가상 가격 분석 실패: "+e.getClass().getSimpleName());}
            return store.count();
        }
    }
    public static DemoAgentCoordinator.Report analyze(Context c,String trigger) throws Exception{
        try(DemoPriceStore store=new DemoPriceStore(c)){
            if(store.count()==0)return null;
            return DemoAgentCoordinator.analyze(c,store,trigger);
        }
    }
    /** One synthetic tick, optionally a forced discount for short presentations. */
    public static DemoAgentCoordinator.Report tick(Context c,boolean forced) throws Exception{
        try(DemoPriceStore store=new DemoPriceStore(c)){
            if(store.count()==0)return null;
            DemoPriceStore.Tick tick=store.tick(RNG,forced,volatility(c));
            store.log("PRICE","[앱 전경 시뮬레이션] 가상 가격 "+tick.changed+"종 변경"
                +(forced?" · 특가 강제":""));
            settings(c).edit().putLong(KEY_LAST,System.currentTimeMillis()).apply();
            DemoAgentCoordinator.Report r=DemoAgentCoordinator.analyze(c,store,
                forced?"가격 하락 후 자동 재분석":"실시간 가상 가격 변화 후 재분석");
            if(r.added>0 && settings(c).getBoolean(KEY_NOTIFY,false))
                AgentNotifications.showSimulation(c,r.added);
            return r;
        }
    }
    public static DemoAgentCoordinator.Report scenario(Context c,String code) throws Exception{
        if(!code.equals(DemoScenarioEngine.NORMAL) && !code.equals(DemoScenarioEngine.FLASH)
           && !code.equals(DemoScenarioEngine.INFLATION) && !code.equals(DemoScenarioEngine.BUDGET))
            throw new IllegalArgumentException("invalid scenario");
        settings(c).edit().putString(DemoAgentCoordinator.SCENARIO,code).apply();
        try(DemoPriceStore store=new DemoPriceStore(c)){
            if(store.count()==0)return null;
            int changed=store.applyScenario(code,20261209L);
            settings(c).edit().putLong(KEY_LAST,System.currentTimeMillis()).apply();
            store.log("SCENARIO","[앱 전경 시뮬레이션] "+code+" / "+changed+"종 가상 가격 변경");
            return DemoAgentCoordinator.analyze(c,store,"시나리오 적용: "+code);
        }
    }
    public static void reset(Context c){
        try(DemoPriceStore store=new DemoPriceStore(c)){store.clearDemo();}
        settings(c).edit().remove(KEY_LAST).remove("chart_id").apply();
    }
    private EmbeddedDemoManager(){}
}
