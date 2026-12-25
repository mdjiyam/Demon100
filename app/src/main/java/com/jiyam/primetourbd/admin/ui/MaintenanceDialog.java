package com.jiyam.primetourbd.admin.ui;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Color;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.firestore.SetOptions;
import com.jiyam.primetourbd.admin.data.FirebaseHelper;
import java.util.HashMap;
import java.util.Map;

/** Turn maintenance ON (asks for the title + message users will see) or OFF. */
public final class MaintenanceDialog {

    public static final String DEFAULT_TITLE = "Oops! App Under Maintenance";
    public static final String DEFAULT_MESSAGE =
            "Our App is currently undergoing scheduled maintenance. We should be back shortly. Thank you for your patience.";

    private MaintenanceDialog() {}

    /** Shows title/message form. onCancel is called when the admin dismisses without activating. */
    public static void showActivate(Context ctx, Runnable onCancel) {
        final Activity act = findActivity(ctx);
        if (act == null) { if (onCancel != null) onCancel.run(); return; }

        FirebaseHelper.getAppSettingsDocumentRef().get().addOnCompleteListener(task -> {
            String t = DEFAULT_TITLE, m = DEFAULT_MESSAGE;
            if (task.isSuccessful() && task.getResult() != null && task.getResult().exists()) {
                String st = task.getResult().getString("maintenance_title");
                String sm = task.getResult().getString("maintenance_message");
                if (st != null && !st.trim().isEmpty()) t = st;
                if (sm != null && !sm.trim().isEmpty()) m = sm;
            }
            if (act.isFinishing() || act.isDestroyed()) return;
            build(act, t, m, onCancel);
        });
    }

    private static void build(Activity act, String title, String message, Runnable onCancel) {
        final float d = act.getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(act);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * d);
        box.setPadding(pad, (int) (8 * d), pad, 0);

        TextView l1 = label(act, "Title (users will see this)");
        final EditText etTitle = new EditText(act);
        etTitle.setText(title);
        etTitle.setHint("Oops! App Under Maintenance");
        etTitle.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        etTitle.setSingleLine(false);
        etTitle.setMaxLines(2);

        TextView l2 = label(act, "Message (users will see this)");
        final EditText etMsg = new EditText(act);
        etMsg.setText(message);
        etMsg.setHint("Write why the app is closed and when it will return");
        etMsg.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        etMsg.setMinLines(3);
        etMsg.setMaxLines(6);
        etMsg.setGravity(Gravity.TOP | Gravity.START);

        box.addView(l1);
        box.addView(etTitle);
        box.addView(l2);
        box.addView(etMsg);

        final boolean[] done = {false};
        new MaterialAlertDialogBuilder(act)
                .setTitle("Turn ON Maintenance")
                .setMessage("The user app will be blocked until you turn maintenance off.")
                .setView(box)
                .setPositiveButton("Activate", (dlg, w) -> {
                    done[0] = true;
                    String t = etTitle.getText().toString().trim();
                    String m = etMsg.getText().toString().trim();
                    if (t.isEmpty()) t = DEFAULT_TITLE;
                    if (m.isEmpty()) m = DEFAULT_MESSAGE;
                    Map<String, Object> map = new HashMap<>();
                    map.put("maintenance_mode", true);
                    map.put("maintenanceMode", true);
                    map.put("app_under_maintenance", true);
                    map.put("maintenance_title", t);
                    map.put("maintenance_message", m);
                    map.put("maintenance_updated_at", System.currentTimeMillis());
                    FirebaseHelper.getAppSettingsDocumentRef().set(map, SetOptions.merge())
                            .addOnSuccessListener(a -> PtbToast.show(act, "Maintenance ON - User app blocked"))
                            .addOnFailureListener(e -> {
                                PtbToast.show(act, "Failed: " + e.getMessage());
                                if (onCancel != null) onCancel.run();
                            });
                })
                .setNegativeButton("Cancel", null)
                .setOnDismissListener(dlg -> {
                    if (!done[0] && onCancel != null) onCancel.run();
                })
                .show();
    }

    public static void turnOff(Context ctx) {
        Map<String, Object> map = new HashMap<>();
        map.put("maintenance_mode", false);
        map.put("maintenanceMode", false);
        map.put("app_under_maintenance", false);
        map.put("maintenance_updated_at", System.currentTimeMillis());
        FirebaseHelper.getAppSettingsDocumentRef().set(map, SetOptions.merge())
                .addOnSuccessListener(a -> PtbToast.show(ctx, "Maintenance OFF - User app open"))
                .addOnFailureListener(e -> PtbToast.show(ctx, "Failed: " + e.getMessage()));
    }

    private static TextView label(Context c, String text) {
        TextView tv = new TextView(c);
        tv.setText(text);
        tv.setTextSize(12);
        tv.setTextColor(Color.parseColor("#8A8FB0"));
        tv.setPadding(0, (int) (10 * c.getResources().getDisplayMetrics().density), 0, 0);
        return tv;
    }

    private static Activity findActivity(Context ctx) {
        while (ctx instanceof ContextWrapper) {
            if (ctx instanceof Activity) return (Activity) ctx;
            ctx = ((ContextWrapper) ctx).getBaseContext();
        }
        return null;
    }
}
