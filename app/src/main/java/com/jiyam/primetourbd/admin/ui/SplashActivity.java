package com.jiyam.primetourbd.admin.ui;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.AdminSession;
import com.jiyam.primetourbd.admin.ui.auth.AdminLoginActivity;
import com.jiyam.primetourbd.admin.ui.dashboard.DashboardActivity;

public class SplashActivity extends AppCompatActivity {

    private void openScreen(Class<?> target) {
        startActivity(new Intent(SplashActivity.this, target));
        finish();
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_splash);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(android.R.id.content), (v, windowInsets) -> {
            Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(insets.left, insets.top, insets.right, insets.bottom);
            return windowInsets;
        });

        ImageView logo = findViewById(R.id.splashLogo);
        TextView appName = findViewById(R.id.splashAppName);
        TextView appDesc = findViewById(R.id.splashAppDesc);

        logo.setAlpha(0f);
        appName.setAlpha(0f);
        appDesc.setAlpha(0f);

        logo.animate().alpha(1f).setDuration(900).start();
        appName.animate().alpha(1f).setStartDelay(250).setDuration(900).start();
        appDesc.animate().alpha(1f).setStartDelay(500).setDuration(900).start();

        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (AdminSession.isLoggedIn(this)) {
                // Re-check against Firestore admins/{uid} before opening the panel
                AdminSession.verifyAndRefresh(this, (allowed, message) -> {
                    if (isFinishing()) return;
                    if (allowed) {
                        openScreen(DashboardActivity.class);
                    } else {
                        if (message != null && !message.isEmpty()) {
                            com.jiyam.primetourbd.admin.ui.PtbToast.show(this, message);
                        }
                        openScreen(AdminLoginActivity.class);
                    }
                });
            } else {
                // Not an approved admin session -> make sure no stray Firebase login stays signed in
                if (com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser() != null) {
                    AdminSession.clearSession(this);
                }
                openScreen(AdminLoginActivity.class);
            }
        }, 2200);
    }
}
