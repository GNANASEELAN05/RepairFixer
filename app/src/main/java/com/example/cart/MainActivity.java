package com.example.cart;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.util.Log;
import android.view.MenuItem;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.FragmentTransaction;

import com.example.cart.databinding.ActivityMainBinding;
import com.google.android.gms.tasks.OnCompleteListener;
import com.google.android.gms.tasks.Task;
import com.google.android.material.navigation.NavigationBarView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.google.firebase.messaging.FirebaseMessaging;

import java.util.HashMap;
import java.util.Map;

public class MainActivity extends AppCompatActivity {
    private ActivityMainBinding binding;
    private FirebaseAuth firebaseAuth;
    private DatabaseReference usersRef;
    private boolean isUserVerified = false;
    private boolean isWorker = false;
    private Dialog verificationDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        firebaseAuth = FirebaseAuth.getInstance();
        usersRef = FirebaseDatabase.getInstance().getReference("Users");

        // Initialize the verification dialog
        setupVerificationDialog();

        // Check if user is logged in, if not, redirect to login option
        if (firebaseAuth.getCurrentUser() == null) {
            startLoginOption();
        } else {
            checkUserStatus();
        }

        // Handle bottom navigation item selection
        binding.bottomNv.setOnItemSelectedListener(new NavigationBarView.OnItemSelectedListener() {
            @Override
            public boolean onNavigationItemSelected(@NonNull MenuItem item) {
                if (isWorker && !isUserVerified) {
                    showVerificationDialog();
                    return false;
                }

                int itemId = item.getItemId();

                if (itemId == R.id.menu_home) {
                    showHomeFragment();
                    return true;
                } else if (itemId == R.id.menu_chats) {
                    if (firebaseAuth.getCurrentUser() == null) {
                        Utils.toast(MainActivity.this, "Login Required...");
                        startLoginOption();
                        return false;
                    } else {
                        showChatFragment();
                        return true;
                    }
                } else if (itemId == R.id.menu_my_ads) {
                    if (firebaseAuth.getCurrentUser() == null) {
                        Utils.toast(MainActivity.this, "Login Required...");
                        startLoginOption();
                        return false;
                    } else {
                        showMyAdsFragment();
                        return true;
                    }
                } else if (itemId == R.id.menu_account) {
                    showAccountFragment();
                    return true;
                } else {
                    return false;
                }
            }
        });

