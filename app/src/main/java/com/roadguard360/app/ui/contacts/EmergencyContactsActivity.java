package com.roadguard360.app.ui.contacts;

import android.content.DialogInterface;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.roadguard360.app.R;
import com.roadguard360.app.RoadGuardApplication;
import com.roadguard360.app.data.EmergencyContactRepository;
import com.roadguard360.app.database.entity.EmergencyContact;
import com.roadguard360.app.databinding.ActivityEmergencyContactsBinding;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class EmergencyContactsActivity extends AppCompatActivity {

    private ActivityEmergencyContactsBinding binding;
    private EmergencyContactRepository repository;
    private List<EmergencyContact> contacts = Collections.emptyList();

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityEmergencyContactsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setSupportActionBar(binding.contactsToolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        binding.contactsToolbar.setNavigationOnClickListener(view -> finish());

        RoadGuardApplication app = (RoadGuardApplication) getApplicationContext();
        repository = app.emergencyContactRepository();
        repository.observeAll().observe(this, this::renderContacts);
        binding.addContactButton.setOnClickListener(view -> showContactEditor(null));
    }

    private void renderContacts(@Nullable List<EmergencyContact> latest) {
        contacts = latest == null ? Collections.emptyList() : new ArrayList<>(latest);
        binding.contactList.removeAllViews();
        boolean isEmpty = contacts.isEmpty();
        binding.contactEmptyState.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        binding.contactCount.setText(getString(
                R.string.emergency_contacts_summary, contacts.size()));

        for (EmergencyContact contact : contacts) {
            if (contact == null) continue;
            binding.contactList.addView(createContactCard(contact));
        }
    }

    @NonNull
    private View createContactCard(@NonNull EmergencyContact contact) {
        MaterialCardView card = new MaterialCardView(this);
        card.setRadius(dp(14));
        card.setCardElevation(dp(1));
        card.setCardBackgroundColor(ContextCompat.getColor(this, R.color.surface_card));
        card.setStrokeWidth(dp(1));
        card.setStrokeColor(ContextCompat.getColor(this, R.color.line));
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardParams.bottomMargin = dp(12);
        card.setLayoutParams(cardParams);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(14), dp(16), dp(12));

        TextView name = new TextView(this);
        name.setText(contact.name);
        name.setTextColor(ContextCompat.getColor(this, R.color.ink));
        name.setTextSize(17);
        name.setTypeface(name.getTypeface(), android.graphics.Typeface.BOLD);
        content.addView(name);

        String details = contact.phoneNumber;
        if (!contact.relationship.trim().isEmpty()) {
            details += " · " + contact.relationship;
        }
        TextView phone = new TextView(this);
        phone.setText(details);
        phone.setTextColor(ContextCompat.getColor(this, R.color.ink_secondary));
        phone.setTextSize(14);
        LinearLayout.LayoutParams phoneParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        phoneParams.topMargin = dp(4);
        content.addView(phone, phoneParams);

        if (contact.isPrimary) {
            TextView primaryLabel = new TextView(this);
            primaryLabel.setText(R.string.emergency_contact_primary_label);
            primaryLabel.setTextColor(ContextCompat.getColor(this, R.color.safety_green_dark));
            primaryLabel.setTextSize(12);
            primaryLabel.setTypeface(primaryLabel.getTypeface(), android.graphics.Typeface.BOLD);
            LinearLayout.LayoutParams primaryParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            primaryParams.topMargin = dp(6);
            content.addView(primaryLabel, primaryParams);
        }

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actionsParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        actionsParams.topMargin = dp(8);
        content.addView(actions, actionsParams);

        if (!contact.isPrimary) {
            actions.addView(actionButton(
                    R.string.emergency_contact_set_primary,
                    view -> setPrimary(contact)));
        }
        actions.addView(actionButton(R.string.emergency_contact_edit,
                view -> showContactEditor(contact)));
        actions.addView(actionButton(R.string.emergency_contact_delete,
                view -> confirmDelete(contact)));

        card.addView(content);
        return card;
    }

    @NonNull
    private MaterialButton actionButton(int labelRes, @NonNull View.OnClickListener listener) {
        MaterialButton button = new MaterialButton(this);
        button.setText(labelRes);
        button.setTextSize(12);
        button.setAllCaps(false);
        button.setOnClickListener(listener);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, dp(40), 1f);
        params.setMarginEnd(dp(5));
        button.setLayoutParams(params);
        return button;
    }

    private void setPrimary(@NonNull EmergencyContact contact) {
        repository.save(contact.id, contact.name, contact.phoneNumber, contact.relationship,
                true, result -> {
                    if (result != null && result.isSuccess()) {
                        Toast.makeText(this, R.string.emergency_contact_primary_label,
                                Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, R.string.emergency_contact_save_error,
                                Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void confirmDelete(@NonNull EmergencyContact contact) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.emergency_contact_delete)
                .setMessage(getString(R.string.emergency_contact_delete_prompt, contact.name))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.emergency_contact_delete, (dialog, which) ->
                        repository.delete(contact.id, result -> {
                            if (result != null && result.isSuccess()
                                    && result.value() != null && result.value() > 0) {
                                Toast.makeText(this, R.string.emergency_contact_deleted,
                                        Toast.LENGTH_SHORT).show();
                            } else {
                                Toast.makeText(this, R.string.emergency_contact_delete_error,
                                        Toast.LENGTH_LONG).show();
                            }
                        }))
                .show();
    }

    private void showContactEditor(@Nullable EmergencyContact existing) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(22), dp(8), dp(22), 0);

        EditText name = createInput(R.string.emergency_contact_name_hint,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText phone = createInput(R.string.emergency_contact_phone_hint,
                InputType.TYPE_CLASS_PHONE);
        EditText relationship = createInput(R.string.emergency_contact_relationship_hint,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        MaterialCheckBox primary = new MaterialCheckBox(this);
        primary.setText(R.string.emergency_contact_set_primary);

        if (existing != null) {
            name.setText(existing.name);
            phone.setText(existing.phoneNumber);
            relationship.setText(existing.relationship);
            primary.setChecked(existing.isPrimary);
        } else {
            primary.setChecked(contacts.isEmpty());
        }

        TextView error = new TextView(this);
        error.setTextColor(ContextCompat.getColor(this, R.color.emergency_red_dark));
        error.setTextSize(13);

        form.addView(name);
        form.addView(phone);
        form.addView(relationship);
        form.addView(primary);
        form.addView(error);

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(existing == null
                        ? R.string.emergency_contact_add
                        : R.string.emergency_contact_edit)
                .setView(form)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.emergency_contact_save, null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(DialogInterface.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String contactName = name.getText().toString().trim();
                    String contactPhone = phone.getText().toString().trim();
                    if (contactName.isEmpty()) {
                        name.setError(getString(R.string.emergency_contact_invalid_name));
                        return;
                    }
                    name.setError(null);
                    if (!EmergencyContactRepository.isValidPhone(contactPhone)) {
                        phone.setError(getString(R.string.emergency_contact_invalid_phone));
                        return;
                    }
                    phone.setError(null);

                    Long id = existing == null ? null : existing.id;
                    repository.save(id, contactName, contactPhone,
                            relationship.getText().toString(), primary.isChecked(), result -> {
                                if (result == null || !result.isSuccess()) {
                                    error.setText(result != null
                                            && "Duplicate".equals(result.errorMessage())
                                            ? R.string.emergency_contact_duplicate_error
                                            : R.string.emergency_contact_save_error);
                                    return;
                                }
                                dialog.dismiss();
                                Toast.makeText(this, existing == null
                                                ? R.string.emergency_contact_saved
                                                : R.string.emergency_contact_updated,
                                        Toast.LENGTH_SHORT).show();
                            });
                }));
        dialog.show();
    }

    @NonNull
    private EditText createInput(int hintRes, int inputType) {
        EditText input = new EditText(this);
        input.setHint(hintRes);
        input.setInputType(inputType);
        input.setSingleLine(true);
        input.setPadding(0, dp(10), 0, dp(10));
        return input;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
