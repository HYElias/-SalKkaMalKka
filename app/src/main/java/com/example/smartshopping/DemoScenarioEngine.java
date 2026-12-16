package com.example.smartshopping;

import java.util.Random;

/** Entirely synthetic presentation scenarios. Seedable for repeatable demos. */
public final class DemoScenarioEngine {
    public static final String NORMAL="normal", FLASH="flash", INFLATION="inflation", BUDGET="budget";
    public static int price(String scenario,int reference,int current,int target,int index,Random random){
        if(reference<=0||current<=0)throw new IllegalArgumentException("positive reference and current required");
        int u=DemoPriceSimulator.unit(reference);
        int min=Math.max(u,DemoPriceSimulator.snap((int)Math.round(reference*.70),u));
        int max=Math.max(min,DemoPriceSimulator.snap((int)Math.round(reference*1.30),u));
        if(FLASH.equals(scenario)){
            if(index%3==0)return Math.max(min,Math.min(max,DemoPriceSimulator.forcedDeal(reference,current,target)));
            return current;
        }
        if(INFLATION.equals(scenario))return Math.max(min,Math.min(max,DemoPriceSimulator.snap((int)Math.round(reference*(1.10+(index%4)*.05)),u)));
        if(BUDGET.equals(scenario))return current;
        return DemoPriceSimulator.nextPrice(reference,current,random);
    }
    private DemoScenarioEngine(){}
}
