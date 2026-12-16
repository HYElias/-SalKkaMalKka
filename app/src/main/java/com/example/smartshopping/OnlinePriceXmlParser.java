package com.example.smartshopping;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Strict parser for bpp_openapi XML; reject error codes and malformed records. */
public final class OnlinePriceXmlParser {
    public static final class Response {
        public String code="",message="";
        public int total=0;
        public final List<OnlinePriceStore.Category> categories=new ArrayList<>();
        public final List<OnlinePriceStore.Quote> quotes=new ArrayList<>();
        public boolean ok(){return "00".equals(code);}
    }
    private static final Pattern DAY=Pattern.compile("\\d{4}-\\d{2}-\\d{2}");
    private static int value(String s){try {return Integer.parseInt(s.trim());}catch(Exception e){return 0;}}
    public static Response parse(byte[] bytes,String categoryCode)throws Exception{
        Response r=new Response();
        XmlPullParserFactory f=XmlPullParserFactory.newInstance();f.setNamespaceAware(false);
        XmlPullParser x=f.newPullParser();x.setInput(new ByteArrayInputStream(bytes),"UTF-8");
        String tag="";boolean inItem=false;String ic="",in="",pi="",pn="",sd="";int sp=0,dp=0,bp=0;
        for(int type=x.getEventType();type!=XmlPullParser.END_DOCUMENT;type=x.next()){
            if(type==XmlPullParser.START_TAG){tag=x.getName();if("item".equals(tag)){
                inItem=true;ic="";in="";pi="";pn="";sd="";sp=0;dp=0;bp=0;
            }}else if(type==XmlPullParser.TEXT){String v=x.getText();if(v==null)continue;v=v.trim();if(v.isEmpty())continue;
                if(!inItem){if("resultCode".equals(tag))r.code=v;else if("resultMsg".equals(tag))r.message=v;else if("totalCount".equals(tag))r.total=value(v);}
                else switch(tag){case "ic":ic=v;break;case "in":in=v;break;case "pi":pi=v;break;case "pn":pn=v;break;
                    case "sp":sp=value(v);break;case "dp":dp=value(v);break;case "bp":bp=value(v);break;case "sd":sd=v;break;}
            }else if(type==XmlPullParser.END_TAG){String close=x.getName();if("item".equals(close)){
                if(!ic.isEmpty()&&!in.isEmpty()&&pi.isEmpty())r.categories.add(new OnlinePriceStore.Category(ic,in));
                if(!pi.isEmpty()&&!pn.isEmpty()&&DAY.matcher(sd).matches()&&sp>0 &&
                    (categoryCode==null||categoryCode.isEmpty()||categoryCode.equals(ic)||ic.isEmpty())){
                    r.quotes.add(new OnlinePriceStore.Quote(categoryCode==null?ic:categoryCode,pi,pn,sd,sp,dp,bp));
                }
                inItem=false;
            }tag="";}
        }
        return r;
    }
    private OnlinePriceXmlParser(){}
}
