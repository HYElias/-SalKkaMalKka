package com.example.smartshopping;
import java.util.Random;

public class DemoPriceSimulatorTest {
    public static void main(String[] args){
        Random r=new Random(42);
        int[] anchors={890,1500,3190,21900,69900};int n=0;
        for(int anchor:anchors){
            int current=anchor;
            for(int i=0;i<400;i++){
                int next=DemoPriceSimulator.nextPrice(anchor,current,r);
                if(next<=0 || next<anchor*.69 || next>anchor*1.31)throw new AssertionError("range "+anchor+" "+next);
                current=next;n++;
            }
            int target=(int)(anchor*.95);
            int forced=DemoPriceSimulator.forcedDeal(anchor,anchor,target);
            if(forced>=target || forced<=0)throw new AssertionError("force price "+anchor+"="+forced);
            n++;
        }
        try{DemoPriceSimulator.nextPrice(0,10,r);throw new AssertionError("invalid input");}
        catch(IllegalArgumentException expected){n++;}
        System.out.println("DEMO_PRICE_SIM_TEST PASS: "+n+" checks");
    }
}
