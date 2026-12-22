package com.paddy.ropeescape.leaderboard;

import java.io.IOException;

/** Only non-sensitive failure categories cross the network boundary. */
final class ApiFailure extends IOException {
    enum Reason { TEMPORARY, INVALID_RESPONSE, REJECTED, UNKNOWN_PLAYER, USERNAME_TAKEN, RECOVERY_REQUIRED, REDIRECT }

    final Reason reason;

    ApiFailure(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    boolean retryable() {
        return reason == Reason.TEMPORARY || reason == Reason.INVALID_RESPONSE
                || reason == Reason.UNKNOWN_PLAYER;
    }

    static ApiFailure invalid() {
        return new ApiFailure(Reason.INVALID_RESPONSE);
    }
}
