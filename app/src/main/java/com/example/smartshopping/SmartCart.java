package com.example.smartshopping;

import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.*;

/** Local cart independent of estimated agent plan. No checkout or external shopping-site access. */
public final class SmartCart {
    public static final String KEY="ai_cart_v6";
    private SmartCart() {}
    public static JSONArray list(SharedPreferences p) {
        try{return new JSONArray(p.getString(KEY,"[]"));}catch(Exception e){return new JSONArray();}
    }
    public static int count(SharedPreferences p){return list(p).length();}
    public static long total(SharedPreferences p) {
        long sum=0;JSONArray a=list(p);
        for(int i=0;i<a.length();i++) {JSONObject o=a.optJSONObject(i);if(o!=null)sum+=(long)o.optInt("qty",1)*o.optInt("price",0);}
        return sum;
    }
    /** Adds new products, retains manual quantity and prices on existing entries. */
    public static boolean add(SharedPreferences p,String name,int price,int qty,String source,String surveyDay) {
        if(name==null||name.trim().isEmpty()||price<=0||qty<1||qty>99)return false;
        String n=name.trim();JSONArray before=list(p),after=new JSONArray();
        for(int i=0;i<before.length();i++) {
            JSONObject o=before.optJSONObject(i);if(o==null)continue;
            if(n.equals(o.optString("name")))return false;
            after.put(o);
        }
        try {
            JSONObject item=new JSONObject();item.put("name",n);item.put("price",price);
            item.put("qty",qty);item.put("source",source);item.put("day",surveyDay);
            item.put("added",System.currentTimeMillis());after.put(item);
            return p.edit().putString(KEY,after.toString()).commit();
        }catch(Exception e){return false;}
    }
    public static boolean update(SharedPreferences p,String name,int qty,int price) {
        if(qty<1||qty>99||price<=0)return false;
        JSONArray a=list(p);boolean found=false;
        for(int i=0;i<a.length();i++) {
            JSONObject o=a.optJSONObject(i);
            if(o!=null&&name.equals(o.optString("name"))) {
                try{o.put("qty",qty);o.put("price",price);o.put("manual",true);found=true;}catch(Exception ignored){}
            }
        }
        return found&&p.edit().putString(KEY,a.toString()).commit();
    }
    public static boolean remove(SharedPreferences p,String name){
        JSONArray a=list(p),out=new JSONArray();boolean found=false;
        for(int i=0;i<a.length();i++) {
            JSONObject o=a.optJSONObject(i);if(o==null)continue;
            if(name.equals(o.optString("name"))){found=true;continue;}out.put(o);
        }
        return found&&p.edit().putString(KEY,out.toString()).commit();
    }
    /** Adds selected predictions but never clears user-edited cart rows. */
    public static int importPlan(SharedPreferences p,JSONObject plan) {
        JSONArray rows=plan.optJSONArray("items");if(rows==null)return 0;
        int added=0;
        for(int i=0;i<rows.length();i++) {
            JSONObject o=rows.optJSONObject(i);
            if(o!=null&&o.optBoolean("selected")&&add(p,o.optString("name"),o.optInt("price"),1,"AI 추천",o.optString("day")))added++;
        }
        return added;
    }
}
