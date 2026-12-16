package com.example.smartshopping;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

/** Drives the *isolated simulated* cart with real ML coefficients and a real budget optimizer. */
public final class DemoAgentCoordinator {
    public static final String PREF="price_demo_v7_1";
    public static final String BUDGET="demo_budget_v72";
    public static final String SCENARIO="demo_scenario_v72";
    public static final class Report {
        public final int selected,total,added,removed,budget,demoFeatures;
        Report(int selected,int total,int added,int removed,int budget,int demoFeatures){
            this.selected=selected;this.total=total;this.added=added;this.removed=removed;
            this.budget=budget;this.demoFeatures=demoFeatures;
        }
    }
    public static Report analyze(Context context,DemoPriceStore store,String trigger) throws Exception {
        SharedPreferences settings=context.getSharedPreferences(PREF,Context.MODE_PRIVATE);
        SharedPreferences user=context.getSharedPreferences(ShoppingAgentEngine.PREFS,Context.MODE_PRIVATE);
        int budget=Math.max(1000,settings.getInt(BUDGET,60000));
        String scenario=settings.getString(SCENARIO,DemoScenarioEngine.NORMAL);
        if(DemoScenarioEngine.BUDGET.equals(scenario))budget=Math.max(1000,(int)(budget*.35));
        ReorderPredictor model=new ReorderPredictor(context);
        PersonalizationManager.Snapshot snapshot=PersonalizationManager.sync(context,model);
        List<DemoAgentOptimizer.Item> items=new ArrayList<>();int demoFeatures=0;
        for(DemoPriceStore.Product product:store.products(false)){
            PersonalizationManager.Prediction real=PersonalizationManager.predict(model,user,product.name,snapshot);
            boolean synthetic=real.adjusted<0;
            double probability;
            if(synthetic){
                // Isolated, reproducible DEMO input to the REAL Kaggle model; never trained as a real user order.
                int code=Math.floorMod(product.id.hashCode(),9);
                int purchases=3+code; // 3..11 previous orders out of 12
                int since=Math.floorMod(product.id.hashCode()>>>8,3);
                probability=model.predict(purchases,12,since);
                demoFeatures++;
            }else probability=real.adjusted;
            items.add(new DemoAgentOptimizer.Item(product.id,product.simulated,product.target,
                product.reference,product.manual,probability,synthetic));
        }
        DemoAgentOptimizer.Result plan=DemoAgentOptimizer.optimize(items,budget);
        DemoPriceStore.CartChange change=store.applyPlan(plan,trigger);
        return new Report(plan.count,plan.total,change.added,change.removed,budget,demoFeatures);
    }
    private DemoAgentCoordinator(){}
}
