package com.example.cart;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.cart.databinding.FragmentMyAdsAdsBinding;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;

public class MyAdsAdsFragment extends Fragment {

    private FragmentMyAdsAdsBinding binding;
    private static final String TAG = "MY_ADS_TAG";
    private Context mContext;
    private FirebaseAuth firebaseAuth;
    private DatabaseReference usersRef;
    private ArrayList<ModelAd> adArrayList;
    private AdapterAd adapterAd;
    private TextView noAdsTv; // Reference to no ads TextView

    public MyAdsAdsFragment() {
        // Required empty public constructor
    }

    @Override
    public void onAttach(@NonNull Context context) {
        mContext = context;
        super.onAttach(context);
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        binding = FragmentMyAdsAdsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        firebaseAuth = FirebaseAuth.getInstance();
        usersRef = FirebaseDatabase.getInstance().getReference("Users");

        // Initialize views safely
        noAdsTv = binding.noAdsTv;
        if (noAdsTv == null) {
            Log.e(TAG, "noAdsTv not found in layout");
        }

        // Check user type before loading ads
        checkUserTypeAndLoadAds();

        binding.searchEt.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence charSequence, int i, int i1, int i2) {
            }

            @Override
            public void onTextChanged(CharSequence charSequence, int i, int i1, int i2) {
                try {
                    String query = charSequence.toString();
                    if (adapterAd != null) {
                        adapterAd.getFilter().filter(query);
                    }
                } catch (Exception e) {
                    Log.e(TAG, "onTextChanged: ", e);
                }
            }

            @Override
            public void afterTextChanged(Editable editable) {
            }
        });
    }

    private void checkUserTypeAndLoadAds() {
        if (firebaseAuth.getCurrentUser() == null) {
            Toast.makeText(mContext, "Login Required...", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(mContext, LoginOptionsActivity.class));
            return;
        }

        usersRef.child(firebaseAuth.getUid()).child("userType")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (snapshot.exists()) {
                            String userType = snapshot.getValue(String.class);
                            if ("Worker".equalsIgnoreCase(userType)) {
                                // Worker - show message and hide content
                                binding.adsRv.setVisibility(View.GONE);
                                binding.searchEt.setVisibility(View.GONE);
                                if (noAdsTv != null) {
                                    noAdsTv.setVisibility(View.VISIBLE);
                                    noAdsTv.setText("Please login as a customer to access this feature");
                                }
                            } else {
                                // Customer - load ads normally
                                binding.adsRv.setVisibility(View.VISIBLE);
                                binding.searchEt.setVisibility(View.VISIBLE);
                                if (noAdsTv != null) {
                                    noAdsTv.setVisibility(View.GONE);
                                }
                                loadAds();
                            }
                        } else {
                            // Default to customer if userType not set
                            loadAds();
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Log.e(TAG, "onCancelled: ", error.toException());
                        Toast.makeText(mContext, "Failed to check user type", Toast.LENGTH_SHORT).show();
                        // Default to customer view on error
                        loadAds();
                    }
                });
    }

    private void loadAds() {
        Log.d(TAG, "loadAds: ");
        adArrayList = new ArrayList<>();

        DatabaseReference ref = FirebaseDatabase.getInstance().getReference("Ads");
        ref.orderByChild("uid").equalTo(firebaseAuth.getUid())
                .addValueEventListener(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        adArrayList.clear();

                        for (DataSnapshot ds : snapshot.getChildren()) {
                            try {
                                ModelAd modelAd = ds.getValue(ModelAd.class);
                                adArrayList.add(modelAd);
                            } catch (Exception e) {
                                Log.e(TAG, "onDataChange: ", e);
                            }
                        }

                        if (noAdsTv != null) {
                            if (adArrayList.isEmpty()) {
                                noAdsTv.setVisibility(View.VISIBLE);
                                noAdsTv.setText("You have no ads");
                            } else {
                                noAdsTv.setVisibility(View.GONE);
                            }
                        }

                        adapterAd = new AdapterAd(mContext, adArrayList);
                        binding.adsRv.setAdapter(adapterAd);
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Log.e(TAG, "onCancelled: ", error.toException());
                        Toast.makeText(mContext, "Failed to load ads", Toast.LENGTH_SHORT).show();
                    }
                });
    }
}