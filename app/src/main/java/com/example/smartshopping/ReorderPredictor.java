package com.example.smartshopping;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Locally evaluates the user's Kaggle-trained logistic regression.
 * There are no network calls and no cloud AI dependencies.
 * Inputs are ORDER COUNTS, never days or months.
 */
public final class ReorderPredictor {
    private final double[] coefficients = new double[3];
    private final double intercept;

    public ReorderPredictor(Context context) throws IOException, JSONException {
        StringBuilder content = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                context.getAssets().open("reorder_model.json"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) content.append(line);
        }
        JSONObject model = new JSONObject(content.toString());
        JSONArray featureOrder = model.getJSONArray("feature_order");
        String[] required = {"f_count", "f_rate", "f_recency"};
        if (featureOrder.length() != 3) throw new JSONException("Unexpected number of features");
        for (int i = 0; i < 3; i++) {
            if (!required[i].equals(featureOrder.getString(i))) {
                throw new JSONException("Model feature order does not match Android inputs");
            }
        }
        JSONArray weights = model.getJSONArray("coef");
        if (weights.length() != 3) throw new JSONException("Unexpected number of model weights");
        for (int i = 0; i < 3; i++) coefficients[i] = weights.getDouble(i);
        intercept = model.getDouble("intercept");
    }

    /**
     * @param purchaseCount Number of previous orders containing this product (>=1).
     * @param priorOrderCount Total number of previous orders (>= purchaseCount).
     * @param ordersSinceLast Number of orders since the last purchase (NOT elapsed days).
     * @return Probability of appearing in the NEXT order, in [0,1].
     */
    public static double[] normalizedFeatures(int purchaseCount, int priorOrderCount, int ordersSinceLast) {
        if (purchaseCount < 1 || priorOrderCount < purchaseCount || ordersSinceLast < 0 ||
                ordersSinceLast >= priorOrderCount)
            throw new IllegalArgumentException("Invalid previous-order counts");
        return new double[]{Math.min(purchaseCount, 30) / 30.0,
                (double)purchaseCount / priorOrderCount,
                Math.min(ordersSinceLast, 20) / 20.0};
    }
    public double baseLogit(double[] features) {
        if (features==null || features.length!=3) throw new IllegalArgumentException("Invalid features");
        return intercept+coefficients[0]*features[0]+coefficients[1]*features[1]+
                coefficients[2]*features[2];
    }
    public double predict(int purchaseCount, int priorOrderCount, int ordersSinceLast) {
        return OnlineReorderLearner.sigmoid(baseLogit(
            normalizedFeatures(purchaseCount,priorOrderCount,ordersSinceLast)));
    }
}
