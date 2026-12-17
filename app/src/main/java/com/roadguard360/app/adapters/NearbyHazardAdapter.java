package com.roadguard360.app.adapters;

import android.content.Context;
import android.content.res.ColorStateList;
import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.roadguard360.app.R;
import com.roadguard360.app.databinding.ItemNearbyHazardBinding;
import com.roadguard360.app.models.HazardCategory;
import com.roadguard360.app.models.NearbyHazard;
import com.roadguard360.app.models.VerificationStatus;

import java.util.ArrayList;
import java.util.List;

public final class NearbyHazardAdapter
        extends RecyclerView.Adapter<NearbyHazardAdapter.HazardViewHolder> {

    private final List<NearbyHazard> items = new ArrayList<>();

    public void submitList(@NonNull List<NearbyHazard> hazards) {
        items.clear();
        items.addAll(hazards);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public HazardViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemNearbyHazardBinding binding = ItemNearbyHazardBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new HazardViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull HazardViewHolder holder, int position) {
        holder.bind(items.get(position));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static final class HazardViewHolder extends RecyclerView.ViewHolder {
        private final ItemNearbyHazardBinding binding;

        HazardViewHolder(ItemNearbyHazardBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(NearbyHazard item) {
            Context context = binding.getRoot().getContext();
            binding.hazardCategory.setText(item.category.labelRes());
            binding.hazardDescription.setText(item.hazard.description == null
                    ? "" : item.hazard.description.trim());
            binding.hazardDistance.setText(formatDistance(context, item.distanceM));
            binding.hazardUpdated.setText(formatUpdated(context, item.updatedAt));

            bindVerification(context, item.verification);
            bindIcon(context, item.category, item.verification);
        }

        private void bindVerification(Context context, VerificationStatus status) {
            int labelRes;
            int colorRes;
            switch (status) {
                case COMMUNITY_CONFIRMED:
                    labelRes = R.string.hazard_verification_community;
                    colorRes = R.color.safety_green_dark;
                    break;
                case DISPUTED:
                    labelRes = R.string.hazard_verification_disputed;
                    colorRes = R.color.warning_amber_dark;
                    break;
                case UNVERIFIED:
                default:
                    labelRes = R.string.hazard_verification_unverified;
                    colorRes = R.color.ink_secondary;
                    break;
            }
            binding.hazardVerification.setText(labelRes);
            binding.hazardVerification.setTextColor(ContextCompat.getColor(context, colorRes));
        }

        private void bindIcon(Context context, HazardCategory category, VerificationStatus status) {
            int iconRes;
            switch (category) {
                case POTHOLE:
                    iconRes = R.drawable.ic_report;
                    break;
                case DAMAGED_ROAD:
                    iconRes = R.drawable.ic_route;
                    break;
                case DANGEROUS_TURN:
                    iconRes = R.drawable.ic_warning;
                    break;
                case POOR_LIGHTING:
                    iconRes = R.drawable.ic_speedometer;
                    break;
                case OBSTACLE:
                    iconRes = R.drawable.ic_shield_check;
                    break;
                case OTHER:
                default:
                    iconRes = R.drawable.ic_location;
                    break;
            }
            int accent = status == VerificationStatus.COMMUNITY_CONFIRMED
                    ? R.color.warning_amber_dark
                    : R.color.emergency_red_dark;
            int badge = status == VerificationStatus.COMMUNITY_CONFIRMED
                    ? R.color.warning_amber_soft
                    : R.color.emergency_red_soft;
            binding.hazardIcon.setImageResource(iconRes);
            binding.hazardIcon.setImageTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(context, accent)));
            binding.hazardIconBadge.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(context, badge)));
        }

        private static String formatDistance(Context context, float distanceM) {
            if (distanceM >= 1000f) {
                return context.getString(R.string.road_alerts_distance_km, distanceM / 1000f);
            }
            return context.getString(R.string.road_alerts_distance_m, Math.round(distanceM));
        }

        private static String formatUpdated(Context context, long updatedAt) {
            if (updatedAt <= 0L) {
                return context.getString(R.string.road_alerts_updated_unknown);
            }
            CharSequence relative = DateUtils.getRelativeTimeSpanString(
                    updatedAt,
                    System.currentTimeMillis(),
                    DateUtils.MINUTE_IN_MILLIS,
                    DateUtils.FORMAT_ABBREV_RELATIVE);
            return context.getString(R.string.road_alerts_updated_value, relative.toString());
        }
    }
}
