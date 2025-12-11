package com.lu.coffeecompanion;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;

import com.bumptech.glide.Glide;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.lu.coffeecompanion.databinding.ActivityOrderDetailsBinding;
import com.lu.coffeecompanion.models.Review;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class OrderDetailsActivity extends AppCompatActivity {

    private static final String TAG = "OrderDetailsActivity";
    private static final long CANCEL_WINDOW = 3 * 60 * 1000;
    private static final String SUPPORT_PHONE_NUMBER = "09999999999";

    private ActivityOrderDetailsBinding binding;
    private FirebaseFirestore db;
    private FirebaseAuth mAuth;
    private String userId;
    private String orderId;
    private ListenerRegistration statusListener;
    private Handler countdownHandler;
    private Runnable countdownRunnable;
    private long orderTimestampMillis;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityOrderDetailsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        initializeFirebase();

        if (!checkUserAuthentication()) {
            return;
        }

        orderId = getIntent().getStringExtra("orderId");
        if (orderId == null) {
            Toast.makeText(this, "Invalid order", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        setupUI();
        loadOrderDetails();
    }

    private void initializeFirebase() {
        db = FirebaseFirestore.getInstance();
        mAuth = FirebaseAuth.getInstance();
    }

    private boolean checkUserAuthentication() {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) {
            Intent intent = new Intent(this, MainActivity.class);
            startActivity(intent);
            finish();
            return false;
        }
        userId = currentUser.getUid();
        return true;
    }

    private void setupUI() {
        binding.back.setOnClickListener(v -> finish());
        binding.btnContactSupport.setOnClickListener(v -> showContactSupportDialog());
    }

    private void loadOrderDetails() {
        showLoading(true);

        statusListener = db.collection("orders")
                .document(orderId)
                .addSnapshotListener((document, error) -> {
                    if (error != null) {
                        Log.e(TAG, "Error loading order", error);
                        showLoading(false);
                        Toast.makeText(OrderDetailsActivity.this, "Failed to load order", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    if (document != null && document.exists()) {
                        displayOrderDetails(document);
                        loadOrderItems();
                        startCancelCountdown(document);
                    } else {
                        showLoading(false);
                        Toast.makeText(OrderDetailsActivity.this, "Order not found", Toast.LENGTH_SHORT).show();
                        finish();
                    }
                });
    }

    private void displayOrderDetails(DocumentSnapshot document) {
        try {
            String name = document.getString("name");
            String address = document.getString("address");
            String mobile = document.getString("mobile");
            String status = document.getString("status");
            String paymentMethod = document.getString("paymentMethod");
            String receiptNumber = document.getString("receiptNumber");
            Double subtotalValue = document.getDouble("subtotal");
            Double deliveryFeeValue = document.getDouble("deliveryFee");
            Double totalPrice = document.getDouble("totalPrice");
            Timestamp orderTimestamp = document.getTimestamp("orderTimestamp");

            binding.name.setText(name != null ? name : "N/A");
            binding.address.setText(address != null ? address : "N/A");
            binding.mobile.setText(mobile != null ? mobile : "N/A");

            binding.status.setText(status != null ? status.toUpperCase() : "PENDING");
            setStatusColor(binding.status, status);

            if (orderTimestamp != null) {
                Date date = orderTimestamp.toDate();
                SimpleDateFormat dateFormat = new SimpleDateFormat("MMMM dd, yyyy - h:mm a", Locale.getDefault());
                binding.date.setText(dateFormat.format(date));
                orderTimestampMillis = orderTimestamp.toDate().getTime();
            }

            binding.paymentMethod.setText(paymentMethod != null ? paymentMethod : "N/A");
            binding.receiptNumber.setText(receiptNumber != null ? receiptNumber : "N/A");

            calculateAndDisplayOrderSummary(subtotalValue, deliveryFeeValue, totalPrice);

            binding.getRoot().setTag(status);

        } catch (Exception e) {
            Log.e(TAG, "Error displaying order details", e);
        }
    }

    private void calculateAndDisplayOrderSummary(Double subtotalValue, Double deliveryFeeValue, Double totalPrice) {
        double subtotal = 0.0;
        double deliveryFee = 0.0;
        double total = 0.0;

        if (totalPrice != null && totalPrice > 0) {
            total = totalPrice;

            if (deliveryFeeValue != null && deliveryFeeValue > 0) {
                deliveryFee = deliveryFeeValue;
                subtotal = total - deliveryFee;
            } else {
                if (subtotalValue != null && subtotalValue > 0) {
                    subtotal = subtotalValue;
                    deliveryFee = total - subtotal;
                } else {
                    deliveryFee = 30.0;
                    subtotal = total - deliveryFee;
                }
            }
        } else {
            subtotal = subtotalValue != null ? subtotalValue : 0.0;
            deliveryFee = deliveryFeeValue != null ? deliveryFeeValue : 30.0;
            total = subtotal + deliveryFee;
        }

        binding.subtotal.setText(String.format("₱%.2f", subtotal));
        binding.deliveryFee.setText(String.format("₱%.2f", deliveryFee));
        binding.totalCost.setText(String.format("₱%.2f", total));

        Log.d(TAG, "Order Summary - Subtotal: " + subtotal +
                ", Delivery: " + deliveryFee +
                ", Total: " + total);
    }

    private void setStatusColor(TextView tvStatus, String status) {
        if (status == null) status = "pending";

        int backgroundColor;
        switch (status.toLowerCase()) {
            case "pending":
                backgroundColor = 0xFFFFC107;
                break;
            case "preparing":
            case "confirmed":
                backgroundColor = 0xFF2196F3;
                break;
            case "out for delivery":
                backgroundColor = 0xFFFF9800;
                break;
            case "delivered":
            case "completed":
                backgroundColor = 0xFF4CAF50;
                break;
            case "cancelled":
                backgroundColor = 0xFFF44336;
                break;
            default:
                backgroundColor = 0xFFFFC107;
        }

        tvStatus.setBackgroundColor(backgroundColor);
        tvStatus.setTextColor(0xFFFFFFFF);
        tvStatus.setPadding(24, 12, 24, 12);
    }

    private void loadOrderItems() {
        showLoading(true);
        binding.itemContainer.removeAllViews();

        db.collection("orders")
                .document(orderId)
                .collection("items")
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    if (querySnapshot.isEmpty()) {
                        showLoading(false);
                        return;
                    }

                    java.util.Set<String> displayedItemIds = new java.util.HashSet<>();

                    for (DocumentSnapshot itemDoc : querySnapshot.getDocuments()) {
                        String docId = itemDoc.getString("docId");
                        Double quantity = itemDoc.getDouble("quantity");

                        if (docId != null && quantity != null && !displayedItemIds.contains(docId)) {
                            displayedItemIds.add(docId);
                            loadMenuItem(docId, quantity);
                        }
                    }

                    showLoading(false);
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Error loading items", e);
                    showLoading(false);
                });
    }

    private void loadMenuItem(String menuItemId, Double quantity) {
        db.collection("shops")
                .get()
                .addOnSuccessListener(shopsSnapshot -> {
                    final boolean[] itemFound = {false};

                    for (DocumentSnapshot shop : shopsSnapshot.getDocuments()) {
                        if (itemFound[0]) break;

                        String shopId = shop.getId();

                        db.collection("shops")
                                .document(shopId)
                                .collection("menu")
                                .document(menuItemId)
                                .get()
                                .addOnSuccessListener(menuItem -> {
                                    if (menuItem.exists() && !itemFound[0]) {
                                        itemFound[0] = true;

                                        String itemName = menuItem.getString("name");
                                        Double price = menuItem.getDouble("price");
                                        String imageUrl = menuItem.getString("imageUrl");

                                        if (itemName != null && price != null) {
                                            displayMenuItem(itemName, price, imageUrl, quantity, menuItemId);
                                        }
                                    }
                                });
                    }
                });
    }

    private void displayMenuItem(String itemName, Double price, String imageUrl, Double quantity, String menuItemId) {
        if (binding.itemContainer == null) return;

        View orderView = LayoutInflater.from(this)
                .inflate(R.layout.item_orderitems, binding.itemContainer, false);

        ImageView imageItem = orderView.findViewById(R.id.img_item);
        TextView productName = orderView.findViewById(R.id.product_name);
        TextView productPrice = orderView.findViewById(R.id.product_price);
        TextView quantityText = orderView.findViewById(R.id.quantity);
        Button rateBtn = orderView.findViewById(R.id.rate_btn);

        if (imageUrl != null && !imageUrl.isEmpty()) {
            Glide.with(this)
                    .load(imageUrl)
                    .placeholder(R.drawable.image_placeholder)
                    .into(imageItem);
        }

        productName.setText(itemName);
        productPrice.setText(String.format("₱%.2f", price));
        quantityText.setText(String.format("x%.0f", quantity));

        Object statusTag = binding.getRoot().getTag();
        String currentStatus = statusTag != null ? statusTag.toString() : "pending";

        if (currentStatus.equalsIgnoreCase("cancelled")) {
            rateBtn.setText("Order Cancelled");
            rateBtn.setEnabled(false);
            rateBtn.setAlpha(0.5f);
            rateBtn.setBackgroundColor(getResources().getColor(android.R.color.darker_gray));
            Log.d(TAG, "Rating disabled for cancelled order");
        } else {
            checkIfAlreadyRated(orderId, menuItemId, rateBtn);

            rateBtn.setOnClickListener(v -> {
                db.collection("orders").document(orderId).get().addOnSuccessListener(doc -> {
                    String status = doc.getString("status");
                    if (status != null && status.equalsIgnoreCase("completed")) {
                        RatingDialog.showRatingDialog(OrderDetailsActivity.this, orderId, menuItemId, itemName,
                                (oId, mId, name, rating, feedback) -> submitRating(oId, mId, name, rating, feedback));
                    } else if (status != null && status.equalsIgnoreCase("cancelled")) {
                        Toast.makeText(OrderDetailsActivity.this, "Cannot rate items in cancelled orders", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(OrderDetailsActivity.this, "Order must be completed to rate", Toast.LENGTH_SHORT).show();
                    }
                });
            });
        }

        binding.itemContainer.addView(orderView);
    }

    private void checkIfAlreadyRated(String orderId, String menuItemId, Button rateBtn) {
        db.collection("reviews")
                .whereEqualTo("orderId", orderId)
                .whereEqualTo("menuItemId", menuItemId)
                .whereEqualTo("userId", userId)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    if (!querySnapshot.isEmpty()) {
                        rateBtn.setText("★ Already Rated");
                        rateBtn.setEnabled(false);
                        rateBtn.setAlpha(0.5f);
                    } else {
                        rateBtn.setText("Rate Item");
                        rateBtn.setEnabled(true);
                        rateBtn.setAlpha(1f);
                    }
                })
                .addOnFailureListener(e -> Log.e(TAG, "Error checking rating", e));
    }

    private void submitRating(String orderId, String menuItemId, String itemName, float rating, String feedback) {
        try {
            String userName = binding.name.getText().toString();

            if (userName == null || userName.isEmpty()) {
                userName = "Anonymous";
            }

            Review review = new Review();
            review.setOrderId(orderId);
            review.setMenuItemId(menuItemId);
            review.setItemName(itemName);
            review.setUserId(userId);
            review.setUserName(userName);
            review.setRating(rating);
            review.setFeedback(feedback);
            review.setCreatedAt(Timestamp.now());

            Log.d(TAG, "Submitting review for: " + itemName + " Rating: " + rating + " Feedback: " + feedback);

            db.collection("reviews").add(review)
                    .addOnSuccessListener(documentReference -> {
                        Toast.makeText(OrderDetailsActivity.this, "Rating submitted successfully", Toast.LENGTH_SHORT).show();
                        Log.d(TAG, "Review added with ID: " + documentReference.getId());

                        // Navigate after successful submission
                        new Handler(Looper.getMainLooper()).postDelayed(() -> {
                            navigateToAllReviews(menuItemId, itemName);
                        }, 1000);
                    })
                    .addOnFailureListener(e -> {
                        Toast.makeText(OrderDetailsActivity.this, "Failed to submit rating: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                        Log.e(TAG, "Error submitting review: " + e.getMessage(), e);
                    });
        } catch (Exception e) {
            Log.e(TAG, "Exception in submitRating: " + e.getMessage(), e);
            Toast.makeText(OrderDetailsActivity.this, "Error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void navigateToAllReviews(String menuItemId, String itemName) {
        try {
            Intent intent = new Intent(OrderDetailsActivity.this, AllReviewsActivity.class);
            intent.putExtra("menuItemId", menuItemId);
            intent.putExtra("productName", itemName);
            intent.putExtra("imageUrl", "");
            startActivity(intent);
            Log.d(TAG, "Navigating to AllReviewsActivity for: " + itemName);
        } catch (Exception e) {
            Log.e(TAG, "Error navigating to AllReviewsActivity: " + e.getMessage(), e);
            Toast.makeText(OrderDetailsActivity.this, "Navigation error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void showContactSupportDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Contact Support")
                .setMessage("Need help with your order? You can:\n\n1. Call support at " + SUPPORT_PHONE_NUMBER + "\n2. Send an email to support@coffeecompanion.com")
                .setPositiveButton("Call Support", (dialog, which) -> {
                    Intent intent = new Intent(Intent.ACTION_DIAL);
                    intent.setData(Uri.parse("tel:" + SUPPORT_PHONE_NUMBER));
                    startActivity(intent);
                })
                .setNeutralButton("Copy Phone", (dialog, which) -> {
                    android.content.ClipboardManager clipboard = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    android.content.ClipData clip = android.content.ClipData.newPlainText("Support Phone", SUPPORT_PHONE_NUMBER);
                    clipboard.setPrimaryClip(clip);
                    Toast.makeText(OrderDetailsActivity.this, "Phone number copied to clipboard", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void startCancelCountdown(DocumentSnapshot document) {
        String status = document.getString("status");

        if (status == null || !status.equalsIgnoreCase("pending")) {
            binding.cancelOrderBtn.setVisibility(View.GONE);
            if (countdownHandler != null && countdownRunnable != null) {
                countdownHandler.removeCallbacks(countdownRunnable);
            }
            return;
        }

        Timestamp orderTimestamp = document.getTimestamp("orderTimestamp");
        if (orderTimestamp != null) {
            orderTimestampMillis = orderTimestamp.toDate().getTime();
        }

        if (countdownHandler == null) {
            countdownHandler = new Handler(Looper.getMainLooper());
        }

        binding.cancelOrderBtn.setOnClickListener(v -> showCancelConfirmation());

        updateCancelButtonState();
    }

    private void updateCancelButtonState() {
        long currentTime = System.currentTimeMillis();
        long elapsedTime = currentTime - orderTimestampMillis;
        long remainingTime = CANCEL_WINDOW - elapsedTime;

        if (remainingTime > 0) {
            long secondsRemaining = remainingTime / 1000;
            binding.cancelOrderBtn.setText(String.format("Cancel Order (%d:%02d)", secondsRemaining / 60, secondsRemaining % 60));
            binding.cancelOrderBtn.setEnabled(true);
            binding.cancelOrderBtn.setVisibility(View.VISIBLE);

            Log.d(TAG, "Cancel button visible - " + secondsRemaining + " seconds remaining");

            if (countdownRunnable != null) {
                countdownHandler.removeCallbacks(countdownRunnable);
            }
            countdownRunnable = () -> updateCancelButtonState();
            countdownHandler.postDelayed(countdownRunnable, 1000);
        } else {
            binding.cancelOrderBtn.setVisibility(View.GONE);
            Log.d(TAG, "Cancel button hidden - time expired");
            if (countdownHandler != null && countdownRunnable != null) {
                countdownHandler.removeCallbacks(countdownRunnable);
            }
        }
    }

    private void showCancelConfirmation() {
        new AlertDialog.Builder(this)
                .setTitle("Cancel Order")
                .setMessage("Are you sure you want to cancel this order?")
                .setPositiveButton("Yes, Cancel", (dialog, which) -> cancelOrder())
                .setNegativeButton("No, Keep Order", null)
                .show();
    }

    private void cancelOrder() {
        db.collection("orders")
                .document(orderId)
                .update("status", "cancelled")
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(OrderDetailsActivity.this, "Order cancelled successfully", Toast.LENGTH_SHORT).show();
                    Log.d(TAG, "Order cancelled: " + orderId);

                    binding.cancelOrderBtn.setVisibility(View.GONE);

                    if (countdownHandler != null && countdownRunnable != null) {
                        countdownHandler.removeCallbacks(countdownRunnable);
                    }

                    loadOrderDetails();
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(OrderDetailsActivity.this, "Failed to cancel order: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    Log.e(TAG, "Error cancelling order", e);
                });
    }

    private void showLoading(boolean show) {
        // Implement loading indicator if you have one in your layout
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (statusListener != null) {
            statusListener.remove();
        }
        if (countdownHandler != null && countdownRunnable != null) {
            countdownHandler.removeCallbacks(countdownRunnable);
        }
    }
}