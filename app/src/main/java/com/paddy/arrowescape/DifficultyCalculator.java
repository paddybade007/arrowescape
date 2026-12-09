package com.paddy.arrowescape;

final class DifficultyCalculator {
    static double score(LevelConfig config, LevelValidator.Geometry geometry, LevelSolver.Result solution) {
        double count = solution.solution().length;
        int edges = 0;
        for (int row = 0; row < config.rows(); row++) {
            for (int col = 0; col < config.columns(); col++) {
                int cell = row * config.columns() + col;
                if (geometry.owners()[cell] < 0) continue;
                if (row == 0 || geometry.owners()[cell - config.columns()] < 0) edges++;
                if (row + 1 == config.rows() || geometry.owners()[cell + config.columns()] < 0) edges++;
                if (col == 0 || geometry.owners()[cell - 1] < 0) edges++;
                if (col + 1 == config.columns() || geometry.owners()[cell + 1] < 0) edges++;
            }
        }
        double occupancy = geometry.activeCount() / (double) (config.rows() * config.columns());
        // Branching along one verified solution is a proxy for freedom of play, not an exhaustive count.
        return 2.3 * solution.maxChain() + 4.0 * solution.dependencies() / count
                + 9.0 * (1 - solution.initialChoices() / count)
                + 1.6 * geometry.activeCount() / count + 2.0 * geometry.bends() / count
                + 7.0 * occupancy + 8.0 * edges / geometry.activeCount()
                + Math.sqrt(geometry.activeCount()) * .55 - 2.0 * solution.logChoices() / count;
    }
}
