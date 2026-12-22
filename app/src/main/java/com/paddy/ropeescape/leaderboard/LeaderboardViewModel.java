package com.paddy.ropeescape.leaderboard;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;

import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.Future;
import java.util.function.Consumer;

import com.paddy.ropeescape.R;

public final class LeaderboardViewModel extends AndroidViewModel {
    enum Status { LOADING, READY, OFFLINE, UNCONFIGURED, ERROR, PROFILE_ERROR, SAVE_ERROR }

    enum NameAvailability { AVAILABLE, TAKEN, OFFLINE, ERROR }

    static final class State {
        final PlayerProfile profile;
        final LeaderboardResponse rankings;
        final Status status;
        final Set<String> friends;

        State(PlayerProfile profile, LeaderboardResponse rankings, Status status, Set<String> friends) {
            this.friends = Collections.unmodifiableSet(new TreeSet<>(friends));
            this.profile = profile;
            this.rankings = rankings;
            this.status = status;
        }
    }

    private final LeaderboardRepository repository;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final MutableLiveData<State> state = new MutableLiveData<>(
            new State(null, null, Status.LOADING, Collections.emptySet()));

    // All mutable snapshots below are confined to the serial disk executor.
    private PlayerProfile player;
    private LeaderboardResponse board;
    private Status status = Status.LOADING;
    private boolean fetching;
    private boolean syncedDuringFetch;
    private boolean friendsChangedDuringFetch;
    private Long lastSync;

    public LeaderboardViewModel(Application application) {
        super(application);
        repository = LeaderboardRepository.get(application);
        lastSync = repository.syncEvents().getValue();
        refresh();
    }

    LiveData<State> state() {
        return state;
    }

    LiveData<Long> syncEvents() {
        return repository.syncEvents();
    }

    void onSynced(Long event) {
        if (event.equals(lastSync)) return;
        lastSync = event;
        repository.disk.execute(() -> {
            if (player == null || !player.needsSync()) return;
            LeaderboardResponse cached = repository.cached();
            if (player.detectedUsername(cached) != null) {
                board = cached;
                publish(status);
            }
            if (fetching) syncedDuringFetch = true;
            else beginRefresh();
        });
    }

    void refresh() {
        repository.disk.execute(this::beginRefresh);
    }

    void changeFriend(String id, boolean add, Consumer<Boolean> completed) {
        repository.disk.execute(() -> {
            boolean changed = repository.changeFriend(id, add);
            if (changed) {
                if (fetching) {
                    friendsChangedDuringFetch = true;
                    publish(Status.LOADING);
                } else {
                    beginRefresh();
                }
            }
            main.post(() -> completed.accept(changed));
        });
    }

    private void beginRefresh() {
        if (fetching) return;
        try {
            player = repository.profile();
            if (board == null) board = repository.cached();
            if (!repository.configured()) {
                publish(Status.UNCONFIGURED);
                return;
            }
            if (player.needsSync()) repository.start();
            if (!repository.online()) {
                publish(Status.OFFLINE);
                return;
            }
            fetching = true;
            publish(Status.LOADING);
            repository.network.execute(this::fetch);
        } catch (GeneralSecurityException | IOException | RuntimeException unavailable) {
            publish(Status.PROFILE_ERROR);
        }
    }

    private void fetch() {
        try {
            LeaderboardResponse response = repository.refresh();
            repository.disk.execute(() -> finishRefresh(response));
        } catch (GeneralSecurityException | IOException | RuntimeException failure) {
            repository.disk.execute(() -> finishRefresh(null));
        }
    }

    private void finishRefresh(LeaderboardResponse response) {
        fetching = false;
        boolean changed = syncedDuringFetch;
        boolean refreshFriends = friendsChangedDuringFetch;
        syncedDuringFetch = false;
        friendsChangedDuringFetch = false;
        try {
            // Read the current local name again, even when a request just failed.
            player = repository.profile();
            if (response != null) {
                board = response;
                publish(Status.READY);
            } else {
                publish(repository.online() ? Status.ERROR : Status.OFFLINE);
            }
            if (refreshFriends || (changed && !player.needsSync() && (response == null || response.myRank == null
                    || !response.myRank.username.equals(player.username)
                    || response.myRank.levelsCompleted < player.levelsCompleted))) beginRefresh();
        } catch (GeneralSecurityException | IOException | RuntimeException failure) {
            publish(Status.PROFILE_ERROR);
        }
    }

    Future<?> checkUsername(String name, Consumer<NameAvailability> completed) {
        return repository.usernameChecks.submit(() -> {
            NameAvailability result;
            try {
                result = repository.checkUsername(name)
                        ? NameAvailability.AVAILABLE : NameAvailability.TAKEN;
            } catch (ApiFailure failure) {
                result = failure.reason == ApiFailure.Reason.USERNAME_TAKEN
                        ? NameAvailability.TAKEN : NameAvailability.ERROR;
            } catch (LeaderboardRepository.Offline offline) {
                result = NameAvailability.OFFLINE;
            } catch (GeneralSecurityException | IOException | RuntimeException failure) {
                result = repository.online() ? NameAvailability.ERROR : NameAvailability.OFFLINE;
            }
            NameAvailability availability = result;
            main.post(() -> completed.accept(availability));
        });
    }

    void rename(String name, Consumer<Integer> completed) {
        if (!repository.online()) {
            completed.accept(R.string.rank_name_offline);
            return;
        }
        repository.network.execute(() -> {
            try {
                PlayerProfile updated = repository.renameOnline(name);
                repository.disk.execute(() -> {
                    player = updated;
                    publish(status);
                    if (fetching) syncedDuringFetch = true;
                    else beginRefresh();
                    main.post(() -> completed.accept(0));
                });
            } catch (ApiFailure failure) {
                int message = failure.reason == ApiFailure.Reason.USERNAME_TAKEN
                        ? R.string.rank_name_taken : R.string.rank_save_error;
                main.post(() -> completed.accept(message));
            } catch (LeaderboardRepository.Offline offline) {
                main.post(
                        () -> completed.accept(R.string.rank_name_offline));
            } catch (GeneralSecurityException | IOException | RuntimeException failure) {
                int message = repository.online()
                        ? R.string.rank_save_error : R.string.rank_name_offline;
                main.post(() -> completed.accept(message));
            }
        });
    }

    private void publish(Status next) {
        status = next;
        state.postValue(new State(player, board, next, repository.friends()));
    }
}
