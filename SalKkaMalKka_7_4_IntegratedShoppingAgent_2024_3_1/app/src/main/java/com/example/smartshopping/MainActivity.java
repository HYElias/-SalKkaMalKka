package com.example.smartshopping;

import android.app.Activity;
import android.app.AlertDialog;
import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.text.InputType;
import java.text.NumberFormat;
import java.util.*;

public class MainActivity extends Activity {
    // Calm, accessible presentation palette — one primary action per section.
    private final int NAVY = Color.rgb(30, 49, 67), BLUE = Color.rgb(35, 97, 166);
    private final int BG = Color.rgb(246, 248, 250), MUTED = Color.rgb(94, 109, 124);
    private final int TEAL = Color.rgb(27, 116, 96), LINE = Color.rgb(222, 229, 235);
    private final int PALE = Color.rgb(232, 243, 250);
    private LinearLayout page, tabs;
    private SharedPreferences prefs;
    private final String[] names = {"즉석밥 24개", "쌀 10kg", "화장지 30롤", "액체 세제 3L", "생수 2L × 12병", "계란 30구"};
    private final int[] prices = {21900, 31900, 16900, 12900, 6900, 8990};
    private final int[] regular = {28000, 35500, 21900, 15900, 8500, 10500};
    private final String[] shops = {"쇼핑몰 A", "쇼핑몰 B", "쇼핑몰 C", "쇼핑몰 A", "쇼핑몰 B", "쇼핑몰 C"};
    private int screen = 0;
    // Presentation prices are shown IN normal tabs; never overwrite any real price or purchase.
    private final android.os.Handler liveDemoHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean demoVisible=false, demoBusy=false;
    private LinearLayout demoLiveContainer;
    private final Runnable liveDemoTick=new Runnable(){@Override public void run(){
        if(!demoVisible || !EmbeddedDemoManager.enabled(MainActivity.this))return;
        runDemoOperation(false,null,false);
    }};
    private ConsumerPriceStore officialPrices;
    private ConsumerPriceStore getPriceStore() {
        if (officialPrices == null) {
            try { officialPrices = new ConsumerPriceStore(this); }
            catch (Exception ex) {
                toast("조사 가격 데이터베이스를 열지 못했습니다.");
                return null;
            }
        }
        return officialPrices;
    }
    private void resetPriceStore(){
        if(officialPrices!=null){officialPrices.close();officialPrices=null;}
    }
    @Override protected void onResume(){
        super.onResume();demoVisible=true;
        scheduleDemoTick();
        refreshLiveDemoPanel();
    }
    @Override protected void onPause(){
        demoVisible=false;liveDemoHandler.removeCallbacks(liveDemoTick);
        super.onPause();
    }
    @Override protected void onDestroy() {
        liveDemoHandler.removeCallbacks(liveDemoTick);
        if (officialPrices != null) officialPrices.close();
        super.onDestroy();
    }

