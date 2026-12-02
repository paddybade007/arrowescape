package com.paddy.ropeescape.gfx;

import com.paddy.ropeescape.game.Rope;
import com.paddy.ropeescape.physics.Vector3;

import java.util.ArrayList;
import java.util.List;

final class RopeCrossingLighting {
    static final int MAX_SPOTS = 12;
    private final List<ProjectedRope> projected = new ArrayList<>();

    static final class ProjectedRope {
        private float[] points = new float[0];
        private int pointCount;
        private float radius;
        private float minX, maxX, minY, maxY;
        final float[] spots = new float[MAX_SPOTS * 4];
        int spotCount;

        void project(Rope rope, float[] matrix, float aspect) {
            Vector3[] source = rope.getRenderPoints();
            radius = rope.physics.ropeRadius * rope.getReleaseScale();
            pointCount = source == null ? 0 : source.length;
            spotCount = 0;
            minX = minY = Float.POSITIVE_INFINITY;
            maxX = maxY = Float.NEGATIVE_INFINITY;
            if (points.length < pointCount * 4) points = new float[pointCount * 4];

            for (int i = 0; i < pointCount; i++) {
                Vector3 p = source[i];
                float w = matrix[3] * p.x + matrix[7] * p.y + matrix[11] * p.z + matrix[15];
                if (w <= 0f) {
                    pointCount = 0;
                    return;
                }
                int offset = i * 4;
                points[offset] = aspect * (matrix[0] * p.x + matrix[4] * p.y + matrix[8] * p.z + matrix[12]) / w;
                points[offset + 1] = (matrix[1] * p.x + matrix[5] * p.y + matrix[9] * p.z + matrix[13]) / w;
                points[offset + 2] = 1f / w;
                minX = Math.min(minX, points[offset]);
                maxX = Math.max(maxX, points[offset]);
                minY = Math.min(minY, points[offset + 1]);
                maxY = Math.max(maxY, points[offset + 1]);
            }
        }

        void addSpot(float x, float y, float width, float strength) {
            if (spotCount == MAX_SPOTS) return;
            for (int i = 0; i < spotCount * 4; i += 4) {
                float dx = spots[i] - x;
                float dy = spots[i + 1] - y;
                if (dx * dx + dy * dy < width * width * 0.06f && spots[i + 3] * strength > 0f) return;
            }
            int i = spotCount++ * 4;
            spots[i] = x;
            spots[i + 1] = y;
            spots[i + 2] = 1f / width;
            spots[i + 3] = strength;
        }
    }

    void update(List<Rope> ropes, float[] viewProjection, float aspect, float focalLength) {
        for (int i = 0; i < ropes.size(); i++) {
            if (i == projected.size()) projected.add(new ProjectedRope());
            projected.get(i).project(ropes.get(i), viewProjection, aspect);
        }

        for (int i = 0; i < ropes.size(); i++) {
            for (int j = i + 1; j < ropes.size(); j++) {
                findCrossings(projected.get(i), projected.get(j), focalLength);
            }
        }
    }

    ProjectedRope get(int index) {
        return projected.get(index);
    }

    private void findCrossings(ProjectedRope first, ProjectedRope second, float focalLength) {
        if (first.pointCount < 2 || second.pointCount < 2 || first.minX > second.maxX
                || second.minX > first.maxX || first.minY > second.maxY || second.minY > first.maxY) return;
        float[] a = first.points;
        float[] b = second.points;
        for (int i = 0; i + 4 < first.pointCount * 4; i += 4) {
            float ax = a[i + 4] - a[i];
            float ay = a[i + 5] - a[i + 1];
            float minX = Math.min(a[i], a[i + 4]);
            float maxX = Math.max(a[i], a[i + 4]);
            float minY = Math.min(a[i + 1], a[i + 5]);
            float maxY = Math.max(a[i + 1], a[i + 5]);

            for (int j = 0; j + 4 < second.pointCount * 4; j += 4) {
                if (Math.min(b[j], b[j + 4]) > maxX || Math.max(b[j], b[j + 4]) < minX
                        || Math.min(b[j + 1], b[j + 5]) > maxY || Math.max(b[j + 1], b[j + 5]) < minY) continue;

                float bx = b[j + 4] - b[j];
                float by = b[j + 5] - b[j + 1];
                float determinant = ax * by - ay * bx;
                if (Math.abs(determinant) < 1e-7f) continue;

                float dx = b[j] - a[i];
                float dy = b[j + 1] - a[i + 1];
                float s = (dx * by - dy * bx) / determinant;
                float t = (dx * ay - dy * ax) / determinant;
                if (s < 0f || s > 1f || t < 0f || t > 1f) continue;

                float depthA = a[i + 2] + (a[i + 6] - a[i + 2]) * s;
                float depthB = b[j + 2] + (b[j + 6] - b[j + 2]) * t;
                if (Math.abs(depthA - depthB) < 1e-5f) continue;

                float distance = Math.abs(1f / depthA - 1f / depthB);
                float strength = 1f - Math.min(0.7f, distance * 0.7f);
                ProjectedRope upper = depthA > depthB ? first : second;
                ProjectedRope lower = depthA > depthB ? second : first;
                float x = a[i] + ax * s;
                float y = a[i + 1] + ay * s;
                float width = Math.max(0.001f, focalLength * Math.max(depthA, depthB)
                        * (upper.radius * 2f + lower.radius));
                lower.addSpot(x, y, width, -0.60f * strength);
                upper.addSpot(x, y, width, 0.20f * strength);
            }
        }
    }
}
