package com.example.smartshopping;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.content.ContentValues;
import java.util.ArrayList;
import java.util.List;

/** Independent cache: online collected listings must never be mixed with KCA store surveys. */
public final class OnlinePriceStore extends SQLiteOpenHelper implements AutoCloseable {
    public OnlinePriceStore(Context c){super(c,"online_collected_prices_v7.db",null,1);}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE categories(code TEXT PRIMARY KEY, name TEXT NOT NULL)");
        db.execSQL("CREATE TABLE quotes(category_code TEXT NOT NULL, product_id TEXT NOT NULL, name TEXT NOT NULL, sale_price INTEGER NOT NULL, discount_price INTEGER NOT NULL, benefit_price INTEGER NOT NULL, price_day TEXT NOT NULL, PRIMARY KEY(category_code,product_id,price_day))");
        db.execSQL("CREATE INDEX idx_quotes_cat_day ON quotes(category_code,price_day)");
        db.execSQL("CREATE INDEX idx_quotes_name ON quotes(name)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){}
    public static final class Category {
        public final String code,name;
        Category(String c,String n){code=c;name=n;}
    }
    public static final class Quote {
        public final String id,name,day,code;
        public final int sale,discount,benefit;
        Quote(String code,String id,String name,String day,int sale,int discount,int benefit){
            this.code=code;this.id=id;this.name=name;this.day=day;this.sale=sale;this.discount=discount;this.benefit=benefit;
        }
        /** Benefit price may be zero / unavailable; never treat it as a zero-cost product. */
        public int estimatedPrice(){return discount>0?discount:sale;}
    }
    public void saveCategories(List<Category> rows){
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try {for(Category r:rows){ ContentValues v=new ContentValues();v.put("code",r.code);v.put("name",r.name);
            db.insertWithOnConflict("categories",null,v,SQLiteDatabase.CONFLICT_REPLACE);
        }db.setTransactionSuccessful();}finally{db.endTransaction();}
    }
    public int saveQuotes(List<Quote> rows){
        SQLiteDatabase db=getWritableDatabase();int n=0;db.beginTransaction();
        try {for(Quote r:rows){ContentValues v=new ContentValues();v.put("category_code",r.code);v.put("product_id",r.id);
            v.put("name",r.name);v.put("sale_price",r.sale);v.put("discount_price",r.discount);
            v.put("benefit_price",r.benefit);v.put("price_day",r.day);
            if(db.insertWithOnConflict("quotes",null,v,SQLiteDatabase.CONFLICT_REPLACE)!=-1)n++;
        }db.setTransactionSuccessful();}finally{db.endTransaction();}return n;
    }
    public List<Category> categories(String filter,int max){List<Category> out=new ArrayList<>();
        String q="%"+(filter==null?"":filter.trim())+"%";
        try(Cursor c=getReadableDatabase().rawQuery("SELECT code,name FROM categories WHERE code LIKE ? OR name LIKE ? ORDER BY name LIMIT ?",new String[]{q,q,String.valueOf(Math.min(250,Math.max(1,max)))})){
            while(c.moveToNext())out.add(new Category(c.getString(0),c.getString(1)));}return out;
    }
    public List<Quote> latestQuotes(String code,int limit){List<Quote> out=new ArrayList<>();
        String sql="SELECT category_code,product_id,name,price_day,sale_price,discount_price,benefit_price FROM quotes WHERE category_code=? AND price_day=(SELECT MAX(price_day) FROM quotes WHERE category_code=?) ORDER BY CASE WHEN discount_price>0 THEN discount_price ELSE sale_price END ASC LIMIT ?";
        try(Cursor c=getReadableDatabase().rawQuery(sql,new String[]{code,code,String.valueOf(Math.min(100,Math.max(1,limit)))})){
            while(c.moveToNext())out.add(new Quote(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getInt(4),c.getInt(5),c.getInt(6)));}return out;
    }
    public String latestDay(String code){try(Cursor c=getReadableDatabase().rawQuery("SELECT MAX(price_day) FROM quotes WHERE category_code=?",new String[]{code})){
        return c.moveToFirst()&&!c.isNull(0)?c.getString(0):"없음";}}
    public int countQuotes(){try(Cursor c=getReadableDatabase().rawQuery("SELECT COUNT(*) FROM quotes",null)){return c.moveToFirst()?c.getInt(0):0;}}
}