    private String today() { return new SimpleDateFormat("yyyy-MM-dd",Locale.KOREA).format(new Date()); }
    private JSONArray readArray(String key) {
        try { return new JSONArray(prefs.getString(key,"[]")); }
        catch(Exception e) { return new JSONArray(); }
    }
    private void appendRecord(String key,int price) {
        JSONArray a=readArray(key);
        JSONObject entry=new JSONObject();
        try { entry.put("date",today());entry.put("price",price);a.put(entry); }
        catch(Exception ignored) {}
        prefs.edit().putString(key,a.toString()).apply();
    }
    private int sumSpent() {
        JSONArray a=readArray("purchases");int total=0;
        String month=today().substring(0,7);
        for(int i=0;i<a.length();i++) {
            JSONObject o=a.optJSONObject(i);
            if(o!=null && o.optString("date").startsWith(month))total+=o.optInt("price");
        }
        return total;
    }
    private void recordPurchase(int i) {
        new AlertDialog.Builder(this).setTitle("구매 기록")
            .setMessage(names[i]+"을(를) "+won(currentPrice(i))+"에 구매한 것으로 기록할까요?")
            .setNegativeButton("취소",null)
            .setPositiveButton("기록",(d,w)->{
                appendPurchase(names[i],currentPrice(i),"일반 구매");
                toast("구매 내역을 기록했습니다.");show(screen);
            }).show();
    }
    private void historyDialog(int i) {
        JSONArray a=readArray("history_"+i);
        LinearLayout wrap=vertical();pad(wrap,18,8,18,8);
        if(a.length()==0) add(wrap,text("기록이 없습니다. 가격 관리에서 가격을 저장하면 기록됩니다.",13,MUTED,false),8);
        else {
            int min=Integer.MAX_VALUE,max=0;long sum=0;
            for(int j=0;j<a.length();j++){
                int price=a.optJSONObject(j).optInt("price");
                min=Math.min(min,price);max=Math.max(max,price);sum+=price;
            }
            add(wrap,text("기록 "+a.length()+"건 · 최저 "+won(min)+" · 최고 "+won(max)+" · 평균 "+won((int)(sum/a.length())),13,NAVY,true),5);
            add(wrap,new PriceGraph(this,a),12);
            for(int j=a.length()-1;j>=Math.max(0,a.length()-6);j--){
                JSONObject o=a.optJSONObject(j);
                add(wrap,text(o.optString("date")+"  "+won(o.optInt("price")),13,MUTED,false),5);
            }
        }
        ScrollView scroll=new ScrollView(this);scroll.addView(wrap);
        new AlertDialog.Builder(this).setTitle(names[i]+" 가격 기록")
            .setView(scroll).setPositiveButton("닫기",null).show();
    }
    private class PriceGraph extends View {
        final JSONArray data; final Paint paint=new Paint(3);
        PriceGraph(Context context,JSONArray data){super(context);this.data=data;setMinimumHeight(dp(155));}
        @Override protected void onMeasure(int w,int h){setMeasuredDimension(MeasureSpec.getSize(w),dp(155));}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);int n=data.length();if(n<1)return;
            float left=dp(12),right=getWidth()-dp(12),top=dp(14),bottom=getHeight()-dp(22);
            int min=Integer.MAX_VALUE,max=Integer.MIN_VALUE;
            for(int j=0;j<n;j++){int v=data.optJSONObject(j).optInt("price");min=Math.min(min,v);max=Math.max(max,v);}
            float range=Math.max(1,max-min);
            paint.setColor(Color.rgb(220,226,238));paint.setStrokeWidth(dp(1));
            c.drawLine(left,bottom,right,bottom,paint);
            paint.setColor(BLUE);paint.setStrokeWidth(dp(3));
            float prevX=0,prevY=0;
            for(int j=0;j<n;j++){
                float x=n==1?(left+right)/2:left+(right-left)*j/(n-1);
                float y=bottom-(data.optJSONObject(j).optInt("price")-min)/range*(bottom-top);
                if(j>0)c.drawLine(prevX,prevY,x,y,paint);
                c.drawCircle(x,y,dp(4),paint);prevX=x;prevY=y;
            }
        }
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("shopping_preferences", MODE_PRIVATE);
        show(getIntent()!=null && getIntent().getBooleanExtra("open_agent_plan",false)?6:0);
        AgentSchedule.schedule(this);
        ShoppingAgentEngine.onOpen(this,result->runOnUiThread(()->{
            if(!isFinishing()&&(screen==0||screen==6))show(screen);
        }));
        OnlinePriceSync.schedule(this);
        OnlinePriceSync.autoOnOpen(this, result->runOnUiThread(()->{
            if(!isFinishing() && (screen==0 || screen==1 || screen==4))show(screen);
        }));
        PriceSyncManager.schedule(this);
        PriceSyncManager.autoOnOpen(this, result -> runOnUiThread(() -> {
            if(result.rows>0) {
                resetPriceStore();
                refreshAgentAfterDataChange();
                show(screen);
            } else if(screen==4) show(4);
        }));
    }
    @Override protected void onNewIntent(android.content.Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if(intent!=null && intent.getBooleanExtra("open_agent_plan",false)) show(6);
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants) {
        super.onRequestPermissionsResult(code,permissions,grants);
        if(code==4104) {
            boolean allowed=grants.length>0 && grants[0]==PackageManager.PERMISSION_GRANTED;
            prefs.edit().putBoolean("agent_notify",allowed).apply();
            toast(allowed?"쇼핑 추천 알림이 켜졌습니다.":"알림 권한이 없어 알림을 보내지 않습니다.");
            show(12);
        } else if(code==5105) {
            boolean allowed=grants.length>0 && grants[0]==PackageManager.PERMISSION_GRANTED;
            if(allowed) sendTestNotification();
            else toast("알림 권한이 거부되어 테스트 알림을 보낼 수 없어요.");
        } else if(code==7115){
            boolean allowed=grants.length>0 && grants[0]==PackageManager.PERMISSION_GRANTED;
            EmbeddedDemoManager.settings(this).edit().putBoolean(EmbeddedDemoManager.KEY_NOTIFY,allowed).apply();
            toast(allowed?"가상 가격 알림을 허용했어요.":"알림 권한이 없어 가상 가격 알림이 꺼져 있어요.");
            show(4);
        }
    }
    private void refreshAgentAfterDataChange() {
        ShoppingAgentEngine.runAsync(this,false,result->runOnUiThread(()->{
            if(!isFinishing() && (screen==0||screen==6))show(screen);
        }));
    }
    private void runAgentNow(boolean openPlan) {
        toast("구매 기록·조사 가격을 분석하고 있어요.");
        ShoppingAgentEngine.runAsync(this,false,result->runOnUiThread(()->{
            if(isFinishing())return;
            toast(result.message);
            show(openPlan?6:screen);
        }));
    }
    private int dp(float x) { return (int)(getResources().getDisplayMetrics().density*x+.5f); }
    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private GradientDrawable outlineShape(int color, int radius) {
        GradientDrawable d=shape(color,radius);d.setStroke(dp(1),LINE);return d;
    }
    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        if(bold)t.setTypeface(null, Typeface.BOLD);
        t.setLineSpacing(dp(3),1.03f); return t;
    }
    private LinearLayout vertical() { LinearLayout l=new LinearLayout(this); l.setOrientation(1); return l; }
    private void pad(View v,int a,int b,int c,int d){v.setPadding(dp(a),dp(b),dp(c),dp(d));}
    private void add(LinearLayout parent, View v, int top) {
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(top);parent.addView(v,p);
    }
    private LinearLayout card() {
        LinearLayout l=vertical(); pad(l,18,17,18,18);
        l.setBackground(outlineShape(Color.WHITE,16));
        add(page,l,12);return l;
    }
    private String won(int n){return NumberFormat.getIntegerInstance(Locale.KOREA).format(n)+"원";}
    private Button button(String s, Runnable r) {
        Button b=new Button(this);b.setText(s);b.setTextSize(14);b.setAllCaps(false);
        b.setTextColor(Color.WHITE);b.setMinimumHeight(dp(48));
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(BLUE));
        b.setOnClickListener(v->r.run());return b;
    }
    private Button secondaryButton(String s,Runnable r) {
        Button b=new Button(this);b.setText(s);b.setTextSize(13);b.setAllCaps(false);
        b.setTextColor(BLUE);b.setMinimumHeight(dp(46));
        b.setBackground(outlineShape(Color.WHITE,12));
        b.setOnClickListener(v->r.run());return b;
    }
    private EditText edit(String hint, String value, boolean numeric){
        EditText e=new EditText(this);e.setSingleLine(true);e.setTextSize(15);e.setHint(hint);e.setText(value);
        if(numeric)e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setMinHeight(dp(48));
        return e;
    }
    private void label(LinearLayout l,String s,int top){add(l,text(s,16,NAVY,true),top);}
    private void note(LinearLayout l,String s,int top){add(l,text(s,12,MUTED,false),top);}
    private void chip(LinearLayout parent,String value,int color){
        TextView t=text(value,11,color,true);pad(t,10,6,10,6);
        t.setBackground(outlineShape(Color.rgb(248,250,252),10));add(parent,t,8);
    }
    private boolean isMainTab(int s){return s==0||s==6||s==7||s==1;}
    private int parentScreen(int s){
        if(s==2||s==3||s==10)return s==10?1:9;
        if(s==5||s==8)return 6;
        if(s==9)return 0;
        if(s==12||s==13||s==14)return 4;
        return 0;
    }
    @Override public void onBackPressed(){
        if(screen!=0)show(parentScreen(screen));else super.onBackPressed();
    }
    private String screenName(int s){
        switch(s){
            case 0:return "홈";case 1:return "상품 가격";
            case 6:return "AI 추천";case 7:return "장바구니";
            case 4:return "설정";case 2:return "관심 상품";
            case 3:return "정기 구매";case 5:return "AI 분석 상세";
            case 8:return "Gemini 비서";case 9:return "쇼핑 관리";
            case 10:return "할인 계산기";case 12:return "AI · 알림";
            case 13:return "가격 API 연동";case 14:return "기타 도구";
            default:return "살까말까";
        }
    }
    private void show(int s) {
        screen=s;
        demoLiveContainer=null;
        LinearLayout root=vertical();root.setBackgroundColor(BG);
        getWindow().setStatusBarColor(Color.WHITE);
        getWindow().setNavigationBarColor(Color.WHITE);
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout toolbar=new LinearLayout(this);toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);pad(toolbar,16,10,16,10);
        toolbar.setBackground(outlineShape(Color.WHITE,0));
        if(!isMainTab(s)){
            TextView back=text("‹",30,NAVY,false);back.setGravity(Gravity.CENTER);
            back.setContentDescription("뒤로가기");
            toolbar.addView(back,new LinearLayout.LayoutParams(dp(42),dp(48)));
            back.setOnClickListener(v->show(parentScreen(s)));
        }
        LinearLayout brand=vertical();
        add(brand,text("살까말까",19,NAVY,true),0);
        add(brand,text(EmbeddedDemoManager.enabled(this)?"가상 가격 변동 켜짐":"쇼핑을 더 간편하게",11,
            EmbeddedDemoManager.enabled(this)?TEAL:MUTED,false),0);
        toolbar.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
        TextView settingsIcon=text("⚙",22,MUTED,false);settingsIcon.setGravity(Gravity.CENTER);
        settingsIcon.setContentDescription("설정 열기");
        toolbar.addView(settingsIcon,new LinearLayout.LayoutParams(dp(48),dp(48)));
        settingsIcon.setOnClickListener(v->show(4));
        root.addView(toolbar);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        page=vertical();pad(page,18,10,18,28);scroll.addView(page);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        tabs=new LinearLayout(this);tabs.setGravity(Gravity.CENTER_VERTICAL);
        tabs.setBackgroundColor(Color.WHITE);pad(tabs,6,5,6,6);
        String[] names={"홈","AI 추천","장바구니","가격"};
        String[] icons={"⌂","✦","▣","⌕"};
        int[] destinations={0,6,7,1};
        for(int i=0;i<names.length;i++){
            final int next=destinations[i];boolean selected=next==s;
            LinearLayout entry=vertical();entry.setGravity(Gravity.CENTER);
            TextView symbol=text(icons[i],21,selected?BLUE:MUTED,selected);
            TextView caption=text(names[i],11,selected?BLUE:MUTED,selected);
            symbol.setGravity(Gravity.CENTER);caption.setGravity(Gravity.CENTER);
            entry.addView(symbol);entry.addView(caption);
            entry.setContentDescription(names[i]+" 탭");
            entry.setMinimumHeight(dp(53));
            if(selected)entry.setBackground(shape(PALE,12));
            tabs.addView(entry,new LinearLayout.LayoutParams(0,-2,1));
            entry.setOnClickListener(v->{if(screen!=next)show(next);else scroll.smoothScrollTo(0,0);});
        }
        root.addView(tabs);setContentView(root);
        switch(s){
            case 0:home();break;case 1:compare();break;case 2:watch();break;
            case 3:repeat();break;case 4:settings();break;case 5:aiRecommendationScreen();break;
            case 6:agentPlanScreen();break;case 7:cartScreen();break;case 8:geminiScreen();break;
            case 9:shoppingManageScreen();break;case 10:discountCalculatorScreen();break;
            case 12:agentAutomationScreen();break;case 13:priceApiSettingsScreen();break;
            case 14:presentationToolsScreen();break;default:home();
        }
    }
    private void openDemoPrices(){
        startActivity(new android.content.Intent(this,DemoPriceActivity.class));
    }
    private void heading(String s,String sub){
        add(page,text(s,22,NAVY,true),18);add(page,text(sub,13,MUTED,false),5);
    }
    private void home(){
        heading("오늘의 쇼핑", "내 쇼핑을 간편하게 관리해요.");
        int budget=prefs.getInt("budget",100000), spent=sumSpent(), remaining=budget-spent;
        LinearLayout wallet=card();
        note(wallet,"이번 달 남은 예산",0);
        add(wallet,text(won(Math.max(0,remaining)),30,remaining<0?Color.rgb(176,55,55):NAVY,true),6);
        note(wallet,"사용한 금액 "+won(spent)+" / 예산 "+won(budget),7);
        ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);bar.setProgress(budget>0?(int)Math.min(1000,1000L*spent/budget):0);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(TEAL));
        bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(LINE));
        add(wallet,bar,10);
        add(wallet,secondaryButton("예산 수정",()->show(4)),9);

        JSONObject plan=ShoppingAgentEngine.getPlan(this);
        LinearLayout ai=card();label(ai,"AI가 추천하는 쇼핑",0);
        if(plan.has("generated_at")){
            int n=plan.optInt("selected_count",0);
            int cartCount=SmartCart.count(prefs);
            add(ai,text(n>0?n+"개 상품을 추천해요":cartCount>0?"장바구니에 "+cartCount+"개 상품이 준비됐어요":"아직 추천 상품이 없어요",19,BLUE,true),8);
            if(n>0) note(ai,"예상 합계 "+won(plan.optInt("total")),5);
            JSONArray rows=plan.optJSONArray("items");int shown=0;
            if(rows!=null)for(int i=0;i<rows.length() && shown<2;i++){
                JSONObject item=rows.optJSONObject(i);
                if(item!=null && item.optBoolean("selected")){
                    add(ai,text(item.optString("name")+"  ·  "+won(item.optInt("price")),13,NAVY,false),8);
                    shown++;
                }
            }
        }else note(ai,"상품을 등록하면 AI가 구매 후보를 찾아줘요.",9);
        add(ai,button("AI 추천 확인하기",()->show(6)),12);
        add(ai,secondaryButton("조건에 맞춰 상품 추천받기",()->quickRecommendationDialog()),5);

        if(EmbeddedDemoManager.enabled(this)){
            mountLiveDemoPanel(0);
        }
        LinearLayout quick=card();label(quick,"바로가기",0);
        add(quick,secondaryButton("상품 찾아보기",()->show(1)),9);
        add(quick,secondaryButton("내 장바구니 · "+SmartCart.count(prefs)+"개",()->show(7)),5);
        add(quick,secondaryButton("쇼핑 비서에게 부탁하기",()->show(8)),5);
    }
    private void choosePriceSection(String section){
        prefs.edit().putString("ui_price_section",section).apply();show(1);
    }
    private void compare(){
        heading("상품 가격", "원하는 상품과 가격을 확인해요.");
        String section=prefs.getString("ui_price_section",EmbeddedDemoManager.enabled(this)?"virtual":"online");
        if("virtual".equals(section) && !EmbeddedDemoManager.enabled(this))section="online";
        LinearLayout filter=card();
        LinearLayout options=new LinearLayout(this);
        options.setOrientation(LinearLayout.HORIZONTAL);
        String[] keys=EmbeddedDemoManager.enabled(this)?
            new String[]{"virtual","online","store"}:new String[]{"online","store"};
        String[] captions=EmbeddedDemoManager.enabled(this)?
            new String[]{"변동 가격","온라인 가격","매장 가격"}:new String[]{"온라인 가격","매장 가격"};
        for(int i=0;i<keys.length;i++){
            final String key=keys[i];boolean current=key.equals(section);
            TextView mode=text(captions[i],12,current?BLUE:MUTED,current);
            mode.setGravity(Gravity.CENTER);
            pad(mode,3,12,3,12);
            mode.setBackground(outlineShape(current?PALE:Color.WHITE,10));
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1);
            if(i>0)params.leftMargin=dp(6);
            options.addView(mode,params);
            mode.setOnClickListener(v->choosePriceSection(key));
        }
        add(filter,options,0);
        if("virtual".equals(section) && EmbeddedDemoManager.enabled(this)){
            mountLiveDemoPanel(1);
        } else if("store".equals(section)){
            officialPricePanel();
        } else {
            onlinePricesPanel();
        }
        note(page,"수집 가격은 조사일 기준이며 현재 결제 금액과 다를 수 있어요. 가상 가격은 별도로 표시됩니다.",12);
    }
    private void discountCalculatorScreen(){
        heading("할인 계산기","쿠폰과 배송비를 반영해 예상 금액을 계산해요.");
        LinearLayout banner=card();label(banner,"가상 가격 예시",0);
        note(banner,"실제 쇼핑몰의 쿠폰·배송비 정책과 무관한 가상 계산입니다.",6);
        Spinner spinner=new Spinner(this);
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,names);
        spinner.setAdapter(adapter);spinner.setSelection(prefs.getInt("selected_product",0));add(page,spinner,12);
        LinearLayout result=card();
        EditText shipping=edit("배송비", "3000",true), coupon=edit("쿠폰 할인액","2000",true);
        EditText cardRate=edit("카드 할인율 (%)","10",true);
        label(result,"배송비 (원)",0);add(result,shipping,2);
        label(result,"쿠폰 할인 (원)",10);add(result,coupon,2);
        label(result,"카드 할인 (%)",10);add(result,cardRate,2);
        LinearLayout output=vertical();add(result,output,8);
        Runnable calc=()->{
            output.removeAllViews();int i=Math.max(0,spinner.getSelectedItemPosition());
            int ship=parse(shipping), cp=parse(coupon), rate=Math.min(100,parse(cardRate));
            int discounted=Math.max(0,currentPrice(i)-cp);
            int total=discounted-(int)Math.round(discounted*rate/100.0)+ship;
            add(output,text("기본 가격  "+won(currentPrice(i)),15,NAVY,false),8);
            add(output,text("최종 예상 결제액  "+won(total),20,BLUE,true),8);
            note(output,"판매처: "+shops[i]+" · 평소 가격: "+won(regular[i]),5);
            note(output,"할인 순서: 쿠폰 → 카드 할인 → 배송비",5);
        };
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onItemSelected(android.widget.AdapterView<?> p,View v,int pos,long id){calc.run();}
            public void onNothingSelected(android.widget.AdapterView<?> p){}
        });
        add(result,button("최종 결제 금액 계산",calc),12);calc.run();
    }
    private int parse(EditText e){try{return Math.max(0,Integer.parseInt(e.getText().toString().trim()));}catch(Exception x){return 0;}}
    private int currentPrice(int i) {
        return prefs.getInt("price_"+i, prices[i]);
    }
    private int targetPrice(int i) {
        return prefs.getInt("target_"+i, (int)(regular[i]*0.8));
    }
    private int savedCount() {
        int count=0;
        for(int i=0;i<names.length;i++) if(prefs.getBoolean("watch_"+i,false))count++;
        return count;
    }
    private int alertCount() {
        int count=0;
        for(int i=0;i<names.length;i++)
            if(prefs.getBoolean("watch_"+i,false) && currentPrice(i)<=targetPrice(i))count++;
        return count;
    }
    private void watch(){
        heading("관심 상품 가격 알림","목표 가격을 설정하고 구매할 시점을 판단하세요.");
        LinearLayout summary=card();
        label(summary,"나의 관심 상품",0);
        add(summary,text((savedCount()+readArray("official_watch").length())+"개 등록 · 가상 목표가 도달 "+alertCount()+"개",19,BLUE,true),8);
        add(summary,text("실제 조사 가격 관심 상품과 기존 가상 상품을 구분해 표시합니다.",12,MUTED,false),6);
        if(savedCount()==0 && readArray("official_watch").length()==0){
            add(summary,text("아직 관심 상품이 없습니다. 아래 상품을 추가해보세요.",14,MUTED,false),12);
        }
        officialWatchPanel();
        for(int i=0;i<names.length;i++) {
            if(!prefs.getBoolean("watch_"+i,false))continue;
            watchCard(i,true);
        }
        add(page,text("상품 추가",19,NAVY,true),22);
        boolean hasUnregistered=false;
        for(int i=0;i<names.length;i++){
            if(prefs.getBoolean("watch_"+i,false))continue;
            hasUnregistered=true;
            watchCard(i,false);
        }
        if(!hasUnregistered)add(page,text("모든 예시 상품이 관심 목록에 등록되었습니다.",13,MUTED,false),12);
        add(page,text("※ 가격은 실시간 수집 데이터가 아닌 가상 값입니다. 목표가 판정은 앱을 열었을 때 확인하며, 백그라운드 알림은 제공하지 않습니다.",12,MUTED,false),16);
    }
    private void watchCard(int i,boolean saved){
        LinearLayout c=card();
        add(c,text(names[i],17,NAVY,true),0);
        int now=currentPrice(i);
        add(c,text("현재 예시 가격  "+won(now),17,BLUE,true),8);
        add(c,text("기준 가격 "+won(regular[i])+" · "+shops[i],12,MUTED,false),4);
        if(!saved){
            add(c,button("관심 상품에 추가",()->{
                prefs.edit().putBoolean("watch_"+i,true).apply();show(2);
            }),10);
            return;
        }
        int target=targetPrice(i);
        boolean reached=now<=target;
        add(c,text(reached?"● 목표 가격 도달 · 구매 검토 가능":"● 목표 가격까지 "+won(now-target)+" 남음",
            14,reached?Color.rgb(19,133,85):MUTED,true),12);
        add(c,text("설정 목표가: "+won(target),13,MUTED,false),4);
        JSONArray history=readArray("history_"+i);
        if(history.length()>0){
            int min=Integer.MAX_VALUE;
            for(int j=0;j<history.length();j++)min=Math.min(min,history.optJSONObject(j).optInt("price"));
            add(c,text("직접 기록한 최저가: "+won(min)+" · "+history.length()+"회 기록",12,MUTED,false),5);
        }
        add(c,button("목표가 및 예시 가격 관리",()->editWatch(i)),10);
        add(c,button("가격 변동 기록 보기",()->historyDialog(i)),5);
        add(c,button("구매 기록 남기기",()->recordPurchase(i)),5);
        add(c,button("이 상품 가격 비교",()->{
            prefs.edit().putInt("selected_product",i).apply();show(1);
        }),5);
        add(c,button("관심 목록에서 삭제",()->new AlertDialog.Builder(this)
            .setTitle("관심 상품 삭제")
            .setMessage(names[i]+"을(를) 관심 목록에서 삭제할까요?")
            .setNegativeButton("취소",null)
            .setPositiveButton("삭제",(d,w)->{
                prefs.edit().putBoolean("watch_"+i,false).apply();show(2);
            }).show()),5);
    }
    private void editWatch(int i){
        LinearLayout layout=vertical();pad(layout,20,8,20,0);
        label(layout,"목표 구매 가격 (원)",0);
        EditText target=edit("목표 가격",String.valueOf(targetPrice(i)),true);
        add(layout,target,3);
        label(layout,"현재 예시 가격 (원)",12);
        EditText price=edit("예시 가격",String.valueOf(currentPrice(i)),true);
        add(layout,price,3);
        add(layout,text("자동 생성된 가상 가격이며, 실제 판매가격과는 달라요.",12,MUTED,false),10);
        new AlertDialog.Builder(this).setTitle(names[i]+" 가격 관리")
            .setView(layout).setNegativeButton("취소",null)
            .setPositiveButton("저장",(d,w)->{
                int t=parse(target),pr=parse(price);
                if(t<1||pr<1){toast("가격은 1원 이상이어야 합니다.");return;}
                prefs.edit().putInt("target_"+i,t).putInt("price_"+i,pr).apply();
                appendRecord("history_"+i,pr);
                show(2);
            }).show();
    }
    private void repeat(){
        heading("생필품 정기 구매","구매 주기와 예산을 저장해보세요.");
        LinearLayout c=card();label(c,"상품명",0);
        EditText item=edit("예: 쌀 10kg",prefs.getString("item","쌀 10kg"),false);add(c,item,4);
        label(c,"구매 주기 (일)",12);
        EditText days=edit("예: 30",String.valueOf(prefs.getInt("days",30)),true);add(c,days,4);
        label(c,"최대 예산 (원)",12);
        EditText limit=edit("예: 35000",String.valueOf(prefs.getInt("limit",35000)),true);add(c,limit,4);
        label(c,"마지막 구매 날짜",12);
        TextView last=text(prefs.getString("last","아직 기록 없음"),14,MUTED,false);add(c,last,6);
        add(c,button("구매 조건 저장",()->{
            if(item.getText().toString().trim().isEmpty()||parse(days)<1||parse(limit)<1){toast("상품명·주기·예산을 확인해 주세요.");return;}
            prefs.edit().putString("item",item.getText().toString().trim()).putInt("days",parse(days)).putInt("limit",parse(limit)).apply();
            toast("구매 조건을 저장했습니다.");show(3);
        }),12);
        add(c,button("오늘 구매한 것으로 기록",()->{
            String product=item.getText().toString().trim();
            if(product.isEmpty()){toast("상품명을 입력해 주세요.");return;}
            LinearLayout dialogLayout=vertical();pad(dialogLayout,22,10,22,4);
            label(dialogLayout,"실제 구매 금액 (원)",0);
            EditText paid=edit("구매 금액을 입력하세요","",true);
            add(dialogLayout,paid,6);
            add(dialogLayout,text("입력한 금액이 이번 달 쇼핑 지출에 포함됩니다.",13,MUTED,false),8);
            AlertDialog dialog=new AlertDialog.Builder(this)
                .setTitle("정기 구매 금액 기록")
                .setView(dialogLayout)
                .setNegativeButton("취소",null)
                .setPositiveButton("구매 완료",null)
                .create();
            dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                int amount=parse(paid);
                if(amount<1){paid.setError("1원 이상의 구매 금액을 입력하세요.");return;}
                appendPurchase(product,amount,"정기 구매");
                prefs.edit().putString("last",today()).putLong("lastMillis",System.currentTimeMillis())
                    .putString("last_purchase_name",product).apply();
                dialog.dismiss();
                toast("정기 구매 "+won(amount)+"이 이번 달 지출에 반영되었습니다.");
                show(3);
            }));
            dialog.show();
        }),8);
        int remainingBudget = prefs.getInt("budget",100000)-sumSpent();
        add(page,text("이번 달 지출: "+won(sumSpent())+" · "+(remainingBudget<0?
            "예산 초과: "+won(-remainingBudget):"남은 예산: "+won(remainingBudget)),14,NAVY,true),14);
        long lastTime=prefs.getLong("lastMillis",0);
        if(lastTime>0){
            long elapsed=Math.max(0,(System.currentTimeMillis()-lastTime)/86400000L);
            long remain=Math.max(0,prefs.getInt("days",30)-elapsed);
            LinearLayout status=card();label(status,"다음 구매까지",0);
            add(status,text(remain==0?"구매 예정일이 지났어요":remain+"일 남았어요",19,BLUE,true),8);
        }
        add(page,button("이번 달 구매 내역 보기",()->purchaseHistoryDialog()),10);
        add(page,button("AI 구매 추천 및 주문 기록 관리",()->show(5)),12);
        aiReorderPanel();
        add(page,text("※ 구매 기록과 주기는 로컬에 저장됩니다. 자동 결제는 하지 않으며, 백그라운드 알림은 설정에서 동의한 경우에만 전송합니다.",12,MUTED,false),15);
    }
    /** Manual sandbox for the fixed Kaggle baseline; personalized learning uses saved completed orders. */
    private void aiReorderPanel() {
        LinearLayout c=card();
        label(c,"재구매 예측 직접 계산",0);
        add(c,text("이전에 구매했던 상품이 다음 쇼핑 주문에 다시 포함될 가능성을 계산합니다.",13,MUTED,false),7);
        add(c,text("상품명 (화면 표시용)",13,NAVY,true),12);
        EditText product=edit("예: 쌀 10kg",prefs.getString("ai_product","쌀 10kg"),false);
        add(c,product,3);
        label(c,"전체 과거 주문 횟수",10);
        EditText prior=edit("예: 20",String.valueOf(prefs.getInt("ai_prior",20)),true);
        add(c,prior,3);
        label(c,"그중 이 상품을 구매한 주문 횟수",10);
        EditText count=edit("예: 8",String.valueOf(prefs.getInt("ai_count",8)),true);
        add(c,count,3);
        label(c,"마지막 상품 구매 이후 지난 주문 횟수",10);
        EditText since=edit("예: 2",String.valueOf(prefs.getInt("ai_since",2)),true);
        add(c,since,3);
        add(c,text("주의: 마지막 값은 지난 '일 수'가 아니라, 그 뒤에 다른 상품을 구매한 '주문 횟수'입니다.",12,MUTED,false),7);
        LinearLayout result=vertical();add(c,result,12);
        add(c,button("학습 모델로 재구매 가능성 계산",()->{
            int all=parse(prior), bought=parse(count), missed=parse(since);
            if(all<1 || bought<1 || bought>all || missed>=all){
                toast("입력값 확인: 전체 주문 ≥ 구매 횟수 ≥ 1, 지난 주문 < 전체 주문");
                return;
            }
            try{
                ReorderPredictor model=new ReorderPredictor(this);
                double probability=model.predict(bought,all,missed);
                prefs.edit().putString("ai_product",product.getText().toString().trim())
                    .putInt("ai_prior",all).putInt("ai_count",bought)
                    .putInt("ai_since",missed).apply();
                result.removeAllViews();
                add(result,text("AI 예측 결과 · "+product.getText().toString().trim(),16,NAVY,true),0);
                add(result,text(String.format(Locale.KOREA,"다음 주문에 포함될 확률: %.1f%%",probability*100),20,BLUE,true),9);
                add(result,text("학습 모델: Instacart Reorder Logistic Regression (오프라인 실행)",12,MUTED,false),8);
                add(result,text("미국 2017년 식료품 구매 기록으로 학습된 모델의 예측입니다. 가격·예산·할인율은 이 확률 계산에 포함되지 않으며, 실제 한국 사용자에 대한 정확도는 검증되지 않았습니다.",12,MUTED,false),6);
            }catch(Exception e){
                toast("AI 모델을 읽는 중 오류가 발생했습니다: "+e.getMessage());
            }
        }),10);
        
    }

    /** Statistics Korea public API - independent online listings, distinct from KCA retail survey. */
    private void onlinePriceSettings(){
        LinearLayout c=card();
        label(c,"온라인 가격 연결",0);
        add(c,text("통계청 온라인 수집 가격 정보(bpp_openapi): 수집 자료 갱신 주기는 공식 가이드 기준 주 1회입니다. 앱은 하루에 한 번 정도 변경 여부를 확인합니다. 온라인 쇼핑몰 실시간 결제가격은 아닙니다.",12,MUTED,false),6);
        label(c,"공공데이터포털 서비스 인증키",10);
        EditText secret=edit("Decoding 인증키",OnlinePriceSync.key(this),false);
        secret.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        add(c,secret,4);
        label(c,"자동 확인할 품목 코드 (쉼표 구분, 최대 8종)",10);
        EditText codes=edit("예: A011010",OnlinePriceSync.tracked(this),false);add(c,codes,4);
        add(c,text("초기 품목 A011010 = 쌀. 먼저 품목 목록을 불러온 뒤 원하는 코드로 바꿀 수 있습니다. 인증키를 다른 사람과 공유하지 마세요.",12,MUTED,false),5);
        add(c,button("온라인 API 설정 저장",()->{
            String value=secret.getText().toString().trim();String cats=OnlinePriceSync.sanitizedCodes(codes.getText().toString());
            if(!value.isEmpty()&&cats.isEmpty()){toast("유효한 품목 코드를 입력해 주세요.");return;}
            OnlinePriceSync.configure(this,value,cats);
            toast(value.isEmpty()?"인증키 삭제 및 예약 취소":"설정 저장 · 자동 확인 예약 완료");show(13);
        }),9);
        add(c,button("온라인 품목 목록 불러오기",()->{
            if(!OnlinePriceSync.configured(this)){toast("먼저 인증키를 저장해 주세요.");return;}
            toast("서버에서 품목 목록을 확인하고 있어요.");
            OnlinePriceSync.categories(this,r->runOnUiThread(()->{
                if(isFinishing())return;
                new AlertDialog.Builder(this).setTitle(r.ok?"품목 조회 성공":"품목 조회 실패")
                    .setMessage(r.message).setPositiveButton("확인",(d,w)->show(13)).show();
            }));
        }),6);
        add(c,button("최신 가격 확인",()->{
            if(!OnlinePriceSync.configured(this)){toast("먼저 인증키를 저장해 주세요.");return;}
            toast("가격 조회 중입니다. 백그라운드에서 실행돼요.");
            OnlinePriceSync.refresh(this,r->runOnUiThread(()->{
                if(isFinishing())return;
                new AlertDialog.Builder(this).setTitle(r.ok?"가격 조회 완료":"가격 조회 실패")
                    .setMessage(r.message).setPositiveButton("결과 보기",(d,w)->show(1)).show();
            }));
        }),6);
        add(c,button("온라인 가격 목록 확인",()->show(1)),6);
        add(c,text("최근 API 상태: "+OnlinePriceSync.status(this),12,MUTED,false),8);
    }

    private void onlinePricesPanel(){
        LinearLayout c=card();label(c,"온라인 상품 가격",0);
        add(c,text("실제 온라인 수집 가격과 KCA 매장 조사 가격은 합산하지 않습니다. 제공 문서에는 쇼핑몰 URL·실시간 재고가 없으며, 할인·혜택 가격의 적용 조건은 확인이 필요합니다.",12,MUTED,false),5);
        if(!OnlinePriceSync.configured(this)){
            add(c,text("API 키 미등록 · 설정에서 온라인 수집 가격 API를 연결해 주세요.",13,MUTED,false),8);
            add(c,secondaryButton("가격 API 연결하기",()->show(13)),6);return;
        }
        try(OnlinePriceStore store=new OnlinePriceStore(this)){
            add(c,text("저장된 온라인 가격: "+store.countQuotes()+"건 · 상태: "+OnlinePriceSync.status(this),12,BLUE,false),6);
            List<OnlinePriceStore.Category> cats=store.categories("",250);
            if(cats.isEmpty()){
                add(c,text("품목 목록을 먼저 조회해 주세요.",12,MUTED,false),8);
                add(c,button("품목 목록 가져오기",()->{
                    OnlinePriceSync.categories(this,r->runOnUiThread(()->{
                        if(!isFinishing()){toast(r.message);show(1);}
                    }));toast("품목 목록 조회 중입니다.");
                }),6);
                return;
            }
            EditText search=edit("품목명 검색: 쌀, 밀가루, 콩...","",false);add(c,search,7);
            LinearLayout output=vertical();add(c,output,7);
            add(c,button("품목 찾기",()->onlineCategorySearch(search.getText().toString(),output)),6);
            onlineCategorySearch("쌀",output);
        }catch(Exception e){add(c,text("온라인 가격 DB를 열지 못했습니다.",13,Color.RED,false),8);}
    }

    private void onlineCategorySearch(String term,LinearLayout output){
        output.removeAllViews();
        try(OnlinePriceStore store=new OnlinePriceStore(this)){
            List<OnlinePriceStore.Category> list=store.categories(term,18);
            if(list.isEmpty()){add(output,text("해당 품목이 없습니다. 품목명이나 코드를 확인해 주세요.",12,MUTED,false),2);return;}
            for(OnlinePriceStore.Category cat:list){
                add(output,button(cat.name+" ("+cat.code+")",()->showOnlineCategory(cat)),5);
            }
        }catch(Exception e){add(output,text("품목 검색 실패",12,Color.RED,false),5);}
    }

    private void showOnlineCategory(OnlinePriceStore.Category category){
        LinearLayout box=vertical();pad(box,14,8,14,10);
        add(box,text(category.name+" ("+category.code+")",18,NAVY,true),3);
        boolean selected=java.util.Arrays.asList(OnlinePriceSync.tracked(this).split(",")).contains(category.code);
        add(box,text("자동 갱신 대상: "+(selected?"등록됨":"미등록"),12,MUTED,false),5);
        if(!selected)add(box,button("이 품목을 자동 갱신 대상에 추가",()->{
            OnlinePriceSync.addTracked(this,category.code);toast("자동 확인 품목에 추가했어요.");show(1);
        }),7);
        try(OnlinePriceStore store=new OnlinePriceStore(this)){
            List<OnlinePriceStore.Quote> quotes=store.latestQuotes(category.code,30);
            add(box,text("저장된 최신 가격일자: "+store.latestDay(category.code),12,BLUE,true),5);
            if(quotes.isEmpty())add(box,text("저장된 가격이 없습니다. 설정에서 '최근 온라인 가격 지금 갱신'을 실행해 주세요.",12,MUTED,false),7);
            for(OnlinePriceStore.Quote row:quotes){
                LinearLayout offer=vertical();pad(offer,9,8,9,8);
                add(offer,text(row.name,14,NAVY,true),5);
                add(offer,text("판매가 "+won(row.sale)+" · 할인가 "+(row.discount>0?won(row.discount):"없음")+
                    " · 혜택가 "+(row.benefit>0?won(row.benefit):"없음"),12,MUTED,false),5);
                add(offer,text("가격일자 "+row.day+" · 상품 ID "+row.id,11,MUTED,false),4);
                add(offer,button("이 상품 앱 장바구니에 담기",()->{
                    if(SmartCart.add(prefs,row.name,row.estimatedPrice(),1,"온라인 수집 가격 (참고)",row.day)){
                        toast("앱 장바구니에 담았어요. 실제 결제 전 가격을 재확인하세요.");
                    }else toast("이미 담았거나 저장할 수 없습니다.");
                }),4);
                add(box,offer,8);
            }
        }catch(Exception e){add(box,text("조회 실패",12,Color.RED,false),5);}
        ScrollView scroll=new ScrollView(this);scroll.addView(box);
        new AlertDialog.Builder(this).setTitle("온라인 수집 가격").setView(scroll)
            .setNegativeButton("닫기",null).setPositiveButton("장바구니 보기",(d,w)->show(7)).show();
    }

    private void priceAutoUpdateSettings(){
        LinearLayout c=card();
        label(c,"공공 가격 자동 갱신",0);
        add(c,text("무료 한국소비자원 GW API를 하루에 한 번 자동 확인합니다. 최근 금요일 조사일 최대 8회분을 확인하며, 해당 자료가 없으면 기존 오프라인 DB를 그대로 사용합니다.",13,MUTED,false),7);
        label(c,"일반 인증키 (Decoding 원문)",12);
        EditText keyInput=edit("공공데이터포털 인증키",PriceSyncManager.key(this),false);
        keyInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        add(c,keyInput,4);
        label(c,"조회할 판매점 ID (쉼표 구분, 최대 3곳)",12);
        EditText storesInput=edit("예: 697",PriceSyncManager.storeIds(this),false);
        add(c,storesInput,4);
        add(c,text("기본값 697은 이전에 조회된 판매점 ID입니다. 현재도 조사되는 매장인지 보장되지 않습니다. 상품별·판매점별 최신 자료는 제공되는 경우에만 저장됩니다.",12,MUTED,false),8);
        add(c,button("인증키 및 판매점 설정 저장",()->{
            String key=keyInput.getText().toString().trim();
            String stores=storesInput.getText().toString().trim();
            if(!key.isEmpty() && PriceSyncManager.validatedStoreIds(stores).length==0){
                storesInput.setError("판매점 ID를 숫자로 입력하세요.");return;
            }
            PriceSyncManager.save(this,key,stores);
            toast("API 설정을 저장했습니다.");show(13);
        }),10);
        add(c,button("지금 최신 가격 확인",()->{
            if(!PriceSyncManager.configured(this)){toast("먼저 인증키를 저장해 주세요.");return;}
            toast("백그라운드에서 공식 가격 데이터를 확인합니다.");
            PriceSyncManager.refresh(this,result->runOnUiThread(()->{
                if(result.rows>0)resetPriceStore();
                show(13);
                new AlertDialog.Builder(this).setTitle(result.rows>0?"가격 갱신 완료":"가격 갱신 결과")
                    .setMessage(result.message).setPositiveButton("확인",null).show();
            }));
        }),7);
        add(c,button("API 연결 테스트 (2022년 예시 데이터)",()->{
            if(!PriceSyncManager.configured(this)){toast("먼저 인증키를 저장해 주세요.");return;}
            toast("2022년 예시 자료의 응답을 검사 중입니다.");
            PriceSyncManager.testSample(this,result->runOnUiThread(()->
                new AlertDialog.Builder(this).setTitle("API 연결 테스트")
                    .setMessage(result.message).setPositiveButton("확인",null).show()));
        }),7);
        android.content.SharedPreferences sync=getSharedPreferences(PriceSyncManager.SETTINGS_PREFS,MODE_PRIVATE);
        String status=sync.getString("status","아직 갱신 기록이 없습니다.");
        long checked=sync.getLong("checked",0L),updated=sync.getLong("updated",0L);
        java.text.DateFormat dateFormat=java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,java.text.DateFormat.SHORT,Locale.KOREA);
        String checkedText=checked==0?"없음":dateFormat.format(new Date(checked));
        String updatedText=updated==0?"없음":dateFormat.format(new Date(updated));
        add(c,text("마지막 API 확인: "+checkedText+"\n실제 데이터 저장: "+updatedText+"\n상태: "+status,12,MUTED,false),12);
        add(c,text("※ 조회 시 사용자의 인증키가 공공데이터 API로 전송됩니다. 키는 앱 전용 저장소에 보관하며 APK에 하드코딩하지 않습니다. API 데이터가 앱에 적용되는 시점이 실제 판매가격을 보증하지는 않습니다.",11,MUTED,false),9);
        add(c,button("API 인증키 삭제 및 자동 갱신 중지",()->{
            PriceSyncManager.save(this,"",storesInput.getText().toString().trim());
            toast("인증키를 삭제하고 자동 갱신을 중지했습니다.");show(13);
        }),6);
    }

    private void settings(){
        heading("설정", "필요한 것만 바꿔 쓰세요.");
        LinearLayout budgetCard=card();label(budgetCard,"월 쇼핑 예산",0);
        EditText budget=edit("이번 달 예산",String.valueOf(prefs.getInt("budget",100000)),true);
        add(budgetCard,budget,8);
        add(budgetCard,button("예산 저장",()->{
            if(parse(budget)<1){budget.setError("1원 이상 입력해 주세요.");return;}
            prefs.edit().putInt("budget",parse(budget)).apply();refreshAgentAfterDataChange();
            toast("예산을 저장했어요.");show(4);
        }),8);
        demoSettingsPanel();
        LinearLayout ai=card();label(ai,"AI와 알림",0);
        add(ai,secondaryButton("개인화·자동 분석·알림 설정",()->show(12)),8);
        LinearLayout more=card();label(more,"데이터 및 내 기록",0);
        add(more,secondaryButton("관심 상품 · 정기 구매",()->show(9)),7);
        add(more,secondaryButton("구매 내역",()->purchaseHistoryDialog()),5);
        add(more,secondaryButton("외부 가격 API 연결",()->show(13)),5);
        add(more,secondaryButton("기타 도구",()->show(14)),5);
        note(page,"앱 버전 7.4.0",18);
    }
    private void shoppingManageScreen(){
        heading("내 쇼핑", "관심 상품과 구매 기록을 관리해요.");
        LinearLayout c=card();label(c,"상품 관리",0);
        add(c,secondaryButton("관심 상품 · 목표가 설정",()->show(2)),9);
        add(c,secondaryButton("정기 구매 관리",()->show(3)),5);
        LinearLayout orders=card();label(orders,"구매 기록",0);
        note(orders,"장바구니에서 실제 구매를 완료하면 이력과 예산에 반영됩니다.",5);
        add(orders,secondaryButton("이번 달 구매 기록",()->purchaseHistoryDialog()),8);
        add(orders,secondaryButton("쇼핑 주문 단위 기록",()->orderHistoryDialog()),5);
        add(orders,secondaryButton("새 주문 한 번에 등록",()->recordShoppingOrderDialog("",0)),5);
    }
    private void agentAutomationScreen(){
        heading("AI와 알림", "자동 분석과 알림을 관리해요.");
        agentSettingsPanel();
        personalLearningSettingsPanel();
    }
    private void priceApiSettingsScreen(){
        heading("가격 API 연동", "실제 공공데이터 가격 조회 및 자동 갱신을 관리해요.");
        onlinePriceSettings();
        priceAutoUpdateSettings();
        note(page,"API를 매일 조회하더라도 제공기관의 가격 수집 주기에 따라 새 가격이 없을 수 있어요.",14);
    }
    private void presentationToolsScreen(){
        heading("기타 도구", "필요할 때만 사용하는 추가 기능이에요.");
        LinearLayout tools=card();label(tools,"알림·데이터 관리",0);
        add(tools,secondaryButton("알림 테스트",()->notificationTestDialog()),7);
        add(tools,secondaryButton("샘플 구매 기록 불러오기",()->confirmDemo()),5);
        add(tools,secondaryButton("할인 계산기",()->show(10)),5);
        LinearLayout advanced=card();label(advanced,"고급 도구",0);
        add(advanced,secondaryButton("가상 가격 상세 보기",()->openDemoPrices()),7);
        add(advanced,secondaryButton("설정 초기화",()->new AlertDialog.Builder(this)
            .setTitle("설정 초기화").setMessage("환경설정과 관심 상품을 초기화할까요? 구매 기록이 영향을 받을 수 있어요.")
            .setNegativeButton("취소",null).setPositiveButton("초기화",(d,w)->{prefs.edit().clear().apply();show(4);}).show()),5);
    }
    /** Single-item purchases also form a new shopping order for the AI feature. */
    private void appendPurchase(String name,int price,String type){
        java.util.List<ShoppingOrderHistory.Item> items=new ArrayList<>();
        items.add(new ShoppingOrderHistory.Item(name,price));
        if(!ShoppingOrderHistory.saveOrder(prefs,items,today(),type))
            toast("구매 기록을 저장하지 못했습니다.");
        else refreshAgentAfterDataChange();
    }
    private void purchaseHistoryDialog(){
        JSONArray purchases=readArray("purchases");
        LinearLayout list=vertical();pad(list,18,10,18,10);
        label(list,"이번 달 누적 지출: "+won(sumSpent()),0);
        if(purchases.length()==0) add(list,text("아직 구매 기록이 없습니다. 관심 상품 또는 정기 구매에서 기록해보세요.",13,MUTED,false),12);
        for(int i=purchases.length()-1;i>=0&&i>=purchases.length()-30;i--){
            JSONObject row=purchases.optJSONObject(i);if(row==null)continue;
            LinearLayout box=vertical();pad(box,10,9,10,9);box.setBackground(shape(BG,10));
            String label=row.optString("name","이전 구매 기록");
            add(box,text(label+" · "+row.optString("type","구매"),14,NAVY,true),0);
            add(box,text(row.optString("date")+"   "+won(row.optInt("price")),13,MUTED,false),5);
            add(list,box,8);
        }
        ScrollView scroll=new ScrollView(this);scroll.addView(list);
        new AlertDialog.Builder(this).setTitle("구매 내역").setView(scroll).setPositiveButton("닫기",null).show();
    }
    private void confirmDemo(){
        new AlertDialog.Builder(this).setTitle("샘플 데이터 불러오기")
            .setMessage("기존 저장 데이터가 모두 지워집니다. 과거 쇼핑 9회와 오늘 쇼핑 1회, 실제 조사 상품 관심 목록을 포함한 샘플 데이터로 대체할까요?")
            .setNegativeButton("취소",null).setPositiveButton("불러오기",(d,w)->{loadDemo();show(0);}).show();
    }
    private void loadDemo(){
        prefs.edit().clear().apply();
        prefs.edit().putInt("budget",100000)
            .putBoolean("watch_0",true).putBoolean("watch_1",true)
            .putInt("target_0",23000).putInt("price_0",21900)
            .putInt("target_1",32000).putInt("price_1",31900)
            .putString("item","쌀 10kg").putInt("days",30).putInt("limit",35000)
            .putString("last",today()).putLong("lastMillis",System.currentTimeMillis()).apply();
        String[] past={"2026-10-01","2026-10-07","2026-10-14","2026-10-21",today()};
        int[] values={28000,26700,24500,23000,21900};
        JSONArray records=new JSONArray();
        for(int i=0;i<values.length;i++){
            JSONObject o=new JSONObject();
            try{o.put("date",past[i]);o.put("price",values[i]);records.put(o);}catch(Exception ignored){}
        }
        prefs.edit().putString("history_0",records.toString()).apply();
        // Ten distinct shopping sessions. Past sessions are excluded from this month's spend
        // because their dates are in earlier months. The last session is today's spending.
        String[] demoItems={"햇반(210g)","진라면 순한맛(5개입)","삼다수(2L*6개)"};
        for(int i=0;i<9;i++){
            Calendar previousOrder=Calendar.getInstance();
            previousOrder.add(Calendar.MONTH,-(9-i));
            String day=new SimpleDateFormat("yyyy-MM-dd",Locale.KOREA).format(previousOrder.getTime());
            List<ShoppingOrderHistory.Item> items=new ArrayList<>();
            if(i!=3) items.add(new ShoppingOrderHistory.Item(demoItems[0],1750));
            if(i%2==0) items.add(new ShoppingOrderHistory.Item(demoItems[1],3800));
            if(i%3==0) items.add(new ShoppingOrderHistory.Item(demoItems[2],7900));
            ShoppingOrderHistory.saveOrder(prefs,items,day,"샘플 구매 기록",true);
        }
        List<ShoppingOrderHistory.Item> lastOrder=new ArrayList<>();
        lastOrder.add(new ShoppingOrderHistory.Item("즉석밥 24개",21900));
        lastOrder.add(new ShoppingOrderHistory.Item("쌀 10kg",31900));
        ShoppingOrderHistory.saveOrder(prefs,lastOrder,today(),"오늘 쇼핑",true);
        ConsumerPriceStore store=getPriceStore();
        JSONArray official=new JSONArray();
        String[] demoWatch={"햇반(210g)","진라면 순한맛(5개입)","삼다수(2L*6개)"};
        if(store!=null) for(String product:demoWatch){
            ConsumerPriceStore.PriceSummary snap=store.summary(product,store.latestDateFor(product));
            if(snap==null) continue;
            JSONObject obj=new JSONObject();
            try {obj.put("name",product);obj.put("target",snap.minimum+100);official.put(obj);}
            catch(Exception ignored){}
        }
        prefs.edit().putString("official_watch",official.toString()).apply();
        refreshAgentAfterDataChange();
        toast("샘플 구매 기록과 관심 상품을 불러왔습니다.");
    }
    // 한국소비자원 조사 가격 데이터: CSV를 SQLite로 변환해 앱 assets에 포함했습니다.
    private void officialPricePanel() {
        LinearLayout card = card();
        label(card,"한국소비자원 생필품 조사 가격",0);
        ConsumerPriceStore priceStore=getPriceStore();
        String newest=priceStore==null?"확인 불가":priceStore.latestDate();
        add(card,text("출처: 한국소비자원 · 데이터에 포함된 가장 최근 조사일 "+newest+
            "\n저장된 조사 가격이며 실시간 쇼핑몰 결제가격이 아닙니다.",12,MUTED,false),7);
        EditText keyword = edit("상품명 검색 (예: 햇반, 진라면)","햇반",false);
        add(card,keyword,12);
        LinearLayout results = vertical();
        add(card,results,12);
        add(card,button("실제 조사 상품 검색",()->searchOfficialPrices(keyword.getText().toString(),results)),8);
        searchOfficialPrices("햇반",results);
    }

    private void searchOfficialPrices(String keyword, LinearLayout results) {
        results.removeAllViews();
        ConsumerPriceStore store=getPriceStore();
        if(store==null){ add(results,text("가격 데이터 로드 실패. 앱을 다시 실행해 주세요.",13,Color.RED,false),4);return; }
        java.util.List<String> found=store.searchProducts(keyword,14);
        add(results,text("검색 결과 "+found.size()+"건"+(found.size()==14?" (최대 14건 표시)":""),13,NAVY,true),0);
        if(found.isEmpty()) {add(results,text("검색 결과가 없습니다. 상품명 일부로 다시 검색하세요.",13,MUTED,false),7);return;}
        for(String name:found) {
            add(results,button(name,()->showOfficialDetail(name,results)),6);
        }
    }

    private void showOfficialDetail(String product, LinearLayout output) {
        ConsumerPriceStore store=getPriceStore();
        if(store==null)return;
        String latest=store.latestDateFor(product);
        ConsumerPriceStore.PriceSummary current=store.summary(product,latest);
        output.removeAllViews();
        add(output,button("← 검색 결과로 돌아가기",()->show(1)),0);
        add(output,text(product,18,NAVY,true),12);
        if(current==null){add(output,text("해당 조사일의 가격이 없습니다.",13,MUTED,false),6);return;}
        add(output,text("조사일: "+latest+" · 조사 판매업소 "+current.offers+"곳",12,MUTED,false),6);
        add(output,text("최저 조사 가격: "+won(current.minimum),20,BLUE,true),8);
        add(output,text("평균: "+won(current.average)+" / 최고: "+won(current.maximum),13,NAVY,false),5);
        String previous=store.previousDateFor(product);
        ConsumerPriceStore.PriceSummary before=store.summary(product,previous);
        if(before!=null) {
            int diff=current.minimum-before.minimum;
            add(output,text("지난 조사일("+previous+") 최저: "+won(before.minimum)+
                " · 최저가 변화: "+(diff>0?"+":"")+NumberFormat.getIntegerInstance(Locale.KOREA).format(diff)+"원",12,MUTED,false),8);
            add(output,text("※ 조사일별 최저가는 서로 다른 매장의 가격일 수 있습니다.",11,MUTED,false),4);
        }
        int remaining=prefs.getInt("budget",100000)-sumSpent();
        add(output,text("이번 달 남은 예산: "+won(Math.max(0,remaining))+" · "+
            (current.minimum<=remaining?"최저 조사 가격 기준 예산 충족":"예산 부족"),13,NAVY,true),12);
        add(output,button("관심 상품에 등록",()->saveOfficialWatch(product,current.minimum)),10);
        add(output,button("이 상품으로 AI 추천 확인",()->{
            saveOfficialWatchIfMissing(product,current.minimum);
            show(5);
        }),5);
        add(output,button("최저 조사 가격으로 구매 기록하기",()->buyOfficialProduct(product,current.minimum)),5);
        add(output,text("최저가 판매업소 (최대 18곳)",15,NAVY,true),15);
        java.util.List<ConsumerPriceStore.PriceOffer> offers=store.cheapestStores(product,latest,18);
        int rank=0;
        for(ConsumerPriceStore.PriceOffer offer:offers) {
            rank++;
            String detail=rank+". "+offer.store+" · "+won(offer.price);
            if(offer.sale)detail+=" · 세일 표시";
            if(offer.onePlusOne)detail+=" · 1+1 표시";
            add(output,text(detail,13,NAVY,false),9);
            add(output,text("유통 유형: "+offer.category,11,MUTED,false),2);
        }
        add(output,text("※ 매장 방문 시점의 실제 판매가·재고·할인 적용 여부는 다를 수 있습니다. 배송비·회원 할인은 이 데이터에 포함되지 않습니다.",12,MUTED,false),16);
    }

    private void saveOfficialWatch(String name,int price) {
        JSONArray arr=readArray("official_watch");
        for(int i=0;i<arr.length();i++) {
            JSONObject x=arr.optJSONObject(i);
            if(x!=null && name.equals(x.optString("name"))) {
                toast("이미 관심 상품으로 등록되어 있습니다."); return;
            }
        }
        JSONObject obj=new JSONObject();
        try {obj.put("name",name);obj.put("target",price);arr.put(obj);}
        catch(Exception ex){ toast("등록에 실패했습니다.");return; }
        prefs.edit().putString("official_watch",arr.toString()).apply();
        refreshAgentAfterDataChange();
        toast("실제 조사 상품이 관심 목록에 등록되었습니다.");
    }

    private void officialWatchPanel() {
        JSONArray arr=readArray("official_watch");
        if(arr.length()==0)return;
        add(page,text("실제 조사 가격 관심 상품",19,NAVY,true),18);
        ConsumerPriceStore store=getPriceStore();
        if(store==null)return;
        for(int i=0;i<arr.length();i++) {
            JSONObject obj=arr.optJSONObject(i);if(obj==null)continue;
            String name=obj.optString("name");int target=obj.optInt("target");
            String surveyDay=store.latestDateFor(name);
            ConsumerPriceStore.PriceSummary snap=store.summary(name,surveyDay);
            if(snap==null)continue;
            LinearLayout card=card();
            add(card,text(name,16,NAVY,true),0);
            add(card,text(surveyDay+" 최저 조사 가격: "+won(snap.minimum),15,BLUE,true),7);
            add(card,text("내 목표가: "+won(target),13,NAVY,false),5);
            boolean reached=snap.minimum<=target;
            add(card,text(reached?"목표 가격 이하 (조사일 기준)":"목표 가격보다 "+won(snap.minimum-target)+" 높음",
                13,reached?Color.rgb(19,133,85):MUTED,true),7);
            add(card,button("목표 가격 변경",()->editOfficialGoal(name,target)),8);
        add(card,button("AI 재구매 분석 보기",()->show(5)),5);
            add(card,button("관심 목록에서 삭제",()->removeOfficialWatch(name)),5);
        }
    }

    private void editOfficialGoal(String name,int oldTarget) {
        EditText edit=edit("목표 가격 (원)",String.valueOf(oldTarget),true);
        LinearLayout layout=vertical();pad(layout,18,8,18,4);add(layout,edit,0);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("목표 가격 설정 · "+name)
            .setView(layout).setNegativeButton("취소",null).setPositiveButton("저장",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            int target=parse(edit);
            if(target<1){edit.setError("1원 이상 입력하세요.");return;}
            JSONArray arr=readArray("official_watch");
            for(int i=0;i<arr.length();i++){
                JSONObject obj=arr.optJSONObject(i);
                if(obj!=null&&name.equals(obj.optString("name"))){
                    try{obj.put("target",target);}catch(Exception ignored){}
                }
            }
            prefs.edit().putString("official_watch",arr.toString()).apply();
            refreshAgentAfterDataChange();
            dialog.dismiss();show(2);
        }));
        dialog.show();
    }

    private void removeOfficialWatch(String name) {
        JSONArray saved=readArray("official_watch");JSONArray next=new JSONArray();
        for(int i=0;i<saved.length();i++){
            JSONObject x=saved.optJSONObject(i);
            if(x!=null&&!name.equals(x.optString("name"))) next.put(x);
        }
        prefs.edit().putString("official_watch",next.toString()).apply();refreshAgentAfterDataChange();show(2);
    }

    private void buyOfficialProduct(String product,int surveyedPrice) {
        EditText input=edit("실제 구매 금액 (원)",String.valueOf(surveyedPrice),true);
        LinearLayout layout=vertical();pad(layout,20,8,20,4);
        add(layout,text("조사 가격은 실제 결제가격이 아닙니다. 실제로 지불한 금액을 확인하고 수정하세요.",13,MUTED,false),0);
        add(layout,input,8);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("구매 지출 기록")
           .setView(layout).setNegativeButton("취소",null).setPositiveButton("기록",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            int paid=parse(input);
            if(paid<1){input.setError("실제 구매 금액을 입력하세요.");return;}
            appendPurchase(product,paid,"참가격 상품 구매");
            dialog.dismiss();toast("이번 달 지출에 "+won(paid)+"을 기록했어요.");show(1);
        }));
        dialog.show();
    }

    /** AI input values are generated from itemized ORDER HISTORY, never elapsed days. */
    private static final class Recommendation {
        String name;
        int price, target;
        ShoppingOrderHistory.Stats stats;
        double probability = -1.0;
        Recommendation(String n, int p, int t, ShoppingOrderHistory.Stats s) {
            name=n;price=p;target=t;stats=s;
        }
    }

    private void saveOfficialWatchIfMissing(String product, int price) {
        JSONArray arr=readArray("official_watch");
        for(int i=0;i<arr.length();i++) {
            JSONObject obj=arr.optJSONObject(i);
            if(obj!=null && product.equals(obj.optString("name"))) return;
        }
        saveOfficialWatch(product,price);
    }

    private void aiRecommendationScreen() {
        heading("AI 자동 구매 추천", "구매 이력 × 한국소비자원 조사 가격 × 남은 예산");
        int remaining=prefs.getInt("budget",100000)-sumSpent();
        LinearLayout overview=card();
        label(overview,"AI 에이전트 분석 상태",0);
        add(overview,text("기록된 쇼핑 주문 "+ShoppingOrderHistory.countOrders(prefs)+"회 · 남은 월 예산 "+won(Math.max(0,remaining)),16,BLUE,true),8);
        add(overview,text("Kaggle 사전 학습 모델에 기기 내 개인화 학습을 결합합니다. 목표가·예산 조건은 별도 규칙으로 판단해요.",13,MUTED,false),7);
        PersonalizationManager.Snapshot personalSnapshot=PersonalizationManager.getSnapshot(prefs);
        add(overview,text("개인화 학습: 전체 확인 주문 "+personalSnapshot.completeOrders+"회 · 정답 예제 "+personalSnapshot.examples+
            "개 · 적용 비중 "+String.format(Locale.KOREA,"%.0f%%",personalSnapshot.influence*100),12,BLUE,true),7);
        add(overview,button("AI 쇼핑 계획·자동 생성 목록 보기",()->show(6)),11);
        add(overview,button("지금 쇼핑 에이전트 실행",()->runAgentNow(true)),6);
        add(overview,button("여러 상품을 한 번의 쇼핑으로 기록",()->recordShoppingOrderDialog("",0)),7);
        add(overview,button("쇼핑 주문 내역 확인",()->orderHistoryDialog()),6);
        add(overview,button("마지막 쇼핑 주문 취소",()->confirmUndoLastOrder()),6);

        ConsumerPriceStore store=getPriceStore();
        if(store==null) {
            add(page,text("조사 가격 데이터베이스를 불러오지 못했습니다.",14,Color.RED,false),15);
            return;
        }
        JSONArray saved=readArray("official_watch");
        add(page,text("관심 상품별 AI 분석",20,NAVY,true),22);
        add(page,text("상품별 최근 조사일을 기준으로 분석합니다. 데이터의 최신 조사일: "+store.latestDate()+" · 실시간 결제가격이 아닙니다.",12,MUTED,false),5);
        if(saved.length()==0) {
            LinearLayout empty=card();
            add(empty,text("아직 한국소비자원 조사 상품을 등록하지 않았어요.",14,NAVY,true),0);
            add(empty,text("상품 비교 화면에서 실제 조사 상품을 검색한 뒤 관심 목록에 추가해 주세요.",13,MUTED,false),7);
            add(empty,button("가격 검색하러 가기",()->show(1)),10);
        }
        ReorderPredictor model=null;
        try { model=new ReorderPredictor(this); }
        catch(Exception e){
            add(page,text("AI 모델 파일 오류: "+e.getMessage(),12,Color.RED,false),8);
        }
        List<Recommendation> recommends=new ArrayList<>();
        for(int i=0;i<saved.length();i++){
            JSONObject row=saved.optJSONObject(i);if(row==null)continue;
            String name=row.optString("name");
            String surveyDay=store.latestDateFor(name);
            ConsumerPriceStore.PriceSummary snap=store.summary(name,surveyDay);
            if(snap==null)continue;
            ShoppingOrderHistory.Stats clean=ShoppingOrderHistory.completedStats(prefs,name);
            Recommendation r=new Recommendation(name,snap.minimum,row.optInt("target"),
                clean.canPredict()?clean:ShoppingOrderHistory.stats(prefs,name));
            if(model!=null && r.stats.canPredict()) {
                try {r.probability=PersonalizationManager.predict(model,prefs,name,personalSnapshot).adjusted;}
                catch(Exception ignored) {r.probability=-1.0;}
            }
            recommends.add(r);
        }
        Collections.sort(recommends,(a,b)->Double.compare(b.probability,a.probability));
        for(Recommendation r:recommends) {
            LinearLayout c=card();
            add(c,text(r.name,17,NAVY,true),0);
            add(c,text("현재 조사 최저가 "+won(r.price)+" · 내 목표가 "+won(r.target),14,BLUE,true),7);
            if(r.probability<0) {
                add(c,text("AI 분석 대기 · 구매 기록이 부족합니다.",14,MUTED,true),9);
                add(c,text("이 상품을 구매한 주문이 1회 이상이고, 전체 쇼핑 주문이 3회 이상이면 분석할 수 있어요.",12,MUTED,false),5);
            } else {
                add(c,text(String.format(Locale.KOREA,"다음 주문의 AI 재구매 예측: %.1f%%",r.probability*100),17,BLUE,true),9);
                add(c,text("전체 "+r.stats.priorOrders+"회 중 이 상품 "+r.stats.purchaseOrders+
                    "회 구매 · 마지막 구매 이후 "+r.stats.ordersSinceLast+"회 쇼핑",12,MUTED,false),5);
            }
            String decision;
            if(r.price>remaining) decision="보류 · 남은 월 예산으로는 구매하기 어려움";
            else if(r.target>0 && r.price>r.target) decision="관찰 · 설정한 목표 가격을 초과함";
            else if(r.probability<0) decision="분석 대기 · AI 구매 이력 부족";
            else if(r.probability>=0.50) decision="구매 우선 검토 · 재구매 예측과 가격·예산 조건 충족";
            else decision="관찰 · 재구매 가능성이 아직 낮게 예측됨";
            boolean favorable=decision.startsWith("구매 우선");
            add(c,text(decision,14,favorable?Color.rgb(19,133,85):MUTED,true),9);
            add(c,button("이 상품을 쇼핑 주문에 기록",()->recordShoppingOrderDialog(r.name,r.price)),9);
        }
        add(page,text("※ AI 확률은 Instacart의 해외 식료품 재구매 패턴으로 학습한 결과입니다. 국내 구매 행동에서의 성능은 검증되지 않았습니다. '구매 우선 검토'는 확률 50% 이상과 가격·예산 조건을 조합한 앱의 규칙이며 자동 구매를 의미하지 않습니다.",12,MUTED,false),16);
        add(page,text("※ 기존 버전에서 주문 번호 없이 기록된 지출은 월 예산에는 반영되지만 AI 입력값에는 포함되지 않습니다. 샘플 이력은 설정 → 샘플 데이터 불러오기에서 만들 수 있습니다.",12,MUTED,false),8);
    }

    private void recordShoppingOrderDialog(String prefillName,int prefillPrice) {
        final List<ShoppingOrderHistory.Item> basket=new ArrayList<>();
        LinearLayout content=vertical();pad(content,20,8,20,5);
        add(content,text("한 번의 쇼핑에서 구매한 상품들을 차례대로 추가한 다음 아래 '이번 쇼핑 저장'을 누르세요.",13,MUTED,false),0);
        CheckBox complete=new CheckBox(this);
        complete.setText("이번 주문에서 구매한 모든 상품을 빠짐없이 입력했습니다 (AI 개인화 학습)");
        complete.setChecked(false);
        add(content,complete,8);
        add(content,text("일부 상품만 입력했다면 체크하지 마세요. 체크하지 않은 주문은 지출과 일반 예측에만 반영되고 개인화 학습의 정답으로 사용되지 않습니다.",12,MUTED,false),4);
        label(content,"상품명 (관심 상품의 이름과 동일하게 입력)",10);
        EditText name=edit("예: 햇반(210g)",prefillName,false);
        add(content,name,4);
        label(content,"실제 결제 금액 (원)",10);
        EditText amount=edit("예: 1500",prefillPrice>0?String.valueOf(prefillPrice):"",true);
        add(content,amount,4);
        LinearLayout list=vertical();add(content,list,10);
        TextView count=text("추가한 상품: 0개",13,NAVY,true);add(list,count,0);
        add(content,button("+ 이 상품을 주문에 추가",()->{
            String product=name.getText().toString().trim();int price=parse(amount);
            if(product.isEmpty()){name.setError("상품명을 입력하세요.");return;}
            if(price<1){amount.setError("1원 이상의 가격이 필요해요.");return;}
            for(ShoppingOrderHistory.Item item:basket){
                if(product.equals(item.name)){toast("한 주문의 같은 상품은 한 번만 추가해 주세요.");return;}
            }
            basket.add(new ShoppingOrderHistory.Item(product,price));
            int total=0;StringBuilder details=new StringBuilder();
            for(ShoppingOrderHistory.Item item:basket){
                total+=item.price;
                details.append("• ").append(item.name).append(" · ").append(won(item.price)).append("\n");
            }
            list.removeAllViews();
            add(list,text("추가한 상품: "+basket.size()+"개 · 합계 "+won(total),14,BLUE,true),0);
            add(list,text(details.toString().trim(),12,NAVY,false),6);
            name.setText("");amount.setText("");
        }),11);
        ScrollView scroll=new ScrollView(this);scroll.addView(content);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("쇼핑 주문 기록")
            .setView(scroll).setNegativeButton("취소",null)
            .setPositiveButton("이번 쇼핑 저장",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(basket.isEmpty()){toast("상품을 하나 이상 추가해 주세요.");return;}
            if(!ShoppingOrderHistory.saveOrder(prefs,basket,today(),"쇼핑 주문",complete.isChecked())){
                toast("주문 기록을 저장하지 못했습니다.");return;
            }
            dialog.dismiss();refreshAgentAfterDataChange();toast("쇼핑 주문 1회가 기록되었습니다.");show(5);
        }));
        dialog.show();
    }

    private void orderHistoryDialog() {
        JSONArray orders=ShoppingOrderHistory.getOrders(prefs);
        LinearLayout list=vertical();pad(list,16,7,16,12);
        add(list,text("쇼핑 주문 "+orders.length()+"건 · 앱에서 기록한 주문 회차만 표시",13,MUTED,false),0);
        if(orders.length()==0) add(list,text("아직 주문 회차 기록이 없습니다.",13,MUTED,false),10);
        for(int i=orders.length()-1;i>=0 && i>=orders.length()-12;i--){
            JSONObject order=orders.optJSONObject(i);if(order==null)continue;
            JSONArray items=order.optJSONArray("items");if(items==null)continue;
            int total=0;StringBuilder description=new StringBuilder();
            for(int j=0;j<items.length();j++){
                JSONObject row=items.optJSONObject(j);if(row==null)continue;
                total+=row.optInt("price");
                if(j>0) description.append(" · ");
                description.append(row.optString("name"));
            }
            LinearLayout itemBox=vertical();pad(itemBox,12,11,12,11);itemBox.setBackground(shape(BG,10));
            add(itemBox,text("주문 #"+order.optLong("id")+" · "+order.optString("date")+" · "+won(total)
                +(order.optBoolean("complete_for_learning",false)?" · 학습 확인":" · 일부/기존 기록"),13,NAVY,true),0);
            add(itemBox,text(description.toString(),12,MUTED,false),5);
            add(list,itemBox,8);
        }
        ScrollView sc=new ScrollView(this);sc.addView(list);
        new AlertDialog.Builder(this).setTitle("쇼핑 주문 내역")
            .setView(sc).setPositiveButton("닫기",null).show();
    }

    private void confirmUndoLastOrder() {
        JSONArray orders=ShoppingOrderHistory.getOrders(prefs);
        if(orders.length()==0){toast("취소할 쇼핑 주문이 없습니다.");return;}
        JSONObject last=orders.optJSONObject(orders.length()-1);
        String when=last==null?"최근":last.optString("date","최근");
        new AlertDialog.Builder(this).setTitle("최근 쇼핑 주문 취소")
            .setMessage(when+"에 등록한 마지막 주문과 해당 주문의 지출 내역을 삭제할까요? 이 작업은 되돌릴 수 없습니다.")
            .setNegativeButton("유지",null)
            .setPositiveButton("주문 취소",(d,w)->{
                if(ShoppingOrderHistory.undoLastOrder(prefs)){
                    refreshAgentAfterDataChange();toast("마지막 주문 및 해당 지출 기록을 취소했습니다.");show(5);
                }else toast("주문 취소에 실패했습니다.");
            }).show();
    }

    private void agentHomeBriefing() {
        JSONObject plan=ShoppingAgentEngine.getPlan(this);
        LinearLayout card=card();label(card,"AI 쇼핑 에이전트 · 자동 브리핑",0);
        if(plan.has("generated_at")) {
            int count=plan.optInt("selected_count");
            add(card,text(count==0?"현재 자동 추천 쇼핑 목록이 비어 있어요.":
                "구매 후보 "+count+"종 · 예상 합계 "+won(plan.optInt("total")),16,BLUE,true),8);
            add(card,text("분석 시각: "+formatTime(plan.optLong("generated_at"))+
                "\n조사 가격은 현재 결제가와 다를 수 있습니다.",12,MUTED,false),6);
            JSONArray items=plan.optJSONArray("items");
            int shown=0;
            if(items!=null)for(int i=0;i<items.length() && shown<3;i++) {
                JSONObject obj=items.optJSONObject(i);
                if(obj!=null && obj.optBoolean("selected")) {
                    add(card,text("• "+obj.optString("name")+" · "+won(obj.optInt("price")),13,NAVY,false),6);
                    shown++;
                }
            }
        } else {
            add(card,text("아직 쇼핑 계획이 없습니다. 관심 상품을 등록한 뒤 AI를 실행해보세요.",14,MUTED,false),8);
        }
        add(card,button("AI 쇼핑 계획 자세히 보기",()->show(6)),10);
        add(card,button("지금 자동 분석 실행",()->runAgentNow(true)),5);
    }

    private String formatTime(long time) {
        if(time<=0)return "아직 없음";
        return java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,
            java.text.DateFormat.SHORT,Locale.KOREA).format(new Date(time));
    }

    private void agentSettingsPanel() {
        LinearLayout c=card();label(c,"AI 에이전트 자동 실행",0);
        add(c,text("기기에서 하루에 한 번 정도 주문 이력과 조사 가격을 분석해 쇼핑 계획을 자동으로 저장합니다. 실제 구매나 결제는 하지 않습니다.",13,MUTED,false),7);
        CheckBox automatic=new CheckBox(this);
        automatic.setText("백그라운드 자동 분석 사용");
        automatic.setChecked(AgentSchedule.enabled(this));
        add(c,automatic,10);
        automatic.setOnCheckedChangeListener((btn,checked)->{
            AgentSchedule.setEnabled(this,checked);
            toast(checked?"일일 분석 작업을 예약했습니다.":"백그라운드 자동 분석을 중지했습니다.");
        });
        CheckBox notify=new CheckBox(this);
        notify.setText("추천 목록 변경 시 알림 받기");
        notify.setChecked(prefs.getBoolean("agent_notify",false));
        add(c,notify,4);
        notify.setOnCheckedChangeListener((btn,checked)->{
            if(!checked) {prefs.edit().putBoolean("agent_notify",false).apply();return;}
            if(Build.VERSION.SDK_INT>=33 && !AgentNotifications.permitted(this)) {
                notify.setChecked(false);
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},4104);
            } else prefs.edit().putBoolean("agent_notify",true).apply();
        });
        add(c,text("처음 실행하거나 사용자가 직접 분석한 경우에는 알림을 보내지 않습니다. 백그라운드 실행 중 추천 목록이 달라질 때만 알림을 보냅니다.",12,MUTED,false),8);
        add(c,text("마지막 분석: "+formatTime(prefs.getLong("agent_last_run",0L)),12,NAVY,false),9);
        CheckBox cartAuto=new CheckBox(this);
        cartAuto.setText("AI 추천 분석 후 장바구니 자동 담기 (기존 수량 유지)");
        cartAuto.setChecked(prefs.getBoolean("agent_cart_auto_v6",false));
        add(c,cartAuto,8);
        cartAuto.setOnCheckedChangeListener((b,on)->prefs.edit().putBoolean("agent_cart_auto_v6",on).apply());
        add(c,button("지금 에이전트 분석 실행",()->runAgentNow(true)),7);
        add(c,button("AI 활동 기록 보기",()->agentActivityDialog()),5);
        add(c,button("알림 테스트 및 설정 확인",()->notificationTestDialog()),5);
        add(c,button("7일 추천 보류 전체 해제",()->{
            ShoppingAgentEngine.clearSnooze(this);runAgentNow(true);
        }),5);
    }

    private void agentActivityDialog() {
        JSONArray logs=ShoppingAgentEngine.getActivity(this);
        LinearLayout layout=vertical();pad(layout,16,10,16,12);
        if(logs.length()==0)add(layout,text("아직 분석 기록이 없습니다.",13,MUTED,false),0);
        for(int i=0;i<logs.length();i++) {
            JSONObject row=logs.optJSONObject(i);if(row==null)continue;
            add(layout,text(formatTime(row.optLong("when"))+"\n"+row.optString("message"),13,NAVY,false),i==0?0:12);
        }
        ScrollView scroll=new ScrollView(this);scroll.addView(layout);
        new AlertDialog.Builder(this).setTitle("에이전트 활동 기록")
            .setView(scroll).setPositiveButton("닫기",null).show();
    }

    private void agentPlanScreen() {
        heading("AI 추천", "내 구매 습관에 맞는 상품을 찾아줘요.");
        LinearLayout top=card();label(top,"쇼핑 비서",0);
        note(top,"원하는 상품이나 예산을 자연스럽게 이야기해 보세요.",5);
        add(top,button("쇼핑 비서에게 말하기",()->show(8)),9);
        add(top,secondaryButton("AI 추천 새로고침",()->runAgentNow(true)),5);

        JSONObject plan=ShoppingAgentEngine.getPlan(this);
        LinearLayout summary=card();label(summary,"추천 상품",0);
        if(!plan.has("items")){
            note(summary,"아직 추천 결과가 없어요. 관심 상품을 등록한 뒤 분석해 보세요.",7);
            add(summary,secondaryButton("관심 상품 찾기",()->show(1)),10);
            add(summary,button("예산·분류로 바로 추천받기",()->quickRecommendationDialog()),7);
            if(EmbeddedDemoManager.enabled(this))mountLiveDemoPanel(6);
            return;
        }
        int count=plan.optInt("selected_count"), total=plan.optInt("total");
        add(summary,text(count+"개 상품  ·  "+won(total),21,BLUE,true),7);
        note(summary,"마지막 분석 "+formatTime(plan.optLong("generated_at")),4);
        if(count>0)add(summary,button("추천 상품 장바구니에 담기",()->{
            int n=SmartCart.importPlan(prefs,ShoppingAgentEngine.getPlan(this));
            toast(n+"개 상품을 새로 담았어요.");show(7);
        }),10);
        JSONArray items=plan.optJSONArray("items");int shown=0;
        if(items!=null)for(int i=0;i<items.length();i++){
            JSONObject obj=items.optJSONObject(i);
            if(obj==null || !obj.optBoolean("selected"))continue;
            if(shown++>=5)break;
            LinearLayout item=card();
            add(item,text(obj.optString("name"),16,NAVY,true),0);
            add(item,text(won(obj.optInt("price"))+" · 재구매 예측 "+
                String.format(Locale.KOREA,"%.0f%%",obj.optDouble("probability")*100),13,BLUE,false),5);
            add(item,secondaryButton("추천 이유",()->agentRecommendationDialog(obj)),8);
        }
        if(count==0){
            note(summary,"관심 상품의 구매 이력·목표가·가격 조사일 조건 때문에 후보가 없을 수 있어요. 아래에서 전체 상품 DB를 기준으로 추천받을 수 있어요.",9);
            add(summary,button("전체 상품에서 조건별 추천받기",()->quickRecommendationDialog()),8);
        }
        if(EmbeddedDemoManager.enabled(this))mountLiveDemoPanel(6);
        LinearLayout details=card();label(details,"더 알아보기",0);
        add(details,secondaryButton("AI 활동 기록",()->agentActivityDialog()),7);
        add(details,secondaryButton("개인화 학습 및 알림 설정",()->show(12)),5);
        note(details,"재구매 확률은 과거 주문 패턴에 기반한 추정치로, 실제 구매 필요성을 보장하지 않아요. 구매 이력이 부족할 땐 예산·분류 추천을 이용할 수 있어요.",10);
    }
    private void agentRecommendationDialog(JSONObject item){
        String name=item.optString("name");
        String reason=item.optString("reason","분석 근거를 확인할 수 없어요.");
        new AlertDialog.Builder(this).setTitle(name)
            .setMessage("AI 추천 이유\n\n"+reason+"\n\n조사 가격 "+won(item.optInt("price"))+" · 조사일 "+item.optString("day"))
            .setNegativeButton("닫기",null)
            .setPositiveButton("7일간 보류",(d,w)->{
                ShoppingAgentEngine.snooze(this,name);runAgentNow(true);
            }).show();
    }
    // ===== In-app presentation mode (main tabs, not a separate activity) =====
    private void scheduleDemoTick(){
        liveDemoHandler.removeCallbacks(liveDemoTick);
        if(demoVisible && !demoBusy && EmbeddedDemoManager.enabled(this))
            liveDemoHandler.postDelayed(liveDemoTick,EmbeddedDemoManager.interval(this)*1000L);
    }
    private void runDemoOperation(boolean forced,String scenario,boolean requestedByUser){
        if(demoBusy){if(requestedByUser)toast("이전 시뮬레이션 분석이 진행 중이에요.");return;}
        if(!EmbeddedDemoManager.enabled(this)){
            if(requestedByUser)toast("설정에서 가상 가격 자동 변동을 켜 주세요.");
            return;
        }
        demoBusy=true;liveDemoHandler.removeCallbacks(liveDemoTick);
        new Thread(()->{
            String error=null;DemoAgentCoordinator.Report report=null;
            try{
                if(scenario!=null)report=EmbeddedDemoManager.scenario(this,scenario);
                else report=EmbeddedDemoManager.tick(this,forced);
            }catch(Exception e){error=e.getClass().getSimpleName()+": "+e.getMessage();}
            final String failure=error;final DemoAgentCoordinator.Report outcome=report;
            runOnUiThread(()->{
                demoBusy=false;
                if(failure!=null && requestedByUser)toast("가상 가격 재분석 실패: "+failure);
                else if(outcome!=null && requestedByUser)
                    toast("가상 가격 반영 · AI "+outcome.selected+"종 선택 / "+won(outcome.total));
                if(!isFinishing())refreshLiveDemoPanel();
                scheduleDemoTick();
            });
        },"DemoAgentForeground").start();
    }
    private void refreshLiveDemoPanel(){
        if(!demoVisible || demoLiveContainer==null || demoLiveContainer.getParent()==null)return;
        demoLiveContainer.removeAllViews();
        try{fillLiveDemoPanel(demoLiveContainer,screen);}
        catch(Exception e){note(demoLiveContainer,"가상 가격 화면 갱신 오류: "+e.getClass().getSimpleName(),8);}
    }
    private void mountLiveDemoPanel(int tab){
        if(!EmbeddedDemoManager.enabled(this))return;
        demoLiveContainer=vertical();pad(demoLiveContainer,16,16,16,16);
        demoLiveContainer.setBackground(outlineShape(Color.WHITE,16));
        add(page,demoLiveContainer,12);
        refreshLiveDemoPanelContents(tab);
    }
    private void refreshLiveDemoPanelContents(int tab){
        if(demoLiveContainer==null)return;
        demoLiveContainer.removeAllViews();
        try{fillLiveDemoPanel(demoLiveContainer,tab);}
        catch(Exception ex){note(demoLiveContainer,"가상 가격 상태 표시 오류: "+ex.getClass().getSimpleName(),7);}
    }
    private void fillLiveDemoPanel(LinearLayout panel,int tab){
        label(panel,"가상 가격 변동",0);
        note(panel,"가상 가격 · 실제 판매가격과 달라요.",5);
        try(DemoPriceStore db=new DemoPriceStore(this)){
            List<DemoPriceStore.Product> products=db.products(false);
            List<DemoPriceStore.Product> picked=db.products(true);
            Map<String,DemoPriceStore.AgentDecision> decisions=db.decisions();
            if(products.isEmpty()){
                note(panel,"표시할 상품이 없어요. 설정에서 상품을 불러와 주세요.",7);
                add(panel,secondaryButton("설정 열기",()->show(4)),7);return;
            }
            long sum=0;for(DemoPriceStore.Product item:picked)sum+=item.simulated;
            if(tab==0){
                note(panel,"AI 선택 "+picked.size()+"개 · 예상 "+won((int)Math.min(Integer.MAX_VALUE,sum)),7);
                add(panel,secondaryButton("변동 가격 확인",()->choosePriceSection("virtual")),7);
            } else if(tab==1){
                int max=prefs.getBoolean("ui_show_more_virtual",false)?Math.min(12,products.size()):Math.min(3,products.size());
                for(int i=0;i<max;i++){
                    DemoPriceStore.Product item=products.get(i);
                    int diff=item.simulated-item.previous;
                    LinearLayout entry=vertical();pad(entry,10,10,10,10);
                    entry.setBackground(outlineShape(Color.rgb(248,250,252),9));add(panel,entry,8);
                    add(entry,text(item.name,14,NAVY,true),0);
                    String change=diff<0?"▼ ":diff>0?"▲ ":"";
                    add(entry,text(won(item.simulated)+"  "+change+(diff==0?"변동 없음":won(Math.abs(diff))),16,
                        diff<0?TEAL:diff>0?Color.rgb(175,70,65):BLUE,true),5);
                    DemoPriceStore.AgentDecision decision=decisions.get(item.id);
                    String recommendation=decision==null?"분석 대기":decision.selected?"AI 추천":"구매 보류";
                    note(entry,"목표 "+won(item.target)+" · "+recommendation,4);
                    add(entry,secondaryButton("상세 보기",()->livePriceDetails(item.id)),5);
                }
                if(products.size()>3)add(panel,secondaryButton(prefs.getBoolean("ui_show_more_virtual",false)?"접기":"상품 더 보기",()->{
                    prefs.edit().putBoolean("ui_show_more_virtual",!prefs.getBoolean("ui_show_more_virtual",false)).apply();
                    refreshLiveDemoPanel();
                }),9);
                add(panel,secondaryButton("가격 한 번 갱신",()->runDemoOperation(false,null,true)),9);
                add(panel,secondaryButton("특가 적용",()->runDemoOperation(false,DemoScenarioEngine.FLASH,true)),4);
            }else if(tab==6){
                int shown=0;
                for(DemoPriceStore.Product item:products){
                    DemoPriceStore.AgentDecision d=decisions.get(item.id);
                    if(d==null||!d.selected)continue;
                    add(panel,text(item.name+" · "+won(item.simulated),14,NAVY,true),8);
                    if(++shown>=3)break;
                }
                if(shown==0)note(panel,"현재 조건에 맞는 구매 후보가 없어요.",7);
                add(panel,secondaryButton("AI 판단 이력",()->liveDemoLogDialog()),8);
            }else if(tab==7){
                note(panel,"가상 가격에서 AI가 고른 상품 "+picked.size()+"개 · "+won((int)Math.min(Integer.MAX_VALUE,sum)),7);
                int shown=0;for(DemoPriceStore.Product item:picked){
                    add(panel,text(item.name+" · "+won(item.simulated),13,NAVY,false),6);
                    if(++shown>=3)break;
                }
                note(panel,"가상 가격용 장바구니는 실제 구매 기록과 별도로 보관돼요.",8);
            }
        }catch(Exception e){note(panel,"가상 가격 데이터를 표시할 수 없어요.",7);}
    }
    private void livePriceDetails(String id){
        try(DemoPriceStore db=new DemoPriceStore(this)){
            DemoPriceStore.Product found=null;
            for(DemoPriceStore.Product product:db.products(false))if(product.id.equals(id)){found=product;break;}
            if(found==null){toast("상품을 찾을 수 없어요.");return;}
            DemoPriceStore.AgentDecision d=db.decisions().get(found.id);
            String reason=d==null?"AI 판단 준비 중":(d.demoFeatures?"가상 주문 이력 기반 예측 · ":"구매 기록 기반 예측 · ")+d.reason;
            String message="현재 가상 가격 "+won(found.simulated)+"\n목표 가격 "+won(found.target)+
                "\n원본 출처 "+found.source+" ("+found.sourceDay+")\n\nAI 판단: "+reason;
            DemoPriceStore.Product product=found;
            new AlertDialog.Builder(this).setTitle(product.name+" · 가상 가격")
                .setMessage(message).setNegativeButton("닫기",null)
                .setNeutralButton("목표가 변경",(dialog,which)->editLiveDemoTarget(product))
                .setPositiveButton("가격 기록",(dialog,which)->{
                    // The original detailed graph remains available via additional tools.
                    startActivity(new android.content.Intent(this,DemoPriceActivity.class));
                }).show();
        }catch(Exception e){toast("가상 가격 상세 정보를 열 수 없어요.");}
    }
    private void liveDemoLogDialog(){
        new AlertDialog.Builder(this).setTitle("AI 자동 분석")
            .setMessage("가격 변동 후 AI가 상품의 재구매 가능성과 예산을 확인해 장바구니를 조정합니다.\n상세 변경 기록은 고급 도구에서 확인할 수 있어요.")
            .setNegativeButton("닫기",null)
            .setPositiveButton("상세 기록",(d,w)->openDemoPrices()).show();
    }
    private void editLiveDemoTarget(DemoPriceStore.Product item){
        EditText input=edit("가상 목표가",String.valueOf(item.target),true);
        new AlertDialog.Builder(this).setTitle("가상 목표가 설정 · "+item.name)
            .setMessage("가상 가격에만 적용됩니다. 원본 가격이나 실제 관심 상품 목표가는 변경하지 않습니다.")
            .setView(input).setNegativeButton("취소",null).setPositiveButton("저장",(d,w)->{
                try(DemoPriceStore db=new DemoPriceStore(this)){
                    if(!db.setTarget(item.id,Integer.parseInt(input.getText().toString().trim()))){
                        toast("가상 목표가 범위가 올바르지 않습니다.");return;}
                    DemoAgentCoordinator.analyze(this,db,"가상 목표가 수정");
                    refreshLiveDemoPanel();
                }catch(Exception ex){toast("유효한 목표 가격을 입력해 주세요.");}
            }).show();
    }
    private void changeLiveDemoBudget(){
        SharedPreferences settings=EmbeddedDemoManager.settings(this);
        EditText input=edit("가상 예산",String.valueOf(settings.getInt(DemoAgentCoordinator.BUDGET,60000)),true);
        new AlertDialog.Builder(this).setTitle("가상 쇼핑 예산")
            .setMessage("실제 월 쇼핑 예산에는 영향을 주지 않아요.")
            .setView(input).setNegativeButton("취소",null).setPositiveButton("저장",(d,w)->{
                try{
                    int amount=Integer.parseInt(input.getText().toString().trim());
                    if(amount<1000||amount>2000000){toast("1,000~2,000,000원 사이로 입력해 주세요.");return;}
                    settings.edit().putInt(DemoAgentCoordinator.BUDGET,amount).apply();
                    EmbeddedDemoManager.analyze(this,"가상 예산 변경");
                    show(4);
                }catch(Exception e){toast("예산을 확인해 주세요.");}
            }).show();
    }
    private void demoSettingsPanel(){
        SharedPreferences settings=EmbeddedDemoManager.settings(this);
        LinearLayout panel=card();label(panel,"가상 가격 변동",0);
        note(panel,"실제 상품명을 이용해 가상 가격이 움직이는 기능이에요.",5);
        Switch enabled=new Switch(this);
        enabled.setText("가상 가격 자동 변동");enabled.setTextSize(14);
        enabled.setChecked(EmbeddedDemoManager.enabled(this));add(panel,enabled,8);
        enabled.setOnCheckedChangeListener((view,on)->{
            settings.edit().putBoolean(EmbeddedDemoManager.KEY_ENABLED,on).apply();
            if(on){
                int count=EmbeddedDemoManager.prepare(this);
                if(count==0){
                    settings.edit().putBoolean(EmbeddedDemoManager.KEY_ENABLED,false).apply();
                    toast("상품을 불러오지 못했어요. 가격 데이터를 확인해 주세요.");
                }else{
                    prefs.edit().putString("ui_price_section","virtual").apply();
                    toast("가상 가격 변동이 켜졌어요.");
                }
            }else{toast("가상 가격 변동을 껐어요.");}
            scheduleDemoTick();show(4);
        });
        if(!EmbeddedDemoManager.enabled(this))return;
        note(panel,"가상 가격은 앱을 사용하는 동안 자동으로 변해요. 실제 결제가와는 달라요.",6);
        label(panel,"변동 간격",10);
        String[] labels={"10초","30초","60초"};int[] seconds={10,30,60};
        Spinner interval=new Spinner(this);
        interval.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,labels));
        int current=EmbeddedDemoManager.interval(this);
        interval.setSelection(current==10?0:current==60?2:1);add(panel,interval,4);
        interval.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(android.widget.AdapterView<?> parent,View v,int pos,long id){
                int secondsValue=seconds[pos];if(secondsValue!=EmbeddedDemoManager.interval(MainActivity.this)){
                    settings.edit().putInt(EmbeddedDemoManager.KEY_INTERVAL,secondsValue).apply();scheduleDemoTick();
                }
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent){}
        });
        add(panel,secondaryButton(prefs.getBoolean("ui_show_price_options",false)?"세부 옵션 접기":"세부 옵션 보기",()->{
            prefs.edit().putBoolean("ui_show_price_options",!prefs.getBoolean("ui_show_price_options",false)).apply();show(4);
        }),10);
        if(!prefs.getBoolean("ui_show_price_options",false))return;
        label(panel,"변동 폭",13);
        String[] volatilityLabels={"낮음 (0.25~1%)","보통 (0.5~3%)","높음 (2~6%)"};
        Spinner volatility=new Spinner(this);
        volatility.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,volatilityLabels));
        volatility.setSelection(EmbeddedDemoManager.volatility(this));add(panel,volatility,5);
        volatility.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(android.widget.AdapterView<?> parent,View v,int pos,long id){
                settings.edit().putInt(EmbeddedDemoManager.KEY_VOLATILITY,pos).apply();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent){}
        });
        String[] scenarios={"일반 변동","특가","가격 상승","예산 줄이기"};
        String[] values={DemoScenarioEngine.NORMAL,DemoScenarioEngine.FLASH,DemoScenarioEngine.INFLATION,DemoScenarioEngine.BUDGET};
        label(panel,"변동 상황",10);
        Spinner scenario=new Spinner(this);
        scenario.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,scenarios));
        add(panel,scenario,4);
        add(panel,button("선택한 상황 적용",()->runDemoOperation(false,values[scenario.getSelectedItemPosition()],true)),9);
        add(panel,secondaryButton("가상 예산 수정",()->changeLiveDemoBudget()),5);
        Switch notify=new Switch(this);notify.setText("가격 변동 알림");notify.setTextSize(14);
        notify.setChecked(settings.getBoolean(EmbeddedDemoManager.KEY_NOTIFY,false));add(panel,notify,7);
        notify.setOnCheckedChangeListener((view,on)->{
            if(on && Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},7115);
            else settings.edit().putBoolean(EmbeddedDemoManager.KEY_NOTIFY,on).apply();
        });
        add(panel,secondaryButton("상품 다시 불러오기",()->{
            int n=EmbeddedDemoManager.prepare(this);toast(n+"개 상품을 확인했어요.");show(4);
        }),9);
        add(panel,secondaryButton("AI 장바구니 선택 초기화",()->{
            try(DemoPriceStore db=new DemoPriceStore(this)){
                db.resetManualOverrides();DemoAgentCoordinator.analyze(this,db,"자동 장바구니 초기화");
            }catch(Exception e){toast("초기화에 실패했어요.");}show(4);
        }),4);
        add(panel,secondaryButton("가상 가격 데이터 초기화",()->new AlertDialog.Builder(this)
            .setTitle("가상 가격 초기화")
            .setMessage("가상 가격과 가상 장바구니 기록만 초기화합니다. 실제 구매 내역은 유지됩니다.")
            .setNegativeButton("취소",null).setPositiveButton("초기화",(d,w)->{
                EmbeddedDemoManager.reset(this);EmbeddedDemoManager.prepare(this);show(4);
            }).show()),4);
    }
    // ===== End foreground presentation integration =====

    private void recordAgentPlanDialog() {
        JSONObject plan=ShoppingAgentEngine.getPlan(this);
        JSONArray rows=plan.optJSONArray("items");if(rows==null)return;
        LinearLayout layout=vertical();pad(layout,20,8,20,8);
        add(layout,text("정말 구매한 항목만 선택하고 실제 결제 금액을 입력해 주세요. 조사 최저가는 참고용이며 자동 결제가 아닙니다.",13,MUTED,false),0);
        CheckBox complete=new CheckBox(this);
        complete.setText("이번 주문에서 구매한 전체 상품을 기록했습니다 (개인화 학습 사용)");
        complete.setChecked(false);
        add(layout,complete,8);
        add(layout,text("이 목록 밖에서 산 상품이 있다면 체크하지 마세요. 누락된 상품이 미구매로 학습되는 오류를 막습니다.",12,MUTED,false),3);
        List<String> names=new ArrayList<>();
        List<CheckBox> checked=new ArrayList<>();
        List<EditText> paid=new ArrayList<>();
        for(int i=0;i<rows.length();i++) {
            JSONObject row=rows.optJSONObject(i);if(row==null||!row.optBoolean("selected"))continue;
            String product=row.optString("name");
            CheckBox cb=new CheckBox(this);cb.setText(product+" (구매한 경우 선택)");
            cb.setChecked(false);add(layout,cb,10);
            EditText amount=edit("실제 결제 금액",String.valueOf(row.optInt("price")),true);
            add(layout,amount,3);
            names.add(product);checked.add(cb);paid.add(amount);
        }
        ScrollView scroll=new ScrollView(this);scroll.addView(layout);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("AI 쇼핑 목록 구매 기록")
            .setView(scroll).setNegativeButton("취소",null).setPositiveButton("구매 기록 저장",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            List<ShoppingOrderHistory.Item> items=new ArrayList<>();
            for(int i=0;i<names.size();i++) {
                if(!checked.get(i).isChecked())continue;
                int amount=parse(paid.get(i));
                if(amount<=0){paid.get(i).setError("실제 결제금액은 1원 이상이어야 해요.");return;}
                items.add(new ShoppingOrderHistory.Item(names.get(i),amount));
            }
            if(items.isEmpty()){toast("실제로 구매한 상품을 하나 이상 선택해 주세요.");return;}
            if(!ShoppingOrderHistory.saveOrder(prefs,items,today(),"AI 쇼핑 계획 구매",complete.isChecked())){
                toast("주문 저장에 실패했습니다.");return;
            }
            dialog.dismiss();runAgentNow(true);
        }));
        dialog.show();
    }

    // === AI 6.0 shopping cart / conversational agent ===
    private void cartScreen() {
        heading("장바구니", "구매할 상품을 한곳에서 관리해요.");
        JSONArray rows=SmartCart.list(prefs);
        LinearLayout summary=card();label(summary,"내 장바구니",0);
        add(summary,text(rows.length()+"개 상품  ·  "+won((int)Math.min(Integer.MAX_VALUE,SmartCart.total(prefs))),23,BLUE,true),9);
        if(rows.length()>0)add(summary,button("구매한 상품 한 번에 기록",()->cartCheckoutDialog()),10);
        else note(summary,"아직 담긴 상품이 없어요. AI 추천이나 상품 검색에서 추가할 수 있어요.",8);
        add(summary,secondaryButton("AI 추천 상품 담기",()->{
            int n=SmartCart.importPlan(prefs,ShoppingAgentEngine.getPlan(this));
            if(n==0){new AlertDialog.Builder(this).setTitle("추천 상품이 없어요")
                .setMessage("기존 AI 분석의 구매 이력·가격 조건을 충족한 상품이 없어요. 전체 상품 카탈로그에서 예산과 품목에 맞춰 추천받을 수 있어요.")
                .setNegativeButton("닫기",null)
                .setPositiveButton("조건별 추천",(d,w)->quickRecommendationDialog()).show();
            }else{toast(n+"개 상품을 추가했어요.");show(7);}
        }),7);
        add(summary,secondaryButton("예산·분류로 쇼핑 목록 구성",()->quickRecommendationDialog()),5);
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.optJSONObject(i);if(row==null)continue;
            String name=row.optString("name");
            LinearLayout item=card();label(item,name,0);
            add(item,text(row.optInt("qty",1)+"개 · "+won(row.optInt("price",0))+" / 개",14,NAVY,false),6);
            add(item,secondaryButton("수량 · 가격 수정",()->cartItemDialog(row)),8);
        }
        if(EmbeddedDemoManager.enabled(this)){
            try(DemoPriceStore demo=new DemoPriceStore(this)){
                int simulated=demo.cartCount();
                if(simulated>0){
                    LinearLayout panel=card();label(panel,"가상 가격 구매 후보",0);
                    note(panel,simulated+"개가 가격 변동으로 선정됐어요. 위의 일반 장바구니와 별도로 저장돼 있어요.",6);
                    add(panel,secondaryButton("가상 가격 후보를 장바구니로 가져오기",()->importVirtualCandidates()),8);
                }
            }catch(Exception ignored){}
            mountLiveDemoPanel(7);
        }
        LinearLayout links=card();label(links,"상품 더 담기",0);
        add(links,secondaryButton("상품 검색",()->show(1)),7);
        add(links,secondaryButton("쇼핑 비서",()->show(8)),5);
        note(page,"장바구니의 가격은 참고 금액이에요. 실제 지출은 구매를 완료한 뒤 기록해요.",12);
    }
    private void cartItemDialog(JSONObject row){
        String name=row.optString("name");
        LinearLayout view=vertical();pad(view,18,8,18,8);
        label(view,"수량",0);
        EditText quantity=edit("수량",String.valueOf(row.optInt("qty",1)),true);add(view,quantity,5);
        label(view,"예상 단가",9);
        EditText price=edit("예상 단가",String.valueOf(row.optInt("price",0)),true);add(view,price,5);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(name).setView(view)
            .setNeutralButton("삭제",(d,w)->{SmartCart.remove(prefs,name);show(7);})
            .setNegativeButton("닫기",null).setPositiveButton("저장",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(!SmartCart.update(prefs,name,parse(quantity),parse(price))){
                quantity.setError("수량은 1~99개, 단가는 1원 이상으로 입력해 주세요.");return;
            }
            dialog.dismiss();show(7);
        }));dialog.show();
    }
    private void cartCheckoutDialog() {
        JSONArray rows=SmartCart.list(prefs);
        if(rows.length()==0){toast("장바구니가 비어 있어요.");return;}
        LinearLayout layout=vertical();pad(layout,20,12,20,12);
        add(layout,text("실제로 구매한 상품을 선택하고 실제 총 결제금액(수량 전체의 금액)을 입력하세요.",13,MUTED,false),0);
        List<String> names=new ArrayList<>();List<Integer> quantities=new ArrayList<>();List<CheckBox> selected=new ArrayList<>();List<EditText> actual=new ArrayList<>();
        for(int i=0;i<rows.length();i++) {
            JSONObject o=rows.optJSONObject(i);if(o==null)continue;
            String name=o.optString("name");int qty=o.optInt("qty",1);
            CheckBox cb=new CheckBox(this);cb.setText(name+" · "+qty+"개");cb.setChecked(true);add(layout,cb,10);
            long estimated=(long)qty*o.optInt("price",0);
            boolean virtualSource=o.optString("source","").contains("가상");
            if(virtualSource)add(layout,text("가상 가격 상품입니다. 실제 결제금액을 직접 입력해야 구매 기록에 반영됩니다.",12,MUTED,false),3);
            EditText paid=edit("실제 총 결제액",virtualSource?"":String.valueOf(estimated),true);add(layout,paid,2);
            names.add(name);quantities.add(qty);selected.add(cb);actual.add(paid);
        }
        CheckBox complete=new CheckBox(this);complete.setChecked(false);
        complete.setText("장바구니 밖에서 구매한 상품까지 포함하여 이번 쇼핑 전체를 기록했습니다");add(layout,complete,12);
        add(layout,text("일부 항목만 입력했다면 체크하지 마세요. 개인화 모델이 미입력 상품을 미구매로 학습하는 문제를 방지합니다.",12,MUTED,false),3);
        ScrollView sc=new ScrollView(this);sc.addView(layout);
        AlertDialog dlg=new AlertDialog.Builder(this).setTitle("일괄 구매 기록")
            .setView(sc).setNegativeButton("취소",null).setPositiveButton("기록 저장",null).create();
        dlg.setOnShowListener(d->dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            List<ShoppingOrderHistory.Item> items=new ArrayList<>();List<String> bought=new ArrayList<>();
            for(int i=0;i<names.size();i++) {
                if(!selected.get(i).isChecked())continue;
                int money=parse(actual.get(i));
                if(money<=0){actual.get(i).setError("실제 결제 금액을 입력하세요.");return;}
                items.add(new ShoppingOrderHistory.Item(names.get(i),money,quantities.get(i)));bought.add(names.get(i));
            }
            if(items.isEmpty()){toast("한 개 이상 구매한 상품을 선택해 주세요.");return;}
            if(!ShoppingOrderHistory.saveOrder(prefs,items,today(),"AI 장바구니 구매",complete.isChecked())) {
                toast("구매 기록 저장에 실패했어요.");return;
            }
            for(String name:bought)SmartCart.remove(prefs,name);
            dlg.dismiss();toast("구매 기록 "+bought.size()+"종 저장 · 개인화 재분석 시작");
            runAgentNow(false);show(7);
        }));
        dlg.show();
    }
    private void geminiScreen() {
        heading("쇼핑 비서", "하고 싶은 쇼핑 작업을 편하게 말해 주세요.");
        LinearLayout intro=card();label(intro,"연결 상태",0);
        add(intro,text(GeminiShoppingAssistant.configured(this)?"Firebase 연결 정보가 감지됐어요. Gemini API 호출을 시도할 수 있어요.":"Firebase 미연결: 앱에 google-services.json을 추가하면 활성화돼요.",13,MUTED,false),7);
        add(intro,text("AI는 작업 제안만 만들고, 앱이 상품명·예산·수량을 검증한 뒤 사용자 승인으로 장바구니를 변경합니다.",12,MUTED,false),7);
        add(intro,button("AI 장바구니로 이동",()->show(7)),8);
        LinearLayout c=card();label(c,"쇼핑 비서에게 말하기",0);
        EditText request=edit("예: 햇반 담고 진라면은 2개로 바꿔줘", "",false);
        request.setSingleLine(false);request.setMinLines(3);add(c,request,7);
        add(c,text("예: 2만 원 이내 식품류 5종 추천해 줘 / 햇반 장바구니에 담아줘. 전체 상품 목록에서 가격과 예산을 확인하며, 저장 전에 내용을 검토할 수 있어요.",12,MUTED,false),6);
        add(c,secondaryButton("전체 상품 DB에서 이름 검색",()->askCatalogSearch()),7);
        add(c,button("Gemini에게 작업 제안 받기",()->{
            final String userText=request.getText().toString().trim();
            if(userText.isEmpty()){request.setError("요청을 입력해 주세요.");return;}
            toast("쇼핑 조건을 확인하고 있어요.");
            GeminiShoppingAssistant.propose(this,userText,prefs,new GeminiShoppingAssistant.Callback(){
                @Override public void success(JSONObject proposed){runOnUiThread(()->{if(!isFinishing())previewGemini(proposed,userText);});}
                @Override public void failure(String error){runOnUiThread(()->{if(!isFinishing()){
                    new AlertDialog.Builder(MainActivity.this).setTitle("Gemini 연결 안내")
                        .setMessage(error+"\n\n상품 추천은 인터넷 AI가 연결되지 않아도 이용할 수 있어요.")
                        .setNegativeButton("닫기",null)
                        .setPositiveButton("기기에서 추천 계속",(d,w)->previewCatalogPlan(NaturalShoppingIntent.parse(userText)))
                        .show();
                }});}
            });
        }),10);
        add(c,secondaryButton("Gemini 없이 예산·분류로 추천",()->quickRecommendationDialog()),6);
        add(c,secondaryButton("기존 구매 이력 기반 AI 분석",()->runAgentNow(true)),5);
    }
    private static final class CartAction {
        final String type,name;final int qty;
        CartAction(String t,String n,int q){type=t;name=n;qty=q;}
    }
    private void previewGemini(JSONObject proposal,String userText) {
        JSONArray actions=proposal.optJSONArray("actions");if(actions==null)return;
        // Generic plan requests are resolved against the FULL local catalog, not just watched SKUs.
        JSONObject planAction=null;
        for(int i=0;i<actions.length();i++){
            JSONObject a=actions.optJSONObject(i);
            if(a!=null&&"plan".equals(a.optString("type"))){planAction=a;break;}
        }
        if(planAction!=null || (NaturalShoppingIntent.shoppingPlanRequest(userText) &&
                (NaturalShoppingIntent.parse(userText).maximumSpend>0 || userText.contains("추천") || userText.contains("계획")))){
            NaturalShoppingIntent intent=NaturalShoppingIntent.parse(userText);
            if(planAction!=null)intent=intent.withExplicit(planAction.optInt("budget",0),
                planAction.optString("category","all"),planAction.optString("query",""));
            previewCatalogPlan(intent);
            return;
        }
        // Whitelist exact product identities known in saved watchlist, current plan, or cart.
        java.util.HashSet<String> allowed=new java.util.HashSet<>();
        JSONArray watch=readArray("official_watch"),cart=SmartCart.list(prefs);
        JSONArray plan=ShoppingAgentEngine.getPlan(this).optJSONArray("items");
        for(int i=0;i<watch.length();i++){JSONObject x=watch.optJSONObject(i);if(x!=null)allowed.add(x.optString("name"));}
        for(int i=0;i<cart.length();i++){JSONObject x=cart.optJSONObject(i);if(x!=null)allowed.add(x.optString("name"));}
        if(plan!=null)for(int i=0;i<plan.length();i++){JSONObject x=plan.optJSONObject(i);if(x!=null)allowed.add(x.optString("name"));}
        List<CartAction> valid=new ArrayList<>();StringBuilder preview=new StringBuilder();
        for(int i=0;i<Math.min(12,actions.length());i++) {
            JSONObject o=actions.optJSONObject(i);if(o==null)continue;
            String type=o.optString("type"),name=o.optString("product");int qty=o.optInt("qty",1);
            if(qty<1||qty>99)continue;
            if(type.equals("find")){
                String query=o.optString("query",name).trim();
                if(!query.isEmpty()){valid.add(new CartAction("find",query,qty));preview.append("• 상품 DB 검색 및 선택: ").append(query).append("\n");}
                continue;
            }
            if(!type.equals("add")&&!type.equals("remove")&&!type.equals("quantity")&&!type.equals("plan"))continue;
            if(!type.equals("plan")&&!allowed.contains(name)){
                List<String> found=ProductNameMatcher.suggest(allowed,name,5);
                if(found.size()==1)name=found.get(0);
                else if(type.equals("add")){valid.add(new CartAction("find",name,qty));preview.append("• 실제 상품 DB 검색 후 선택: ").append(name).append("\n");continue;}
                else continue; // never guess which product to remove/resize
            }
            valid.add(new CartAction(type,name,qty));preview.append("• ").append(type).append(" ").append(name).append(" ").append(qty).append("개\n");
        }
        String summary=proposal.optString("summary","작업 제안을 받았어요.");
        if(valid.isEmpty()) {new AlertDialog.Builder(this).setTitle("실행 가능한 작업 없음")
            .setMessage(summary+"\n\n관심 상품 또는 AI 추천 목록에 등록한 이름만 사용할 수 있어요.")
            .setPositiveButton("확인",null).show();return;}
        new AlertDialog.Builder(this).setTitle("Gemini 작업 승인")
            .setMessage(summary+"\n\n"+preview+"\n승인하면 앱 내부 장바구니에만 반영돼요.")
            .setNegativeButton("취소",null).setPositiveButton("확인하고 실행",(d,w)->applyGemini(valid)).show();
    }
    private void applyGemini(List<CartAction> actions) {
        int done=0;boolean replan=false;
        JSONArray watch=readArray("official_watch");
        java.util.ArrayList<CartAction> findActions=new java.util.ArrayList<>();
        for(CartAction action:actions) {
            if(action.type.equals("find")){findActions.add(action);continue;}
            if(action.type.equals("plan")){replan=true;continue;}
            if(action.type.equals("remove")) {if(SmartCart.remove(prefs,action.name))done++;continue;}
            JSONArray cart=SmartCart.list(prefs);JSONObject item=null;
            for(int i=0;i<cart.length();i++){
                JSONObject o=cart.optJSONObject(i);if(o!=null&&action.name.equals(o.optString("name"))){item=o;break;}
            }
            if(action.type.equals("quantity")){if(item!=null&&SmartCart.update(prefs,action.name,action.qty,item.optInt("price")))done++;continue;}
            if(action.type.equals("add")){
                if(item!=null){if(SmartCart.update(prefs,action.name,action.qty,item.optInt("price")))done++;continue;}
                // Ground new cart price in the actual local ConsumerPriceStore, never model output.
                ConsumerPriceStore store=getPriceStore();if(store==null)continue;
                String day=store.latestDateFor(action.name);
                ConsumerPriceStore.PriceSummary summary=store.summary(action.name,day);
                if(summary!=null&&summary.minimum>0&&SmartCart.add(prefs,action.name,summary.minimum,action.qty,"Gemini 요청 · 실제 조사 가격",day))done++;
            }
        }
        toast(done+"개 작업 적용"+(replan?" · 재분석 실행":""));
        if(replan)ShoppingAgentEngine.runAsync(this,false,r->runOnUiThread(()->{if(!isFinishing())show(7);}));
        else show(7);
        if(!findActions.isEmpty()){
            CartAction first=findActions.get(0);
            // Unknown products are resolved only by an explicit user selection of a real DB SKU.
            searchCatalogAndChoose(first.name,first.qty);
        }
    }
    private void askCatalogSearch(){
        EditText input=edit("예: 햇반, 진라면 순한맛", "",false);
        new AlertDialog.Builder(this).setTitle("실제 조사 상품 검색").setView(input)
            .setNegativeButton("취소",null)
            .setPositiveButton("검색",(d,w)->searchCatalogAndChoose(input.getText().toString(),1)).show();
    }
    private void searchCatalogAndChoose(String requested,int qty){
        String keyword=requested==null?"":requested.trim();if(keyword.isEmpty()){toast("검색어가 비어 있어요.");return;}
        ConsumerPriceStore db=getPriceStore();if(db==null){toast("조사 상품 DB를 열 수 없어요.");return;}
        List<String> matches=db.searchProducts(keyword,15);
        if(matches.isEmpty()){
            for(String token:keyword.split("[\\s,]+")){
                if(token.length()<2||token.matches(".*(담아|추가|바꿔|제외|해줘|빼줘).*"))continue;
                matches=db.searchProducts(token,15);if(!matches.isEmpty())break;
            }
        }
        if(matches.isEmpty()){
            new AlertDialog.Builder(this).setTitle("검색 결과 없음")
                .setMessage("상품명 또는 카테고리의 일부만 입력해 다시 검색해 보세요. API에 없는 상품은 생성하지 않습니다.")
                .setPositiveButton("다시 검색",(d,w)->askCatalogSearch())
                .setNegativeButton("닫기",null).show();return;
        }
        final String[] options=matches.toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle("정확한 상품을 선택하세요")
            .setItems(options,(d,index)->{
                String name=options[index];String date=db.latestDateFor(name);
                ConsumerPriceStore.PriceSummary summary=db.summary(name,date);
                if(summary==null||summary.minimum<=0){toast("유효한 조사 가격이 없어요.");return;}
                new AlertDialog.Builder(this).setTitle("장바구니 추가 확인")
                    .setMessage(name+"\n조사 최저가격: "+won(summary.minimum)+"\n원본 조사일: "+date+"\n\n실시간 쇼핑몰 결제 가격은 아니에요.")
                    .setNegativeButton("취소",null)
                    .setPositiveButton("앱 장바구니에 추가",(d2,w)->{
                        if(SmartCart.add(prefs,name,summary.minimum,qty,"공공 조사 가격 · 사용자 선택",date)){
                            toast("장바구니에 추가했어요.");show(7);
                        }else toast("이미 등록된 상품이거나 추가하지 못했어요.");
                    }).show();
            }).setNegativeButton("취소",null).show();
    }

    /** A natural-language plan is a draft with real SKU identities and bounded prices.
     * The expensive catalog query executes off the UI thread; nothing is added until approval.
     */
    private void previewCatalogPlan(NaturalShoppingIntent intent){
        toast("상품과 예산을 확인하는 중이에요.");
        new Thread(()->{
            try{
                CatalogRecommendationEngine.Result result=CatalogRecommendationEngine.build(getApplicationContext(),intent);
                runOnUiThread(()->{if(!isFinishing())catalogPlanDialog(result);});
            }catch(Exception e){
                android.util.Log.e("CatalogPlan","Failed to create catalog plan",e);
                runOnUiThread(()->{if(!isFinishing())new AlertDialog.Builder(this)
                    .setTitle("추천을 만들지 못했어요")
                    .setMessage("상품 DB를 조회하는 중 문제가 생겼어요. 상품 검색이나 가격 설정을 확인해 주세요.")
                    .setPositiveButton("확인",null).show();});
            }
        },"catalog-recommendation").start();
    }
    private void catalogPlanDialog(CatalogRecommendationEngine.Result result){
        StringBuilder summary=new StringBuilder();
        summary.append(result.intent.description()).append("\n")
            .append("신규 구매에 사용할 수 있는 금액: ").append(won(result.available))
            .append(" (기존 장바구니 금액 차감)\n\n");
        if(result.selected.isEmpty()){
            summary.append("현재 조건으로 추가할 상품이 없습니다.\n")
                .append("• 월 예산이나 기존 장바구니 합계를 확인해 주세요.\n")
                .append("• 상품 종류를 '전체'로 바꾸거나 상품명을 다시 검색할 수 있어요.\n")
                .append("• 데이터의 상품 카탈로그 개수: ").append(result.catalogSize);
            new AlertDialog.Builder(this).setTitle("구매 후보 0개")
                .setMessage(summary.toString())
                .setNegativeButton("닫기",null)
                .setPositiveButton("조건 변경",(d,w)->quickRecommendationDialog()).show();
            return;
        }
        int idx=1;boolean uncertain=false;
        for(CatalogRecommendationPolicy.Decision d:result.selected){
            CatalogRecommendationPolicy.Offer o=d.offer;
            summary.append(idx++).append(". ").append(o.name).append("\n    ")
                .append(won(o.price)).append(" · ").append(o.source).append("\n    ")
                .append(o.probability>=0?String.format(Locale.KOREA,"AI 재구매 추정 %.0f%% · ",o.probability*100):"구매 이력 부족 · ")
                .append(d.reason).append("\n");
            if(o.source.contains("공공"))uncertain=true;
        }
        summary.append("\n예상 합계: ").append(won(result.total))
            .append(" / 사용 가능 ").append(won(result.available));
        if(uncertain)summary.append("\n\n일부 가격은 ").append(result.priceDay)
            .append(" 기준 과거 조사 가격으로 실제 결제 가격과 다를 수 있어요.");
        if(result.usedVirtual)summary.append("\n가상 가격은 실제 판매가격이 아닙니다.");
        new AlertDialog.Builder(this).setTitle("추천 "+result.selected.size()+"종 · 장바구니 확인")
            .setMessage(summary.toString())
            .setNeutralButton("조건 다시 선택",(d,w)->quickRecommendationDialog())
            .setNegativeButton("취소",null)
            .setPositiveButton("선택 상품 담기",(d,w)->{
                // Re-evaluate monthly budget and existing cart total on approval.
                int existing=prefs.getInt("budget",100000)-sumSpent()-(int)Math.min(Integer.MAX_VALUE,SmartCart.total(prefs));
                int available=Math.max(0,Math.min(existing,result.intent.maximumSpend>0?result.intent.maximumSpend:existing));
                int n=0,skipped=0;
                for(CatalogRecommendationPolicy.Decision decision:result.selected){
                    CatalogRecommendationPolicy.Offer offer=decision.offer;
                    if(offer.price>available){skipped++;continue;}
                    if(SmartCart.add(prefs,offer.name,offer.price,1,offer.source+" · 추천",offer.day)){
                        available-=offer.price;n++;
                    }else skipped++;
                }
                toast(n+"개 상품을 담았어요"+(skipped>0?" · "+skipped+"개는 중복·예산 제한으로 제외":""));
                show(7);
            }).show();
    }
    private void quickRecommendationDialog(){
        LinearLayout panel=vertical();pad(panel,18,10,18,12);
        label(panel,"이번 쇼핑 예산 (원)",0);
        int budget=Math.max(0,prefs.getInt("budget",100000)-sumSpent());
        EditText money=edit("예: 20000",String.valueOf(Math.min(20000,budget)),true);
        add(panel,money,4);
        label(panel,"원하는 품목",10);
        String[] categories={"식품류","생활용품","전체 상품"};
        Spinner category=new Spinner(this);
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,categories);
        category.setAdapter(adapter);
        category.setSelection(0);
        add(panel,category,5);
        new AlertDialog.Builder(this).setTitle("조건에 맞춰 상품 추천")
            .setView(panel).setNegativeButton("취소",null)
            .setPositiveButton("추천 찾기",(d,w)->{
                final String current=money.getText().toString();
                int chosen;
                try{chosen=Integer.parseInt(current.replace(",",""));}catch(Exception e){chosen=0;}
                if(chosen<=0){toast("예산을 1원 이상 입력해 주세요.");return;}
                final String cat=categories[Math.max(0,Math.min(2,category.getSelectedItemPosition()))];
                previewCatalogPlan(NaturalShoppingIntent.parse(chosen+"원 이내 "+cat+" 추천"));
            }).show();
    }
    /** Keeps simulated picks separate until the user explicitly imports them into the real cart. */
    private void importVirtualCandidates(){
        List<DemoPriceStore.Product> candidates;
        try(DemoPriceStore demo=new DemoPriceStore(this)){candidates=demo.products(true);}
        catch(Exception e){toast("가상 가격 후보를 읽을 수 없어요.");return;}
        if(candidates.isEmpty()){toast("추가할 후보가 없어요.");return;}
        int total=0;StringBuilder names=new StringBuilder();
        for(DemoPriceStore.Product p:candidates){total+=p.simulated;names.append("• ").append(p.name).append(" · ").append(won(p.simulated)).append("\n");}
        new AlertDialog.Builder(this).setTitle("가상 가격 후보 가져오기")
            .setMessage(names+"\n예상 합계 "+won(total)+"\n\n가상 가격은 실제 결제 가격이 아니에요. 실제 구매 기록으로 저장할 때는 결제한 금액으로 수정해야 합니다.")
            .setNegativeButton("취소",null)
            .setPositiveButton("장바구니에 담기",(d,w)->{
                int n=0,skipped=0;
                long available=(long)prefs.getInt("budget",100000)-sumSpent()-SmartCart.total(prefs);
                for(DemoPriceStore.Product p:candidates){
                    if(p.simulated>available){skipped++;continue;}
                    if(SmartCart.add(prefs,p.name,p.simulated,1,"가상 가격 (참고)",p.sourceDay)){
                        n++;available-=p.simulated;
                    }else skipped++;
                }
                toast(n+"개 후보를 장바구니로 가져왔어요"+(skipped>0?" · "+skipped+"개는 예산·중복 확인으로 제외":""));
                show(7);
            }).show();
    }

    private void personalLearningSettingsPanel() {
        LinearLayout c=card();label(c,"개인화 지속 학습 관리",0);
        add(c,text("Kaggle 기본 모델은 그대로 보존하고, 전체 구매 내역을 기록했다고 확인한 주문으로만 기기 내부에서 보정 모델을 학습합니다.",13,MUTED,false),7);
        CheckBox enabled=new CheckBox(this);
        enabled.setText("개인화 예측 적용 사용");
        enabled.setChecked(PersonalizationManager.enabled(prefs));
        add(c,enabled,8);
        enabled.setOnCheckedChangeListener((b,checked)->{
            prefs.edit().putBoolean(PersonalizationManager.ENABLED_KEY,checked).apply();
            toast(checked?"개인화 보정 적용을 활성화했어요.":"기본 Kaggle 모델만 적용합니다.");
            refreshAgentAfterDataChange();
        });
        PersonalizationManager.Snapshot s=PersonalizationManager.getSnapshot(prefs);
        add(c,text("전체 주문 확인 "+s.completeOrders+"회 · 학습용 정답 "+s.examples+"개",14,BLUE,true),8);
        add(c,text("현재 개인화 적용 비중: "+String.format(Locale.KOREA,"%.0f%%",s.influence*100),13,NAVY,false),5);
        add(c,text(s.examples<8?"아직 개인화 적용 전입니다. 확인된 전체 주문과 학습 예제가 더 필요해요.":
            "개인화 모델을 기본 재구매 예측에 제한적으로 적용하고 있어요.",12,MUTED,false),5);
        if(s.examples>0) {
            add(c,text(String.format(Locale.KOREA,
                "시간순 학습 전 예측 손실(낮을수록 좋음) · 기본 %.3f / 보정 %.3f",
                s.baselineLoss,s.adaptiveLoss),12,MUTED,false),5);
            add(c,text("위 지표는 주문을 시간순으로 학습하면서 확인한 참고값이며, 별도 검증 데이터에서의 성능 향상을 보장하지 않아요.",11,MUTED,false),4);
        }
        add(c,button("개인화 학습 갱신 및 AI 재분석",()->runAgentNow(true)),8);
        add(c,button("학습 내용 초기화 (구매 기록 유지)",()->new AlertDialog.Builder(this)
            .setTitle("개인화 모델 초기화")
            .setMessage("개인화 가중치를 초기화하고, 기존 주문의 학습 정답은 재사용하지 않습니다. 주문 기록과 지출 및 기본 Kaggle 모델은 유지됩니다. 이후 새로 확인한 전체 주문부터 다시 학습합니다.")
            .setNegativeButton("취소",null)
            .setPositiveButton("학습 초기화",(d,w)->{
                PersonalizationManager.reset(prefs);
                runAgentNow(false);
                toast("개인화 학습이 초기화되었습니다.");
            }).show()),5);
        add(c,text("※ 기존 4.0 구매 내역은 삭제되지 않아요. 단, 전체 주문 여부가 명시되지 않은 과거 기록은 개인화 학습 정답으로 사용하지 않습니다.",11,MUTED,false),7);
    }

    private void sendTestNotification() {
        if(AgentNotifications.showTest(this))
            toast("테스트 알림을 전송했어요. 알림창을 확인해 보세요.");
        else toast("알림이 차단되어 있어요. 휴대폰 설정에서 살까말까 알림을 허용해 주세요.");
    }
    private void requestNotificationTest() {
        if(Build.VERSION.SDK_INT>=33 && !AgentNotifications.permitted(this)) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},5105);
            return;
        }
        sendTestNotification();
    }
    private void notificationTestDialog() {
        LinearLayout layout=vertical();pad(layout,18,8,18,8);
        add(layout,text("테스트 알림은 자동 분석 알림 설정과 무관하게, 이 버튼을 눌렀을 때만 전송해요. 실제 추천 목록 변경이나 하루 주기 작업은 필요하지 않아요.",13,MUTED,false),0);
        add(layout,text("OS 알림 권한: "+(AgentNotifications.permitted(this)?"허용":"허용 필요"),14,NAVY,true),9);
        add(layout,text("자동 추천 알림: "+(prefs.getBoolean("agent_notify",false)?"켜짐":"꺼짐"),13,NAVY,false),5);
        add(layout,text("마지막 테스트: "+formatTime(prefs.getLong("agent_test_notification_last",0L)),13,NAVY,false),5);
        add(layout,button("지금 테스트 알림 보내기",()->requestNotificationTest()),10);
        add(layout,text("알림을 누르면 AI 쇼핑 계획 화면으로 이동하는지 확인해 보세요. 시스템 설정에서 앱 알림 또는 채널을 차단했다면 전송되지 않을 수 있어요.",12,MUTED,false),9);
        new AlertDialog.Builder(this).setTitle("알림 기능 테스트")
            .setView(layout).setPositiveButton("닫기",null).show();
    }

    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
}
