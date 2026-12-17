package com.roadguard360.app.ui.common;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.fragment.app.Fragment;

import com.roadguard360.app.databinding.FragmentPlaceholderBinding;

/**
 * Shared shell for modules that are visible in navigation but not implemented
 * yet. Each destination keeps its own concrete Fragment class so later modules
 * can replace one screen without touching the others.
 */
public abstract class BasePlaceholderFragment extends Fragment {

    @DrawableRes
    protected abstract int iconRes();

    @StringRes
    protected abstract int titleRes();

    @StringRes
    protected abstract int messageRes();

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState) {
        FragmentPlaceholderBinding binding =
                FragmentPlaceholderBinding.inflate(inflater, container, false);
        binding.placeholderIcon.setImageResource(iconRes());
        binding.placeholderTitle.setText(titleRes());
        binding.placeholderBody.setText(messageRes());
        return binding.getRoot();
    }
}
