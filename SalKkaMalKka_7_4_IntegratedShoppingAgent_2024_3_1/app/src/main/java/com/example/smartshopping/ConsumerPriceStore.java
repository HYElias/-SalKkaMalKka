package com.example.smartshopping;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 오프라인 한국소비자원 생필품 조사 가격 데이터.
 * assets의 SQLite 스냅샷을 앱 전용 저장소로 복사하고 읽기 전용으로 조회합니다.
 * 데이터는 2026-10-09 / 2026-10-23 조사 결과이며 실시간 API가 아닙니다.
 */
public final class ConsumerPriceStore implements AutoCloseable {
    private static final String ASSET_NAME = "consumer_prices.db";
    private static final String DB_NAME = "consumer_prices_20261023.db";
    public static File databaseFile(Context context) { return new File(context.getFilesDir(), DB_NAME); }
    private final SQLiteDatabase db;

    public static final class PriceSummary {
        public final String date;
        public final int minimum;
        public final int maximum;
        public final int offers;
        public final int average;
        PriceSummary(String date, int minimum, int maximum, int offers, int average) {
            this.date = date;
            this.minimum = minimum;
            this.maximum = maximum;
            this.offers = offers;
            this.average = average;
        }
    }

    public static final class PriceOffer {
        public final String store;
        public final String category;
        public final int price;
        public final boolean sale;
        public final boolean onePlusOne;
        PriceOffer(String store, String category, int price, boolean sale, boolean onePlusOne) {
            this.store = store;
            this.category = category;
            this.price = price;
            this.sale = sale;
            this.onePlusOne = onePlusOne;
        }
    }

    public ConsumerPriceStore(Context context) throws IOException {
        File file = new File(context.getFilesDir(), DB_NAME);
        if (!file.exists() || file.length() == 0) {
            File tmp = new File(context.getFilesDir(), DB_NAME + ".tmp");
            try (InputStream input = context.getAssets().open(ASSET_NAME);
                 FileOutputStream output = new FileOutputStream(tmp)) {
                byte[] buffer = new byte[32768];
                int length;
                while ((length = input.read(buffer)) != -1) {
                    output.write(buffer, 0, length);
                }
            } catch (IOException e) {
                tmp.delete();
                throw e;
            }
            if (!tmp.renameTo(file)) {
                tmp.delete();
                throw new IOException("가격 DB를 앱 저장소에 복사하지 못했습니다.");
            }
        }
        db = SQLiteDatabase.openDatabase(file.getAbsolutePath(), null, SQLiteDatabase.OPEN_READONLY);
    }

    /** Latest survey-day SKU offers, one row per exact product name. Historical prices are not live checkout quotes. */
    public static final class CatalogQuote {
        public final int id, price;
        public final String name, day;
        CatalogQuote(int id,String name,int price,String day){this.id=id;this.name=name;this.price=price;this.day=day;}
    }
    public List<CatalogQuote> latestCatalog(int limit) {
        List<CatalogQuote> rows=new ArrayList<>();
        String day=latestDate();
        if(day==null||day.isEmpty())return rows;
        String sql="SELECT p.id,p.name,MIN(r.price),MAX(r.survey_date) FROM products p " +
            "JOIN price_records r ON r.product_id=p.id WHERE r.survey_date=? " +
            "GROUP BY p.id,p.name HAVING MIN(r.price)>0 ORDER BY p.id LIMIT ?";
        try(Cursor c=db.rawQuery(sql,new String[]{day,String.valueOf(Math.max(1,Math.min(limit,1000)))})){
            while(c.moveToNext())rows.add(new CatalogQuote(c.getInt(0),c.getString(1),c.getInt(2),c.getString(3)));
        }
        return rows;
    }

    public List<String> searchProducts(String keyword, int limit) {
        List<String> results = new ArrayList<>();
        String term = keyword == null ? "" : keyword.trim();
        String safe = term.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        String sql = "SELECT name FROM products WHERE name LIKE ? ESCAPE '\\' ORDER BY name LIMIT ?";
        try (Cursor c = db.rawQuery(sql, new String[]{"%" + safe + "%", String.valueOf(Math.max(1, limit))})) {
            while (c.moveToNext()) results.add(c.getString(0));
        }
        return results;
    }

    public PriceSummary summary(String product, String date) {
        String sql = "SELECT MIN(r.price), MAX(r.price), COUNT(*), ROUND(AVG(r.price)) " +
                "FROM price_records r JOIN products p ON r.product_id=p.id " +
                "WHERE p.name=? AND r.survey_date=?";
        try (Cursor c = db.rawQuery(sql, new String[]{product, date})) {
            if (c.moveToFirst() && c.getInt(2) > 0) {
                return new PriceSummary(date, c.getInt(0), c.getInt(1), c.getInt(2), c.getInt(3));
            }
        }
        return null;
    }

    public List<PriceOffer> cheapestStores(String product, String date, int limit) {
        List<PriceOffer> offers = new ArrayList<>();
        String sql = "SELECT s.name, s.store_type, r.price, r.on_sale, r.one_plus_one " +
                "FROM price_records r JOIN products p ON r.product_id=p.id " +
                "JOIN stores s ON s.id=r.store_id " +
                "WHERE p.name=? AND r.survey_date=? ORDER BY r.price ASC, s.name ASC LIMIT ?";
        try (Cursor c = db.rawQuery(sql, new String[]{product, date, String.valueOf(Math.max(1, limit))})) {
            while (c.moveToNext()) {
                offers.add(new PriceOffer(c.getString(0), c.getString(1), c.getInt(2), c.getInt(3) == 1, c.getInt(4) == 1));
            }
        }
        return offers;
    }

    public String latestDate() {
        try (Cursor c = db.rawQuery("SELECT MAX(survey_date) FROM price_records", null)) {
            return c.moveToFirst() ? c.getString(0) : "";
        }
    }

    public String latestDateFor(String product) {
        String sql = "SELECT MAX(r.survey_date) FROM price_records r JOIN products p ON p.id=r.product_id WHERE p.name=?";
        try (Cursor c=db.rawQuery(sql,new String[]{product})) {
            return c.moveToFirst() && !c.isNull(0) ? c.getString(0) : "";
        }
    }

    public String previousDateFor(String product) {
        String latest=latestDateFor(product);
        String sql="SELECT MAX(r.survey_date) FROM price_records r JOIN products p ON p.id=r.product_id " +
            "WHERE p.name=? AND r.survey_date < ?";
        try(Cursor c=db.rawQuery(sql,new String[]{product,latest})) {
            return c.moveToFirst() && !c.isNull(0) ? c.getString(0) : "";
        }
    }

    public String previousDate() {
        String latest = latestDate();
        try (Cursor c = db.rawQuery("SELECT MAX(survey_date) FROM price_records WHERE survey_date < ?", new String[]{latest})) {
            return c.moveToFirst() ? c.getString(0) : "";
        }
    }

    @Override public void close() { db.close(); }
}
