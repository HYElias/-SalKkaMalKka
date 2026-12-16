package com.example.smartshopping;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.text.DateFormat;
import java.text.NumberFormat;
import java.util.Date;
import java.util.List;
import java.util.Map;
import android.content.DialogInterface;
import java.util.Locale;
import java.util.Random;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Clearly labeled price SIMULATOR for student presentations.
 * It never substitutes synthetic prices into real quote tables or real purchase histories.
 * Timer runs only while this activity is visible, not as a claimed live-price network service.
 */
public final class DemoPriceActivity extends Activity {
    private static final int NAVY=Color.rgb(30,49,67), BLUE=Color.rgb(35,97,166);
    private static final int MUTED=Color.rgb(94,109,124), BG=Color.rgb(246,248,250);
    private static final int BORDER=Color.rgb(222,229,235);
    private static final String PREF="price_demo_v7_1";
    private static final String CHANNEL="price_demo_simulation_only";
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Random random=new Random();
    private final Runnable timer=new Runnable(){@Override public void run(){
        if(!resumed||!prefs.getBoolean("auto",false))return;
        simulate(false);scheduleTick();
    }};
    private SharedPreferences prefs;
    private DemoPriceStore store;
    private ScrollView scroll;
    private boolean resumed=false;

    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        prefs=getSharedPreferences(PREF,MODE_PRIVATE);
        store=new DemoPriceStore(this);
        render();
    }
    @Override protected void onResume(){super.onResume();resumed=true;scheduleTick();}
    @Override protected void onPause(){resumed=false;handler.removeCallbacks(timer);super.onPause();}
    @Override protected void onDestroy(){handler.removeCallbacks(timer);if(store!=null)store.close();super.onDestroy();}

    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private String won(int n){return NumberFormat.getIntegerInstance(Locale.KOREA).format(n)+"원";}
    private String when(long time){return DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.MEDIUM,Locale.KOREA).format(new Date(time));}
    private GradientDrawable background(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private GradientDrawable outlined(int color,int radius){GradientDrawable d=background(color,radius);d.setStroke(dp(1),BORDER);return d;}
    private LinearLayout column(){LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);return c;}
    private void put(LinearLayout parent,View view,int margin){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(margin);parent.addView(view,p);
    }
    private void pad(View v,int p){v.setPadding(dp(p),dp(p),dp(p),dp(p));}
    private TextView text(String msg,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(msg);t.setTextColor(color);t.setTextSize(size);
        if(bold)t.setTypeface(null,Typeface.BOLD);t.setLineSpacing(dp(2),1.0f);return t;
    }
    private Button btn(String name,Runnable action){
        Button b=new Button(this);b.setAllCaps(false);b.setText(name);b.setTextSize(14);b.setMinimumHeight(dp(48));
        b.setTextColor(Color.WHITE);b.setBackgroundTintList(ColorStateList.valueOf(BLUE));
        b.setOnClickListener(v->action.run());return b;
    }
    private Button secondary(String name,Runnable action){
        Button b=new Button(this);b.setAllCaps(false);b.setText(name);b.setTextSize(13);
        b.setTextColor(BLUE);b.setMinimumHeight(dp(46));b.setBackground(outlined(Color.WHITE,12));
        b.setOnClickListener(v->action.run());return b;
    }
    private LinearLayout card(LinearLayout parent){
        LinearLayout c=column();pad(c,16);c.setBackground(outlined(Color.WHITE,16));put(parent,c,12);return c;
    }
    private void message(String m){Toast.makeText(this,m,Toast.LENGTH_LONG).show();}

    private void render(){
        int oldY=scroll==null?0:scroll.getScrollY();
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);
        LinearLayout page=column();page.setPadding(dp(17),dp(17),dp(17),dp(26));scroll.addView(page);
        setContentView(scroll);
        put(page,secondary("‹  앱으로 돌아가기",()->finish()),0);
        put(page,text("가격 변동 상세 설정",23,NAVY,true),10);
        put(page,text("실제 상품명 · 가상 가격 변동",12,MUTED,false),3);
        LinearLayout warning=card(page);warning.setBackground(outlined(Color.rgb(255,248,235),12));
        put(warning,text("가상 시뮬레이션 · 실제 판매가가 아닙니다",14,Color.rgb(127,78,19),true),0);
        put(warning,text("가격 변동은 가상 데이터에만 적용됩니다. 실제 API 가격과 구매 기록, 개인화 학습은 변경하지 않아요.",12,Color.rgb(113,84,45),false),5);
        LinearLayout status=card(page);
        put(status,text("가격 현황",16,NAVY,true),0);
        int visibleCount=store.count();
        String market=prefs.getString(DemoAgentCoordinator.SCENARIO,DemoScenarioEngine.NORMAL);
        String marketName=market.equals(DemoScenarioEngine.FLASH)?"특가 이벤트":market.equals(DemoScenarioEngine.INFLATION)?"가격 급등":market.equals(DemoScenarioEngine.BUDGET)?"예산 부족":"일반 시장";
        put(status,text("상품 "+visibleCount+"종 · AI 장바구니 "+store.cartCount()+"종",19,BLUE,true),7);
        put(status,text("현재 시나리오: "+marketName+" · 자동 가격 변동 "+(prefs.getBoolean("auto",false)?"켜짐":"꺼짐"),12,MUTED,false),5);
        put(status,btn("지금 특가 이벤트 실행 · AI 재분석",()->{
            if(store.count()==0){message("상품명을 먼저 가져와 주세요.");return;}
            prefs.edit().putString(DemoAgentCoordinator.SCENARIO,DemoScenarioEngine.FLASH).apply();
            store.applyScenario(DemoScenarioEngine.FLASH,20261209L);
            analyzeDemo("특가 적용");
        }),9);
        put(status,secondary("다른 시나리오 · 예산 설정 보기",()->{
            View target=scroll.findViewWithTag("scenario_settings");
            if(target!=null)scroll.smoothScrollTo(0,target.getTop());
        }),5);

        LinearLayout options=card(page);
        put(options,text("1. 상품명 불러오기",17,NAVY,true),0);
        int countBefore=store.count();
        boolean showSources=countBefore==0 || prefs.getBoolean("expand_sources",false);
        if(countBefore>0){
            put(options,text(countBefore+"개 상품 등록됨 · 기존 상품 유지",12,MUTED,false),5);
            put(options,secondary(showSources?"상품명 설정 접기":"상품명 변경·추가하기",()->{
                prefs.edit().putBoolean("expand_sources",!showSources).apply();render();
            }),6);
        }
        if(showSources){
        put(options,text("공공 API에서 수집된 상품명 또는 기존 조사 상품명을 사용해요.",12,MUTED,false),6);
        put(options,btn("온라인 가격 API에 저장된 상품으로 시작",()->{
            try {int n=store.seedFromOnline(this);
                message(n>0?"실제 온라인 API 상품명 "+n+"개를 시뮬레이션에 추가했습니다.":"저장된 온라인 가격 상품이 없어요. API 가격 갱신을 먼저 실행하세요.");
            }catch(Exception e){message("상품 불러오기 실패: "+e.getClass().getSimpleName());}
            if(store.count()>0)analyzeDemo("API 상품명 가져온 후 분석");else render();
        }),9);
        put(options,btn("대체 1: API 품목명만 사용 (가격 전부 가상)",()->{
            int n=store.seedFromApiCategories(this);
            message(n>0?"API 품목명 "+n+"개를 추가했습니다. 개별 상품이 아니고 가격도 전부 가상입니다.":"저장된 API 품목명이 없습니다. 품목 목록 API를 먼저 조회하세요.");
            if(store.count()>0)analyzeDemo("API 품목명 가져온 후 분석");else render();
        }),5);
        put(options,btn("대체 2: 기존 한국소비자원 상품명 사용",()->{
            int n=store.seedFromSurvey(this);message(n>0?"한국소비자원 조사 상품명 "+n+"개를 추가했습니다.":"저장된 조사 상품을 찾지 못했어요.");if(store.count()>0)analyzeDemo("조사 상품명 가져온 후 분석");else render();
        }),5);
        put(options,text("API 품목명은 실제 개별 상품이 아니고 가격은 모두 가상입니다. 한국소비자원 대체 상품명은 별도 출처가 표시돼요.",11,MUTED,false),5);
        }
        LinearLayout control=card(page);
        put(control,text("2. 가상 가격 변동",17,NAVY,true),0);
        int count=store.count();put(control,text("등록된 API/조사 상품명: "+count+"개 · 표시 가격은 가상 시뮬레이션",12,MUTED,false),5);
        String[] times={"10초","30초","60초"};int[] values={10,30,60};
        Spinner spinner=new Spinner(this);spinner.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,times));
        int current=prefs.getInt("interval",30);spinner.setSelection(current==10?0:current==60?2:1);
        put(control,text("가격 변화 간격 (앱이 전경에 있을 때)",12,MUTED,false),8);
        put(control,spinner,4);
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onItemSelected(android.widget.AdapterView<?> parent,View view,int position,long id){
                int v=values[position];if(v!=prefs.getInt("interval",30)){prefs.edit().putInt("interval",v).apply();scheduleTick();}
            }
            public void onNothingSelected(android.widget.AdapterView<?> parent){}
        });
        Switch auto=new Switch(this);auto.setText("가상 가격 자동 변동");auto.setTextSize(14);auto.setChecked(prefs.getBoolean("auto",false));
        put(control,auto,10);auto.setOnCheckedChangeListener((v,on)->{
            prefs.edit().putBoolean("auto",on).apply();scheduleTick();
            message(on?"가격 시뮬레이션 시작 · 일반 앱 화면에서도 변동됩니다.":"가격 시뮬레이션을 중지했습니다.");
        });
        Switch notify=new Switch(this);notify.setText("AI 가상 장바구니에 상품 추가 시 알림");notify.setTextSize(14);
        notify.setChecked(prefs.getBoolean("notify",false));put(control,notify,6);
        notify.setOnCheckedChangeListener((v,on)->{
            if(on && Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
                prefs.edit().putBoolean("notify",false).apply();requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},7112);
            } else prefs.edit().putBoolean("notify",on).apply();
        });
        put(control,btn("가격 한 번 변화시키기",()->simulate(false)),10);
        put(control,btn("특가 적용 후 AI 다시 분석",()->simulate(true)),5);
        put(control,text("특가 적용 시 가상 가격을 목표가 아래로 조정해요. 예산과 AI 추천 조건에 따라 장바구니에 담기지 않을 수도 있어요.",12,MUTED,false),6);
        long last=prefs.getLong("last_step",0);
        put(control,text("마지막 가상 변동: "+(last==0?"없음":when(last)),12,MUTED,false),7);

        LinearLayout agent=card(page);agent.setTag("scenario_settings");
        put(agent,text("3. AI 시뮬레이션 에이전트 · 예산 최적화",17,NAVY,true),0);
        put(agent,text("재구매 예측 모델로 분석해요. 구매 기록이 없는 상품의 분석값에는 가상 주문 정보가 사용될 수 있어요.",12,MUTED,false),6);
        String scenario=prefs.getString(DemoAgentCoordinator.SCENARIO,DemoScenarioEngine.NORMAL);
        String[] scenarioNames={"일반 시장 (소폭 변동)","특가 이벤트 (가격 하락)","가격 급등", "예산 부족 (설정 예산의 35%)"};
        String[] scenarioValues={DemoScenarioEngine.NORMAL,DemoScenarioEngine.FLASH,DemoScenarioEngine.INFLATION,DemoScenarioEngine.BUDGET};
        Spinner scenarioSelect=new Spinner(this);
        scenarioSelect.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,scenarioNames));
        int selectedScenario=0;
        for(int i=0;i<scenarioValues.length;i++)if(scenarioValues[i].equals(scenario))selectedScenario=i;
        scenarioSelect.setSelection(selectedScenario);put(agent,scenarioSelect,7);
        scenarioSelect.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(android.widget.AdapterView<?> parent,View v,int pos,long id){
                if(!scenarioValues[pos].equals(prefs.getString(DemoAgentCoordinator.SCENARIO,DemoScenarioEngine.NORMAL)))
                    prefs.edit().putString(DemoAgentCoordinator.SCENARIO,scenarioValues[pos]).apply();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent){}
        });
        int budget=prefs.getInt(DemoAgentCoordinator.BUDGET,60000);
        put(agent,text("기본 가상 쇼핑 예산: "+won(budget)+(DemoScenarioEngine.BUDGET.equals(scenario)?" · 예산 부족 시나리오 적용 중":""),13,BLUE,true),8);
        put(agent,btn("가상 예산 수정",()->changeBudget()),5);
        put(agent,btn("선택 시나리오 실행 (고정 난수 · 재현 가능)",()->runScenario()),7);
        put(agent,btn("지금 AI 재분석 및 가상 장바구니 재구성",()->analyzeDemo("사용자 요청 분석")),5);
        put(agent,btn("AI 추천 잠금 모두 해제 · 자동 관리로 복귀",()->{
            store.resetManualOverrides();analyzeDemo("사용자 잠금 해제");
        }),5);
        put(agent,text("Gemini 자연어 시뮬레이션 명령 (Firebase 설정 필요)",13,NAVY,true),12);
        EditText language=new EditText(this);language.setHint("예: 특가를 적용하고 가상 예산을 3만 원으로 바꿔줘");
        language.setSingleLine(false);language.setMinLines(2);put(agent,language,4);
        put(agent,btn("Gemini로 시나리오·예산 명령 해석",()->{
            GeminiShoppingAssistant.proposeSimulation(this,language.getText().toString(),new GeminiShoppingAssistant.Callback(){
                @Override public void success(JSONObject proposal){runOnUiThread(()->{
                    if(!isFinishing())previewDemoGemini(proposal);
                });}
                @Override public void failure(String err){runOnUiThread(()->{if(!isFinishing())
                    new AlertDialog.Builder(DemoPriceActivity.this).setTitle("Gemini 안내").setMessage(err).setPositiveButton("확인",null).show();});}
            });
        }),7);
        put(agent,text("Gemini는 허용된 시나리오와 예산 변경만 제안합니다. 앱이 확인 창을 표시한 뒤 실행하며 실제 상품·가격 DB는 변경하지 않습니다.",11,MUTED,false),5);
        Map<String,DemoPriceStore.AgentDecision> decisions=store.decisions();
        int estimated=0;for(DemoPriceStore.Product pr:store.products(true))estimated+=pr.simulated;
        put(agent,text("AI 가상 장바구니: "+store.cartCount()+"종 · 가상 합계 "+won(estimated),14,NAVY,true),9);
        put(agent,text("파란색 판단 근거는 AI 재구매 확률 + 목표가 + 예산 규칙을 결합한 결과입니다.",11,MUTED,false),4);
        SharedPreferences user=getSharedPreferences(ShoppingAgentEngine.PREFS,MODE_PRIVATE);
        PersonalizationManager.Snapshot snapshot=PersonalizationManager.getSnapshot(user);
        put(agent,text("실제 사용자 개인화 학습: 완료 주문 "+snapshot.completeOrders+"회 · 학습 예제 "+snapshot.examples+"개",12,MUTED,false),7);
        if(snapshot.examples>=8)put(agent,text(String.format(Locale.KOREA,"실제 구매 정답 기반 평균 로그 손실: Kaggle %.3f / 개인화 %.3f (낮을수록 좋음)",snapshot.baselineLoss,snapshot.adaptiveLoss),12,MUTED,false),4);
        else put(agent,text("개인화 모델 성능 비교: 검증할 실제 주문 예제 부족 (시뮬레이션 결과로 학습하지 않음)",12,MUTED,false),4);

        LinearLayout offers=card(page);
        put(offers,text("4. 상품별 가상 가격과 AI 판단",17,NAVY,true),0);
        List<DemoPriceStore.Product> products=store.products(false);
        if(products.isEmpty())put(offers,text("상품이 없어요. 먼저 위의 공공 API 상품명 불러오기 버튼을 눌러주세요.",13,MUTED,false),9);
        for(DemoPriceStore.Product p:products){
            LinearLayout item=column();pad(item,10);item.setBackground(background(Color.rgb(245,248,253),10));put(offers,item,9);
            put(item,text(p.name,13,NAVY,true),0);
            put(item,text(p.source+" · 원본 기준일 "+p.sourceDay,11,MUTED,false),3);
            boolean allFake=p.source.contains("시작가격도 가상");
            put(item,text((allFake?"가상 시작가격 ":"원본 참고 가격 ")+won(p.reference)+" / 가상 현재가 "+won(p.simulated),13,BLUE,true),5);
            String change=p.simulated<p.previous?"▼ ":p.simulated>p.previous?"▲ ":"— ";
            put(item,text("직전 가상 가격: "+won(p.previous)+" · "+change+"  /  가상 목표가 "+won(p.target)+(p.inCart?"  · 가상 장바구니에 담김":""),11,MUTED,false),4);
            DemoPriceStore.AgentDecision decision=decisions.get(p.id);
            if(decision!=null){
                String prob=String.format(Locale.KOREA,"%.1f%%",Math.max(0,decision.probability)*100);
                put(item,text("Kaggle 재구매 예측 "+prob+(decision.demoFeatures?" · [가상 구매 이력 입력]":" · [사용자 기록 입력]"),12,BLUE,true),5);
                put(item,text((decision.selected?"AI 선택 · ":"AI 보류 · ")+decision.reason,11,MUTED,false),3);
            }else put(item,text("AI 재분석 전 · 분석 버튼을 눌러주세요.",11,MUTED,false),4);
            put(item,btn("이 상품의 가상 목표가 수정",()->editTarget(p)),5);
            put(item,btn("상품 가격 그래프 보기",()->{prefs.edit().putString("chart_id",p.id).apply();render();}),4);
            if(p.manual==0)put(item,btn("사용자 고정: AI가 이 상품을 삭제하지 않게",()->{
                store.setManual(p.id,1);analyzeDemo("수동 장바구니 고정");
            }),4);
            else put(item,btn("사용자 지정 잠금 해제",()->{
                store.setManual(p.id,0);analyzeDemo("수동 잠금 해제");
            }),4);
            if(p.manual!=-1)put(item,btn("이 상품은 추천하지 않기",()->{
                store.setManual(p.id,-1);analyzeDemo("수동 추천 제외");
            }),4);
        }

        LinearLayout graph=card(page);put(graph,text("5. 가상 가격 변동 그래프",17,NAVY,true),0);
        String graphId=prefs.getString("chart_id","");
        DemoPriceStore.Product graphProduct=null;
        for(DemoPriceStore.Product p:products)if(p.id.equals(graphId)){graphProduct=p;break;}
        if(graphProduct==null&&!products.isEmpty())graphProduct=products.get(0);
        if(graphProduct!=null){
            put(graph,text(graphProduct.name+" · 파란선은 가상 가격, 주황선은 가상 목표가",12,MUTED,false),7);
            put(graph,new DemoPriceChart(this,store.chartPrices(graphProduct.id,40),graphProduct.target),5);
        }else put(graph,text("등록된 시뮬레이션 상품이 없습니다.",12,MUTED,false),5);

        LinearLayout cart=card(page);
        put(cart,text("6. AI가 최적화한 가상 장바구니",17,NAVY,true),0);
        put(cart,text("재구매 예측·목표 가격·예산 최적화로 선택한 상품입니다. 실제 장바구니·구매 기록·학습 데이터와 분리되어 있습니다.",12,MUTED,false),6);
        List<DemoPriceStore.Product> cartItems=store.products(true);
        int total=0;
        for(DemoPriceStore.Product p:cartItems){
            total+=p.simulated;
            put(cart,text("• "+p.name+" — 가상 "+won(p.simulated),12,NAVY,false),6);
            put(cart,btn("장바구니에서 제거: "+p.name,()->{store.removeFromCart(p.id);analyzeDemo("장바구니에서 사용자 제외");}),3);
        }
        put(cart,text("담긴 상품 "+cartItems.size()+"종 · 가상 합계 "+won(total),15,BLUE,true),8);
        int scenarioBudget=prefs.getInt(DemoAgentCoordinator.BUDGET,60000);
        if(DemoScenarioEngine.BUDGET.equals(scenario))scenarioBudget=Math.max(1000,(int)(scenarioBudget*.35));
        if(total>scenarioBudget)put(cart,text("고정된 상품 때문에 가상 예산 "+won(scenarioBudget)+"을 초과했습니다.",12,Color.rgb(175,61,45),true),7);
        if(!cartItems.isEmpty())put(cart,btn("선택 상품 모두 제외 · AI 자동 담기 잠금",()->{store.clearCart();analyzeDemo("사용자 장바구니 비우기");}),5);

        LinearLayout logControls=card(page);
        put(logControls,text("7. 실행 기록 및 데이터 관리",17,NAVY,true),0);
        put(logControls,text("가격 변화·AI 판단·장바구니 실행 결과를 기록합니다.",12,MUTED,false),5);
        boolean showLogs=prefs.getBoolean("expand_logs",false);
        put(logControls,secondary(showLogs?"상세 로그 접기":"상세 실행 로그 펼치기",()->{
            prefs.edit().putBoolean("expand_logs",!showLogs).apply();render();
        }),8);
        if(showLogs){
        LinearLayout trace=card(page);
        put(trace,text("AI 에이전트 행동 로그 · 판단 기록",16,NAVY,true),0);
        put(trace,text("가상 가격 → 재구매 예측 → 예산 최적화 → 장바구니 변경 이력",12,MUTED,false),5);
        List<String> logs=store.agentEvents(18);
        if(logs.isEmpty())put(trace,text("아직 AI 분석을 실행하지 않았어요.",12,MUTED,false),5);
        for(String line:logs)put(trace,text("• "+line,11,MUTED,false),6);

        LinearLayout events=card(page);
        put(events,text("가상 가격 변동 기록",16,NAVY,true),0);
        List<String> history=store.events(8);
        if(history.isEmpty())put(events,text("아직 시뮬레이션 기록이 없습니다.",12,MUTED,false),5);
        for(String e:history)put(events,text("• "+e+" (가상)",11,MUTED,false),6);
        }
        put(logControls,secondary("시뮬레이션 데이터만 초기화",()->new AlertDialog.Builder(this)
            .setTitle("가격 시뮬레이션 초기화")
            .setMessage("가상 상품, 가상 변동 기록, 가상 장바구니만 삭제합니다. 실제 API 및 기존 구매 기록은 그대로 유지합니다.")
            .setNegativeButton("취소",null).setPositiveButton("가상 데이터 삭제",(d,w)->{store.clearDemo();prefs.edit().remove("last_step").remove("chart_id").apply();render();}).show()),11);
        if(oldY>0)scroll.post(()->scroll.scrollTo(0,oldY));
    }
    private void editTarget(DemoPriceStore.Product p){
        EditText field=new EditText(this);field.setInputType(InputType.TYPE_CLASS_NUMBER);field.setSingleLine(true);field.setText(String.valueOf(p.target));
        new AlertDialog.Builder(this).setTitle("가상 목표가 설정 — "+p.name)
            .setView(field).setNegativeButton("취소",null).setPositiveButton("저장",(d,w)->{
                try{int value=Integer.parseInt(field.getText().toString().trim());if(!store.setTarget(p.id,value))message("설정 가능한 가상 가격 범위보다 목표가가 낮습니다. 기준 가격의 약 70%보다 높은 값을 입력해 주세요.");else analyzeDemo("목표가 변경 후 분석");}
                catch(Exception e){message("올바른 숫자를 입력해 주세요.");}
            }).show();
    }
    private void simulate(boolean forced){
        if(store.count()==0){message("먼저 실제 API 상품명 또는 조사 상품명을 불러와 주세요.");return;}
        DemoPriceStore.Tick result=store.tick(random,forced);
        prefs.edit().putLong("last_step",System.currentTimeMillis()).apply();
        store.log("PRICE","가상 가격 "+result.changed+"종 변경"+(forced?" · 특가 적용":""));
        analyzeDemo(forced?"강제 하락 후 AI 판단":"시세 변동 후 AI 판단");
    }
    private void previewDemoGemini(JSONObject proposal){
        JSONArray actions=proposal.optJSONArray("actions");if(actions==null)return;
        String scenario=null;int budget=0;boolean run=false;
        for(int i=0;i<Math.min(8,actions.length());i++){
            JSONObject a=actions.optJSONObject(i);if(a==null)continue;
            String type=a.optString("type","");
            if(type.equals("scenario")){
                String value=a.optString("value","");
                if(value.equals(DemoScenarioEngine.NORMAL)||value.equals(DemoScenarioEngine.FLASH)||
                    value.equals(DemoScenarioEngine.INFLATION)||value.equals(DemoScenarioEngine.BUDGET))scenario=value;
            }else if(type.equals("budget")){
                int requested=a.optInt("value",0);if(requested>=1000&&requested<=2000000)budget=requested;
            }else if(type.equals("run"))run=true;
        }
        if(scenario==null&&budget==0&&!run){message("실행 가능한 시뮬레이션 명령이 없습니다.");return;}
        final String newScenario=scenario;final int newBudget=budget;
        String details="AI 설명: "+proposal.optString("summary","")+"\n"+
            (scenario==null?"":"시나리오: "+scenario+"\n")+
            (budget==0?"":"가상 예산: "+won(budget)+"\n")+
            "\n실제 API와 구매 기록은 변경하지 않습니다.";
        new AlertDialog.Builder(this).setTitle("Gemini 작업 승인").setMessage(details)
            .setNegativeButton("취소",null).setPositiveButton("실행",(d,w)->{
                SharedPreferences.Editor editor=prefs.edit();
                if(newScenario!=null)editor.putString(DemoAgentCoordinator.SCENARIO,newScenario);
                if(newBudget!=0)editor.putInt(DemoAgentCoordinator.BUDGET,newBudget);
                editor.apply();
                if(store.count()>0){
                    if(newScenario!=null)store.applyScenario(newScenario,20261209L);
                    analyzeDemo("Gemini 승인 작업 · 시나리오/예산 재분석");
                }else {message("설정은 저장했습니다. 먼저 상품명을 불러와 주세요.");render();}
            }).show();
    }
    private void changeBudget(){
        EditText field=new EditText(this);field.setInputType(InputType.TYPE_CLASS_NUMBER);
        field.setText(String.valueOf(prefs.getInt(DemoAgentCoordinator.BUDGET,60000)));
        new AlertDialog.Builder(this).setTitle("시뮬레이션 쇼핑 예산")
            .setMessage("이 금액은 실제 월 예산과 별도로 관리돼요.")
            .setView(field).setNegativeButton("취소",null).setPositiveButton("저장",(d,w)->{
                try{
                    int v=Integer.parseInt(field.getText().toString().trim());
                    if(v<1000||v>2000000){message("1,000~2,000,000원 사이로 입력하세요.");return;}
                    prefs.edit().putInt(DemoAgentCoordinator.BUDGET,v).apply();analyzeDemo("시뮬레이션 예산 수정");
                }catch(Exception e){message("올바른 숫자를 입력하세요.");}
            }).show();
    }
    private void runScenario(){
        if(store.count()==0){message("먼저 API 또는 조사 상품명을 불러와 주세요.");return;}
        String mode=prefs.getString(DemoAgentCoordinator.SCENARIO,DemoScenarioEngine.NORMAL);
        int changed=store.applyScenario(mode,20261209L);
        store.log("SCENARIO","가상 상황 실행: "+mode+" · 가격 변경 "+changed+"종 · 고정 시드 20261209");
        prefs.edit().putLong("last_step",System.currentTimeMillis()).apply();
        analyzeDemo("상황별 가격/예산 시나리오: "+mode);
    }
    private void analyzeDemo(String reason){
        if(store.count()==0){message("먼저 상품명을 불러와 주세요.");render();return;}
        try{
            DemoAgentCoordinator.Report r=DemoAgentCoordinator.analyze(this,store,reason);
            message("AI 재분석 완료 · "+r.selected+"종 선택, "+won(r.total)+" / 예산 "+won(r.budget)+
                " · 추가 "+r.added+"종 · 제외 "+r.removed+"종");
            if(r.added>0)sendDemoNotification(r.added);
        }catch(Exception e){store.log("ERROR","AI 재분석 실패: "+e.getClass().getSimpleName());
            message("AI 재분석 오류: "+e.getClass().getSimpleName());}
        render();
    }
    private void scheduleTick(){
        handler.removeCallbacks(timer);
        if(resumed && prefs.getBoolean("auto",false)&&store!=null&&store.count()>0)
            handler.postDelayed(timer,prefs.getInt("interval",30)*1000L);
    }
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] results){
        super.onRequestPermissionsResult(requestCode,permissions,results);
        if(requestCode==7112){boolean ok=results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED;
            prefs.edit().putBoolean("notify",ok).apply();message(ok?"가상 가격 알림이 활성화되었습니다.":"알림 권한을 허용하지 않아 알림이 꺼졌습니다.");render();}
    }
    private void sendDemoNotification(int added){
        if(!prefs.getBoolean("notify",false))return;
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return;
        NotificationManager nm=(NotificationManager)getSystemService(Context.NOTIFICATION_SERVICE);
        if(nm==null||!nm.areNotificationsEnabled())return;
        nm.createNotificationChannel(new NotificationChannel(CHANNEL,"가상 가격 알림",NotificationManager.IMPORTANCE_DEFAULT));
        Intent intent=new Intent(this,DemoPriceActivity.class);
        PendingIntent pending=PendingIntent.getActivity(this,7113,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification n=new Notification.Builder(this,CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("[시뮬레이션] AI 가상 장바구니 변경")
            .setContentText("AI의 가상 쇼핑 분석으로 가상 장바구니에 "+added+"종 추가했습니다.")
            .setContentIntent(pending).setAutoCancel(true).build();
        nm.notify(7114,n);
    }
}
