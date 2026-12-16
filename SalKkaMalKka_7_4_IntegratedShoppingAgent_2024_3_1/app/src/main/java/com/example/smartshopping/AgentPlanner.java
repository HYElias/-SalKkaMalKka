package com.example.smartshopping;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Pure Java policy: the ML estimates reorders; this class makes auditable decisions. */
public final class AgentPlanner {
    public static final double DEFAULT_REORDER_THRESHOLD = 0.50;
    public static final int MAX_PRICE_AGE_DAYS = 45;

    public static final class Candidate {
        public final String name, surveyDate;
        public final int price, target;
        public final double probability; // -1 means insufficient history
        public final boolean snoozed;
        public Candidate(String name, String date, int price, int target, double p, boolean snoozed) {
            this.name = name; this.surveyDate = date; this.price = price;
            this.target = target; this.probability = p; this.snoozed = snoozed;
        }
    }

    public static final class Decision {
        public final Candidate item;
        public final boolean selected;
        public final String reason;
        Decision(Candidate item, boolean selected, String reason) {
            this.item = item; this.selected = selected; this.reason = reason;
        }
    }

    public static final class Plan {
        public final List<Decision> decisions;
        public final int estimatedTotal, remainingBefore, remainingAfter;
        Plan(List<Decision> decisions, int amount, int available) {
            this.decisions = Collections.unmodifiableList(decisions);
            this.estimatedTotal = amount;
            this.remainingBefore = available;
            this.remainingAfter = Math.max(0, available - amount);
        }
        public int selectedCount() {
            int count=0;
            for(Decision d: decisions) if(d.selected) count++;
            return count;
        }
    }

    public static Plan create(List<Candidate> candidates, int availableBudget, LocalDate today) {
        int available = Math.max(0, availableBudget);
        List<Candidate> ordered = new ArrayList<>(candidates);
        ordered.sort(Comparator.comparingDouble((Candidate c)->c.probability).reversed()
                .thenComparingInt(c->c.price).thenComparing(c->c.name));
        List<Decision> out = new ArrayList<>();
        int total = 0;
        for(Candidate c: ordered) {
            String reason;
            boolean selected=false;
            if(c.snoozed) reason="사용자가 7일간 추천을 보류했습니다.";
            else if(c.price<=0) reason="비교할 조사 가격이 없습니다.";
            else if(stale(c.surveyDate, today)) reason="가격 조사일이 오래되었거나 불명확합니다. 새 가격 확인이 필요해요.";
            else if(c.target>0 && c.price>c.target) reason="현재 조사 가격이 설정한 목표 가격보다 높아요.";
            else if(c.probability<0) reason="AI 분석용 쇼핑 주문 기록이 부족해요.";
            else if(c.probability<DEFAULT_REORDER_THRESHOLD) reason="다음 주문 재구매 예측이 기준 50%보다 낮아요.";
            else if(c.price>available-total) reason="나머지 월 예산으로 구매하기 어려워요.";
            else {selected=true; total+=c.price; reason="AI 재구매 예측·목표 가격·남은 예산 조건을 모두 충족했어요.";}
            out.add(new Decision(c,selected,reason));
        }
        return new Plan(out,total,available);
    }

    private static boolean stale(String date, LocalDate now) {
        if(date==null || date.isEmpty())return true;
        try {
            long days=ChronoUnit.DAYS.between(LocalDate.parse(date),now);
            return days<0 || days>MAX_PRICE_AGE_DAYS;
        } catch(Exception ignored) {return true;}
    }
    private AgentPlanner() {}
}
