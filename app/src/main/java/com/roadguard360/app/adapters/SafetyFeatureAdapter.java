package com.roadguard360.app.adapters;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.roadguard360.app.R;
import com.roadguard360.app.databinding.ItemSafetyFeatureBinding;
import com.roadguard360.app.models.SafetyFeature;

import java.util.Arrays;
import java.util.List;

public final class SafetyFeatureAdapter
        extends RecyclerView.Adapter<SafetyFeatureAdapter.FeatureViewHolder> {

    public interface OnFeatureClickListener {
        void onFeatureClick(SafetyFeature feature);
    }

    private final List<SafetyFeature> features = Arrays.asList(SafetyFeature.values());
    private final OnFeatureClickListener clickListener;
    private boolean ridingUnlocked;

    public SafetyFeatureAdapter(OnFeatureClickListener clickListener, boolean ridingUnlocked) {
        this.clickListener = clickListener;
        this.ridingUnlocked = ridingUnlocked;
    }

    public void setRidingUnlocked(boolean ridingUnlocked) {
        if (this.ridingUnlocked != ridingUnlocked) {
            this.ridingUnlocked = ridingUnlocked;
            notifyItemRangeChanged(0, features.size());
        }
    }

    @NonNull
    @Override
    public FeatureViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemSafetyFeatureBinding binding = ItemSafetyFeatureBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new FeatureViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull FeatureViewHolder holder, int position) {
        holder.bind(features.get(position), ridingUnlocked);
    }

    @Override
    public int getItemCount() {
        return features.size();
    }

    final class FeatureViewHolder extends RecyclerView.ViewHolder {

        private final ItemSafetyFeatureBinding binding;

        FeatureViewHolder(ItemSafetyFeatureBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(SafetyFeature feature, boolean unlocked) {
            Context context = binding.getRoot().getContext();
            boolean locked = feature.requiresRidingSession() && !unlocked;

            binding.featureLabel.setText(feature.labelRes());
            binding.featureHint.setText(locked
                    ? R.string.feature_locked_hint
                    : feature.hintRes());
            binding.featureIcon.setImageResource(feature.iconRes());
            binding.featureIcon.setImageTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(context, feature.accentColorRes())));
            binding.featureIconBadge.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(context, feature.badgeColorRes())));
            binding.featureCard.setAlpha(locked ? 0.55f : 1f);

            String accessibleLabel = context.getString(feature.labelRes())
                    + ". " + context.getString(locked
                    ? R.string.feature_locked_hint
                    : feature.hintRes());
            if (feature != SafetyFeature.SPEED_ALERT
                    && feature != SafetyFeature.ROAD_ALERTS
                    && feature != SafetyFeature.PEOPLE_ALERT
                    && feature != SafetyFeature.HELMET_SAFETY
                    && feature != SafetyFeature.EMERGENCY_RELAY
                    && feature != SafetyFeature.MY_SAFETY) {
                accessibleLabel += ". " + context.getString(R.string.feature_placeholder_note);
            }
            binding.featureCard.setContentDescription(accessibleLabel);
            binding.featureCard.setOnClickListener(view -> {
                if (clickListener != null) {
                    clickListener.onFeatureClick(feature);
                }
            });
        }
    }
}
