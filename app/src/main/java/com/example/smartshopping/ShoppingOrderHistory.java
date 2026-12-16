package com.example.smartshopping;

import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/**
 * A shopping session is ONE order and can contain multiple products.
 * Model inputs must be order counts, not elapsed days. Existing legacy
 * purchase records have no reliable order/session IDs and are deliberately
 * excluded from model feature extraction (but retained in monthly spending).
 */
public final class ShoppingOrderHistory {
    private ShoppingOrderHistory() {}

    public static final class Item {
        public final String name;
        public final int price; // Total actual amount for this line, not unit price
        public final int quantity;
        public Item(String name, int price) { this(name,price,1); }
        public Item(String name, int price, int quantity) {
            this.name = name == null ? "" : name.trim();
            this.price = price;
            this.quantity = quantity;
        }
    }

    public static final class Stats {
        public final int priorOrders;
        public final int purchaseOrders;
        public final int ordersSinceLast;
        Stats(int all, int found, int since) {
            priorOrders = all;
            purchaseOrders = found;
            ordersSinceLast = since;
        }
        public boolean canPredict() { return priorOrders >= 3 && purchaseOrders >= 1; }
    }

    private static JSONArray parse(String value) {
        try { return new JSONArray(value); }
        catch(Exception e) { return new JSONArray(); }
    }

    public static JSONArray getOrders(SharedPreferences prefs) {
        return parse(prefs.getString("shopping_orders_v2", "[]"));
    }

    public static int countOrders(SharedPreferences prefs) {
        return getOrders(prefs).length();
    }

    /** Creates a single order; itemized expenses are saved exactly once. */
    public static boolean saveOrder(SharedPreferences prefs, List<Item> items,
                                    String date, String type) {
        // Single-product and legacy calls are incomplete by default; no false negative labels.
        return saveOrder(prefs,items,date,type,false);
    }

    public static boolean saveOrder(SharedPreferences prefs, List<Item> items,
                                    String date, String type, boolean completeForLearning) {
        if (items == null || items.isEmpty()) return false;
        for (Item item : items) {
            if (item == null || item.name.isEmpty() || item.price < 1 || item.quantity < 1) return false;
        }
        JSONArray orders = getOrders(prefs);
        JSONArray purchases = parse(prefs.getString("purchases", "[]"));
        long id = Math.max(0, prefs.getLong("next_shopping_order_id", 0)) + 1;
        try {
            JSONObject order = new JSONObject();
            order.put("id", id);
            order.put("date", date);
            order.put("complete_for_learning",completeForLearning);
            JSONArray lineItems = new JSONArray();
            for (Item item : items) {
                JSONObject line = new JSONObject();
                line.put("name", item.name);
                line.put("price", item.price);
                line.put("quantity", item.quantity);
                lineItems.put(line);

                JSONObject purchase = new JSONObject();
                purchase.put("order_id", id);
                purchase.put("date", date);
                purchase.put("name", item.name);
                purchase.put("price", item.price);
                purchase.put("quantity", item.quantity);
                purchase.put("type", type);
                purchases.put(purchase);
            }
            order.put("items", lineItems);
            orders.put(order);
            return prefs.edit().putString("shopping_orders_v2", orders.toString())
                .putString("purchases", purchases.toString())
                .putLong("next_shopping_order_id", id).commit();
        } catch(Exception e) { return false; }
    }

    public static Stats stats(SharedPreferences prefs, String product) {
        return stats(getOrders(prefs),product,false);
    }
    public static Stats completedStats(SharedPreferences prefs, String product) {
        return stats(getOrders(prefs),product,true);
    }
    private static Stats stats(JSONArray orders, String product, boolean completedOnly) {
        int count = 0;
        int lastIndex = -1;
        int considered = 0;
        for (int i = 0; i < orders.length(); i++) {
            JSONObject order = orders.optJSONObject(i);
            if(order == null || (completedOnly && !order.optBoolean("complete_for_learning",false))) continue;
            JSONArray items = order.optJSONArray("items");
            boolean included = false;
            if(items != null) for(int j = 0; j < items.length(); j++) {
                JSONObject item = items.optJSONObject(j);
                if(item != null && product.equals(item.optString("name"))) {
                    included = true;
                    break;
                }
            }
            if(included) { count++; lastIndex = considered; }
            considered++;
        }
        return new Stats(considered, count,
            lastIndex < 0 ? considered : considered - 1 - lastIndex);
    }

    /** Deletes the last order and exactly its linked spending records. */
    public static boolean undoLastOrder(SharedPreferences prefs) {
        JSONArray orders = getOrders(prefs);
        if (orders.length() == 0) return false;
        JSONObject last = orders.optJSONObject(orders.length() - 1);
        if (last == null) return false;
        long id = last.optLong("id", -1);
        JSONArray keptOrders = new JSONArray();
        for(int i=0;i<orders.length()-1;i++) keptOrders.put(orders.opt(i));
        JSONArray purchases = parse(prefs.getString("purchases", "[]"));
        JSONArray keptPurchases = new JSONArray();
        for(int i=0;i<purchases.length();i++) {
            JSONObject item = purchases.optJSONObject(i);
            if(item != null && item.optLong("order_id", -2) != id)
                keptPurchases.put(item);
        }
        return prefs.edit().putString("shopping_orders_v2", keptOrders.toString())
            .putString("purchases", keptPurchases.toString()).commit();
    }
}
