package com.roadguard360.app.ui.map;

import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;

import com.roadguard360.app.R;
import com.roadguard360.app.ui.common.BasePlaceholderFragment;

public final class MapFragment extends BasePlaceholderFragment {

    @Override
    @DrawableRes
    protected int iconRes() {
        return R.drawable.ic_map;
    }

    @Override
    @StringRes
    protected int titleRes() {
        return R.string.nav_map;
    }

    @Override
    @StringRes
    protected int messageRes() {
        return R.string.placeholder_map_message;
    }
}
