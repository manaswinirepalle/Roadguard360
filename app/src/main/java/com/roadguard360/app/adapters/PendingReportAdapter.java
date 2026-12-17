package com.roadguard360.app.adapters;

import android.content.Context;
import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.roadguard360.app.R;
import com.roadguard360.app.database.entity.PendingReport;
import com.roadguard360.app.databinding.ItemPendingReportBinding;
import com.roadguard360.app.models.HazardCategory;
import com.roadguard360.app.models.ReportSyncStatus;

import java.util.ArrayList;
import java.util.List;

public final class PendingReportAdapter
        extends RecyclerView.Adapter<PendingReportAdapter.ReportViewHolder> {

    private final List<PendingReport> reports = new ArrayList<>();

    public void submitList(List<PendingReport> newReports) {
        reports.clear();
        if (newReports != null) {
            reports.addAll(newReports);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ReportViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemPendingReportBinding binding = ItemPendingReportBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new ReportViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ReportViewHolder holder, int position) {
        holder.bind(reports.get(position));
    }

    @Override
    public int getItemCount() {
        return reports.size();
    }

    static final class ReportViewHolder extends RecyclerView.ViewHolder {
        private final ItemPendingReportBinding binding;

        ReportViewHolder(ItemPendingReportBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(PendingReport report) {
            Context context = binding.getRoot().getContext();
            HazardCategory category = HazardCategory.fromStored(report.reportType);
            ReportSyncStatus status = ReportSyncStatus.fromStored(report.syncStatus);

            binding.reportCategory.setText(category.labelRes());
            binding.reportDescription.setText(report.description);
            binding.reportStatus.setText(status.labelRes());

            CharSequence relativeTime = DateUtils.getRelativeTimeSpanString(
                    report.createdAt,
                    System.currentTimeMillis(),
                    DateUtils.MINUTE_IN_MILLIS,
                    DateUtils.FORMAT_ABBREV_RELATIVE);
            binding.reportTime.setText(context.getString(R.string.report_saved_time, relativeTime));

            if (report.latitude != null && report.longitude != null) {
                binding.reportLocation.setText(R.string.report_location_added);
            } else {
                binding.reportLocation.setText(R.string.report_location_unknown);
            }
        }
    }
}
