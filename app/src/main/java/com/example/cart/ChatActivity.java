package com.example.cart;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.ProgressDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.util.Log;
import android.view.Menu;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.PopupMenu;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.bumptech.glide.Glide;
import com.example.cart.databinding.ActivityChatBinding;
import com.google.android.gms.tasks.OnFailureListener;
import com.google.android.gms.tasks.OnSuccessListener;
import com.google.android.gms.tasks.Task;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.OnProgressListener;
import com.google.firebase.storage.StorageReference;
import com.google.firebase.storage.UploadTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

public class ChatActivity extends AppCompatActivity {

    private ActivityChatBinding binding;
    private static final String TAG = "CHAT_TAG";
    private ProgressDialog progressDialog;
    private FirebaseAuth firebaseAuth;
    private String receiptUid = "";
    private String myUid = "";
    private String chatPath = "";
    private Uri imageUri = null;
    private boolean isDoctor = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityChatBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        firebaseAuth = FirebaseAuth.getInstance();
        progressDialog = new ProgressDialog(this);
        progressDialog.setTitle("Please Wait");
        progressDialog.setCanceledOnTouchOutside(false);

        receiptUid = getIntent().getStringExtra("receiptUid");
        myUid = firebaseAuth.getUid();
        chatPath = Utils.chatPath(receiptUid, myUid);

        checkUserType();
        createNotificationChannel();

        loadReceiptDetails();
        loadMessages();

