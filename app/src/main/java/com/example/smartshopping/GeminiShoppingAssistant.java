package com.example.smartshopping;

import android.content.Context;
import android.content.SharedPreferences;
import com.google.firebase.FirebaseApp;
import com.google.firebase.ai.FirebaseAI;
import com.google.firebase.ai.type.GenerativeBackend;
import com.google.firebase.ai.GenerativeModel;
import com.google.firebase.ai.java.GenerativeModelFutures;
import com.google.firebase.ai.type.Content;
import com.google.firebase.ai.type.GenerateContentResponse;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.FutureCallback;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.concurrent.Executor;

/** Gemini only translates natural language into a proposed command; application validates it. */
public final class GeminiShoppingAssistant {
    public interface Callback {void success(JSONObject proposal);void failure(String message);}
    private GeminiShoppingAssistant(){}
    public static boolean configured(Context context) {return !FirebaseApp.getApps(context).isEmpty();}
    public static void propose(Context context,String message,SharedPreferences prefs,Callback callback) {
        if(!configured(context)){callback.failure("Firebase 연결 정보가 없습니다. 앱에 google-services.json을 추가하고 다시 실행하세요.");return;}
        if(message==null||message.trim().isEmpty()){callback.failure("요청을 입력해 주세요.");return;}
        if(message.length()>1500){callback.failure("요청이 너무 길어요 (최대 1500자).");return;}
        JSONObject catalog=new JSONObject();JSONArray allowed=new JSONArray();
        try{
            JSONArray watched=new JSONArray(prefs.getString("official_watch","[]"));
            for(int i=0;i<watched.length()&&i<80;i++){
                JSONObject o=watched.optJSONObject(i);if(o==null)continue;
                String name=o.optString("name");if(!name.isEmpty()&&!catalog.has(name)) {catalog.put(name,o.optInt("target",0));allowed.put(name);}
            }
            JSONArray cart=SmartCart.list(prefs);
            for(int i=0;i<cart.length();i++){
                JSONObject o=cart.optJSONObject(i);if(o==null)continue;
                String name=o.optString("name");if(!name.isEmpty()&&!catalog.has(name)){catalog.put(name,0);allowed.put(name);}
            }
            JSONArray plan=ShoppingAgentEngine.getPlan(context).optJSONArray("items");
            if(plan!=null)for(int i=0;i<plan.length();i++){
                JSONObject o=plan.optJSONObject(i);if(o==null)continue;
                String name=o.optString("name");if(!name.isEmpty()&&!catalog.has(name)){catalog.put(name,0);allowed.put(name);}
            }
        }catch(Exception e){callback.failure("상품 목록을 준비할 수 없어요.");return;}
        String prompt="당신은 쇼핑 앱의 명령 해석기입니다. JSON 객체 한 개만 반환하세요. " +
            "필수 형식: {\"summary\":\"간단한 설명\",\"actions\":[{\"type\":\"plan\",\"budget\":20000,\"category\":\"food\",\"query\":\"\"}]} " +
            "명령: add, remove, quantity, find, plan. 예산 이내 추천·상품 골라줘·식품 추천·장바구니 구성처럼 " +
            "여러 상품을 선택하는 요청은 반드시 plan 작업을 반환하세요. plan에는 budget(원 단위 정수, 미지정 0), " +
            "category(food/household/all), query(상품명 키워드, 없으면 빈 문자열)를 포함하세요. " +
            "plan은 기존 관심 상품뿐 아니라 전체 로컬 상품 DB를 검색하고 사용자 승인 후에만 장바구니에 저장됩니다. " +
            "add/remove/quantity는 제공된 제품명 중 정확히 선택하며 수량 qty는 1~99 정수. " +
            "목록에 없는 특정 상품은 find + query를 반환하세요. 상품 가격이나 재고는 만들어내지 마세요. " +
            "사용자가 명시하지 않은 구매 완료, 결제, 가격 변경 등의 행동은 금지입니다. " +
            "등록된 특정 상품: "+allowed.toString()+"\n사용자 요청: "+message;
        try {
            GenerativeModel ai=FirebaseAI.getInstance(GenerativeBackend.googleAI())
                .generativeModel("gemini-3.5-flash-lite");
            GenerativeModelFutures model=GenerativeModelFutures.from(ai);
            Content content=new Content.Builder().addText(prompt).build();
            Executor executor=command->new Thread(command,"gemini-response").start();
            Futures.addCallback(model.generateContent(content),new FutureCallback<GenerateContentResponse>() {
                @Override public void onSuccess(GenerateContentResponse response){
                    try {callback.success(extract(response.getText()));}
                    catch(Exception e){callback.failure("Gemini 응답을 명령으로 해석하지 못했어요.");}
                }
                @Override public void onFailure(Throwable t){android.util.Log.e("GeminiConnection","Gemini request failed",t);
                    callback.failure("Gemini 연결 실패: "+t.getClass().getSimpleName()+". Gemini 연결 상태 및 App Check를 확인하세요.");}
            },executor);
        }catch(Exception e){callback.failure("Gemini 초기화 실패: "+e.getClass().getSimpleName());}
    }
    /** Separately constrained command interpreter for the isolated simulation; no real cart access. */
    public static void proposeSimulation(Context context,String message,Callback callback){
        if(!configured(context)){callback.failure("Gemini가 연결되지 않았어요. 가격 변동 상황은 직접 선택할 수 있어요.");return;}
        if(message==null||message.trim().isEmpty()||message.length()>1000){callback.failure("1~1000자 자연어 요청을 입력해 주세요.");return;}
        String prompt="당신은 가상 쇼핑 시뮬레이션 명령 해석기입니다. 오직 JSON 객체로 반환하세요. "+
            "형식: {\"summary\":\"설명\",\"actions\":[{\"type\":\"scenario\",\"value\":\"flash\"},{\"type\":\"budget\",\"value\":30000},{\"type\":\"run\"}]}. "+
            "scenario 값은 normal(일반), flash(특가 할인), inflation(가격 급등), budget(예산 부족) 중 하나. budget은 원 단위 정수. run은 분석 실행. "+
            "요청이 명확하지 않으면 actions는 빈 배열. 요청하지 않은 행동 추가하지 마세요. 실제 가격·실제 구매·개인정보에 접근 불가. 사용자 입력: "+message;
        try {
            GenerativeModel ai=FirebaseAI.getInstance(GenerativeBackend.googleAI()).generativeModel("gemini-3.5-flash-lite");
            GenerativeModelFutures f=GenerativeModelFutures.from(ai);
            Executor executor=cmd->new Thread(cmd,"gemini-demo-response").start();
            Futures.addCallback(f.generateContent(new Content.Builder().addText(prompt).build()),new FutureCallback<GenerateContentResponse>(){
                @Override public void onSuccess(GenerateContentResponse response){
                    try {callback.success(extract(response.getText()));}
                    catch(Exception e){callback.failure("Gemini의 명령 형식을 이해하지 못했어요.");}
                }
                @Override public void onFailure(Throwable error){callback.failure("Gemini 연결 실패: "+error.getClass().getSimpleName());}
            },executor);
        }catch(Exception e){callback.failure("Gemini 초기화 실패: "+e.getClass().getSimpleName());}
    }
    static JSONObject extract(String value)throws Exception {
        if(value==null||value.length()>30000)throw new IllegalArgumentException();
        int start=value.indexOf('{'),end=value.lastIndexOf('}');
        if(start<0||end<start)throw new IllegalArgumentException();
        JSONObject o=new JSONObject(value.substring(start,end+1));
        if(o.optJSONArray("actions")==null)throw new IllegalArgumentException();
        return o;
    }
}
