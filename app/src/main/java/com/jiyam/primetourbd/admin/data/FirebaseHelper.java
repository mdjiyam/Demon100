package com.jiyam.primetourbd.admin.data;

import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;

public class FirebaseHelper {

    public static FirebaseFirestore getFirestore() {
        return FirebaseFirestore.getInstance();
    }

    public static CollectionReference getCategoriesFirestoreRef() {
        return getFirestore().collection("categories");
    }

    /** Category groups (group name + group image + order). Categories link to a group by its name (section). */
    public static CollectionReference getCategoryGroupsFirestoreRef() {
        return getFirestore().collection("categoryGroups");
    }

    public static CollectionReference getMatchesFirestoreRef() {
        return getFirestore().collection("matches");
    }

    public static CollectionReference getUsersFirestoreRef() {
        return getFirestore().collection("users");
    }

    public static CollectionReference getDepositsFirestoreRef() {
        return getFirestore().collection("deposits");
    }

    public static CollectionReference getWithdrawalsFirestoreRef() {
        return getFirestore().collection("withdrawals");
    }

    public static CollectionReference getTopupOrdersFirestoreRef() {
        return getFirestore().collection("topupOrders");
    }

    public static CollectionReference getTopupPackagesFirestoreRef() {
        return getFirestore().collection("topupPackages");
    }

    public static CollectionReference getTopupCategoriesFirestoreRef() {
        return getFirestore().collection("topupCategories");
    }

    public static CollectionReference getTopupBannersFirestoreRef() {
        return getFirestore().collection("topupBanners");
    }

    public static CollectionReference getBannersFirestoreRef() {
        return getFirestore().collection("banners");
    }

    public static CollectionReference getNotificationsFirestoreRef() {
        return getFirestore().collection("notifications");
    }

    public static CollectionReference getTransactionsFirestoreRef() {
        return getFirestore().collection("transactions");
    }

    public static DocumentReference getAppSettingsDocumentRef() {
        return getFirestore().collection("app_settings").document("config");
    }

    public static CollectionReference getAdminsFirestoreRef() {
        return getFirestore().collection("admins");
    }

    public static CollectionReference getMatchParticipantsFirestoreRef(String matchId) {
        return getFirestore().collection("matches").document(matchId).collection("participants");
    }
}
