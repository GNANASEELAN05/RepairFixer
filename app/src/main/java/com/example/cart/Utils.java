package com.example.cart;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.format.DateFormat;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.google.android.gms.tasks.OnFailureListener;
import com.google.android.gms.tasks.OnSuccessListener;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.util.Arrays;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Locale;

public class Utils {

    // Ad status constants
    public static final String AD_STATUS_AVAILABLE = "AVAILABLE";
    public static final String AD_STATUS_SOLD = "SOLD";

    // Message type constants
    public static final String MESSAGE_TYPE_TEXT = "TEXT";
    public static final String MESSAGE_TYPE_IMAGE = "IMAGE";
    public static final String MESSAGE_TYPE_PRESCRIPTION = "PRESCRIPTION"; // New message type

    // Categories and icons
    public static final String[] categories = {
            "Day",
            "Night",
            "Flexible",
    };

    public static final int[] categoryIcons = {
            R.drawable.day,
            R.drawable.night,
            R.drawable.flex,
    };

    // Utility method to show toast messages
    public static void toast(Context context, String message) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
    }

    // Utility method to get current timestamp
    public static long getTimestamp() {
        return System.currentTimeMillis();
    }

    // Utility method to format timestamp as date
    public static String formatTimestampDate(Long timestamp) {
        Calendar calendar = Calendar.getInstance(Locale.ENGLISH);
        calendar.setTimeInMillis(timestamp);
        return DateFormat.format("dd/MM/yyyy", calendar).toString();
    }

    // Utility method to format timestamp as date and time
    public static String formatTimestampDateTime(Long timestamp) {
        Calendar calendar = Calendar.getInstance(Locale.ENGLISH);
        calendar.setTimeInMillis(timestamp);
        return DateFormat.format("dd/MM/yyyy hh:mm:a", calendar).toString();
    }

    // Utility method to generate chat path
    public static String chatPath(String receiptUid, String yourUid) {
        String[] arrayUids = new String[]{receiptUid, yourUid};
        Arrays.sort(arrayUids);
        return arrayUids[0] + "_" + arrayUids[1];
    }

    // Utility method to add an ad to favorites
    public static void addToFavorite(Context context, String adId) {
        FirebaseAuth firebaseAuth = FirebaseAuth.getInstance();
        if (firebaseAuth.getCurrentUser() == null) {
            Utils.toast(context, "You're not logged in...");
        } else {
            long timestamp = Utils.getTimestamp();
            HashMap<String, Object> hashMap = new HashMap<>();
            hashMap.put("adId", adId);
            hashMap.put("timestamp", timestamp);

            DatabaseReference ref = FirebaseDatabase.getInstance().getReference("Users");
            ref.child(firebaseAuth.getUid()).child("Favorites").child(adId)
                    .setValue(hashMap)
                    .addOnSuccessListener(new OnSuccessListener<Void>() {
                        @Override
                        public void onSuccess(Void unused) {
                            Utils.toast(context, "Added to favorite.");
                        }
                    })
                    .addOnFailureListener(new OnFailureListener() {
                        @Override
                        public void onFailure(@NonNull Exception e) {
                            Utils.toast(context, "Failed to add to favorite due to " + e.getMessage());
                        }
                    });
        }
    }

    // Utility method to remove an ad from favorites
    public static void removeFromFavorite(Context context, String adId) {
        FirebaseAuth firebaseAuth = FirebaseAuth.getInstance();
        if (firebaseAuth.getCurrentUser() == null) {
            Utils.toast(context, "You're not logged in...");
        } else {
            DatabaseReference ref = FirebaseDatabase.getInstance().getReference("Users");
            ref.child(firebaseAuth.getUid()).child("Favorites").child(adId)
                    .removeValue()
                    .addOnSuccessListener(new OnSuccessListener<Void>() {
                        @Override
                        public void onSuccess(Void unused) {
                            Utils.toast(context, "Removed from favorites.");
                        }
                    })
                    .addOnFailureListener(new OnFailureListener() {
                        @Override
                        public void onFailure(@NonNull Exception e) {
                            Utils.toast(context, "Failed to remove due to " + e.getMessage());
                        }
                    });
        }
    }

    // Utility method to initiate a call
    public static void callIntent(Context context, String phone) {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse("tel:" + Uri.encode(phone)));
        context.startActivity(intent);
    }

    // Utility method to initiate an SMS
    public static void smsIntent(Context context, String phone) {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.fromParts("sms", Uri.encode(phone), null));
        context.startActivity(intent);
    }

    // Utility method to open a location in Google Maps
    public static void mapIntent(Context context, double latitude, double longitude) {
        Uri gmmIntentUri = Uri.parse("http://maps.google.com/maps?daddr=" + latitude + "," + longitude);
        Intent mapIntent = new Intent(Intent.ACTION_VIEW, gmmIntentUri);
        mapIntent.setPackage("com.google.android.apps.maps");

        if (mapIntent.resolveActivity(context.getPackageManager()) != null) {
            context.startActivity(mapIntent);
        } else {
            Utils.toast(context, "Google Maps not installed");
        }
    }
}