package com.example.smartshopping;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Deterministic demo-cart optimizer. ML provides reorder probability; this policy optimizes budget. */
public final class DemoAgentOptimizer {
    public static final class Item {
        public final String id;
        public final int price, target, reference, manual;
        public final double probability;
        public final boolean simulatedFeatures;
        public Item(String id,int price,int target,int reference,int manual,double probability,boolean demoFeatures){
            this.id=id;this.price=price;this.target=target;this.reference=reference;
            this.manual=manual;this.probability=probability;this.simulatedFeatures=demoFeatures;
        }
    }
    public static final class Decision {
        public final Item item;
        public final boolean selected;
        public final double priority;
        public final String reason;
        Decision(Item item,boolean selected,double score,String reason){
            this.item=item;this.selected=selected;this.priority=score;this.reason=reason;
        }
    }
    public static final class Result {
        public final List<Decision> decisions;
        public final int total, count, budget, manualCost;
        Result(List<Decision> d,int total,int count,int budget,int manualCost){
            this.decisions=Collections.unmodifiableList(d);this.total=total;this.count=count;
            this.budget=budget;this.manualCost=manualCost;
        }
    }
    private static double priority(Item x){
        double discount=x.reference<=0?0:(double)(x.reference-x.price)/x.reference;
        return Math.max(0,x.probability)*100 + Math.max(0,discount)*55 + (x.price<=x.target?10:0);
    }
    /** Optimizes a 0/1 cart using a conservatively rounded cost (never exceeds actual budget).
     *  Explicit manual includes are pinned, manual excludes remain excluded.
     */
    public static Result optimize(List<Item> items,int budget){
        int cap=Math.max(0,budget), pinned=0;List<Item> eligible=new ArrayList<>();
        for(Item x:items){if(x.manual==1)pinned+=Math.max(0,x.price);}
        int available=Math.max(0,cap-pinned);
        int unit=available<50000?1:available<=500000?10:100;
        int buckets=(available/unit);
        List<Item> allEligible=new ArrayList<>();
        for(Item x:items)if(x.manual==0 && x.price>0 && x.price<=x.target && x.probability>=.50 && x.price<=available)allEligible.add(x);
        int n=allEligible.size();
        boolean[][] take=new boolean[n+1][buckets+1];
        // Exact 0/1 reconstruction via layer-specific DP (up to ~50K doubles total).
        double[][] layer=new double[n+1][buckets+1];
        for(int b=1;b<=buckets;b++)layer[0][b]=Double.NEGATIVE_INFINITY;
        for(int i=1;i<=n;i++){
            Item x=allEligible.get(i-1);int w=(x.price+unit-1)/unit;
            for(int b=0;b<=buckets;b++){
                layer[i][b]=layer[i-1][b];take[i][b]=false;
                if(b>=w && layer[i-1][b-w]!=Double.NEGATIVE_INFINITY){
                    double candidate=layer[i-1][b-w]+priority(x);
                    if(candidate>layer[i][b]+1e-9){layer[i][b]=candidate;take[i][b]=true;}
                }
            }
        }
        int best=0;for(int b=1;b<=buckets;b++)if(layer[n][b]>layer[n][best]+1e-9)best=b;
        java.util.HashSet<String> selected=new java.util.HashSet<>();
        for(int i=n;i>=1;i--){if(take[i][best]){
            Item x=allEligible.get(i-1);selected.add(x.id);best-=(x.price+unit-1)/unit;
        }}
        List<Decision> decisions=new ArrayList<>();int total=0,count=0;
        for(Item x:items){
            boolean chosen=x.manual==1 || selected.contains(x.id);
            String reason;
            if(x.manual==1)reason="사용자가 고정한 상품 · AI가 제거하지 않음";
            else if(x.manual==-1)reason="사용자가 추천에서 제외함";
            else if(x.probability<0)reason="재구매 예측을 계산할 입력 이력 없음";
            else if(x.probability<.50)reason="재구매 예측이 기준 50% 미만";
            else if(x.price>x.target)reason="가상 가격이 목표가 초과";
            else if(chosen)reason="재구매 예측·목표가·예산 최적화 조건 충족";
            else reason="다른 구매 후보가 예산 대비 우선순위가 높음";
            if(chosen){total+=x.price;count++;}
            decisions.add(new Decision(x,chosen,priority(x),reason));
        }
        return new Result(decisions,total,count,cap,pinned);
    }
    private DemoAgentOptimizer(){}
}
