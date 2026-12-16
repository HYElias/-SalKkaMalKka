package com.example.smartshopping;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

/**
 * Parses the public-data-portal XML. Tolerates item/result/body wrapper variations.
 * Does NOT treat a successful XML response without rows as a price update.
 */
public final class GovPriceXmlParser {
    public static final class PriceRow {
        public final String day, storeId, goodId;
        public final int price;
        public PriceRow(String day, String storeId, String goodId, int price) {
            this.day=day;this.storeId=storeId;this.goodId=goodId;this.price=price;
        }
    }
    public static final class Response {
        public final String resultCode;
        public final String resultMessage;
        public final Map<String,String> products = new HashMap<>();
        public final Map<String,String> stores = new HashMap<>();
        public final List<PriceRow> prices = new ArrayList<>();
        Response(String code,String message){resultCode=code;resultMessage=message;}
        public boolean ok() { return resultCode.isEmpty() || "00".equals(resultCode) || "0".equals(resultCode); }
    }

    public static Response parse(byte[] bytes) throws Exception {
        DocumentBuilderFactory factory=DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(false);
        factory.setExpandEntityReferences(false);
        try { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true); }
        catch (ParserConfigurationException ignored) { /* Android parser differences */ }
        try { factory.setFeature("http://xml.org/sax/features/external-general-entities",false); }
        catch (ParserConfigurationException ignored) {}
        try { factory.setFeature("http://xml.org/sax/features/external-parameter-entities",false); }
        catch (ParserConfigurationException ignored) {}
        Document doc=factory.newDocumentBuilder().parse(new ByteArrayInputStream(bytes));
        Element root=doc.getDocumentElement();
        if(root==null)throw new IOException("비어 있는 XML 응답입니다.");
        String code=descendantText(root,"resultCode");
        String message=descendantText(root,"resultMsg");
        Response response=new Response(code,message);
        visit(root,response);
        return response;
    }
    private static void visit(Element element,Response response) {
        Map<String,String> fields=new HashMap<>();
        NodeList children=element.getChildNodes();
        for(int i=0;i<children.getLength();i++) {
            Node n=children.item(i);
            if(n instanceof Element && onlyText((Element)n)) {
                fields.put(cleanKey(n.getNodeName()),n.getTextContent().trim());
            }
        }
        String id=field(fields,"goodid","productid");
        String name=field(fields,"goodname","goodnm","productname","productnm");
        String entp=field(fields,"entpid","storeid");
        String entpName=field(fields,"entpname","entpnm","storename","storenm");
        if(!id.isEmpty()&&!name.isEmpty())response.products.put(id,name);
        if(!entp.isEmpty()&&!entpName.isEmpty())response.stores.put(entp,entpName);
        String day=field(fields,"goodinspectday","surveydate","inspectday");
        String rawPrice=field(fields,"goodprice","price","saleprice","sellingprice","goodpriceamt","goodpricevalue");
        if(!day.isEmpty()&&!entp.isEmpty()&&!id.isEmpty()&&!rawPrice.isEmpty()) {
            try {
                int price=Integer.parseInt(rawPrice.replace(",", "").trim());
                if(price>0 && price<100000000 && day.matches("\\d{8}"))
                    response.prices.add(new PriceRow(day,entp,id,price));
            } catch(NumberFormatException ignored) {}
        }
        for(int i=0;i<children.getLength();i++) {
            Node n=children.item(i);
            if(n instanceof Element)visit((Element)n,response);
        }
    }
    private static boolean onlyText(Element e) {
        NodeList nodes=e.getChildNodes();
        for(int j=0;j<nodes.getLength();j++)if(nodes.item(j) instanceof Element)return false;
        return true;
    }
    private static String cleanKey(String s) {
        int colon=s.lastIndexOf(':');if(colon>=0)s=s.substring(colon+1);
        return s.toLowerCase(Locale.ROOT);
    }
    private static String field(Map<String,String> f,String...names) {
        for(String n:names) {
            String value=f.get(n);
            if(value!=null&&!value.trim().isEmpty())return value.trim();
        }
        return "";
    }
    private static String descendantText(Element e,String name) {
        NodeList list=e.getElementsByTagName(name);
        if(list.getLength()==0)return "";
        return list.item(0).getTextContent().trim();
    }
    private GovPriceXmlParser(){}
}