        binding.toolbarBackBtn.setOnClickListener(view -> finish());
        binding.attachFab.setOnClickListener(view -> imagePickDialog());
        binding.sendBtn.setOnClickListener(view -> validateData());
        Button prescribeBtn = findViewById(R.id.toolbarMedicinesBtn);
        prescribeBtn.setOnClickListener(v -> {
            // Open prescription dialog or activity
            showPrescriptionDialog();
        });
    }

    private void checkUserType() {
        DatabaseReference ref = FirebaseDatabase.getInstance().getReference("Users").child(myUid);
        ref.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                String userType = snapshot.child("userType").getValue(String.class);
                isDoctor = "doctor".equalsIgnoreCase(userType);
                binding.toolbarMedicinesBtn.setVisibility(isDoctor ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        });
    }

    private void showPrescriptionDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Write Prescription");

        final EditText input = new EditText(this);
        input.setHint("Enter medicines and dosage...");
        builder.setView(input);

        builder.setPositiveButton("Send", (dialog, which) -> {
            String prescription = input.getText().toString().trim();
            if (!TextUtils.isEmpty(prescription)) {
                sendPrescription(prescription);
            }
        });
        builder.setNegativeButton("Cancel", null);
        builder.show();
    }

    private void sendPrescription(String prescription) {
        progressDialog.setMessage("Sending Prescription...");
        progressDialog.show();

        DatabaseReference refChat = FirebaseDatabase.getInstance().getReference("Chats");
        String keyId = refChat.push().getKey();

        HashMap<String, Object> hashMap = new HashMap<>();
        hashMap.put("messageId", keyId);
        hashMap.put("messageType", Utils.MESSAGE_TYPE_PRESCRIPTION);
        hashMap.put("message", prescription);
        hashMap.put("fromUid", myUid);
        hashMap.put("toUid", receiptUid);
        hashMap.put("timestamp", Utils.getTimestamp());

        refChat.child(chatPath).child(keyId)
                .setValue(hashMap)
                .addOnSuccessListener(unused -> {
                    processPrescriptionOrder(prescription);
                    progressDialog.dismiss();
                })
                .addOnFailureListener(e -> {
                    progressDialog.dismiss();
                    Utils.toast(ChatActivity.this, "Failed to send: " + e.getMessage());
                });
    }

    private void processPrescriptionOrder(String prescription) {
        DatabaseReference patientRef = FirebaseDatabase.getInstance().getReference("Users").child(receiptUid);
        patientRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                String patientAddress = snapshot.child("address").getValue(String.class);

                DatabaseReference storesRef = FirebaseDatabase.getInstance().getReference("MedicalStores");
                storesRef.orderByChild("address").equalTo(patientAddress)
                        .limitToFirst(1)
                        .addListenerForSingleValueEvent(new ValueEventListener() {
                            @Override
                            public void onDataChange(@NonNull DataSnapshot snapshot) {
                                if (snapshot.exists()) {
                                    for (DataSnapshot storeSnapshot : snapshot.getChildren()) {
                                        createOrder(storeSnapshot.getKey(), prescription);
                                        break;
                                    }
                                } else {
                                    Utils.toast(ChatActivity.this, "No nearby medical store found");
                                }
                            }

                            @Override
                            public void onCancelled(@NonNull DatabaseError error) {
                                Utils.toast(ChatActivity.this, "Failed to find stores: " + error.getMessage());
                            }
                        });
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Utils.toast(ChatActivity.this, "Failed to get patient location: " + error.getMessage());
            }
        });
    }

    private void createOrder(String storeId, String prescription) {
        DatabaseReference orderRef = FirebaseDatabase.getInstance().getReference("Orders").push();
        Map<String, Object> order = new HashMap<>();
        order.put("prescription", prescription);
        order.put("patientId", receiptUid);
        order.put("storeId", storeId);
        order.put("status", "pending");
        order.put("timestamp", Utils.getTimestamp());

        orderRef.setValue(order)
                .addOnSuccessListener(aVoid -> {
                    sendStoreNotification(storeId, orderRef.getKey());
                    Utils.toast(ChatActivity.this, "Order placed successfully");
                })
                .addOnFailureListener(e -> {
                    Utils.toast(ChatActivity.this, "Failed to create order: " + e.getMessage());
                });
    }

    private void sendStoreNotification(String storeId, String orderId) {
        DatabaseReference storeRef = FirebaseDatabase.getInstance().getReference("MedicalStores").child(storeId);
        storeRef.child("fcmToken").addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                String fcmToken = snapshot.getValue(String.class);
                if (fcmToken != null) {
                    sendFCMNotification(fcmToken, "New Prescription Order",
                            "Order ID: " + orderId + "\nView orders for details");
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
            }
        });
    }

    private void sendFCMNotification(String token, String title, String message) {
        // Implement FCM notification logic here
    }

    // Rest of original methods (loadReceiptDetails, loadMessages, imagePickDialog, etc.)
    private void loadReceiptDetails() {
        DatabaseReference ref = FirebaseDatabase.getInstance().getReference("Users");
        ref.child(receiptUid)
                .addValueEventListener(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        String name = snapshot.child("name").getValue(String.class);
                        String profileImageUrl = snapshot.child("profileImageUrl").getValue(String.class);

                        binding.toolbarTitleTv.setText(name);
                        Glide.with(ChatActivity.this)
                                .load(profileImageUrl)
                                .placeholder(R.drawable.ic_person_gray)
                                .error(R.drawable.ic_image_broken_gray)
                                .into(binding.toolbarProfileIv);
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                    }
                });
    }

    private void loadMessages() {
        ArrayList<ModelChat> chatArrayList = new ArrayList<>();

        DatabaseReference ref = FirebaseDatabase.getInstance().getReference("Chats");
        ref.child(chatPath)
                .addValueEventListener(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        chatArrayList.clear();
                        for (DataSnapshot ds : snapshot.getChildren()) {
                            ModelChat modelChat = ds.getValue(ModelChat.class);
                            chatArrayList.add(modelChat);

                            if (!modelChat.getFromUid().equals(myUid)) {
                                showNotification(modelChat);
                            }
                        }
                        AdapterChat adapterChat = new AdapterChat(ChatActivity.this, chatArrayList);
                        binding.chatRv.setAdapter(adapterChat);
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                    }
                });
    }

    private void showNotification(ModelChat modelChat) {
        if (FirebaseAuth.getInstance().getUid() == null ||
                modelChat.getFromUid().equals(myUid) ||
                AppVisibilityTracker.isAppInForeground()) {
            return;
        }

        DatabaseReference userRef = FirebaseDatabase.getInstance().getReference("Users").child(modelChat.getFromUid());
        userRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                String senderName = snapshot.child("name").getValue(String.class);
                NotificationCompat.Builder builder = new NotificationCompat.Builder(ChatActivity.this, "chat_notifications")
                        .setSmallIcon(R.drawable.ic_notifications)
                        .setContentTitle("New message from " + (senderName != null ? senderName : "Unknown"))
                        .setContentText(modelChat.getMessageType().equals(Utils.MESSAGE_TYPE_TEXT)
                                ? modelChat.getMessage()
                                : "Sent an image")
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setAutoCancel(true);

                NotificationManagerCompat notificationManager = NotificationManagerCompat.from(ChatActivity.this);
                if (ActivityCompat.checkSelfPermission(ChatActivity.this,
                        Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    ActivityCompat.requestPermissions(ChatActivity.this,
                            new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1001);
                    return;
                }
                notificationManager.notify((int) System.currentTimeMillis(), builder.build());
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e("ChatActivity", "Failed to load sender's name", error.toException());
            }
        });
    }

    private void imagePickDialog() {
        PopupMenu popupMenu = new PopupMenu(this, binding.attachFab);
        popupMenu.getMenu().add(Menu.NONE, 1, 1, "Camera");
        popupMenu.getMenu().add(Menu.NONE, 2, 2, "Gallery");

        popupMenu.setOnMenuItemClickListener(menuItem -> {
            int itemId = menuItem.getItemId();
            if (itemId == 1) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    requestCameraPermissions.launch(new String[]{Manifest.permission.CAMERA});
                } else {
                    requestCameraPermissions.launch(new String[]{Manifest.permission.CAMERA,
                            Manifest.permission.WRITE_EXTERNAL_STORAGE});
                }
            } else if (itemId == 2) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pickImageGallery();
                } else {
                    requestStoragePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE);
                }
            }
            return true;
        });
        popupMenu.show();
    }

    private ActivityResultLauncher<String[]> requestCameraPermissions = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(),
            result -> {
                boolean allGranted = true;
                for (Boolean isGranted : result.values()) {
                    if (!isGranted) {
                        allGranted = false;
                        break;
                    }
                }
                if (allGranted) pickImageCamera();
                else Utils.toast(ChatActivity.this, "Camera or Storage permissions denied!");
            }
    );

    private ActivityResultLauncher<String> requestStoragePermission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(),
            isGranted -> {
                if (isGranted) pickImageGallery();
                else Utils.toast(ChatActivity.this, "Storage permission denied!");
            }
    );

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel("chat_notifications",
                    "Chat Notifications", NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Notifications for new chat messages");
            NotificationManager notificationManager = getSystemService(NotificationManager.class);
            notificationManager.createNotificationChannel(channel);
        }
    }

    private void pickImageCamera() {
        ContentValues contentValues = new ContentValues();
        contentValues.put(MediaStore.Images.Media.TITLE, "CHAT_IMAGE_TEMP");
        contentValues.put(MediaStore.Images.Media.DESCRIPTION, "CHAT_IMAGE_TEMP_DESCRIPTION");
        imageUri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues);

        Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        intent.putExtra(MediaStore.EXTRA_OUTPUT, imageUri);
        cameraActivityResultLauncher.launch(intent);
    }

    private ActivityResultLauncher<Intent> cameraActivityResultLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == Activity.RESULT_OK) {
                    uploadToFirebaseStorage();
                } else {
                    Utils.toast(ChatActivity.this, "Cancelled.");
                }
            }
    );

    private void pickImageGallery() {
        Intent intent = new Intent(Intent.ACTION_PICK);
        intent.setType("image/*");
        galleryActivityResultLauncher.launch(intent);
    }

    private ActivityResultLauncher<Intent> galleryActivityResultLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == Activity.RESULT_OK) {
                    imageUri = result.getData().getData();
                    uploadToFirebaseStorage();
                } else {
                    Utils.toast(ChatActivity.this, "Cancelled.");
                }
            }
    );

    private void uploadToFirebaseStorage() {
        progressDialog.setMessage("Uploading image...");
        progressDialog.show();

        String filePathAndName = "ChatImages/" + Utils.getTimestamp();
        StorageReference storageReference = FirebaseStorage.getInstance().getReference(filePathAndName);
        storageReference.putFile(imageUri)
                .addOnProgressListener(snapshot -> {
                    double progress = (100.0 * snapshot.getBytesTransferred()) / snapshot.getTotalByteCount();
                    progressDialog.setMessage("Uploading image..Progress: " + (int) progress + "%");
                })
                .addOnSuccessListener(taskSnapshot -> {
                    Task<Uri> uriTask = taskSnapshot.getStorage().getDownloadUrl();
                    while (!uriTask.isSuccessful());
                    sendMessage(Utils.MESSAGE_TYPE_IMAGE, uriTask.getResult().toString(), Utils.getTimestamp());
                })
                .addOnFailureListener(e -> {
                    Utils.toast(ChatActivity.this, "Failed to upload: " + e.getMessage());
                    progressDialog.dismiss();
                });
    }

    private void validateData() {
        String message = binding.messageEt.getText().toString().trim();
        if (message.isEmpty()) {
            Utils.toast(this, "Type Message to send...");
        } else {
            sendMessage(Utils.MESSAGE_TYPE_TEXT, message, Utils.getTimestamp());
        }
    }

    private void sendMessage(String messageType, String message, long timestamp) {
        progressDialog.setMessage("Sending...");
        progressDialog.show();

        DatabaseReference refChat = FirebaseDatabase.getInstance().getReference("Chats");
        String keyId = refChat.push().getKey();

        HashMap<String, Object> hashMap = new HashMap<>();
        hashMap.put("messageId", keyId);
        hashMap.put("messageType", messageType);
        hashMap.put("message", message);
        hashMap.put("fromUid", myUid);
        hashMap.put("toUid", receiptUid);
        hashMap.put("timestamp", timestamp);

        refChat.child(chatPath).child(keyId)
                .setValue(hashMap)
                .addOnSuccessListener(unused -> {
                    binding.messageEt.setText("");
                    progressDialog.dismiss();
                })
                .addOnFailureListener(e -> {
                    Utils.toast(ChatActivity.this, "Failed to send: " + e.getMessage());
                    progressDialog.dismiss();
                });
    }
}