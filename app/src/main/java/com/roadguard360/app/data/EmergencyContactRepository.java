package com.roadguard360.app.data;

import android.os.Handler;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import com.roadguard360.app.database.AppDatabase;
import com.roadguard360.app.database.dao.EmergencyContactDao;
import com.roadguard360.app.database.entity.EmergencyContact;
import com.roadguard360.app.models.OperationResult;
import java.util.List;
import java.util.concurrent.Executor;

public final class EmergencyContactRepository extends LocalRepository {
    private final EmergencyContactDao dao;
    public EmergencyContactRepository(AppDatabase db, Executor ex, Handler h) { super(ex, h); dao = db.emergencyContactDao(); }

    public LiveData<List<EmergencyContact>> observeAll() { return dao.observeAll(); }

    public static String normalizePhone(String raw) {
        if (raw == null) return "";
        String t = raw.trim().replace(" ", "").replace("-", "");
        // keep leading + and digits
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if ((c == '+' && i == 0) || Character.isDigit(c)) sb.append(c);
        }
        return sb.toString();
    }

    public static boolean isValidPhone(String raw) {
        String p = normalizePhone(raw);
        int digits = 0;
        for (int i = 0; i < p.length(); i++) if (Character.isDigit(p.charAt(i))) digits++;
        return digits >= 7 && digits <= 15;
    }

    public void save(@Nullable Long id, @NonNull String name, @NonNull String phone, @NonNull String relationship, boolean primary,
                     @Nullable RepositoryCallback<Long> cb) {
        String cleanName = name == null ? "" : name.trim();
        String cleanPhone = normalizePhone(phone);
        String cleanRel = relationship == null ? "" : relationship.trim();
        if (cleanName.isEmpty()) { complete(cb, OperationResult.<Long>failure("Name required")); return; }
        if (!isValidPhone(cleanPhone)) { complete(cb, OperationResult.<Long>failure("Invalid phone")); return; }
        runOperation(() -> {
            // Check duplicates before changing any primary flag so a rejected save
            // cannot leave the contact list without a primary contact.
            EmergencyContact duplicate = dao.getByPhoneNow(cleanPhone);
            if (duplicate != null && (id == null || id <= 0 || duplicate.id != id)) {
                return OperationResult.<Long>failure("Duplicate");
            }
            if (id == null || id <= 0) {
                boolean makePrimary = primary || dao.getPrimaryNow() == null;
                EmergencyContact c = EmergencyContact.create(
                        cleanName, cleanPhone, cleanRel, false, System.currentTimeMillis());
                long row = dao.insert(c);
                if (row == -1) return OperationResult.<Long>failure("Duplicate");
                if (makePrimary) dao.setPrimaryById(row);
                return OperationResult.success(row);
            }

            EmergencyContact existing = dao.getById(id);
            if (existing == null) return OperationResult.<Long>failure("Not found");
            boolean wasPrimary = existing.isPrimary;
            EmergencyContact nextPrimary = null;
            if (wasPrimary && !primary) {
                for (EmergencyContact contact : dao.getAllNow()) {
                    if (contact.id != id) {
                        nextPrimary = contact;
                        break;
                    }
                }
            }

            long primaryId;
            if (primary || (wasPrimary && nextPrimary == null)) {
                primaryId = id;
            } else if (nextPrimary != null) {
                primaryId = nextPrimary.id;
            } else {
                EmergencyContact currentPrimary = dao.getPrimaryNow();
                primaryId = currentPrimary == null ? id : currentPrimary.id;
            }
            if (dao.updateContactAndPrimary(
                    id, cleanName, cleanPhone, cleanRel, primaryId) <= 0) {
                return OperationResult.<Long>failure("Could not update contact");
            }
            return OperationResult.success(id);
        }, cb);
    }

    public void delete(long id, @Nullable RepositoryCallback<Integer> cb) {
        runOperation(() -> {
            if (dao.getById(id) == null) {
                return OperationResult.<Integer>failure("Not found");
            }
            int deleted = dao.deleteById(id);
            if (deleted > 0 && dao.getPrimaryNow() == null) {
                List<EmergencyContact> remaining = dao.getAllNow();
                if (!remaining.isEmpty()) {
                    dao.setPrimaryById(remaining.get(0).id);
                }
            }
            return OperationResult.success(deleted);
        }, cb);
    }

    private static <T> void complete(@Nullable RepositoryCallback<T> cb, OperationResult<T> r) {
        if (cb != null) cb.onResult(r);
    }
}
