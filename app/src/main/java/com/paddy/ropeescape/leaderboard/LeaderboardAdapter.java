package com.paddy.ropeescape.leaderboard;

import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.paddy.ropeescape.R;

import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

final class LeaderboardAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
    private static final int PODIUM = 1;
    private static final int[] AVATAR_COLORS = {
            0xFF135940, 0xFF51417C, 0xFF286079, 0xFF9C434B, 0xFF72552A
    };
    private static final int[] MEDAL_COLORS = {0xFFAD7119, 0xFF697988, 0xFF95562D};
    private static final int[] MEDAL_LIGHT = {0xFFFFF6D5, 0xFFF4FAFF, 0xFFFFEDDB};
    private static final int[] MEDAL_SHADE = {0xFFF6D487, 0xFFD8E1E7, 0xFFE7BB97};

    private final Consumer<LeaderboardPlayer> openPlayer;
    private LeaderboardResponse board;
    private Set<String> friends = Collections.emptySet();

    LeaderboardAdapter(Consumer<LeaderboardPlayer> openPlayer) {
        this.openPlayer = openPlayer;
        setStateRestorationPolicy(StateRestorationPolicy.PREVENT_WHEN_EMPTY);
    }

    void submit(LeaderboardResponse rankings, Set<String> currentFriends) {
        if (board == rankings && friends.equals(currentFriends)) return;
        board = rankings;
        friends = currentFriends;
        notifyDataSetChanged();
    }

    @Override
    public int getItemCount() {
        return board == null || board.totalPlayers == 0 ? 0
                : 1 + board.topThree.size() + board.remaining.size();
    }

    @Override
    public int getItemViewType(int position) {
        return position == 0 ? PODIUM : 0;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (type == PODIUM) return new Podium(inflater.inflate(R.layout.rank_header, parent, false));
        return new Row(inflater.inflate(R.layout.rank_row, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        if (holder instanceof Podium) {
            bindPodium((Podium) holder);
            return;
        }
        Row row = (Row) holder;
        int index = position - 1;
        LeaderboardPlayer player = index < board.topThree.size()
                ? board.topThree.get(index) : board.remaining.get(index - board.topThree.size());
        boolean mine = isMe(player);
        boolean canAddFriend = !mine && PlayerProfile.isLegacyId(player.playerId);
        boolean friend = friends.contains(player.playerId);
        Resources res = row.itemView.getResources();
        row.itemView.setBackgroundResource(mine ? R.drawable.bg_rank_row_me : R.drawable.bg_rank_row);
        row.position.setText(res.getString(R.string.rank_number, player.rank));
        row.position.setBackgroundResource(rankBadge(player.rank));
        row.position.setTextColor(player.rank <= 3 ? 0xFF174634 : Color.WHITE);
        bindAvatar(row.avatar, player.username, player.avatarSeed());
        row.name.setText(displayName(res, player, mine));
        row.levels.setText(String.valueOf(player.bestLevel));
        String completed = Integer.toString(player.levelsCompleted);
        row.time.setText(player.bestTimeMs > 0
                ? res.getString(R.string.rank_count_and_time, completed, formatTime(player.bestTimeMs))
                : res.getString(R.string.rank_count_only, completed));
        row.action.setText(canAddFriend ? (friend ? "✓" : "+") : "");
        row.itemView.setOnClickListener(canAddFriend ? v -> openPlayer.accept(player) : null);
        row.itemView.setClickable(canAddFriend);
        row.itemView.setFocusable(canAddFriend);
    }

    private void bindPodium(Podium podium) {
        for (int i = 0; i < podium.places.length; i++) {
            int rank = i + 1;
            LeaderboardPlayer player = null;
            for (LeaderboardPlayer candidate : board.topThree) {
                if (candidate.rank == rank) player = candidate;
            }
            bindPlace(podium.places[i], rank, player);
        }
    }

    private void bindPlace(View place, int rank, LeaderboardPlayer player) {
        Resources res = place.getResources();
        int index = rank - 1;
        float density = res.getDisplayMetrics().density;
        GradientDrawable fill = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{MEDAL_LIGHT[index], MEDAL_SHADE[index]});
        fill.setCornerRadius(17 * density);
        fill.setStroke(Math.round(density), MEDAL_COLORS[index]);
        place.setBackground(fill);
        place.setElevation((rank == 1 ? 4 : 2) * density);

        ImageView medal = place.findViewById(R.id.rank_medal);
        medal.setImageResource(rank == 1 ? R.drawable.ic_rank_crown : R.drawable.ic_medal);
        if (rank > 1) medal.setColorFilter(MEDAL_COLORS[index]);
        else medal.clearColorFilter();

        TextView avatar = place.findViewById(R.id.rank_avatar_initials);
        int size = Math.round((rank == 1 ? 49 : 36) * density);
        ViewGroup.LayoutParams avatarSize = avatar.getLayoutParams();
        avatarSize.width = avatarSize.height = size;
        avatar.setLayoutParams(avatarSize);
        bindAvatar(avatar, player == null ? "" : player.username, player == null ? "" : player.avatarSeed());
        TextView position = place.findViewById(R.id.rank_position);
        position.setText(res.getString(R.string.rank_number, rank));
        position.setTextColor(MEDAL_COLORS[index]);
        TextView name = place.findViewById(R.id.rank_name);
        name.setText(player == null ? res.getString(R.string.rank_waiting_player) : displayName(res, player, isMe(player)));
        ((TextView) place.findViewById(R.id.rank_levels)).setText(player == null ? "—"
                : res.getString(R.string.rank_level_value, player.bestLevel));
        ((TextView) place.findViewById(R.id.rank_time)).setText(player != null && player.bestTimeMs > 0
                ? formatTime(player.bestTimeMs) : " ");
    }

    private boolean isMe(LeaderboardPlayer player) {
        if (board.myRank == null || !board.myRank.playerId.equals(player.playerId)) return false;
        return !player.playerId.isEmpty() || (board.myRank.rank == player.rank
                && board.myRank.username.equalsIgnoreCase(player.username));
    }

    private static CharSequence displayName(Resources res, LeaderboardPlayer player, boolean mine) {
        return mine ? res.getString(R.string.rank_player_name, player.username) : player.username;
    }

    static void bindAvatar(TextView view, String name, String seed) {
        StringBuilder initials = new StringBuilder(2);
        for (String part : name.split("[ _]+")) {
            if (!part.isEmpty()) initials.append(part.charAt(0));
            if (initials.length() == 2) break;
        }
        view.setText(initials.length() == 0 ? "—" : initials.toString().toUpperCase(Locale.ROOT));
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(AVATAR_COLORS[Math.floorMod(seed.hashCode(), AVATAR_COLORS.length)]);
        view.setBackground(circle);
    }

    static String formatTime(long millis) {
        return String.format(Locale.US, "%d:%02d.%03d", millis / 60000, millis / 1000 % 60, millis % 1000);
    }

    private static int rankBadge(int rank) {
        if (rank == 1) return R.drawable.bg_rank_ribbon;
        if (rank == 2) return R.drawable.bg_rank_silver;
        if (rank == 3) return R.drawable.bg_rank_bronze;
        return R.drawable.bg_rank_avatar;
    }

    private static final class Podium extends RecyclerView.ViewHolder {
        final View[] places;
        Podium(View item) {
            super(item);
            places = new View[]{item.findViewById(R.id.rank_gold),
                    item.findViewById(R.id.rank_silver), item.findViewById(R.id.rank_bronze)};
        }
    }

    private static final class Row extends RecyclerView.ViewHolder {
        final TextView position, avatar, name, levels, time, action;
        Row(View item) {
            super(item);
            position = item.findViewById(R.id.rank_position);
            avatar = item.findViewById(R.id.rank_avatar_initials);
            name = item.findViewById(R.id.rank_name);
            levels = item.findViewById(R.id.rank_levels);
            time = item.findViewById(R.id.rank_time);
            action = item.findViewById(R.id.rank_friend_action);
        }
    }
}
