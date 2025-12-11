package com.lu.coffeecompanion;

import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.lu.coffeecompanion.adapters.ReviewAdapter;
import com.lu.coffeecompanion.models.Review;

import java.util.ArrayList;
import java.util.List;

public class AllReviewsActivity extends AppCompatActivity {

    private static final String TAG = "AllReviewsActivity";

    private RecyclerView recyclerViewReviews;
    private ReviewAdapter adapter;
    private List<Review> reviewList;
    private FirebaseFirestore db;

    private TextView tvProductName;
    private ImageView ivProductImage;
    private TextView tvNoReviews;
    private ProgressBar progressBar;
    private Button btnBack;

    private String menuItemId;
    private String productName;
    private String imageUrl;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_all_reviews);

        // Initialize Firebase
        db = FirebaseFirestore.getInstance();

        // Get data from intent
        menuItemId = getIntent().getStringExtra("menuItemId");
        productName = getIntent().getStringExtra("productName");
        imageUrl = getIntent().getStringExtra("imageUrl");

        Log.d(TAG, "Product ID: " + menuItemId + ", Name: " + productName);

        // Initialize views
        initializeViews();

        // Setup UI
        setupUI();

        // Load reviews
        if (menuItemId != null) {
            loadAllReviews();
        } else {
            Toast.makeText(this, "Invalid product", Toast.LENGTH_SHORT).show();
            finish();
        }
    }

    private void initializeViews() {
        try {
            btnBack = findViewById(R.id.back_btn);
            recyclerViewReviews = findViewById(R.id.reviews_recycler);
            progressBar = findViewById(R.id.progressBar);

            // Don't initialize tvNoReviews here - handle it safely later
            tvNoReviews = null;

            // Initialize reviewList FIRST before using it
            reviewList = new ArrayList<>();

            // Create adapter with context and review list
            adapter = new ReviewAdapter(this, reviewList);

            if (recyclerViewReviews != null) {
                recyclerViewReviews.setLayoutManager(new LinearLayoutManager(this));
                recyclerViewReviews.setAdapter(adapter);
            }

            Log.d(TAG, "Views initialized successfully");
        } catch (Exception e) {
            Log.e(TAG, "Error initializing views: " + e.getMessage(), e);
            Toast.makeText(this, "Error initializing views: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void setupUI() {
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }

        Log.d(TAG, "UI setup completed");
    }

    private void loadAllReviews() {
        showLoading(true);

        Log.d(TAG, "Loading all reviews for product: " + menuItemId);

        // Query reviews collection - filter by menuItemId WITHOUT orderBy (no index needed)
        db.collection("reviews")
                .whereEqualTo("menuItemId", menuItemId)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    showLoading(false);

                    Log.d(TAG, "Got reviews. Total count: " + querySnapshot.size());

                    if (querySnapshot.isEmpty()) {
                        Log.d(TAG, "No reviews found for this product");
                        showNoReviews();
                        return;
                    }

                    // Sort in Java instead of Firestore
                    List<DocumentSnapshot> sortedDocs = new ArrayList<>(querySnapshot.getDocuments());
                    sortedDocs.sort((doc1, doc2) -> {
                        com.google.firebase.Timestamp ts1 = doc1.getTimestamp("createdAt");
                        com.google.firebase.Timestamp ts2 = doc2.getTimestamp("createdAt");
                        if (ts1 == null || ts2 == null) return 0;
                        return ts2.compareTo(ts1); // Descending order
                    });

                    processReviews(sortedDocs);
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Error loading reviews: " + e.getMessage(), e);
                    showLoading(false);
                    showNoReviews();
                    Toast.makeText(AllReviewsActivity.this, "Failed to load reviews: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    private void processReviews(List<DocumentSnapshot> documents) {
        if (reviewList == null) {
            reviewList = new ArrayList<>();
        }

        reviewList.clear();

        for (DocumentSnapshot document : documents) {
            try {
                // Create Review object from Firestore document
                Review review = new Review();
                review.setReviewId(document.getId());
                review.setOrderId(document.getString("orderId"));
                review.setMenuItemId(document.getString("menuItemId"));
                review.setItemName(document.getString("itemName"));
                review.setUserId(document.getString("userId"));
                review.setUserName(document.getString("userName"));

                // Get rating and convert to float
                Double ratingDouble = document.getDouble("rating");
                if (ratingDouble != null) {
                    review.setRating(ratingDouble.floatValue());
                } else {
                    review.setRating(0f);
                }

                // Get feedback
                review.setFeedback(document.getString("feedback"));

                // Get createdAt timestamp
                review.setCreatedAt(document.getTimestamp("createdAt"));

                reviewList.add(review);
                Log.d(TAG, "Added review: " + review.getUserName() + " - " + review.getRating() + "★ - " + review.getFeedback());
            } catch (Exception e) {
                Log.e(TAG, "Error parsing review", e);
            }
        }

        updateUI();
    }

    private void updateUI() {
        try {
            if (reviewList == null || reviewList.isEmpty()) {
                showNoReviews();
            } else {
                adapter.setReviewList(reviewList);
                if (recyclerViewReviews != null) {
                    recyclerViewReviews.setVisibility(View.VISIBLE);
                }
                if (tvNoReviews != null) {
                    tvNoReviews.setVisibility(View.GONE);
                }
                Log.d(TAG, "Displayed " + reviewList.size() + " reviews");
            }
        } catch (Exception e) {
            Log.e(TAG, "Error updating UI", e);
        }
    }

    private void showNoReviews() {
        try {
            if (recyclerViewReviews != null) {
                recyclerViewReviews.setVisibility(View.GONE);
            }
            // tvNoReviews might not exist in all layouts, so check if it exists first
            View noReviewsView = findViewById(R.id.tvNoReviews);
            if (noReviewsView != null) {
                noReviewsView.setVisibility(View.VISIBLE);
                // Try to set text if it's a TextView
                if (noReviewsView instanceof TextView) {
                    ((TextView) noReviewsView).setText("No reviews yet for this product");
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Error showing no reviews message", e);
        }
    }

    private void showLoading(boolean show) {
        if (progressBar != null) {
            progressBar.setVisibility(show ? View.VISIBLE : View.GONE);
        }
    }
}