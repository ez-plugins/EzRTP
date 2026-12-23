package com.skyblockexp.ezrtp.teleport.filter;

import com.skyblockexp.ezrtp.unsafe.UnsafeLocationCause;

/**
 * Result of running a {@link SearchFilter}.
 */
public record SearchFilterResult(
        boolean passed, RejectionReason rejectionReason, UnsafeLocationCause unsafeCause) {

    public static SearchFilterResult pass() {
        return new SearchFilterResult(true, RejectionReason.NONE, null);
    }

    public static SearchFilterResult rejected(RejectionReason reason) {
        return new SearchFilterResult(false, reason != null ? reason : RejectionReason.NONE, null);
    }

    /** A safety rejection that keeps its cause, so it does not have to be checked again. */
    public static SearchFilterResult unsafe(UnsafeLocationCause cause) {
        return new SearchFilterResult(false, RejectionReason.UNSAFE_OR_NULL_CANDIDATE, cause);
    }

    public enum RejectionReason {
        NONE,
        UNSAFE_OR_NULL_CANDIDATE,
        BIOME_FILTERED,
        PROTECTED_CLAIM
    }
}
