package com.example.cart;

import android.app.ProgressDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import android.text.TextUtils;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import com.bumptech.glide.Glide;
import com.example.cart.databinding.FragmentAccountBinding;
import com.google.android.gms.tasks.OnFailureListener;
import com.google.android.gms.tasks.OnSuccessListener;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

public class AccountFragment extends Fragment {

    private FragmentAccountBinding binding;
    private static final String TAG = "ACCOUNT_TAG";
    private FirebaseAuth firebaseAuth;
    private DatabaseReference usersRef;
    private Context mContext;
    private ProgressDialog progressDialog;

    @Override
    public void onAttach(@NonNull Context context) {
        mContext = context;
        super.onAttach(context);
    }

    public AccountFragment() {
        // Required empty public constructor
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        binding = FragmentAccountBinding.inflate(LayoutInflater.from(mContext), container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        initProgressDialog();
        initFirebaseAuth();
        setupClickListeners();
        loadMyInfo();
    }

    private void initProgressDialog() {
        progressDialog = new ProgressDialog(mContext);
        progressDialog.setTitle("Please Wait");
        progressDialog.setCanceledOnTouchOutside(false);
    }

    private void initFirebaseAuth() {
        firebaseAuth = FirebaseAuth.getInstance();
        usersRef = FirebaseDatabase.getInstance().getReference("Users");
    }

    private void setupClickListeners() {
        binding.logoutCv.setOnClickListener(view -> {
            firebaseAuth.signOut();
            startActivity(new Intent(mContext, MainActivity.class));
            getActivity().finishAffinity();
        });

        binding.editProfileCv.setOnClickListener(view ->
                startActivity(new Intent(mContext, ProfileEditActivity.class)));

        binding.verifyAccountCv.setOnClickListener(view -> verifyAccount());

        binding.deleteAccountCv.setOnClickListener(view -> {
            startActivity(new Intent(mContext, DeleteAccountActivity.class));
            getActivity().finishAffinity();
        });
    }

    private void loadMyInfo() {
        usersRef.child(firebaseAuth.getUid()).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    String email = "" + snapshot.child("email").getValue();
                    String dob = ""+ snapshot.child("dob").getValue();
                    String timestamp = ""+ snapshot.child("timestamp").getValue();
                    String phoneCode = ""+ snapshot.child("phoneCode").getValue();
                    String phoneNumber = ""+ snapshot.child("phoneNumber").getValue();
                    String name = "" + snapshot.child("name").getValue();
                    String profileImageUrl = "" + snapshot.child("profileImageUrl").getValue();
                    String userType = "" + snapshot.child("userType").getValue();
                    String phone = phoneCode + phoneNumber;

                    if (timestamp.equals("null")){
                        timestamp = "0";
                    }
                    String formattedDate = Utils.formatTimestampDate(Long.parseLong(timestamp));

                    // Check if accountStatus exists, if not, set it to "Pending"
                    if (!snapshot.child("accountStatus").exists()) {
                        usersRef.child(firebaseAuth.getUid()).child("accountStatus").setValue("Pending");
                    }

                    // Get updated accountStatus
                    String accountStatus = snapshot.child("accountStatus").exists() ?
                            snapshot.child("accountStatus").getValue(String.class) : "Pending";

                    binding.emailTv.setText(email);
                    binding.nameTv.setText(name);
                    binding.memberSinceTv.setText(formattedDate);
                    binding.phoneTv.setText(phone);
                    binding.dobTv.setText(dob);
                    updateVerificationStatus(userType, accountStatus);

                    try {
                        Glide.with(mContext)
                                .load(profileImageUrl)
                                .placeholder(R.drawable.ic_person_white)
                                .into(binding.profileIv);
                    } catch (Exception e) {
                        Log.e(TAG, "onDataChange: ", e);
                    }
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "Database Error: " + error.getMessage());
            }
        });
    }

    private void updateVerificationStatus(String userType, String accountStatus) {
        if (TextUtils.isEmpty(accountStatus)) {
            accountStatus = "Pending"; // Default to pending if no value exists
        }

        if (userType.equals("Email")) {
            switch (accountStatus.toLowerCase()) {
                case "verified":
                    binding.verifyAccountCv.setVisibility(View.GONE);
                    binding.verificationTv.setText("Verified");
                    binding.verificationTv.setTextColor(getResources().getColor(R.color.green));
                    break;
                case "pending":
                    binding.verifyAccountCv.setVisibility(View.VISIBLE);
                    binding.verificationTv.setText("Pending Verification");
                    binding.verificationTv.setTextColor(getResources().getColor(R.color.red));
                    break;
                case "rejected":
                    binding.verifyAccountCv.setVisibility(View.VISIBLE);
                    binding.verificationTv.setText("Verification Rejected");
                    binding.verificationTv.setTextColor(getResources().getColor(R.color.red));
                    break;
                default:
                    binding.verifyAccountCv.setVisibility(View.VISIBLE);
                    binding.verificationTv.setText("Verification Required");
                    binding.verificationTv.setTextColor(getResources().getColor(R.color.red));
            }
        } else {
            if ("verified".equalsIgnoreCase(accountStatus)) {
                binding.verifyAccountCv.setVisibility(View.GONE);
                binding.verificationTv.setText("Verified");
                binding.verificationTv.setTextColor(getResources().getColor(R.color.green));
            } else {
                binding.verifyAccountCv.setVisibility(View.VISIBLE);
                binding.verificationTv.setText("Verification Needed");
                binding.verificationTv.setTextColor(getResources().getColor(R.color.red));
            }
        }
    }

    private void verifyAccount() {
        Log.d(TAG, "verifyAccount: ");
        progressDialog.setMessage("Sending account verification instructions to your email");
        progressDialog.show();

        firebaseAuth.getCurrentUser().sendEmailVerification()
                .addOnSuccessListener(unused -> {
                    Log.d(TAG, "onSuccess: Verification email sent");
                    progressDialog.dismiss();
                    usersRef.child(firebaseAuth.getUid()).child("accountStatus").setValue("Pending"); // Set to pending when email is sent
                    Utils.toast(mContext, "Verification email sent. Please check your inbox.");
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "onFailure: ", e);
                    progressDialog.dismiss();
                    Utils.toast(mContext, "Failed to send verification: " + e.getMessage());
                });
    }
}
