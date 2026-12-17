package com.roadguard360.app.data;

import com.roadguard360.app.models.OperationResult;

public interface RepositoryCallback<T> {
    void onResult(OperationResult<T> result);
}
