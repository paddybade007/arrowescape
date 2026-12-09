package com.paddy.arrowescape;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Build-time only. The app loads immutable, prevalidated level records. */
public final class LevelGenerator {
    public static void main(String[] args) throws IOException {
        Path assets = Path.of(args[0]);
        Path report = Path.of(args[1]);
        Files.createDirectories(assets);
        Files.createDirectories(report.getParent());
        List<byte[]> records = new ArrayList<>();
        Set<String> fingerprints = new HashSet<>();
        Set<Integer> specialShapes = new HashSet<>();
        Set<Long> seeds = new HashSet<>();
        StringBuilder csv = new StringBuilder("level,rows,columns,shape,expansion,arrows,difficulty,dependencies,max_chain,initial_moves,small,medium,long,extra_long,duplicate,solver\n");
        double previousScore = 0;
        for (int level = 1; level <= LevelConfig.COUNT; level++) {
            LevelConfig config = LevelConfig.of(level);
            if (level <= 200 && level % 5 == 0) LevelValidator.require(specialShapes.add(config.shape()), "Repeated special shape");
            Candidate best = choose(config, fingerprints, previousScore);
            previousScore = best.score;
            LevelDefinition definition = best.definition;
            fingerprints.add(best.fingerprint);
            LevelValidator.require(seeds.add(definition.seed()), "Repeated seed");
            LevelValidator.verifyGameplay(definition);
            records.add(encode(definition));
            int[] sizes = best.geometry.lengths();
            csv.append(String.format(Locale.ROOT, "%d,%d,%d,%s,%s,%d,%.2f,%d,%d,%d,%d,%d,%d,%d,no,solved%n",
                    level, config.rows(), config.columns(), Puzzle.SHAPES[config.shape()], config.expansion(),
                    definition.arrows().size(), best.score, best.solver.dependencies(), best.solver.maxChain(),
                    best.solver.initialChoices(), sizes[0], sizes[1], sizes[2], sizes[3]));
        }

        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(packed)) {
            output.writeInt(LevelRepository.MAGIC);
            output.writeShort(records.size());
            int offset = 0;
            for (byte[] entry : records) {
                output.writeInt(offset);
                offset += entry.length;
            }
            for (byte[] entry : records) output.write(entry);
        }
        byte[] asset = packed.toByteArray();
        for (int level = 1; level <= LevelConfig.COUNT; level++) {
            LevelDefinition decoded = LevelRepository.read(new ByteArrayInputStream(asset), level);
            LevelValidator.require(Arrays.equals(encode(decoded), records.get(level - 1)), "Asset round trip");
            LevelValidator.verifyGameplay(decoded);
        }
        Files.write(assets.resolve(LevelRepository.ASSET), asset);
        Files.writeString(report, csv);
        System.out.println("Validated " + records.size() + " unique campaign puzzles and stored solution sequences.");
    }

    private static Candidate choose(LevelConfig config, Set<String> fingerprints, double previousScore) {
        Candidate best = null;
        double low = Double.POSITIVE_INFINITY;
        int level = config.level();
        boolean harderPair = level == 4 || level == 9 || level == 14 || level == 23;
        double target = 52 + 130 * (1 - Math.exp(-level / 55d));
        if (harderPair) target = Math.max(target, previousScore + 2);
        int tries = 36;
        IllegalStateException lastFailure = null;
        for (int attempt = 0; attempt < tries; attempt++) {
            long seed = config.seed() + 0xd1b54a32d192ed03L * attempt;
            try {
                LevelDefinition trial = LevelDefinition.from(config, seed, Puzzle.generateCampaign(config, seed));
                LevelValidator.Geometry geometry = LevelValidator.geometry(trial);
                LevelSolver.Result solved = LevelSolver.solve(trial, geometry);
                double score = DifficultyCalculator.score(config, geometry, solved);
                if (harderPair && score <= previousScore) continue;
                double distance = Math.abs(score - target);
                if (distance >= low) continue;
                String fingerprint = LevelFingerprint.canonical(trial);
                if (fingerprints.contains(fingerprint)) continue;
                low = distance;
                LevelDefinition verified = new LevelDefinition(config, seed, trial.arrows(), solved.solution());
                best = new Candidate(verified, fingerprint, geometry, solved, score);
                if (attempt >= 4 && low < 2.0) break;
            } catch (IllegalStateException invalid) {
                lastFailure = invalid;
            }
        }
        if (best == null) throw new IllegalStateException("No valid arrangement for level " + config.level(), lastFailure);
        return best;
    }

    private static byte[] encode(LevelDefinition definition) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream output = new DataOutputStream(bytes)) { definition.write(output); }
        return bytes.toByteArray();
    }

    private record Candidate(LevelDefinition definition, String fingerprint, LevelValidator.Geometry geometry,
                             LevelSolver.Result solver, double score) {}
}
