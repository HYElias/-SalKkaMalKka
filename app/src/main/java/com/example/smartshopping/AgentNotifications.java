package com.example.smartshopping;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import java.util.Locale;

/** Automatic recommendations require explicit opt-in; manual tests are user-initiated. */
public final class AgentNotifications {
    private static final String CHANNEL="agent_plan_channel";
    public static boolean permitted(Context context) {
        return Build.VERSION.SDK_INT<33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED;
    }
    private static boolean deliver(Context context,String title,String message,int id) {
        if(!permitted(context))return false;
        NotificationManager manager=(NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
        if(manager==null||!manager.areNotificationsEnabled())return false;
        manager.createNotificationChannel(new NotificationChannel(CHANNEL,"AI 쇼핑 계획 알림",
            NotificationManager.IMPORTANCE_DEFAULT));
        NotificationChannel channel=manager.getNotificationChannel(CHANNEL);
        if(channel!=null && channel.getImportance()==NotificationManager.IMPORTANCE_NONE)return false;
        Intent intent=new Intent(context,MainActivity.class);
        intent.putExtra("open_agent_plan",true);
        intent.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pending=PendingIntent.getActivity(context,id,intent,
            PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification note=new Notification.Builder(context,CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title).setContentText(message)
            .setContentIntent(pending).setAutoCancel(true).build();
        manager.notify(id,note);
        return true;
    }
    public static void show(Context context,int count,int total) {
        if(!context.getSharedPreferences(ShoppingAgentEngine.PREFS,Context.MODE_PRIVATE)
            .getBoolean("agent_notify",false))return;
        deliver(context,"살까말까 · AI 쇼핑 계획 변경",String.format(Locale.KOREA,
            "구매 후보 %d개 · 예상 합계 %,d원",count,total),1105);
    }
    /** Explicitly marked simulation-only alert. Opt-in checked by caller. */
    public static boolean showSimulation(Context context,int added){
        return deliver(context,"[가상 가격] AI 장바구니 변경",
            "가상 가격 변동으로 가상 장바구니에 "+added+"개 상품이 추가됐습니다.",7116);
    }
    /** User-requested test notification; does not enable automatic notifications. */
    public static boolean showTest(Context context) {
        boolean sent=deliver(context,"살까말까 · 알림 테스트",
            "테스트 알림을 보냈어요. 눌러서 AI 쇼핑 목록을 열어 보세요.",1106);
        if(sent)context.getSharedPreferences(ShoppingAgentEngine.PREFS,Context.MODE_PRIVATE)
            .edit().putLong("agent_test_notification_last",System.currentTimeMillis()).apply();
        return sent;
    }
    private AgentNotifications(){}
}
