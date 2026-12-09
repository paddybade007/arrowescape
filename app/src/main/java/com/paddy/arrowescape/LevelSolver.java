package com.paddy.arrowescape;

import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;

final class LevelSolver {
    record Result(int[] solution, int dependencies, int maxChain, int initialChoices, double logChoices) {}

    static Result solve(LevelDefinition level, LevelValidator.Geometry geometry) {
        LevelConfig config = level.config();
        int size = level.arrows().size();
        int[] pending = new int[size], depth = new int[size], seen = new int[size];
        List<List<Integer>> dependent = new ArrayList<>(size);
        for (int i = 0; i < size; i++) dependent.add(new ArrayList<>());
        int dependencies = 0;
        for (int i = 0; i < size; i++) {
            LevelDefinition.ArrowData arrow = level.arrows().get(i);
            int head = arrow.cells()[0];
            int x = head % config.columns() + arrow.dx();
            int y = head / config.columns() + arrow.dy();
            // The game ray crosses empty mask cells and can still hit an arrow beyond a hole.
            while (x >= 0 && y >= 0 && x < config.columns() && y < config.rows()) {
                int owner = geometry.owners()[y * config.columns() + x];
                LevelValidator.require(owner != i, "Arrow intersects its own exit ray");
                if (owner >= 0 && seen[owner] != i + 1) {
                    seen[owner] = i + 1;
                    dependent.get(owner).add(i);
                    pending[i]++;
                    dependencies++;
                }
                x += arrow.dx();
                y += arrow.dy();
            }
        }
        PriorityQueue<Integer> legal = new PriorityQueue<>(java.util.Comparator.reverseOrder());
        for (int i = 0; i < size; i++) if (pending[i] == 0) legal.add(i);
        int initialChoices = legal.size(), maxChain = 0, count = 0;
        double logChoices = 0;
        int[] solution = new int[size];
        while (!legal.isEmpty()) {
            logChoices += Math.log(legal.size());
            int freed = legal.remove();
            solution[count++] = freed;
            maxChain = Math.max(maxChain, depth[freed]);
            for (int wait : dependent.get(freed)) {
                depth[wait] = Math.max(depth[wait], depth[freed] + 1);
                if (--pending[wait] == 0) legal.add(wait);
            }
        }
        LevelValidator.require(count == size, "Deadlock");
        return new Result(solution, dependencies, maxChain, initialChoices, logChoices);
    }
}
