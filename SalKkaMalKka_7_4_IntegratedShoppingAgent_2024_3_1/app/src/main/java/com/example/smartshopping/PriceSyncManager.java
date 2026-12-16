package com.example.smartshopping;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.sqlite.SQLiteDatabase;
import android.content.ContentValues;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Small school-project price updater: official free GW endpoint, on-device fetch & cache. */
public final class PriceSyncManager {
    public interface Callback {void completed(Result result);}
    public static final String SECRET_PREFS="price_sync_private";
    public static final String SETTINGS_PREFS="price_sync_state";
    private static final int JOB_ID=221031;
    private static final long DAY=86400000L;
    private static final AtomicBoolean RUNNING=new AtomicBoolean(false);
    private static final ExecutorService EXECUTOR=Executors.newSingleThreadExecutor();
    private static final String BASE="https://apis.data.go.kr/B551919/ProductPriceInfoService/";
    private static final int MAX_FRIDAYS=8;

    public static final class Result {
        public final boolean success;
        public final int rows;
        public final String message;
        Result(boolean success,int rows,String message) {this.success=success;this.rows=rows;this.message=message;}
    }
    public static String key(Context context) {
        return context.getSharedPreferences(SECRET_PREFS,Context.MODE_PRIVATE).getString("key","").trim();
    }
    public static String storeIds(Context context) {
        return context.getSharedPreferences(SECRET_PREFS,Context.MODE_PRIVATE).getString("stores","697").trim();
    }
    public static void save(Context context,String key,String storeIds) {
        context.getSharedPreferences(SECRET_PREFS,Context.MODE_PRIVATE).edit()
            .putString("key",key.trim()).putString("stores",storeIds.trim()).apply();
        schedule(context);
    }
    public static boolean configured(Context c){return !key(c).isEmpty();}
    public static void schedule(Context context) {
        JobScheduler js=(JobScheduler)context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if(js==null)return;
        if(!configured(context)) {js.cancel(JOB_ID);return;}
        if(js.getPendingJob(JOB_ID)!=null)return;
        JobInfo job=new JobInfo.Builder(JOB_ID,new ComponentName(context,PriceUpdateJobService.class))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPersisted(true)
            .setPeriodic(DAY)
            .build();
        js.schedule(job);
    }
    public static void autoOnOpen(Context context,Callback callback) {
        if(!configured(context))return;
        long last=context.getSharedPreferences(SETTINGS_PREFS,Context.MODE_PRIVATE).getLong("attempt",0);
        if(System.currentTimeMillis()-last<DAY)return;
        refresh(context,callback);
    }
    public static void refresh(Context context,Callback callback) {
        Context app=context.getApplicationContext();
        EXECUTOR.execute(()->{
            Result result=syncBlocking(app);
            if(callback!=null)callback.completed(result);
        });
    }
    public static void testSample(Context context,Callback callback){
        Context app=context.getApplicationContext();
        EXECUTOR.execute(()->{
            Result result;
            try {
                String serviceKey=key(app);
                if(serviceKey.isEmpty())result=new Result(false,0,"인증키가 없습니다.");
                else {
                    GovPriceXmlParser.Response response=get("getProductPriceInfoSvc","serviceKey",serviceKey,
                        "&goodInspectDay=20220805&entpId=697&goodId=1182");
                    if(!response.ok())result=new Result(false,0,"API 응답 오류: "+response.resultCode+" "+response.resultMessage);
                    else if(response.prices.isEmpty())result=new Result(false,0,"요청은 정상 처리되었으나 예시 가격 행을 해석하지 못했습니다. 데이터가 없거나 XML 구조가 다를 수 있습니다.");
                    else result=new Result(true,response.prices.size(),"2022년 예시 데이터 "+response.prices.size()+"건을 읽었습니다. 이 테스트는 현재 가격을 저장하지 않습니다.");
                }
            }catch(Exception ex){result=new Result(false,0,"연결 실패: "+ex.getClass().getSimpleName()+" (URL·인증키·네트워크 확인)");}
            if(callback!=null)callback.completed(result);
        });
    }
    public static Result syncBlocking(Context context) {
        if(!RUNNING.compareAndSet(false,true))return new Result(false,0,"다른 갱신 작업이 진행 중입니다.");
        SharedPreferences state=context.getSharedPreferences(SETTINGS_PREFS,Context.MODE_PRIVATE);
        state.edit().putLong("attempt",System.currentTimeMillis()).apply();
        try {
            String serviceKey=key(context);
            if(serviceKey.isEmpty())return finish(state,false,0,"인증키가 설정되지 않았습니다.");
            String[] stores=validatedStoreIds(storeIds(context));
            if(stores.length==0)return finish(state,false,0,"유효한 판매점 ID가 없습니다.");
            // Product catalog is required to avoid displaying raw product IDs as names.
            GovPriceXmlParser.Response catalogue=get("getProductInfoSvc.do","ServiceKey",serviceKey,"");
            if(!catalogue.ok())return finish(state,false,0,"상품 목록 API 오류: "+catalogue.resultCode);
            if(catalogue.products.isEmpty())return finish(state,false,0,"상품 ID/이름을 읽지 못했습니다. API XML 형식을 확인해 주세요.");
            // Fetching recent Fridays only; this API sometimes returns '00 ok' without rows.
            List<GovPriceXmlParser.PriceRow> rows=new ArrayList<>();
            Map<String,String> matchedNames=new HashMap<>(catalogue.products);
            String mostRecentDay="";
            int empty=0;
            for(String store:stores){
                for(String friday:recentFridays(MAX_FRIDAYS)) {
                    GovPriceXmlParser.Response price=get("getProductPriceInfoSvc","serviceKey",serviceKey,
                        "&goodInspectDay="+friday+"&entpId="+store);
                    if(!price.ok())return finish(state,false,0,"가격 조회 오류: "+price.resultCode+" "+price.resultMessage);
                    if(price.prices.isEmpty()){empty++;continue;}
                    for(GovPriceXmlParser.PriceRow row:price.prices) {
                        if(matchedNames.containsKey(row.goodId) && row.storeId.equals(store) && row.day.equals(friday)){
                            rows.add(row);
                            if(row.day.compareTo(mostRecentDay)>0)mostRecentDay=row.day;
                        }
                    }
                }
            }
            if(rows.isEmpty())return finish(state,true,0,"최근 조사 데이터가 API에 없어요. 기존 오프라인 가격을 유지합니다. (조회 "+empty+"회)");
            // Ensure bundled DB exists first; then persist validated rows in a transaction.
            try(ConsumerPriceStore ignored=new ConsumerPriceStore(context)) { /* copies asset once */ }
            SQLiteDatabase db=SQLiteDatabase.openDatabase(ConsumerPriceStore.databaseFile(context).getAbsolutePath(),null,SQLiteDatabase.OPEN_READWRITE);
            int saved=0;
            try {
                db.beginTransaction();
                for(GovPriceXmlParser.PriceRow row:rows){
                    String name=matchedNames.get(row.goodId);
                    if(name==null||name.isEmpty())continue;
                    // API IDs are distinct from the bundled snapshot's internal SQLite IDs.
                    String storeName="참가격 API 판매점 "+row.storeId;
                    ContentValues product=new ContentValues();product.put("name",name);
                    db.insertWithOnConflict("products",null,product,SQLiteDatabase.CONFLICT_IGNORE);
                    ContentValues shop=new ContentValues();shop.put("name",storeName);shop.put("store_type","공식 API 조사점");
                    db.insertWithOnConflict("stores",null,shop,SQLiteDatabase.CONFLICT_IGNORE);
                    long productId=android.database.DatabaseUtils.longForQuery(db,"SELECT id FROM products WHERE name=?",new String[]{name});
                    long storeId=android.database.DatabaseUtils.longForQuery(db,"SELECT id FROM stores WHERE name=?",new String[]{storeName});
                    String day=row.day.substring(0,4)+"-"+row.day.substring(4,6)+"-"+row.day.substring(6,8);
                    db.delete("price_records","product_id=? AND store_id=? AND survey_date=?",
                        new String[]{String.valueOf(productId),String.valueOf(storeId),day});
                    ContentValues v=new ContentValues();
                    v.put("product_id",productId);v.put("store_id",storeId);v.put("survey_date",day);
                    v.put("price",row.price);v.put("on_sale",0);v.put("one_plus_one",0);
                    if(db.insertOrThrow("price_records",null,v)>0)saved++;
                }
                db.setTransactionSuccessful();
            } finally { db.endTransaction();db.close(); }
            return finish(state,true,saved,"공식 API 가격 "+saved+"건 저장 · 최근 조사일 "+mostRecentDay+". 조사 가격이며 실시간 결제가는 아닙니다.");
        }catch(Exception e){
            // Exception messages (not the URL) only; never log the service key.
            return finish(state,false,0,"갱신 실패: 네트워크 또는 API 응답을 확인해 주세요 ("+e.getClass().getSimpleName()+"). 기존 데이터 유지.");
        }finally { RUNNING.set(false); }
    }
    private static Result finish(SharedPreferences state,boolean success,int rows,String message){
        SharedPreferences.Editor edit=state.edit().putString("status",message)
            .putBoolean("success",success);
        if(success)edit.putLong("checked",System.currentTimeMillis());
        if(rows>0)edit.putLong("updated",System.currentTimeMillis());
        edit.apply();return new Result(success,rows,message);
    }
    static List<String> recentFridays(int count){
        Calendar day=Calendar.getInstance(Locale.KOREA);
        while(day.get(Calendar.DAY_OF_WEEK)!=Calendar.FRIDAY)day.add(Calendar.DATE,-1);
        List<String> results=new ArrayList<>();
        SimpleDateFormat fmt=new SimpleDateFormat("yyyyMMdd",Locale.KOREA);
        for(int i=0;i<count;i++){results.add(fmt.format(day.getTime()));day.add(Calendar.DATE,-7);}
        return results;
    }
    static String[] validatedStoreIds(String input){
        List<String> found=new ArrayList<>();
        for(String s:input.split(",")){
            String v=s.trim();
            if(v.matches("[0-9]{1,8}")&&!found.contains(v))found.add(v);
            if(found.size()>=3)break;
        }
        return found.toArray(new String[0]);
    }
    private static GovPriceXmlParser.Response get(String path,String keyName,String key,String suffix)throws Exception{
        String url=BASE+path+"?"+keyName+"="+URLEncoder.encode(key,"UTF-8")+suffix;
        HttpURLConnection conn=(HttpURLConnection)new URL(url).openConnection();
        conn.setConnectTimeout(12000);conn.setReadTimeout(16000);
        conn.setRequestMethod("GET");conn.setRequestProperty("Accept","application/xml");
        try{
            int status=conn.getResponseCode();
            if(status!=200) {
                if(path.equals("getProductPriceInfoSvc") && status==404)
                    return get("getProductPriceInfoSvc.do",keyName,key,suffix);
                throw new IOException("HTTP "+status);
            }
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(InputStream in=conn.getInputStream()){
                byte[] buffer=new byte[8192];int n;
                while((n=in.read(buffer))!=-1){
                    if(bytes.size()+n>8*1024*1024)throw new IOException("XML 응답이 너무 큽니다.");
                    bytes.write(buffer,0,n);
                }
            }
            return GovPriceXmlParser.parse(bytes.toByteArray());
        }finally{conn.disconnect();}
    }
    private PriceSyncManager(){}
}
