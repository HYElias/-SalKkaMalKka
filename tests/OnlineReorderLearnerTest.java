import com.example.smartshopping.OnlineReorderLearner;

public final class OnlineReorderLearnerTest {
    private static void check(boolean c,String msg) {if(!c)throw new AssertionError(msg);}
    public static void main(String[] args) {
        double[] f={0.3,0.7,0.15};
        OnlineReorderLearner positives=new OnlineReorderLearner();
        double before=OnlineReorderLearner.sigmoid(-0.3);
        check(positives.weight()==0,"no adaptation without evidence");
        for(int i=0;i<40;i++)positives.observe(-0.3,f,1);
        check(positives.examples()==40,"example count");
        check(positives.weight()>0 && positives.weight()<=0.35,"safe blending bound");
        check(positives.predict(-0.3,f)>before,"positive confirmed outcomes increase likelihood");
        OnlineReorderLearner negatives=new OnlineReorderLearner();
        for(int i=0;i<40;i++)negatives.observe(0.6,f,0);
        check(negatives.predict(0.6,f)<OnlineReorderLearner.sigmoid(0.6),
            "negative confirmed outcomes decrease likelihood");
        check(positives.baselineMeanLoss()>0 && positives.personalMeanLoss()>0,"loss metrics");
        for(double d:positives.deltas())check(Double.isFinite(d) && Math.abs(d)<=2,"weights bounded");
        check(Double.isFinite(positives.bias()) && Math.abs(positives.bias())<=2,"bias bounded");
        boolean badLabel=false;
        try{positives.observe(0.2,f,2);}catch(IllegalArgumentException e){badLabel=true;}
        check(badLabel,"invalid label rejected");
        check(positives.examples()==40,"invalid input cannot mutate model");
        check(Math.abs(OnlineReorderLearner.logLoss(0.999999999,1))<0.000001,
            "loss stability for near-certain correct prediction");
        System.out.println("OnlineReorderLearner: 10 behavior checks passed");
    }
}
