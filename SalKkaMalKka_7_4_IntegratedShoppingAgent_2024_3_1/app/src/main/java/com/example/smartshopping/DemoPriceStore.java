package com.example.smartshopping;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Dedicated, removable DEMO-only cache. Never writes to the actual online/Consumer price databases. */
public final class DemoPriceStore extends SQLiteOpenHelper implements AutoCloseable {
    public static final String DB_NAME="shopping_simulation_only_v1.db";
    private static final int MAX_PRODUCTS=24;
    public DemoPriceStore(Context context){super(context,DB_NAME,null,2);}

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE demo_products (id TEXT PRIMARY KEY, name TEXT NOT NULL, source TEXT NOT NULL, source_day TEXT NOT NULL, reference_price INTEGER NOT NULL, simulated_price INTEGER NOT NULL, previous_price INTEGER NOT NULL, target_price INTEGER NOT NULL, changed_at INTEGER NOT NULL, in_cart INTEGER NOT NULL DEFAULT 0, manual_override INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE demo_events (event_id INTEGER PRIMARY KEY AUTOINCREMENT, product_id TEXT NOT NULL, old_price INTEGER NOT NULL, new_price INTEGER NOT NULL, changed_at INTEGER NOT NULL)");
        createAgentTables(db);
    }
    private void createAgentTables(SQLiteDatabase db){
        db.execSQL("CREATE TABLE IF NOT EXISTS demo_agent_decisions (product_id TEXT PRIMARY KEY, probability REAL NOT NULL, demo_features INTEGER NOT NULL, selected INTEGER NOT NULL, score REAL NOT NULL, reason TEXT NOT NULL, analyzed_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS demo_agent_events (event_id INTEGER PRIMARY KEY AUTOINCREMENT, happened_at INTEGER NOT NULL, kind TEXT NOT NULL, product_id TEXT, message TEXT NOT NULL)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int from,int to){
        if(from<2){db.execSQL("ALTER TABLE demo_products ADD COLUMN manual_override INTEGER NOT NULL DEFAULT 0");createAgentTables(db);}
    }

    public static final class Product {
        public final String id,name,source,sourceDay;
        public final int reference,simulated,previous,target;
        public final long changedAt;
        public final boolean inCart;
        public final int manual;
        Product(Cursor c){
            id=c.getString(0); name=c.getString(1); source=c.getString(2); sourceDay=c.getString(3);
            reference=c.getInt(4); simulated=c.getInt(5); previous=c.getInt(6); target=c.getInt(7);
            changedAt=c.getLong(8); inCart=c.getInt(9)!=0; manual=c.getInt(10);
        }
    }
    public static final class Tick {
        public final int changed,cartAdded;
        Tick(int changed,int cartAdded){this.changed=changed;this.cartAdded=cartAdded;}
    }

    /** Always preserves manually set demo prices/target/cart when called a second time. */
    private boolean seed(SQLiteDatabase db,String id,String name,String origin,String sourceDay,int reference) {
        if(reference<100 || name==null || name.trim().isEmpty())return false;
        ContentValues v=new ContentValues();
        v.put("id",id);v.put("name",name);v.put("source",origin);v.put("source_day",sourceDay);
        v.put("reference_price",reference);v.put("simulated_price",reference);v.put("previous_price",reference);
        v.put("target_price",Math.max(1,(int)Math.round(reference*.95)));v.put("changed_at",System.currentTimeMillis());v.put("in_cart",0);
        return db.insertWithOnConflict("demo_products",null,v,SQLiteDatabase.CONFLICT_IGNORE)!=-1;
    }

    /** Import ONLY real product names and the historical reference price from the online government API cache. */
    public int seedFromOnline(Context context) {
        int imported=0;
        try(OnlinePriceStore source=new OnlinePriceStore(context)) {
            SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
            try {
                List<OnlinePriceStore.Category> categories=source.categories("",250);
                for(OnlinePriceStore.Category category:categories) {
                    if(count(db)>=MAX_PRODUCTS)break;
                    for(OnlinePriceStore.Quote quote:source.latestQuotes(category.code,30)) {
                        if(count(db)>=MAX_PRODUCTS)break;
                        int base=quote.estimatedPrice();
                        if(seed(db,"online:"+category.code+":"+quote.id,quote.name,
                            "온라인 가격 API 상품명",quote.day,base))imported++;
                    }
                }
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
        }
        return imported;
    }

    /** Fallback for successful item-list responses without price quotes.
     *  Category labels are genuine API data; even the initial reference price is synthetic.
     */
    public int seedFromApiCategories(Context context){
        int imported=0;
        try(OnlinePriceStore source=new OnlinePriceStore(context)) {
            SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
            try {
                for(OnlinePriceStore.Category category:source.categories("",250)) {
                    if(count(db)>=MAX_PRODUCTS)break;
                    // Category names are not individual purchasable SKUs: label this explicitly.
                    int fakeStartingPrice=3500+Math.floorMod(category.code.hashCode(),22)*500;
                    if(seed(db,"category:"+category.code,category.name,
                        "온라인 API 품목명(개별 상품 아님) · 시작가격도 가상",
                        "실제 가격일자 없음",fakeStartingPrice))imported++;
                }
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
        }
        return imported;
    }

    /** Explicit fallback: product names and old reference prices are from the existing KCA survey DB. */
    public int seedFromSurvey(Context context) {
        String[] keywords={"햇반","진라면","삼다수","신라면","비비고","참치","세제","화장지","우유","라면","즉석밥"};
        int imported=0;
        try(ConsumerPriceStore source=new ConsumerPriceStore(context)) {
            SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
            try {
                for(String word:keywords){
                    for(String name:source.searchProducts(word,4)) {
                        if(count(db)>=MAX_PRODUCTS)break;
                        String day=source.latestDateFor(name);
                        ConsumerPriceStore.PriceSummary s=source.summary(name,day);
                        if(s!=null && seed(db,"survey:"+name,name,"한국소비자원 조사 상품명",day,s.minimum))imported++;
                    }
                    if(count(db)>=MAX_PRODUCTS)break;
                }
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
        }catch(Exception ignored) {return imported;}
        return imported;
    }

    private int count(SQLiteDatabase db){
        try(Cursor c=db.rawQuery("SELECT COUNT(*) FROM demo_products",null)){return c.moveToFirst()?c.getInt(0):0;}
    }
    public int count(){return count(getReadableDatabase());}
    public List<Product> products(boolean onlyCart){
        List<Product> out=new ArrayList<>();String sql="SELECT id,name,source,source_day,reference_price,simulated_price,previous_price,target_price,changed_at,in_cart,manual_override FROM demo_products"+(onlyCart?" WHERE in_cart=1":"")+" ORDER BY in_cart DESC, name COLLATE NOCASE LIMIT 50";
        try(Cursor c=getReadableDatabase().rawQuery(sql,null)){while(c.moveToNext())out.add(new Product(c));}
        return out;
    }
    public int cartCount(){try(Cursor c=getReadableDatabase().rawQuery("SELECT COUNT(*) FROM demo_products WHERE in_cart=1",null)){return c.moveToFirst()?c.getInt(0):0;}}
    public void clearCart(){ContentValues v=new ContentValues();v.put("in_cart",0);v.put("manual_override",-1);getWritableDatabase().update("demo_products",v,"in_cart=1",null);}
    public void resetManualOverrides(){ContentValues v=new ContentValues();v.put("manual_override",0);getWritableDatabase().update("demo_products",v,null,null);}
    public void setManual(String id,int lock){if(lock<-1||lock>1)throw new IllegalArgumentException();
        ContentValues v=new ContentValues();v.put("manual_override",lock);
        if(lock==-1)v.put("in_cart",0);if(lock==1)v.put("in_cart",1);
        getWritableDatabase().update("demo_products",v,"id=?",new String[]{id});}
    public void removeFromCart(String id){setManual(id,-1);}
    public void clearDemo(){SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{db.delete("demo_events",null,null);db.delete("demo_products",null,null);db.delete("demo_agent_decisions",null,null);db.delete("demo_agent_events",null,null);db.setTransactionSuccessful();}finally{db.endTransaction();}}

    public boolean setTarget(String id,int target){
        if(target<1)return false;
        Product found=null;
        for(Product p:products(false))if(p.id.equals(id)){found=p;break;}
        if(found==null)return false;
        // Keep the presentation's forced-discount scenario reachable with bounded prices.
        int min=(int)Math.round(found.reference*.70)+DemoPriceSimulator.unit(found.reference);
        if(target<=min)return false;
        ContentValues v=new ContentValues();v.put("target_price",target);
        return getWritableDatabase().update("demo_products",v,"id=?",new String[]{id})==1;
    }

    public Tick tick(Random random,boolean forced){return tick(random,forced,1);}
    public Tick tick(Random random,boolean forced,int volatility){
        SQLiteDatabase db=getWritableDatabase();
        List<Product> ps=products(false);
        if(ps.isEmpty())return new Tick(0,0);
        int changed=0,added=0;long now=System.currentTimeMillis();
        db.beginTransaction();
        try {
            Product forcedTarget=null;
            if(forced){
                java.util.Map<String,AgentDecision> previous=decisions();
                // Prefer an ML-positive not-yet-selected item for an effective, honest classroom demo.
                for(Product p:ps){AgentDecision d=previous.get(p.id);
                    if(!p.inCart && p.manual==0 && d!=null && d.probability>=.50){forcedTarget=p;break;}}
                if(forcedTarget==null)for(Product p:ps){if(!p.inCart&&p.manual==0){forcedTarget=p;break;}}
                if(forcedTarget==null)forcedTarget=ps.get(0);
            }
            int mustChangeIndex=random.nextInt(ps.size());
            for(int index=0;index<ps.size();index++){
                Product p=ps.get(index);
                // At least one product changes on each automatic tick, with others changing probabilistically.
                if(!forced && index!=mustChangeIndex && random.nextDouble()>.65)continue;
                int next=forced? (p==forcedTarget?DemoPriceSimulator.forcedDeal(p.reference,p.simulated,p.target):p.simulated)
                    :DemoPriceSimulator.nextPrice(p.reference,p.simulated,random,volatility);
                if(next==p.simulated)continue;
                int add=0; // AI7.2: cart is managed ONLY after ML + budget evaluation.
                ContentValues v=new ContentValues();v.put("simulated_price",next);v.put("previous_price",p.simulated);
                v.put("changed_at",now);
                db.update("demo_products",v,"id=?",new String[]{p.id});
                ContentValues event=new ContentValues();event.put("product_id",p.id);
                event.put("old_price",p.simulated);event.put("new_price",next);event.put("changed_at",now);
                db.insert("demo_events",null,event);changed++;added+=add;
            }
            db.execSQL("DELETE FROM demo_events WHERE event_id NOT IN (SELECT event_id FROM demo_events ORDER BY event_id DESC LIMIT 300)");
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        return new Tick(changed,added);
    }
    /** Apply a deterministic simulation event while preserving real source/reference prices. */
    public int applyScenario(String scenario,long seed){
        List<Product> ps=products(false);if(ps.isEmpty())return 0;
        Random r=new Random(seed);long now=System.currentTimeMillis();int changed=0;
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try {
            for(int i=0;i<ps.size();i++){
                Product p=ps.get(i);
                int next=DemoScenarioEngine.price(scenario,p.reference,p.simulated,p.target,i,r);
                if(next==p.simulated)continue;
                ContentValues v=new ContentValues();v.put("simulated_price",next);v.put("previous_price",p.simulated);v.put("changed_at",now);
                db.update("demo_products",v,"id=?",new String[]{p.id});
                ContentValues e=new ContentValues();e.put("product_id",p.id);e.put("old_price",p.simulated);
                e.put("new_price",next);e.put("changed_at",now);db.insert("demo_events",null,e);changed++;
            }
            prune(db);db.setTransactionSuccessful();
        }finally {db.endTransaction();}
        return changed;
    }
    private void prune(SQLiteDatabase db){
        db.execSQL("DELETE FROM demo_events WHERE event_id NOT IN (SELECT event_id FROM demo_events ORDER BY event_id DESC LIMIT 300)");
        db.execSQL("DELETE FROM demo_agent_events WHERE event_id NOT IN (SELECT event_id FROM demo_agent_events ORDER BY event_id DESC LIMIT 250)");
    }
    public static final class AgentDecision {
        public final String id,reason;public final double probability,score;
        public final boolean selected,demoFeatures;
        AgentDecision(Cursor c){id=c.getString(0);probability=c.getDouble(1);demoFeatures=c.getInt(2)!=0;
            selected=c.getInt(3)!=0;score=c.getDouble(4);reason=c.getString(5);}
    }
    public java.util.Map<String,AgentDecision> decisions(){
        java.util.Map<String,AgentDecision> result=new java.util.HashMap<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT product_id,probability,demo_features,selected,score,reason FROM demo_agent_decisions",null)){
            while(c.moveToNext()){AgentDecision d=new AgentDecision(c);result.put(d.id,d);}
        }
        return result;
    }
    public static final class CartChange {
        public final int added,removed;public CartChange(int added,int removed){this.added=added;this.removed=removed;}
    }
    /** Atomic plan+cart update. Manual locks and explicit user exclusions are respected. */
    public CartChange applyPlan(DemoAgentOptimizer.Result result,String mode){
        SQLiteDatabase db=getWritableDatabase();long now=System.currentTimeMillis();int added=0,removed=0;
        db.beginTransaction();
        try {
            for(DemoAgentOptimizer.Decision decision:result.decisions){
                DemoAgentOptimizer.Item x=decision.item;
                int before=0;
                try(Cursor c=db.rawQuery("SELECT in_cart FROM demo_products WHERE id=?",new String[]{x.id})){
                    if(!c.moveToFirst())continue;before=c.getInt(0);
                }
                int after=decision.selected?1:0;
                if(before!=after){
                    ContentValues update=new ContentValues();update.put("in_cart",after);
                    db.update("demo_products",update,"id=?",new String[]{x.id});
                    if(after==1)added++;else removed++;
                    logInternal(db,now,"CART",x.id,(after==1?"추가: ":"제외: ")+decision.reason);
                }
                ContentValues values=new ContentValues();values.put("product_id",x.id);
                values.put("probability",x.probability);values.put("demo_features",x.simulatedFeatures?1:0);
                values.put("selected",after);values.put("score",decision.priority);values.put("reason",decision.reason);
                values.put("analyzed_at",now);
                db.insertWithOnConflict("demo_agent_decisions",null,values,SQLiteDatabase.CONFLICT_REPLACE);
            }
            logInternal(db,now,"PLAN",null,mode+" · 후보 "+result.decisions.size()+"종 · 선택 "+result.count+"종 · 합계 "+result.total+"원 · 한도 "+result.budget+"원 · 추가 "+added+"종 · 제거 "+removed+"종");
            prune(db);db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        return new CartChange(added,removed);
    }
    private void logInternal(SQLiteDatabase db,long when,String kind,String productId,String text){
        ContentValues v=new ContentValues();v.put("happened_at",when);v.put("kind",kind);
        v.put("product_id",productId);v.put("message",text);db.insert("demo_agent_events",null,v);
    }
    public void log(String kind,String msg){SQLiteDatabase db=getWritableDatabase();logInternal(db,System.currentTimeMillis(),kind,null,msg);prune(db);}
    public List<String> agentEvents(int limit){
        List<String> rows=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT kind,message FROM demo_agent_events ORDER BY event_id DESC LIMIT ?",new String[]{String.valueOf(Math.min(60,Math.max(1,limit)))})){
            while(c.moveToNext())rows.add("["+c.getString(0)+"] "+c.getString(1));
        }return rows;
    }
    public List<Integer> chartPrices(String productId,int limit){
        List<Integer> values=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT old_price FROM demo_events WHERE product_id=? ORDER BY event_id DESC LIMIT ?",new String[]{productId,String.valueOf(Math.max(1,Math.min(80,limit)))})){
            while(c.moveToNext())values.add(0,c.getInt(0));
        }
        for(Product p:products(false))if(p.id.equals(productId)){values.add(p.simulated);break;}
        return values;
    }
    public List<String> events(int max){
        List<String> out=new ArrayList<>();String sql="SELECT p.name,e.old_price,e.new_price,e.changed_at FROM demo_events e LEFT JOIN demo_products p ON e.product_id=p.id ORDER BY e.event_id DESC LIMIT ?";
        try(Cursor c=getReadableDatabase().rawQuery(sql,new String[]{String.valueOf(Math.min(30,Math.max(1,max)))})){
            while(c.moveToNext())out.add(c.getString(0)+"  "+c.getInt(1)+" → "+c.getInt(2)+"원");
        }
        return out;
    }
}
