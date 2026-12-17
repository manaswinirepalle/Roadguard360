package com.roadguard360.app.ui.reports;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.snackbar.Snackbar;
import com.roadguard360.app.R;
import com.roadguard360.app.RoadGuardApplication;
import com.roadguard360.app.adapters.PendingReportAdapter;
import com.roadguard360.app.data.ReportRepository;
import com.roadguard360.app.databinding.FragmentReportsBinding;
import com.roadguard360.app.models.HazardCategory;
import com.roadguard360.app.models.OperationResult;

/**
 * Saves road-hazard reports to the on-device database. Reports stay local and
 * are never uploaded or described as delivered by this screen.
 */
public final class ReportsFragment extends Fragment {

    private FragmentReportsBinding binding;
    private ReportRepository reportRepository;
    private PendingReportAdapter adapter;
    private boolean saving;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        binding = FragmentReportsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        RoadGuardApplication application =
                (RoadGuardApplication) requireContext().getApplicationContext();
        reportRepository = application.reportRepository();

        adapter = new PendingReportAdapter();
        binding.reportsList.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.reportsList.setAdapter(adapter);
        binding.reportsList.setItemAnimator(null);

        binding.saveReportButton.setOnClickListener(button -> saveReport());
        observeReports();
    }

    private void observeReports() {
        reportRepository.observeReports().observe(getViewLifecycleOwner(), reports -> {
            if (binding == null) {
                return;
            }
            adapter.submitList(reports == null ? java.util.Collections.emptyList() : reports);
            boolean empty = reports == null || reports.isEmpty();
            binding.reportsEmptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
            binding.reportsList.setVisibility(empty ? View.GONE : View.VISIBLE);
        });
    }

    private void saveReport() {
        if (saving || binding == null) {
            return;
        }
        String description = valueOf(binding.descriptionInput.getText());
        if (description.trim().isEmpty()) {
            binding.descriptionLayout.setError(getString(R.string.report_description_hint));
            return;
        }
        binding.descriptionLayout.setError(null);

        saving = true;
        binding.saveReportButton.setEnabled(false);

        HazardCategory category = selectedCategory();
        reportRepository.saveReport(
                category,
                description,
                null,
                null,
                null,
                result -> {
                    if (binding == null) {
                        return;
                    }
                    saving = false;
                    binding.saveReportButton.setEnabled(true);
                    handleSaveResult(result);
                });
    }

    private void handleSaveResult(OperationResult<Long> result) {
        if (result == null) {
            showMessage(R.string.report_save_error);
            return;
        }
        if (result.outcome() == OperationResult.Outcome.SUCCESS) {
            binding.descriptionInput.setText("");
            binding.descriptionLayout.setError(null);
            showMessage(R.string.report_saved_message);
            return;
        }
        if (result.outcome() == OperationResult.Outcome.DUPLICATE) {
            showMessage(R.string.report_duplicate_message);
            return;
        }
        showMessage(R.string.report_save_error);
    }

    private HazardCategory selectedCategory() {
        int checkedId = binding.categoryGroup.getCheckedChipId();
        if (checkedId == R.id.category_damaged_road) {
            return HazardCategory.DAMAGED_ROAD;
        }
        if (checkedId == R.id.category_dangerous_turn) {
            return HazardCategory.DANGEROUS_TURN;
        }
        if (checkedId == R.id.category_poor_lighting) {
            return HazardCategory.POOR_LIGHTING;
        }
        if (checkedId == R.id.category_obstacle) {
            return HazardCategory.OBSTACLE;
        }
        if (checkedId == R.id.category_other) {
            return HazardCategory.OTHER;
        }
        return HazardCategory.POTHOLE;
    }

    private void showMessage(int messageRes) {
        if (binding == null) {
            return;
        }
        Snackbar snackbar = Snackbar.make(binding.getRoot(), messageRes, Snackbar.LENGTH_SHORT);
        View anchor = requireActivity().findViewById(R.id.bottom_navigation);
        if (anchor != null) {
            snackbar.setAnchorView(anchor);
        }
        snackbar.show();
    }

    private static String valueOf(@Nullable CharSequence value) {
        return value == null ? "" : value.toString();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
