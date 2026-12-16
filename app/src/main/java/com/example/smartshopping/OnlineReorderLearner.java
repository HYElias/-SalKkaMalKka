package com.example.smartshopping;

/**
 * Small on-device online logistic residual learner (SGD, no Python dependency).
 * The offline Instacart base coefficients are NEVER modified.
 * Observations must be previous-order features with a known NEXT-order label.
 * This class is deliberately free of Android APIs for standalone unit testing.
 */
public final class OnlineReorderLearner {
    private static final double LEARNING_RATE = 0.12;
    private static final double REGULARIZATION = 0.004;
    private static final double MAX_RESIDUAL = 2.0;
    private final double[] delta = new double[3];
    private double bias;
    private int examples;
    private double baselineLossSum, personalizedLossSum;

    public static double sigmoid(double x) {
        if(x>=0) return 1.0/(1.0+Math.exp(-x));
        double t=Math.exp(x);
        return t/(1.0+t);
    }
    public static double logLoss(double prob, int label) {
        double p=Math.max(1e-8, Math.min(1.0-1e-8, prob));
        return label==1 ? -Math.log(p) : -Math.log(1.0-p);
    }
    public double correction(double[] features) {
        requireFeatures(features);
        return bias+delta[0]*features[0]+delta[1]*features[1]+delta[2]*features[2];
    }
    public double fullProbability(double baseLogit, double[] features) {
        return sigmoid(baseLogit+correction(features));
    }
    public double predict(double baseLogit, double[] features) {
        return sigmoid(baseLogit+weight()*correction(features));
    }
    /** Gate and cap adaptation while the number of completed orders is small. */
    public double weight() {
        if(examples<8) return 0.0;
        return Math.min(0.35, (examples-4)*0.35/26.0);
    }
    public void observe(double baseLogit, double[] features, int label) {
        requireFeatures(features);
        if(label!=0 && label!=1) throw new IllegalArgumentException("Expected 0/1 label");
        // Pre-update predictions; these are NOT in-sample fitted accuracies.
        double base=sigmoid(baseLogit);
        double personal=fullProbability(baseLogit,features);
        baselineLossSum+=logLoss(base,label);
        personalizedLossSum+=logLoss(personal,label);
        double error=label-personal;
        bias=clamp(bias+LEARNING_RATE*error);
        for(int i=0;i<3;i++) {
            delta[i]=clamp(delta[i]+LEARNING_RATE*(error*features[i]-REGULARIZATION*delta[i]));
        }
        examples++;
    }
    private static void requireFeatures(double[] values) {
        if(values==null || values.length!=3)throw new IllegalArgumentException("Need three features");
        for(double v:values)if(!Double.isFinite(v)||v<0||v>1)throw new IllegalArgumentException("Invalid normalized feature");
    }
    private static double clamp(double v){return Math.max(-MAX_RESIDUAL,Math.min(MAX_RESIDUAL,v));}
    public int examples(){return examples;}
    public double baselineMeanLoss(){return examples==0?0:baselineLossSum/examples;}
    public double personalMeanLoss(){return examples==0?0:personalizedLossSum/examples;}
    public double[] deltas(){return delta.clone();}
    public double bias(){return bias;}
}
