package io.github.duckysmacky.combatdrones.client;

import java.util.ArrayList;
import java.util.List;

/** One camera session, measured in client ticks and blocks. */
final class FlightTrack {
    private static final int MAX_SAMPLES = 4097;

    static final class Sample {
        final double x, y, z;
        final double distance;

        Sample(double x, double y, double z, double distance) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.distance = distance;
        }
    }

    final String typeId;
    private final List<Sample> samples = new ArrayList<>();
    private int stride = 1;
    private int ticks = -1;

    FlightTrack(String typeId) {
        this.typeId = typeId;
    }

    void record(double x, double y, double z) {
        double distance = 0;
        if (!samples.isEmpty()) {
            Sample last = samples.get(samples.size() - 1);
            double dx = x - last.x, dy = y - last.y, dz = z - last.z;
            distance = last.distance + Math.sqrt(dx * dx + dy * dy + dz * dz);

            // Keep the latest tick even between samples, and thin long flights without losing either end.
            if (ticks % stride != 0) {
                samples.remove(samples.size() - 1);
            } else if (samples.size() == MAX_SAMPLES) {
                for (int i = 1; i <= MAX_SAMPLES / 2; i++) {
                    samples.set(i, samples.get(i * 2));
                }
                samples.subList(MAX_SAMPLES / 2 + 1, MAX_SAMPLES).clear();
                stride *= 2;
            }
        }
        ticks++;
        samples.add(new Sample(x, y, z, distance));
    }

    int duration() {
        return ticks;
    }

    int size() {
        return samples.size();
    }

    int tickAt(int index) {
        return Math.min(ticks, index * stride);
    }

    Sample get(int index) {
        return samples.get(index);
    }

    Sample at(double tick) {
        if (tick >= ticks) {
            return get(size() - 1);
        }
        int index = (int) tick / stride;
        Sample a = get(index), b = get(index + 1);
        double t = (tick - tickAt(index)) / (tickAt(index + 1) - tickAt(index));
        return new Sample(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t,
                a.distance + (b.distance - a.distance) * t);
    }
}
