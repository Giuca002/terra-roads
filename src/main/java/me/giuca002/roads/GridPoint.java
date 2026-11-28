package me.giuca002.roads;

public record GridPoint(int x, int z) {

    public long distanceSquared(GridPoint other) {
        long dx = (long) x - other.x;
        long dz = (long) z - other.z;
        return dx * dx + dz * dz;
    }

    public double distance(GridPoint other) {
        return Math.sqrt(distanceSquared(other));
    }
}
