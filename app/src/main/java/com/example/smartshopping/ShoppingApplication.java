package com.example.smartshopping;

import android.app.Application;
import com.google.firebase.FirebaseApp;
import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory;

/** Registers the App Check DEBUG provider for classroom development only. */
public final class ShoppingApplication extends Application {
    @Override public void onCreate() {
        super.onCreate();
        if (FirebaseApp.initializeApp(this) != null && (getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance());
        }
    }
}
