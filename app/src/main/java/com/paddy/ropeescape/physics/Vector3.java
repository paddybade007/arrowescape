package com.paddy.ropeescape.physics;

public class Vector3 {
    public float x;
    public float y;
    public float z;

    public Vector3() {
        this(0f, 0f, 0f);
    }

    public Vector3(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public Vector3(Vector3 other) {
        this.x = other.x;
        this.y = other.y;
        this.z = other.z;
    }

    public Vector3 set(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
        return this;
    }

    public Vector3 set(Vector3 v) {
        this.x = v.x;
        this.y = v.y;
        this.z = v.z;
        return this;
    }

    public Vector3 add(Vector3 v) {
        this.x += v.x;
        this.y += v.y;
        this.z += v.z;
        return this;
    }

    public Vector3 add(float dx, float dy, float dz) {
        this.x += dx;
        this.y += dy;
        this.z += dz;
        return this;
    }

    public static Vector3 add(Vector3 a, Vector3 b) {
        return new Vector3(a.x + b.x, a.y + b.y, a.z + b.z);
    }

    public Vector3 sub(Vector3 v) {
        this.x -= v.x;
        this.y -= v.y;
        this.z -= v.z;
        return this;
    }

    public static Vector3 sub(Vector3 a, Vector3 b) {
        return new Vector3(a.x - b.x, a.y - b.y, a.z - b.z);
    }

    public Vector3 scale(float scalar) {
        this.x *= scalar;
        this.y *= scalar;
        this.z *= scalar;
        return this;
    }

    public static Vector3 scale(Vector3 v, float scalar) {
        return new Vector3(v.x * scalar, v.y * scalar, v.z * scalar);
    }

    public float length() {
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    public float lengthSquared() {
        return x * x + y * y + z * z;
    }

    public Vector3 normalize() {
        float len = length();
        if (len > 1e-6f) {
            x /= len;
            y /= len;
            z /= len;
        }
        return this;
    }

    public static Vector3 normalize(Vector3 v) {
        Vector3 res = new Vector3(v);
        return res.normalize();
    }

    public float dot(Vector3 v) {
        return x * v.x + y * v.y + z * v.z;
    }

    public static float dot(Vector3 a, Vector3 b) {
        return a.x * b.x + a.y * b.y + a.z * b.z;
    }

    public Vector3 cross(Vector3 v) {
        float nx = y * v.z - z * v.y;
        float ny = z * v.x - x * v.z;
        float nz = x * v.y - y * v.x;
        return set(nx, ny, nz);
    }

    public static Vector3 cross(Vector3 a, Vector3 b) {
        return new Vector3(
                a.y * b.z - a.z * b.y,
                a.z * b.x - a.x * b.z,
                a.x * b.y - a.y * b.x
        );
    }

    public float distance(Vector3 v) {
        float dx = x - v.x;
        float dy = y - v.y;
        float dz = z - v.z;
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public float distanceSquared(Vector3 v) {
        float dx = x - v.x;
        float dy = y - v.y;
        float dz = z - v.z;
        return dx * dx + dy * dy + dz * dz;
    }

    public static Vector3 lerp(Vector3 a, Vector3 b, float t) {
        return new Vector3(
                a.x + (b.x - a.x) * t,
                a.y + (b.y - a.y) * t,
                a.z + (b.z - a.z) * t
        );
    }

    /**
     * Calculates shortest distance squared between segment (p1, p2) and segment (p3, p4).
     * Output parametric coords s, t placed in outST array if provided.
     */
    public static float segmentSegmentDistanceSquared(Vector3 p1, Vector3 p2, Vector3 p3, Vector3 p4, float[] outST) {
        float ux = p2.x - p1.x;
        float uy = p2.y - p1.y;
        float uz = p2.z - p1.z;
        float vx = p4.x - p3.x;
        float vy = p4.y - p3.y;
        float vz = p4.z - p3.z;
        float wx = p1.x - p3.x;
        float wy = p1.y - p3.y;
        float wz = p1.z - p3.z;

        float a = ux * ux + uy * uy + uz * uz;
        float b = ux * vx + uy * vy + uz * vz;
        float c = vx * vx + vy * vy + vz * vz;
        float d = ux * wx + uy * wy + uz * wz;
        float e = vx * wx + vy * wy + vz * wz;
        float D = a * c - b * b;
        float sc, sN, sD = D;
        float tc, tN, tD = D;

        if (D < 1e-6f) {
            sN = 0.0f;
            sD = 1.0f;
            tN = e;
            tD = c;
        } else {
            sN = (b * e - c * d);
            tN = (a * e - b * d);
            if (sN < 0.0f) {
                sN = 0.0f;
                tN = e;
                tD = c;
            } else if (sN > sD) {
                sN = sD;
                tN = e + b;
                tD = c;
            }
        }

        if (tN < 0.0f) {
            tN = 0.0f;
            if (-d < 0.0f) {
                sN = 0.0f;
            } else if (-d > a) {
                sN = sD;
            } else {
                sN = -d;
                sD = a;
            }
        } else if (tN > tD) {
            tN = tD;
            if ((-d + b) < 0.0f) {
                sN = 0.0f;
            } else if ((-d + b) > a) {
                sN = sD;
            } else {
                sN = (-d + b);
                sD = a;
            }
        }

        sc = (Math.abs(sN) < 1e-6f ? 0.0f : sN / sD);
        tc = (Math.abs(tN) < 1e-6f ? 0.0f : tN / tD);

        if (outST != null && outST.length >= 2) {
            outST[0] = sc;
            outST[1] = tc;
        }

        float dx = wx + (ux * sc - vx * tc);
        float dy = wy + (uy * sc - vy * tc);
        float dz = wz + (uz * sc - vz * tc);
        return dx * dx + dy * dy + dz * dz;
    }

    @Override
    public String toString() {
        return String.format("(%.2f, %.2f, %.2f)", x, y, z);
    }
}