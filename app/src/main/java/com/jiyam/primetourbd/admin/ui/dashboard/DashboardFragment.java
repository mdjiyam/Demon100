package com.jiyam.primetourbd.admin.ui.dashboard;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.SetOptions;
import com.jiyam.primetourbd.admin.R;
import com.jiyam.primetourbd.admin.data.FirebaseHelper;
import com.jiyam.primetourbd.admin.ui.categories.CategoriesFragment;
import com.jiyam.primetourbd.admin.ui.deposits.DepositsFragment;
import com.jiyam.primetourbd.admin.ui.matches.MatchCategoryFragment;
import com.jiyam.primetourbd.admin.ui.orders.OrdersFragment;
import com.jiyam.primetourbd.admin.ui.dashboard.AnalyticsFragment;
import com.jiyam.primetourbd.admin.ui.settings.NotifyFragment;
import com.jiyam.primetourbd.admin.ui.settings.SettingsFragment;
import com.jiyam.primetourbd.admin.ui.settings.SlidersFragment;
import com.jiyam.primetourbd.admin.ui.settings.SupportFragment;
import com.jiyam.primetourbd.admin.ui.settings.UpdateFragment;
import com.jiyam.primetourbd.admin.ui.topup.TopupFragment;
import com.jiyam.primetourbd.admin.ui.users.UsersFragment;
import com.jiyam.primetourbd.admin.ui.withdraw.WithdrawFragment;
import java.util.HashMap;
import java.util.Map;

public class DashboardFragment extends Fragment {

    private TextView tvTotalUsers;
    private TextView tvTotalMatches;
    private TextView tvPendingDepositsStat;
    private TextView tvPendingWithdrawalsStat;
    private TextView tvMaintenanceStatus;
    private MaterialSwitch switchMaintenance;

    private TextView badgeWithdrawals;
    private TextView badgeDeposits;
    private TextView badgeOrders;

    private ListenerRegistration usersListener;
    private ListenerRegistration matchesListener;
    private ListenerRegistration settingsListener;
    private ListenerRegistration withdrawalsListener;
    private ListenerRegistration depositsListener;
    private ListenerRegistration ordersListener;

