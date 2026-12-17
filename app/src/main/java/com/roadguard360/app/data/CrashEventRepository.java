package com.roadguard360.app.data;

import android.os.Handler;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import com.roadguard360.app.database.AppDatabase;
import com.roadguard360.app.database.dao.CrashEventDao;
import com.roadguard360.app.database.entity.CrashEvent;
import com.roadguard360.app.models.OperationResult;
import java.util.List;
import java.util.concurrent.Executor;

public final class CrashEventRepository extends LocalRepository {
    private final CrashEventDao dao;
    public CrashEventRepository(AppDatabase db, Executor ex, Handler h) { super(ex, h); dao = db.crashEventDao(); }
    public LiveData<List<CrashEvent>> observeRecent() { return dao.observeRecent(); }
    public void insert(CrashEvent event, @Nullable RepositoryCallback<Long> cb) {
        runOperation(() -> OperationResult.success(dao.insert(event)), cb);
    }
    public void update(CrashEvent event, @Nullable RepositoryCallback<Integer> cb) {
        runOperation(() -> OperationResult.success(dao.update(event)), cb);
    }
}
