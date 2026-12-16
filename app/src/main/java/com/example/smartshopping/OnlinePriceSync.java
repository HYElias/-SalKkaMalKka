package com.example.smartshopping;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Statistics Korea bpp_openapi - weekly observations, daily check (approximate JobScheduler). */
public final class OnlinePriceSync {
    public interface Callback {void finished(Result r);}
    public static final class Result {public final boolean ok;public final int saved;public final String message;
        Result(boolean ok,int saved,String message){this.ok=ok;this.saved=saved;this.message=message;}}
    private static final String PREF="online_price_api_v7";
    private static final String BASE="https://apis.data.go.kr/1240000/bpp_openapi/";
    private static final long DAY=86400000L;
    private static final int JOB_ID=221037;
    private static final ExecutorService THREAD=Executors.newSingleThreadExecutor();
    private static final Object LOCK=new Object();
    private static boolean busy=false;
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREF,Context.MODE_PRIVATE);}
    public static String key(Context c){return prefs(c).getString("key","").trim();}
    public static boolean configured(Context c){return !key(c).isEmpty();}
    public static String status(Context c){return prefs(c).getString("status","아직 조회한 적이 없습니다.");}
    public static String tracked(Context c){return prefs(c).getString("tracked","A011010");}
    public static void configure(Context c,String key,String selectedCodes){
        prefs(c).edit().putString("key",key.trim()).putString("tracked",sanitizedCodes(selectedCodes)).apply();schedule(c);
    }
    public static String sanitizedCodes(String input){StringBuilder b=new StringBuilder();Set<String> seen=new HashSet<>();
        for(String v:input.toUpperCase(Locale.ROOT).split(",")){String s=v.trim();if(!s.matches("[A-Z][0-9]{6}")||!seen.add(s))continue;
            if(b.length()>0)b.append(',');b.append(s);if(seen.size()>=8)break;}
        return b.toString();
    }
    public static void addTracked(Context c,String code){configure(c,key(c),tracked(c)+","+code);}
    public static void schedule(Context c){JobScheduler js=(JobScheduler)c.getSystemService(Context.JOB_SCHEDULER_SERVICE);if(js==null)return;
        if(!configured(c)){js.cancel(JOB_ID);return;}
        JobInfo job=new JobInfo.Builder(JOB_ID,new ComponentName(c,OnlinePriceJobService.class))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).setPeriodic(DAY).build();
        js.schedule(job);
    }
    public static void autoOnOpen(Context c,Callback cb){if(!configured(c))return;
        long last=prefs(c).getLong("checked",0);if(System.currentTimeMillis()-last>=DAY)refresh(c,cb);
    }
    public static void refresh(Context c,Callback cb){Context app=c.getApplicationContext();THREAD.execute(()->{
        Result r=syncBlocking(app);if(cb!=null)cb.finished(r);
    });}
    public static void categories(Context c,Callback cb){Context app=c.getApplicationContext();THREAD.execute(()->{
        Result r=loadCategories(app);if(cb!=null)cb.finished(r);
    });}
    private static Result saveStatus(Context c,boolean ok,int saved,String msg){
        SharedPreferences.Editor e=prefs(c).edit().putString("status",msg).putLong("checked",System.currentTimeMillis());
        if(saved>0)e.putLong("updated",System.currentTimeMillis());e.apply();return new Result(ok,saved,msg);
    }
    public static Result loadCategories(Context c){if(!configured(c))return saveStatus(c,false,0,"먼저 API 인증키를 등록하세요.");
        try(OnlinePriceStore store=new OnlinePriceStore(c)){
            List<OnlinePriceStore.Category> all=new ArrayList<>();int count=-1;int page=1;
            while(page<=25){OnlinePriceXmlParser.Response r=request("getPriceItemList","&pageNo="+page+"&numOfRows=100",key(c),"");
                if(!r.ok())return saveStatus(c,false,0,"품목 조회 오류 ["+r.code+"]: "+r.message);
                if(r.categories.isEmpty())break;all.addAll(r.categories);count=r.total;
                if((count>0 && all.size()>=count)||r.categories.size()<100)break;page++;
            }
            if(all.isEmpty())return saveStatus(c,false,0,"품목 목록이 비어 있습니다. API 응답을 확인하세요.");
            store.saveCategories(all);return saveStatus(c,true,all.size(),"온라인 품목 목록 "+all.size()+"종 저장 완료");
        }catch(Exception e){return saveStatus(c,false,0,"품목 API 요청 실패 ("+e.getClass().getSimpleName()+"). 기존 자료 유지.");}
    }
    public static Result syncBlocking(Context c){
        synchronized(LOCK){if(busy)return new Result(false,0,"다른 온라인 가격 갱신이 실행 중입니다.");busy=true;}
        try {
            if(!configured(c))return saveStatus(c,false,0,"온라인 가격 API 인증키가 없습니다.");
            String codes=sanitizedCodes(tracked(c));if(codes.isEmpty())return saveStatus(c,false,0,"조회할 품목 코드를 설정해 주세요.");
            // Max 30 days, ending no later than D-2. Use a 14-day inclusive window.
            Calendar end=Calendar.getInstance(Locale.KOREA);end.add(Calendar.DATE,-2);
            Calendar start=(Calendar)end.clone();start.add(Calendar.DATE,-13);
            SimpleDateFormat f=new SimpleDateFormat("yyyyMMdd",Locale.KOREA);
            String suffix="&startDate="+f.format(start.getTime())+"&endDate="+f.format(end.getTime())+"&numOfRows=200";
            int saved=0,empty=0;String mostRecent="";
            try(OnlinePriceStore store=new OnlinePriceStore(c)){
                for(String code:codes.split(",")){
                    List<OnlinePriceStore.Quote> all=new ArrayList<>();int total=-1;
                    for(int page=1;page<=20;page++){
                        OnlinePriceXmlParser.Response r=request("getPriceInfo","&itemCode="+code+suffix+"&pageNo="+page,key(c),code);
                        if("21".equals(r.code)){empty++;break;}
                        if(!r.ok())return saveStatus(c,false,saved,"가격 조회 오류 ["+r.code+"]: "+r.message+" · 기존 자료 유지");
                        if(r.quotes.isEmpty()){empty++;break;}
                        all.addAll(r.quotes);total=r.total;
                        if((total>0 && all.size()>=total)||r.quotes.size()<200)break;
                    }
                    if(!all.isEmpty()){
                        saved+=store.saveQuotes(all);
                        for(OnlinePriceStore.Quote q:all)if(q.day.compareTo(mostRecent)>0)mostRecent=q.day;
                    }
                }
            }
            if(saved==0)return saveStatus(c,true,0,"조회 성공 · 신규 가격 없음 (빈 품목 "+empty+"개). 저장된 가격 유지.");
            return saveStatus(c,true,saved,"온라인 가격 "+saved+"건 저장 · 가장 최근 가격일자 "+mostRecent+" · 결제 시 가격 보장 아님");
        }catch(Exception e){return saveStatus(c,false,0,"온라인 가격 조회 실패 ("+e.getClass().getSimpleName()+"). 기존 자료 유지.");}
        finally{synchronized(LOCK){busy=false;}}
    }
    private static OnlinePriceXmlParser.Response request(String endpoint,String suffix,String key,String category)throws Exception{
        String target=BASE+endpoint+"?serviceKey="+URLEncoder.encode(key,"UTF-8")+suffix;
        HttpURLConnection connection=(HttpURLConnection)new URL(target).openConnection();
        connection.setRequestMethod("GET");connection.setConnectTimeout(13000);connection.setReadTimeout(25000);
        connection.setRequestProperty("Accept","application/xml");
        try{if(connection.getResponseCode()!=200)throw new java.io.IOException("API HTTP 실패");
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            try(InputStream in=connection.getInputStream()){
                byte[] buffer=new byte[8192];int len;
                while((len=in.read(buffer))!=-1){if(out.size()+len>12*1024*1024)throw new java.io.IOException("응답 크기 제한");out.write(buffer,0,len);}
            }
            return OnlinePriceXmlParser.parse(out.toByteArray(),category);
        }finally{connection.disconnect();}
    }
    private OnlinePriceSync(){}
}