    private boolean isUpdatingSwitchFromFirebase = false;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_dashboard, container, false);
        initViews(view);
        setupClickListeners(view);
        listenToFirestore();
        return view;
    }

    private void initViews(View view) {
        tvTotalUsers = view.findViewById(R.id.tvTotalUsers);
        tvTotalMatches = view.findViewById(R.id.tvTotalMatches);
        tvPendingDepositsStat = view.findViewById(R.id.tvPendingDepositsStat);
        tvPendingWithdrawalsStat = view.findViewById(R.id.tvPendingWithdrawalsStat);
        tvMaintenanceStatus = view.findViewById(R.id.tvMaintenanceStatus);
        switchMaintenance = view.findViewById(R.id.switchMaintenance);

        // App Maintenance card — only if owner assigned app_maintenance permission
        View maintenanceCard = view.findViewById(R.id.cardMaintenance);
        if (maintenanceCard == null && switchMaintenance != null) {
            maintenanceCard = (View) switchMaintenance.getParent();
            if (maintenanceCard != null && maintenanceCard.getParent() instanceof View) {
                View p = (View) maintenanceCard.getParent();
                // Prefer outer card container if exists
                if (p.getId() != View.NO_ID) maintenanceCard = p;
            }
        }
        boolean canMaintenance = com.jiyam.primetourbd.admin.data.AdminSession.hasPermission(
                requireContext(), com.jiyam.primetourbd.admin.data.AdminSession.PERM_APP_MAINTENANCE);
        if (!canMaintenance) {
            if (maintenanceCard != null) maintenanceCard.setVisibility(View.GONE);
            if (switchMaintenance != null) switchMaintenance.setVisibility(View.GONE);
            if (tvMaintenanceStatus != null) tvMaintenanceStatus.setVisibility(View.GONE);
        }

        badgeWithdrawals = view.findViewById(R.id.badgeWithdrawals);
        badgeDeposits = view.findViewById(R.id.badgeDeposits);
        badgeOrders = view.findViewById(R.id.badgeOrders);
    }

    private void setupClickListeners(View view) {
        // Maintenance Mode Toggle listener
        if (switchMaintenance != null) {
            // Never let Android restore an OLD switch state into this view (it used to re-write
            // "maintenance ON" to Firestore when coming back to the dashboard).
            switchMaintenance.setSaveEnabled(false);
            switchMaintenance.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (isUpdatingSwitchFromFirebase) return;
                // Only a real finger tap may change maintenance; restores / code changes are ignored
                if (!buttonView.isPressed()) return;
                if (!com.jiyam.primetourbd.admin.data.AdminSession.hasPermission(
                        requireContext(), com.jiyam.primetourbd.admin.data.AdminSession.PERM_APP_MAINTENANCE)) {
                    com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "No permission for App Maintenance");
                    isUpdatingSwitchFromFirebase = true;
                    buttonView.setChecked(!isChecked);
                    isUpdatingSwitchFromFirebase = false;
                    return;
                }

                if (isChecked) {
                    // Ask for the title + message users will see; revert the switch if cancelled
                    MaintenanceDialog_show(buttonView);
                } else {
                    com.jiyam.primetourbd.admin.ui.MaintenanceDialog.turnOff(requireContext());
                    updateMaintenanceStatusUI(false);
                }
            });
        }

        // give old matches their permanent serial number (runs once per app start)
        try { com.jiyam.primetourbd.admin.data.MatchNumbering.backfillOnce(); } catch (Exception ignored) { }

        // Admin Management — OWNER only
        View cardOwner = view.findViewById(R.id.cardOwnerAdminConsole);
        if (cardOwner != null) {
            if (com.jiyam.primetourbd.admin.data.AdminSession.isOwner(requireContext())) {
                cardOwner.setVisibility(View.VISIBLE);
                cardOwner.setOnClickListener(v -> startActivity(new android.content.Intent(requireContext(),
                        com.jiyam.primetourbd.admin.ui.auth.AdminManagementActivity.class)));
            } else {
                cardOwner.setVisibility(View.GONE);
            }
        }

        // Core Modules — show only if admin has permission
        setCardWithPermission(view, R.id.cardMatches,
                com.jiyam.primetourbd.admin.data.AdminSession.PERM_MANAGE_MATCHES,
                v -> openMatchCategoryFragment());
        setCardWithPermission(view, R.id.cardCategories,
                com.jiyam.primetourbd.admin.data.AdminSession.PERM_MANAGE_CATEGORIES,
                v -> openCategoriesFragment());
        setCardWithAnyPermission(view, R.id.cardUsers, new String[]{ com.jiyam.primetourbd.admin.data.AdminSession.PERM_VIEW_USERS, com.jiyam.primetourbd.admin.data.AdminSession.PERM_MANAGE_USERS,
                com.jiyam.primetourbd.admin.data.AdminSession.PERM_EDIT_DEPOSIT_BALANCE, com.jiyam.primetourbd.admin.data.AdminSession.PERM_EDIT_TOPUP_BALANCE,
                com.jiyam.primetourbd.admin.data.AdminSession.PERM_EDIT_WIN_BALANCE },
                v -> openUsersFragment());
        setCardWithPermission(view, R.id.cardWithdrawals,
                com.jiyam.primetourbd.admin.data.AdminSession.PERM_MANAGE_WITHDRAWALS,
                v -> openWithdrawFragment());
        setCardWithPermission(view, R.id.cardDeposits,
                com.jiyam.primetourbd.admin.data.AdminSession.PERM_MANAGE_PAYOUTS,
                v -> openDepositsFragment());
        setCardWithPermission(view, R.id.cardTopup,
                com.jiyam.primetourbd.admin.data.AdminSession.PERM_MANAGE_TOPUP,
                v -> openTopupFragment());
        setCardWithPermission(view, R.id.cardOrders,
                com.jiyam.primetourbd.admin.data.AdminSession.PERM_MANAGE_ORDERS,
                v -> openOrdersFragment());
        // Analytics — assignable via Owner Control (view_analytics)
        setCardWithPermission(view, R.id.cardAnalytics,
                com.jiyam.primetourbd.admin.data.AdminSession.PERM_VIEW_ANALYTICS,
                v -> openAnalyticsFragment());

        // Payment — assignable via Owner Control (manage_payment)
        setCardWithPermission(view, R.id.cardPayment,
                com.jiyam.primetourbd.admin.data.AdminSession.PERM_MANAGE_PAYMENT,
                v -> openPaymentFragment());
        setCardWithPermission(view, R.id.cardDepositBonus,
                com.jiyam.primetourbd.admin.data.AdminSession.PERM_MANAGE_DEPOSIT_BONUS,
                v -> openFragment(new DepositBonusFragment()));

        // Configuration
        setCardWithPermission(view, R.id.cardSettings,
                com.jiyam.primetourbd.admin.data.AdminSession.PERM_MANAGE_SETTINGS,
                v -> openSettingsFragment());
        setCardWithPermission(view, R.id.cardSupport,
                com.jiyam.primetourbd.admin.data.AdminSession.PERM_MANAGE_SUPPORT,
                v -> openSupportFragment());
        setCardWithPermission(view, R.id.cardUpdate,
                com.jiyam.primetourbd.admin.data.AdminSession.PERM_MANAGE_UPDATE,
                v -> openUpdateFragment());
        setCardWithPermission(view, R.id.cardSliders,
                com.jiyam.primetourbd.admin.data.AdminSession.PERM_MANAGE_SLIDERS,
                v -> openSlidersFragment());
        // Admin History (view only) — every admin sees ONLY their own activity
        setCardWithPermission(view, R.id.cardAdminHistory,
                com.jiyam.primetourbd.admin.data.AdminSession.PERM_ADMIN_HISTORY,
                v -> startActivity(new android.content.Intent(requireContext(),
                        com.jiyam.primetourbd.admin.ui.history.AdminHistoryActivity.class)));
        setCardWithPermission(view, R.id.cardNotify,
                com.jiyam.primetourbd.admin.data.AdminSession.PERM_PUSH_NOTIFICATIONS,
                v -> openNotifyFragment());

        // Change PIN card always hidden (PIN feature removed)
        View cardChangePin = view.findViewById(R.id.cardChangePin);
        if (cardChangePin != null) cardChangePin.setVisibility(View.GONE);

        // Sub-admin with no module assigned yet -> tell them instead of showing an empty screen
        com.jiyam.primetourbd.admin.data.model.AdminModel me =
                com.jiyam.primetourbd.admin.data.AdminSession.getSession(requireContext());
        if (me != null && !me.isOwner()
                && (me.getPermissions() == null || me.getPermissions().isEmpty())) {
            com.jiyam.primetourbd.admin.ui.PtbToast.show(requireContext(), "No modules assigned yet. Ask the Owner to give you permissions.");
        }
    }

    /**
     * Shows the card only if the current admin has the required permission.
     * OWNER always sees everything. Cards without permission are completely hidden.
     */
        private void setCardWithAnyPermission(View root, int viewId, String[] permissions, View.OnClickListener listener) {
        View card = root.findViewById(viewId);
        if (card == null) return;
        boolean allowed = com.jiyam.primetourbd.admin.data.AdminSession.isOwner(requireContext());
        if (!allowed && permissions != null) {
            for (String p : permissions) {
                if (com.jiyam.primetourbd.admin.data.AdminSession.hasPermission(requireContext(), p)) {
                    allowed = true;
                    break;
                }
            }
        }
        if (allowed) {
            card.setVisibility(View.VISIBLE);
            card.setOnClickListener(v -> {
                v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90)
                        .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(120)
                                .withEndAction(() -> { if (listener != null) listener.onClick(v); }).start())
                        .start();
            });
        } else {
            card.setVisibility(View.GONE);
        }
    }


        private void setCardWithPermission(View root, int viewId, String permission, View.OnClickListener listener) {
        View card = root.findViewById(viewId);
        if (card == null) return;
        boolean allowed = com.jiyam.primetourbd.admin.data.AdminSession.isOwner(requireContext())
                || com.jiyam.primetourbd.admin.data.AdminSession.hasPermission(requireContext(), permission);
        // Owner-tagged email / full list
        com.jiyam.primetourbd.admin.data.model.AdminModel a =
                com.jiyam.primetourbd.admin.data.AdminSession.getSession(requireContext());
        if (!allowed && a != null && a.getPermissions() != null) {
            for (String p : a.getPermissions()) {
                if (p != null && (p.equalsIgnoreCase("all") || p.equals("*"))) {
                    allowed = true;
                    break;
                }
            }
        }
        if (allowed) {
            card.setVisibility(View.VISIBLE);
            card.setOnClickListener(v -> {
                v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90)
                        .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(120)
                                .withEndAction(() -> { if (listener != null) listener.onClick(v); }).start())
                        .start();
            });
        } else {
            card.setVisibility(View.GONE);
        }
    }


    private void setCardClick(View root, int viewId, View.OnClickListener listener) {
        View card = root.findViewById(viewId);
        if (card != null) card.setOnClickListener(listener);
    }

    private void openFragment(Fragment fragment) {
        if (!isAdded() || fragment == null) return;
        if (getActivity() instanceof DashboardActivity) {
            ((DashboardActivity) getActivity()).loadFragment(fragment);
        } else {
            getParentFragmentManager().beginTransaction()
                    .replace(R.id.fragment_container, fragment)
                    .addToBackStack(fragment.getClass().getSimpleName())
                    .commit();
        }
    }


    private void openSlidersFragment() {
        openFragment(new SlidersFragment());
    }

    private void openNotifyFragment() {
        openFragment(new NotifyFragment());
    }

    // showChangePinDialog() removed — PIN feature disabled

    private void openSettingsFragment() {
        openFragment(new SettingsFragment());
    }

    private void openSupportFragment() {
        openFragment(new SupportFragment());
    }

    private void openUpdateFragment() {
        openFragment(new UpdateFragment());
    }

    private void openMatchCategoryFragment() {
        openFragment(new MatchCategoryFragment());
    }

    private void openDepositsFragment() {
        openFragment(new DepositsFragment());
    }

    private void openWithdrawFragment() {
        openFragment(new WithdrawFragment());
    }

    private void openTopupFragment() {
        openFragment(new TopupFragment());
    }

    private void openOrdersFragment() {
        openFragment(new OrdersFragment());
    }

    private void openAnalyticsFragment() {
        openFragment(new AnalyticsFragment());
    }

    private void openPaymentFragment() {
        openFragment(new PaymentFragment());
    }

    private void openCategoriesFragment() {
        openFragment(new CategoriesFragment());
    }

    private void openUsersFragment() {
        openFragment(new UsersFragment());
    }

    private void MaintenanceDialog_show(android.widget.CompoundButton sw) {
        com.jiyam.primetourbd.admin.ui.MaintenanceDialog.showActivate(requireContext(), () -> {
            if (!isAdded()) return;
            sw.post(() -> {
                isUpdatingSwitchFromFirebase = true;
                sw.setChecked(false);
                isUpdatingSwitchFromFirebase = false;
                updateMaintenanceStatusUI(false);
            });
        });
    }

    private void updateMaintenanceStatusUI(boolean isMaintenanceOn) {
        if (!isAdded()) return;
        if (isMaintenanceOn) {
            tvMaintenanceStatus.setText("App is OFF — users see maintenance screen");
            tvMaintenanceStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.danger));
        } else {
            tvMaintenanceStatus.setText("App is LIVE — users can play normally");
            tvMaintenanceStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.success));
        }
    }

    /** Lower-case trimmed status, never throws even if the field is not a string. */
    private static String statusOf(DocumentSnapshot doc) {
        try {
            Object o = doc.get("status");
            return o == null ? "" : o.toString().trim().toLowerCase();
        } catch (Exception e) {
            return "";
        }
    }

    /** Same rule as the Deposits / Withdrawals / Orders screens: empty status counts as pending. */
    private static boolean isPendingDoc(DocumentSnapshot doc) {
        String st = statusOf(doc);
        return st.isEmpty() || st.equals("pending");
    }

    private void listenToFirestore() {
        // 1. Total Users
        usersListener = FirebaseHelper.getUsersFirestoreRef().addSnapshotListener((snapshot, error) -> {
            long count = snapshot != null ? snapshot.size() : 0;
            if (isAdded() && tvTotalUsers != null) {
                tvTotalUsers.setText(String.valueOf(count));
            }
        });

        // 2. Total Matches
        matchesListener = FirebaseHelper.getMatchesFirestoreRef().addSnapshotListener((snapshot, error) -> {
            // Only ACTIVE matches (upcoming / ongoing). Finished, completed, cancelled are not counted.
            long count = 0;
            if (snapshot != null) {
                for (DocumentSnapshot doc : snapshot.getDocuments()) {
                    String st = statusOf(doc);
                    boolean done = st.equals("finished") || st.equals("completed")
                            || st.equals("cancelled") || st.equals("canceled");
                    if (!done) count++;
                }
            }
            if (isAdded() && tvTotalMatches != null) {
                tvTotalMatches.setText(String.valueOf(count));
            }
        });

        // 3. App Settings - Maintenance Mode
        settingsListener = FirebaseHelper.getAppSettingsDocumentRef().addSnapshotListener((snapshot, error) -> {
            if (!isAdded() || snapshot == null || !snapshot.exists() || switchMaintenance == null) return;

            boolean maint = false;
            Object val = snapshot.get("maintenance_mode");
            if (val == null) val = snapshot.get("maintenanceMode");

            if (val instanceof Boolean) {
                maint = (Boolean) val;
            } else if (val != null) {
                maint = "true".equalsIgnoreCase(val.toString()) || "1".equals(val.toString());
            }

            isUpdatingSwitchFromFirebase = true;
            switchMaintenance.setChecked(maint);
            isUpdatingSwitchFromFirebase = false;

            updateMaintenanceStatusUI(maint);
        });

        // 4. Pending Withdrawals Count Badge & Stat
        withdrawalsListener = FirebaseHelper.getWithdrawalsFirestoreRef().addSnapshotListener((snapshot, error) -> {
            int pending = 0;
            if (snapshot != null) {
                for (DocumentSnapshot doc : snapshot.getDocuments()) {
                    if (isPendingDoc(doc)) pending++;
                }
            }
            if (isAdded()) {
                if (tvPendingWithdrawalsStat != null) {
                    tvPendingWithdrawalsStat.setText(String.valueOf(pending));
                }
                if (badgeWithdrawals != null) {
                    if (pending > 0) {
                        badgeWithdrawals.setVisibility(View.VISIBLE);
                        badgeWithdrawals.setText(String.valueOf(pending));
                    } else {
                        badgeWithdrawals.setVisibility(View.GONE);
                    }
                }
            }
        });

        // 5. Pending Deposits Count Badge & Stat
        depositsListener = FirebaseHelper.getDepositsFirestoreRef().addSnapshotListener((snapshot, error) -> {
            int pending = 0;
            if (snapshot != null) {
                for (DocumentSnapshot doc : snapshot.getDocuments()) {
                    if (isPendingDoc(doc)) pending++;
                }
            }
            if (isAdded()) {
                if (tvPendingDepositsStat != null) {
                    tvPendingDepositsStat.setText(String.valueOf(pending));
                }
                if (badgeDeposits != null) {
                    if (pending > 0) {
                        badgeDeposits.setVisibility(View.VISIBLE);
                        badgeDeposits.setText(String.valueOf(pending));
                    } else {
                        badgeDeposits.setVisibility(View.GONE);
                    }
                }
            }
        });

        // 6. Pending Topup Orders Count Badge
        ordersListener = FirebaseHelper.getTopupOrdersFirestoreRef().addSnapshotListener((snapshot, error) -> {
            int pending = 0;
            if (snapshot != null) {
                for (DocumentSnapshot doc : snapshot.getDocuments()) {
                    if (isPendingDoc(doc)) pending++;
                }
            }
            if (isAdded() && badgeOrders != null) {
                if (pending > 0) {
                    badgeOrders.setVisibility(View.VISIBLE);
                    badgeOrders.setText(String.valueOf(pending));
                } else {
                    badgeOrders.setVisibility(View.GONE);
                }
            }
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (usersListener != null) usersListener.remove();
        if (matchesListener != null) matchesListener.remove();
        if (settingsListener != null) settingsListener.remove();
        if (withdrawalsListener != null) withdrawalsListener.remove();
        if (depositsListener != null) depositsListener.remove();
        if (ordersListener != null) ordersListener.remove();
    }
}
