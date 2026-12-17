package com.roadguard360.app.ui.profile;

import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.roadguard360.app.R;
import com.roadguard360.app.RoadGuardApplication;
import com.roadguard360.app.data.EmergencyContactRepository;
import com.roadguard360.app.database.entity.EmergencyContact;
import com.roadguard360.app.databinding.FragmentProfileBinding;
import com.roadguard360.app.database.entity.UserSafetyProfile;
import com.roadguard360.app.models.OperationResult;

import java.util.List;

public final class ProfileFragment extends Fragment {

    private FragmentProfileBinding binding;
    private boolean hasLoadedProfile;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentProfileBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        RoadGuardApplication app = (RoadGuardApplication) requireContext().getApplicationContext();
        app.safetyProfileRepository().observeProfile().observe(getViewLifecycleOwner(), this::renderProfile);
        binding.profileSaveButton.setOnClickListener(v -> saveProfile(app));

        app.emergencyContactRepository().observeAll().observe(getViewLifecycleOwner(), this::renderEmergencyContacts);
        binding.addEmergencyContactButton.setOnClickListener(v -> showContactDialog(app, null));
    }

    private void renderProfile(@Nullable UserSafetyProfile profile) {
        if (binding == null || profile == null || hasLoadedProfile) return;
        hasLoadedProfile = true;
        binding.profileNameInput.setText(profile.displayName);
        binding.profileContactInput.setText(profile.emergencyContact);
        binding.profilePreferencesInput.setText(profile.emergencyPreferences);
    }

    private void saveProfile(@NonNull RoadGuardApplication app) {
        if (binding == null) return;
        String name = value(binding.profileNameInput.getText());
        if (name.trim().isEmpty()) {
            binding.profileNameLayout.setError(getString(R.string.profile_name_required));
            return;
        }
        binding.profileNameLayout.setError(null);
        app.safetyProfileRepository().saveProfile(
                name,
                "en",
                value(binding.profileContactInput.getText()),
                value(binding.profilePreferencesInput.getText()),
                result -> {
                    if (binding == null) return;
                    int message = result != null
                            && result.outcome() == OperationResult.Outcome.SUCCESS
                            ? R.string.profile_saved
                            : R.string.profile_save_error;
                    Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_SHORT).show();
                });
    }

    private void renderEmergencyContacts(@Nullable List<EmergencyContact> contacts) {
        if (binding == null) return;
        binding.emergencyContactsContainer.removeAllViews();
        boolean empty = contacts == null || contacts.isEmpty();
        binding.emergencyContactsEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (empty) return;
        RoadGuardApplication app = (RoadGuardApplication) requireContext().getApplicationContext();
        for (EmergencyContact c : contacts) {
            if (c == null) continue;
            com.google.android.material.card.MaterialCardView card = new com.google.android.material.card.MaterialCardView(requireContext());
            LinearLayout inner = new LinearLayout(requireContext());
            inner.setOrientation(LinearLayout.VERTICAL);
            int pad = getResources().getDimensionPixelSize(R.dimen.spacing_l);
            inner.setPadding(pad, pad, pad, pad);
            TextView title = new TextView(requireContext());
            title.setText(c.isPrimary
                    ? getString(R.string.emergency_contact_name_primary, c.name, getString(R.string.emergency_contact_primary_label))
                    : c.name);
            title.setTextAppearance(R.style.TextAppearance_RoadGuard360_CardTitle);
            TextView body = new TextView(requireContext());
            String rel = c.relationship == null || c.relationship.trim().isEmpty() ? "" : c.relationship.trim();
            body.setText(rel.isEmpty()
                    ? c.phoneNumber
                    : getString(R.string.emergency_contact_body_relationship, c.phoneNumber, rel));
            body.setTextAppearance(R.style.TextAppearance_RoadGuard360_Body);
            LinearLayout actions = new LinearLayout(requireContext());
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.setPadding(0, getResources().getDimensionPixelSize(R.dimen.spacing_s), 0, 0);
            MaterialButton edit = new MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
            edit.setText(R.string.emergency_contact_edit);
            edit.setOnClickListener(v -> showContactDialog(app, c));
            MaterialButton delete = new MaterialButton(requireContext(), null, com.google.android.material.R.attr.borderlessButtonStyle);
            delete.setText(R.string.emergency_contact_delete);
            delete.setOnClickListener(v -> confirmDeleteContact(app, c));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(getResources().getDimensionPixelSize(R.dimen.spacing_s));
            actions.addView(edit, lp);
            actions.addView(delete);
            inner.addView(title);
            inner.addView(body);
            inner.addView(actions);
            card.addView(inner);
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cardLp.bottomMargin = getResources().getDimensionPixelSize(R.dimen.spacing_s);
            binding.emergencyContactsContainer.addView(card, cardLp);
        }
    }

    private void showContactDialog(@NonNull RoadGuardApplication app, @Nullable EmergencyContact existing) {
        LinearLayout container = new LinearLayout(requireContext());
        container.setOrientation(LinearLayout.VERTICAL);
        int margin = getResources().getDimensionPixelSize(R.dimen.spacing_l);
        container.setPadding(margin, margin / 2, margin, 0);

        TextInputEditText nameInput = new TextInputEditText(requireContext());
        nameInput.setHint(R.string.emergency_contact_name_hint);
        nameInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        if (existing != null) nameInput.setText(existing.name);
        container.addView(nameInput);

        TextInputEditText phoneInput = new TextInputEditText(requireContext());
        phoneInput.setHint(R.string.emergency_contact_phone_hint);
        phoneInput.setInputType(InputType.TYPE_CLASS_PHONE);
        if (existing != null) phoneInput.setText(existing.phoneNumber);
        container.addView(phoneInput);

        TextInputEditText relInput = new TextInputEditText(requireContext());
        relInput.setHint(R.string.emergency_contact_relationship_hint);
        relInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        if (existing != null) relInput.setText(existing.relationship);
        container.addView(relInput);

        final boolean[] primary = {existing != null && existing.isPrimary};
        final String[] options = {getString(R.string.emergency_contact_primary)};
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(existing == null ? R.string.emergency_contact_add : R.string.emergency_contact_edit)
                .setView(container)
                .setMultiChoiceItems(options, new boolean[]{primary[0]}, (d, which, isChecked) -> primary[0] = isChecked)
                .setPositiveButton(R.string.emergency_contact_save, (d, w) -> {
                    String name = value(nameInput.getText()).trim();
                    String phone = value(phoneInput.getText()).trim();
                    String rel = value(relInput.getText()).trim();
                    if (name.isEmpty()) { toast(R.string.emergency_contact_invalid_name); return; }
                    if (!EmergencyContactRepository.isValidPhone(phone)) { toast(R.string.emergency_contact_invalid_phone); return; }
                    app.emergencyContactRepository().save(existing == null ? null : existing.id, name, phone, rel, primary[0], result -> {
                        if (binding == null) return;
                        int msg = (result != null && result.outcome() == OperationResult.Outcome.SUCCESS)
                                ? R.string.emergency_contact_saved : R.string.emergency_contact_save_error;
                        Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_SHORT).show();
                    });
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void confirmDeleteContact(@NonNull RoadGuardApplication app, @NonNull EmergencyContact contact) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.emergency_contact_delete)
                .setMessage(contact.name + " (" + contact.phoneNumber + ")")
                .setPositiveButton(R.string.emergency_contact_delete, (d, w) -> {
                    app.emergencyContactRepository().delete(contact.id, result -> {
                        if (binding == null) return;
                        int msg = (result != null && result.outcome() == OperationResult.Outcome.SUCCESS)
                                ? R.string.emergency_contact_deleted : R.string.emergency_contact_delete_error;
                        Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_SHORT).show();
                    });
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void toast(int res) { if (getContext() != null) android.widget.Toast.makeText(getContext(), res, android.widget.Toast.LENGTH_SHORT).show(); }

    private static String value(@Nullable CharSequence value) { return value == null ? "" : value.toString(); }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }
}
