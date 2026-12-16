package com.example.smartshopping;
import java.util.Random;
public class InAppVolatilityTest {
    public static void main(String[] args){
        int checks=0;
        for(int level=0;level<3;level++){
            Random random=new Random(9901);
            for(int base:new int[]{600,1500,3190,21900,75000}){
                int cur=base;
                for(int i=0;i<400;i++){
                    int next=DemoPriceSimulator.nextPrice(base,cur,random,level);
                    if(next<Math.max(1,base*.69) || next>base*1.31)
                        throw new AssertionError("Out of safe bounds "+base+" -> "+next+" at "+level);
                    if(next<=0)throw new AssertionError("Non-positive demo price");
                    cur=next;checks++;
                }
            }
        }
        System.out.println("IN_APP_VOLATILITY_TEST PASS: "+checks+" checks");
    }
}