        // Handle window insets (system bars)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        // Set up the floating action button
        binding.sellFab.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (isWorker && !isUserVerified) {
                    showVerificationDialog();
                    return;
                }
                startActivity(new Intent(MainActivity.this, AdCreateActivity.class));
            }
        });
    }

    private void setupVerificationDialog() {
        verificationDialog = new Dialog(this);
        verificationDialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        verificationDialog.setContentView(R.layout.dialog_verification_required);
        verificationDialog.setCancelable(false);
        verificationDialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));

        TextView messageTv = verificationDialog.findViewById(R.id.messageTv);
        Button okBtn = verificationDialog.findViewById(R.id.okBtn);

        messageTv.setText("Your worker account is pending verification. Please wait for admin approval or contact support.");
        okBtn.setOnClickListener(v -> {
            verificationDialog.dismiss();
            binding.bottomNv.setSelectedItemId(R.id.menu_account); // Navigate to account tab
        });
    }

    private void showVerificationDialog() {
        if (!verificationDialog.isShowing()) {
            verificationDialog.show();
        }
    }

    private void checkUserStatus() {
        usersRef.child(firebaseAuth.getCurrentUser().getUid())
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (snapshot.exists()) {
                            // Check user type
                            String userType = snapshot.child("userType").getValue(String.class);
                            isWorker = "Worker".equalsIgnoreCase(userType);

                            if (isWorker) {
                                // For workers, check verification status
                                String accountStatus = snapshot.child("accountStatus").exists() ?
                                        snapshot.child("accountStatus").getValue(String.class) : "Pending";

                                isUserVerified = "verified".equalsIgnoreCase(accountStatus);

                                if (!isUserVerified) {
                                    showVerificationDialog();
                                    // Restrict access to only account tab
                                    binding.bottomNv.setSelectedItemId(R.id.menu_account);
                                } else {
                                    // Worker is verified - enable all features
                                    enableAppFeatures();
                                }
                            } else {
                                // For customers - no restrictions
                                isUserVerified = true;
                                enableAppFeatures();
                            }

                            // Get FCM token for all verified users
                            if (isUserVerified) {
                                getFCMToken();
                            }
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Toast.makeText(MainActivity.this, "Failed to check user status", Toast.LENGTH_SHORT).show();
                        // Default to most restrictive access
                        isWorker = true;
                        isUserVerified = false;
                        showVerificationDialog();
                    }
                });
    }

    private void enableAppFeatures() {
        binding.bottomNv.setVisibility(View.VISIBLE);
        binding.sellFab.setVisibility(View.VISIBLE);

        // Show home fragment by default
        showHomeFragment();
    }

    // Method to retrieve Firebase Cloud Messaging token
    public void getFCMToken() {
        FirebaseMessaging.getInstance().getToken().addOnCompleteListener(new OnCompleteListener<String>() {
            @Override
            public void onComplete(@NonNull Task<String> task) {
                if (task.isSuccessful()) {
                    String token = task.getResult();
                    Log.i("FCM Token", token);

                    if (firebaseAuth.getCurrentUser() != null) {
                        String uid = firebaseAuth.getCurrentUser().getUid();
                        uploadTokenToRealtimeDatabase(uid, token);
                    }
                } else {
                    Log.e("FCM Error", "Fetching FCM registration token failed", task.getException());
                }
            }
        });
    }

    private void uploadTokenToRealtimeDatabase(String uid, String token) {
        Map<String, Object> tokenMap = new HashMap<>();
        tokenMap.put("fcmToken", token);

        usersRef.child(uid).updateChildren(tokenMap)
                .addOnSuccessListener(aVoid -> Log.i("RealtimeDB", "FCM token uploaded successfully"))
                .addOnFailureListener(e -> Log.e("RealtimeDB Error", "Failed to upload FCM token", e));
    }

    private void showHomeFragment() {
        binding.toolbarTitleTv.setText("Home");
        HomeFragment fragment = new HomeFragment();
        FragmentTransaction fragmentTransaction = getSupportFragmentManager().beginTransaction();
        fragmentTransaction.replace(binding.fragmentsFl.getId(), fragment, "HomeFragment");
        fragmentTransaction.commit();
    }

    private void showChatFragment() {
        binding.toolbarTitleTv.setText("Chats");
        ChatsFragment fragment = new ChatsFragment();
        FragmentTransaction fragmentTransaction = getSupportFragmentManager().beginTransaction();
        fragmentTransaction.replace(binding.fragmentsFl.getId(), fragment, "ChatsFragment");
        fragmentTransaction.commit();
    }

    private void showMyAdsFragment() {
        binding.toolbarTitleTv.setText("My Ads");
        MyAdsFragment fragment = new MyAdsFragment();
        FragmentTransaction fragmentTransaction = getSupportFragmentManager().beginTransaction();
        fragmentTransaction.replace(binding.fragmentsFl.getId(), fragment, "MyAdsFragment");
        fragmentTransaction.commit();
    }

    private void showAccountFragment() {
        binding.toolbarTitleTv.setText("Account");
        AccountFragment fragment = new AccountFragment();
        FragmentTransaction fragmentTransaction = getSupportFragmentManager().beginTransaction();
        fragmentTransaction.replace(binding.fragmentsFl.getId(), fragment, "AccountFragment");
        fragmentTransaction.commit();
    }

    private void startLoginOption() {
        startActivity(new Intent(this, LoginOptionsActivity.class));
        finish();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Check user status again when activity resumes
        if (firebaseAuth.getCurrentUser() != null) {
            checkUserStatus();
        }
    }
}