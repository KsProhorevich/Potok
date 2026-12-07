package kursach.server.service;

import kursach.server.domain.Codes;
import kursach.server.domain.MetricBucket;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public final class SeriesAggregator {
    private SeriesAggregator() {
    }

    public record Point(Instant timestamp, BigDecimal value, long samples) {
    }

    public static List<Point> aggregate(List<MetricBucket> buckets, int stepSeconds) {
        List<Point> points = new ArrayList<>();
        if (buckets.isEmpty()) {
            return points;
        }
        Instant groupStart = null;
        BigDecimal weighted = BigDecimal.ZERO;
        BigDecimal sum = BigDecimal.ZERO;
        BigDecimal min = null;
        BigDecimal max = null;
        long samples = 0;
        Codes.AggregationType type = buckets.get(0).getMetric().getAggregation();
        for (MetricBucket bucket : buckets) {
            Instant aligned = align(bucket.getBucketStart(), stepSeconds);
            if (groupStart == null) {
                groupStart = aligned;
            }
            if (!aligned.equals(groupStart)) {
                points.add(finish(groupStart, type, weighted, sum, min, max, samples));
                groupStart = aligned;
                weighted = BigDecimal.ZERO;
                sum = BigDecimal.ZERO;
                min = null;
                max = null;
                samples = 0;
            }
            int count = bucket.getSampleCount() == null ? 0 : bucket.getSampleCount();
            samples += count;
            sum = sum.add(bucket.getSumValue());
            weighted = weighted.add(bucket.getAvgValue().multiply(BigDecimal.valueOf(Math.max(count, 1))));
            min = min == null || bucket.getMinValue().compareTo(min) < 0 ? bucket.getMinValue() : min;
            max = max == null || bucket.getMaxValue().compareTo(max) > 0 ? bucket.getMaxValue() : max;
        }
        if (groupStart != null && samples > 0) {
            points.add(finish(groupStart, type, weighted, sum, min, max, samples));
        }
        return points;
    }

    private static Point finish(Instant timestamp, Codes.AggregationType type, BigDecimal weighted, BigDecimal sum,
                                BigDecimal min, BigDecimal max, long samples) {
        BigDecimal value = switch (type) {
            case SUM -> sum;
            case MIN -> min;
            case MAX -> max;
            case AVG -> samples == 0 ? BigDecimal.ZERO : weighted.divide(BigDecimal.valueOf(samples), 6, RoundingMode.HALF_UP);
        };
        return new Point(timestamp, value, samples);
    }

    static Instant align(Instant timestamp, int stepSeconds) {
        long epoch = timestamp.getEpochSecond();
        long aligned = epoch - Math.floorMod(epoch, stepSeconds);
        return Instant.ofEpochSecond(aligned);
    }
}
