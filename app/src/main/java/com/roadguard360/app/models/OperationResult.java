package com.roadguard360.app.models;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Small result wrapper shared by the local repositories.
 *
 * <p>{@code errorMessage} is for developers and logs only. Screens should map
 * outcomes to their own short user-facing strings.</p>
 */
public final class OperationResult<T> {

    public enum Outcome {
        SUCCESS,
        DUPLICATE,
        FAILURE
    }

    private final Outcome outcome;
    private final T value;
    private final String errorMessage;

    private OperationResult(Outcome outcome, T value, String errorMessage) {
        this.outcome = outcome;
        this.value = value;
        this.errorMessage = errorMessage;
    }

    public static <T> OperationResult<T> success(T value) {
        return new OperationResult<>(Outcome.SUCCESS, value, null);
    }

    /** The record already existed, so no second row was written. */
    public static <T> OperationResult<T> duplicate(T value) {
        return new OperationResult<>(Outcome.DUPLICATE, value, null);
    }

    public static <T> OperationResult<T> failure(String errorMessage) {
        return new OperationResult<>(Outcome.FAILURE, null, errorMessage);
    }

    @NonNull
    public Outcome outcome() {
        return outcome;
    }

    public boolean isSuccess() {
        return outcome == Outcome.SUCCESS;
    }

    @Nullable
    public T value() {
        return value;
    }

    @Nullable
    public String errorMessage() {
        return errorMessage;
    }
}
