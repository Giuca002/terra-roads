
package me.giuca002.roads;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;

public final class AStarPathfinder {

    private static final int SIZE = TerrainGrid.SIZE;

    private static final int[][] DIRECTIONS = {
            { 1, 0 },
            {-1, 0 },
            { 0, 1 },
            { 0,-1 },
            { 1, 1 },
            { 1,-1 },
            {-1, 1 },
            {-1,-1}
    };

    private AStarPathfinder() {
    }

    public record Point(int x, int z) {
    }

    private record Node(int x, int z, double fScore) {
    }

    public static List<Point> findPath(
            TerrainGrid terrain,
            int startX,
            int startZ,
            int goalX,
            int goalZ
    ) {
        if (!terrain.isWalkable(startX, startZ)
                || !terrain.isWalkable(goalX, goalZ)) {
            return List.of();
        }

        double[][] gScore = new double[SIZE][SIZE];
        boolean[][] closed = new boolean[SIZE][SIZE];

        int[][] parentX = new int[SIZE][SIZE];
        int[][] parentZ = new int[SIZE][SIZE];

        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {
                gScore[x][z] = Double.POSITIVE_INFINITY;
                parentX[x][z] = -1;
                parentZ[x][z] = -1;
            }
        }

        PriorityQueue<Node> open = new PriorityQueue<>(
                (a, b) -> Double.compare(a.fScore(), b.fScore())
        );

        gScore[startX][startZ] = 0.0;

        open.add(new Node(
                startX,
                startZ,
                heuristic(startX, startZ, goalX, goalZ)
        ));

        while (!open.isEmpty()) {
            Node current = open.poll();

            int x = current.x();
            int z = current.z();

            if (closed[x][z]) {
                continue;
            }

            if (x == goalX && z == goalZ) {
                return reconstructPath(
                        parentX,
                        parentZ,
                        startX,
                        startZ,
                        goalX,
                        goalZ
                );
            }

            closed[x][z] = true;

            for (int[] direction : DIRECTIONS) {
                int nextX = x + direction[0];
                int nextZ = z + direction[1];

                if (nextX < 0 || nextX >= SIZE
                        || nextZ < 0 || nextZ >= SIZE) {
                    continue;
                }

                if (closed[nextX][nextZ]
                        || !terrain.isWalkable(nextX, nextZ)) {
                    continue;
                }

                boolean diagonal =
                        direction[0] != 0 && direction[1] != 0;

                if (diagonal) {
                    if (!terrain.isWalkable(nextX, z)
                            || !terrain.isWalkable(x, nextZ)) {
                        continue;
                    }
                }

                int heightDifference = Math.abs(
                        terrain.heightAt(x, z)
                                - terrain.heightAt(nextX, nextZ)
                );

                if (heightDifference > 3) {
                    continue;
                }

                double distance = diagonal
                        ? Math.sqrt(2.0)
                        : 1.0;

                double movementCost = terrain.movementCost(
                        x,
                        z,
                        nextX,
                        nextZ
                );

                double tentativeG =
                        gScore[x][z] + distance * movementCost;

                if (tentativeG < gScore[nextX][nextZ]) {
                    parentX[nextX][nextZ] = x;
                    parentZ[nextX][nextZ] = z;

                    gScore[nextX][nextZ] = tentativeG;

                    open.add(new Node(
                            nextX,
                            nextZ,
                            tentativeG + heuristic(
                                    nextX,
                                    nextZ,
                                    goalX,
                                    goalZ
                            )
                    ));
                }
            }
        }

        return List.of();
    }

    private static double heuristic(
            int x,
            int z,
            int goalX,
            int goalZ
    ) {
        int dx = Math.abs(goalX - x);
        int dz = Math.abs(goalZ - z);

        return Math.max(dx, dz)
                + (Math.sqrt(2.0) - 1.0) * Math.min(dx, dz);
    }

    private static List<Point> reconstructPath(
            int[][] parentX,
            int[][] parentZ,
            int startX,
            int startZ,
            int goalX,
            int goalZ
    ) {
        List<Point> path = new ArrayList<>();

        int x = goalX;
        int z = goalZ;

        path.add(new Point(x, z));

        while (x != startX || z != startZ) {
            int previousX = parentX[x][z];
            int previousZ = parentZ[x][z];

            if (previousX < 0 || previousZ < 0) {
                return List.of();
            }

            x = previousX;
            z = previousZ;

            path.add(new Point(x, z));
        }

        Collections.reverse(path);
        return path;
    }
}
